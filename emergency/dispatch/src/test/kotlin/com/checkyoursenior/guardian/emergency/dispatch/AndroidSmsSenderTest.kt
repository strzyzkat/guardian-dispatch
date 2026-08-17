package com.checkyoursenior.guardian.emergency.dispatch

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Looper
import android.telephony.SmsManager
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowContextImpl
import org.robolectric.shadows.ShadowSmsManager

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [SplittingShadowSmsManager::class])
class AndroidSmsSenderTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val application = shadowOf(context as Application)
    private val packages = shadowOf(context.packageManager)

    @Suppress("DEPRECATION")
    private val smsShadow: ShadowSmsManager
        get() = Shadow.extract(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(SmsManager::class.java)
            } else {
                SmsManager.getDefault()
            },
        )

    private val subject = AndroidSmsSender(context)

    private fun sendAcknowledged(
        address: String,
        message: String,
        vararg resultCodes: Int,
    ): SmsSendResult = runBlocking {
        val pending: Deferred<SmsSendResult> = async(Dispatchers.Unconfined) { subject.send(address, message) }
        acknowledge(*resultCodes)
        pending.await()
    }

    private fun acknowledge(vararg resultCodes: Int) {
        val intents = smsShadow.lastSentMultipartTextMessageParams?.sentIntents
            ?: listOfNotNull(smsShadow.lastSentTextMessageParams?.sentIntent)
        assertTrue("nothing was handed to SmsManager, so there is nothing to acknowledge", intents.isNotEmpty())
        intents.forEachIndexed { part, intent ->
            val code = resultCodes.getOrElse(part) { resultCodes.first() }
            intent.send(context, code, Intent())
        }
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Before
    fun setUp() {
        packages.setSystemFeature(PackageManager.FEATURE_TELEPHONY, true)
        application.grantPermissions(Manifest.permission.SEND_SMS)
    }

    @Test
    fun `a phone with the permission granted can send`() {
        assertEquals(SmsAvailability.AVAILABLE, subject.availability())
    }

    @Test
    fun `a declined SEND_SMS is reported as declined, not as a failure`() {
        application.denyPermissions(Manifest.permission.SEND_SMS)

        assertEquals(SmsAvailability.PERMISSION_DENIED, subject.availability())
    }

    @Test
    fun `a device with no radio is reported before the permission is even considered`() {
        packages.setSystemFeature(PackageManager.FEATURE_TELEPHONY, false)
        application.denyPermissions(Manifest.permission.SEND_SMS)

        assertEquals(SmsAvailability.NO_TELEPHONY, subject.availability())
    }

    @Test
    fun `a short message goes out as one text`() {
        val result = sendAcknowledged("+15550101", "GUARDIAN ALERT: a short one.", Activity.RESULT_OK)

        assertEquals(SmsSendResult.Sent(segmentCount = 1), result)
        val sent = requireNotNull(smsShadow.lastSentTextMessageParams) { "nothing reached SmsManager" }
        assertEquals("+15550101", sent.destinationAddress)
        assertEquals("GUARDIAN ALERT: a short one.", sent.text)
    }

    @Test
    fun `a message past one segment takes the multipart path and reports every part`() {
        val long = "GUARDIAN ALERT: ".repeat(20)

        val result = sendAcknowledged("+15550101", long, Activity.RESULT_OK)

        val sent = requireNotNull(smsShadow.lastSentMultipartTextMessageParams) { "expected a multipart send" }
        assertEquals("+15550101", sent.destinationAddress)
        assertEquals(sent.parts.size, (result as SmsSendResult.Sent).segmentCount)
        assertTrue("expected more than one part, got ${sent.parts.size}", sent.parts.size > 1)
    }

    @Test
    @Config(sdk = [Build.VERSION_CODES.O], shadows = [SplittingShadowSmsManager::class])
    fun `minSdk 26 reaches the same SmsManager through the pre-31 accessor`() {
        val result = sendAcknowledged("+15550101", "GUARDIAN ALERT: a short one.", Activity.RESULT_OK)

        assertEquals(SmsSendResult.Sent(segmentCount = 1), result)
        val sent = requireNotNull(smsShadow.lastSentTextMessageParams) { "nothing reached SmsManager on API 26" }
        assertEquals("+15550101", sent.destinationAddress)
    }

    @Test
    fun `a phone with no messaging service at all answers rather than throwing`() {
        val serviceName = requireNotNull(context.getSystemServiceName(SmsManager::class.java))
        Shadow.extract<ShadowContextImpl>((context as Application).baseContext)
            .removeSystemService(serviceName)

        val result = runBlocking { subject.send("+15550101", "GUARDIAN ALERT") }

        assertEquals(
            SmsSendResult.Failed("this phone has no messaging service", retryable = false),
            result,
        )
    }

    @Test
    fun `a message the radio refuses for want of signal is a retryable failure`() {
        val result = sendAcknowledged("+15550101", "GUARDIAN ALERT", SmsManager.RESULT_ERROR_NO_SERVICE)

        assertEquals(SmsSendResult.Failed("there is no signal here", retryable = true), result)
    }

    @Test
    fun `a radio switched off is retryable too`() {
        val result = sendAcknowledged("+15550101", "GUARDIAN ALERT", SmsManager.RESULT_ERROR_RADIO_OFF)

        assertEquals(SmsSendResult.Failed("the phone's radio is switched off", retryable = true), result)
    }

    @Test
    fun `a message that cannot be encoded is permanent, not retried`() {
        val result = sendAcknowledged("+15550101", "GUARDIAN ALERT", SmsManager.RESULT_ERROR_NULL_PDU)

        assertEquals(
            SmsSendResult.Failed("that message could not be encoded to send", retryable = false),
            result,
        )
    }

    @Test
    fun `a generic failure is retried, because the cost of not retrying is worse`() {
        val result = sendAcknowledged("+15550101", "GUARDIAN ALERT", SmsManager.RESULT_ERROR_GENERIC_FAILURE)

        assertTrue("expected a failure, got $result", result is SmsSendResult.Failed)
        assertTrue("a generic failure should be retried", (result as SmsSendResult.Failed).retryable)
    }

    @Test
    fun `a multipart message that fails halfway is a failure, not a partial success`() {
        val long = "GUARDIAN ALERT: ".repeat(20)

        val result = sendAcknowledged(
            "+15550101",
            long,
            Activity.RESULT_OK,
            SmsManager.RESULT_ERROR_NO_SERVICE,
        )

        assertEquals(SmsSendResult.Failed("there is no signal here", retryable = true), result)
    }

    @Test
    fun `a mixed multipart failure is retried if any part could succeed on a retry`() {
        val long = "GUARDIAN ALERT: ".repeat(20)

        val retryableFirst = sendAcknowledged(
            "+15550101",
            long,
            SmsManager.RESULT_ERROR_NO_SERVICE,
            SmsManager.RESULT_ERROR_NULL_PDU,
        )
        val retryableSecond = sendAcknowledged(
            "+15550101",
            long,
            SmsManager.RESULT_ERROR_NULL_PDU,
            SmsManager.RESULT_ERROR_NO_SERVICE,
        )

        assertEquals(
            "the same two failures in the other order were answered differently",
            retryableFirst,
            retryableSecond,
        )
        assertTrue("expected a failure, got $retryableFirst", retryableFirst is SmsSendResult.Failed)
        assertTrue(
            "a part that could succeed on a retry should be retried",
            (retryableFirst as SmsSendResult.Failed).retryable,
        )
    }

    @Test
    fun `a multipart message is not answered until every part has reported`() = runBlocking {
        val long = "GUARDIAN ALERT: ".repeat(20)
        val pending = async(Dispatchers.Unconfined) { subject.send("+15550101", long) }
        val intents = requireNotNull(smsShadow.lastSentMultipartTextMessageParams).sentIntents
        assertTrue("this fixture needs more than one part", intents.size > 1)

        intents.first().send(context, Activity.RESULT_OK, Intent())
        shadowOf(Looper.getMainLooper()).idle()

        assertTrue("answered on the first part alone", pending.isActive)
        intents.drop(1).forEach { it.send(context, Activity.RESULT_OK, Intent()) }
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(SmsSendResult.Sent(segmentCount = intents.size), pending.await())
    }

    @Test
    fun `a cancelled send leaves no receiver registered`() = runBlocking {
        val before = shadowOf(context as Application).registeredReceivers.size

        val pending = async(Dispatchers.Unconfined) { subject.send("+15550101", "GUARDIAN ALERT") }
        assertEquals(
            "the send should be waiting for a receipt",
            before + 1,
            shadowOf(context).registeredReceivers.size,
        )

        pending.cancel()
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(before, shadowOf(context).registeredReceivers.size)
    }

    @Test
    fun `two sends in flight do not answer each other`() = runBlocking {
        val first = async(Dispatchers.Unconfined) { subject.send("+15550101", "GUARDIAN ALERT: one") }
        val firstIntent = requireNotNull(smsShadow.lastSentTextMessageParams).sentIntent
        val second = async(Dispatchers.Unconfined) { subject.send("+15550102", "GUARDIAN ALERT: two") }
        val secondIntent = requireNotNull(smsShadow.lastSentTextMessageParams).sentIntent

        firstIntent.send(context, Activity.RESULT_OK, Intent())
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(SmsSendResult.Sent(segmentCount = 1), first.await())
        assertTrue("the second contact was answered by the first one's receipt", second.isActive)

        secondIntent.send(context, SmsManager.RESULT_ERROR_NO_SERVICE, Intent())
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(SmsSendResult.Failed("there is no signal here", retryable = true), second.await())
    }

    @Test
    fun `a send that throws at hand-over leaves no receiver behind`() {
        val before = shadowOf(context as Application).registeredReceivers.size

        val result = runBlocking { subject.send("", "GUARDIAN ALERT") }

        assertTrue("expected a failure value, got $result", result is SmsSendResult.Failed)
        assertEquals(before, shadowOf(context).registeredReceivers.size)
    }

    @Test
    fun `an unusable number comes back as a value, never as a throw`() {
        val result = runBlocking { subject.send("", "GUARDIAN ALERT") }

        assertTrue("expected a failure value, got $result", result is SmsSendResult.Failed)
        assertEquals(
            "a number that is not a number will not become one in two seconds",
            false,
            (result as SmsSendResult.Failed).retryable,
        )
    }
}
