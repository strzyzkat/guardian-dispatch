package com.checkyoursenior.guardian.emergency.dispatch

import android.Manifest
import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SmsManager
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.atomic.AtomicLong

class AndroidSmsSender(private val context: Context) : SmsSender {
    private val nextToken = AtomicLong()

    override fun availability(): SmsAvailability = when {
        !context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY) ->
            SmsAvailability.NO_TELEPHONY

        context.checkSelfPermission(Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED ->
            SmsAvailability.PERMISSION_DENIED

        else -> SmsAvailability.AVAILABLE
    }

    override suspend fun send(address: String, message: String): SmsSendResult {
        val manager = smsManager()
            ?: return SmsSendResult.Failed("this phone has no messaging service", retryable = false)
        return try {
            val parts = manager.divideMessage(message)
            awaitReceipts(parts.size) { sentIntents ->
                if (parts.size > 1) {
                    manager.sendMultipartTextMessage(address, null, parts, ArrayList(sentIntents), null)
                } else {
                    manager.sendTextMessage(address, null, message, sentIntents.first(), null)
                }
            }
        } catch (e: IllegalArgumentException) {
            SmsSendResult.Failed("that phone number cannot be texted ($e)", retryable = false)
        } catch (e: SecurityException) {
            SmsSendResult.Failed("permission to send text messages was withdrawn ($e)", retryable = false)
        }
    }

    private suspend fun awaitReceipts(
        parts: Int,
        handOver: (List<PendingIntent>) -> Unit,
    ): SmsSendResult {
        val expected = maxOf(parts, 1)
        val action = "${context.packageName}.$SENT_ACTION_SUFFIX.${nextToken.incrementAndGet()}"
        val codes = IntArray(expected) { UNREPORTED }
        var outstanding = expected

        return suspendCancellableCoroutine { continuation ->
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(receivedIn: Context, intent: Intent) {
                    val part = intent.getIntExtra(EXTRA_PART, -1)
                    if (part !in 0 until expected || codes[part] != UNREPORTED) return
                    codes[part] = resultCode
                    outstanding--
                    if (outstanding > 0) return
                    unregister(this)
                    if (continuation.isActive) continuation.resume(verdictOf(codes, expected)) { _, _, _ -> }
                }
            }
            register(receiver, action)
            continuation.invokeOnCancellation { unregister(receiver) }

            @Suppress("TooGenericExceptionCaught")
            try {
                handOver(List(expected) { part -> sentIntent(action, part) })
            } catch (e: RuntimeException) {
                unregister(receiver)
                throw e
            }
        }
    }

    private fun register(receiver: BroadcastReceiver, action: String) {
        val filter = IntentFilter(action)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(receiver, filter)
        }
    }

    private fun unregister(receiver: BroadcastReceiver) {
        runCatching { context.unregisterReceiver(receiver) }
    }

    private fun sentIntent(action: String, part: Int): PendingIntent = PendingIntent.getBroadcast(
        context,
        part,
        Intent(action).setPackage(context.packageName).putExtra(EXTRA_PART, part),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT,
    )

    private fun verdictOf(codes: IntArray, parts: Int): SmsSendResult {
        val failures = codes.filter { it != Activity.RESULT_OK }.map(::failureFor)
        if (failures.isEmpty()) return SmsSendResult.Sent(parts)
        return failures.firstOrNull { it.retryable } ?: failures.first()
    }

    private fun failureFor(code: Int): SmsSendResult.Failed = when (code) {
        SmsManager.RESULT_ERROR_NO_SERVICE ->
            SmsSendResult.Failed("there is no signal here", retryable = true)
        SmsManager.RESULT_ERROR_RADIO_OFF ->
            SmsSendResult.Failed("the phone's radio is switched off", retryable = true)
        SmsManager.RESULT_ERROR_NULL_PDU ->
            SmsSendResult.Failed("that message could not be encoded to send", retryable = false)
        else ->
            SmsSendResult.Failed("the phone could not send it (code $code)", retryable = true)
    }

    @Suppress("DEPRECATION")
    private fun smsManager(): SmsManager? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(SmsManager::class.java)
        } else {
            SmsManager.getDefault()
        }

    private companion object {
        const val SENT_ACTION_SUFFIX = "GUARDIAN_SMS_SENT"
        const val EXTRA_PART = "part"

        const val UNREPORTED = Int.MIN_VALUE
    }
}
