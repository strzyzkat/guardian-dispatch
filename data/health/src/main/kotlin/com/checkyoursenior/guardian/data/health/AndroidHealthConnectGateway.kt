package com.checkyoursenior.guardian.data.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter

internal class AndroidHealthConnectGateway(private val context: Context) : HealthConnectGateway {
    private val client: HealthConnectClient by lazy { HealthConnectClient.getOrCreate(context) }

    override fun status(): HealthConnectStatus =
        when (HealthConnectClient.getSdkStatus(context)) {
            HealthConnectClient.SDK_AVAILABLE -> HealthConnectStatus.AVAILABLE
            HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> HealthConnectStatus.UPDATE_REQUIRED
            else -> HealthConnectStatus.NOT_INSTALLED
        }

    override suspend fun grantedPermissions(): Set<String> =
        client.permissionController.getGrantedPermissions()

    override suspend fun readHeartRate(window: VitalsWindow): List<HeartRateReading> =
        client
            .readRecords(
                ReadRecordsRequest(
                    recordType = HeartRateRecord::class,
                    timeRangeFilter = TimeRangeFilter.between(window.start, window.end),
                ),
            )
            .records
            .flatMap { record -> record.samples }
            .map { sample -> HeartRateReading(sample.time.toEpochMilli(), sample.beatsPerMinute.toInt()) }

    override suspend fun readSteps(window: VitalsWindow): Long? =
        client
            .aggregate(
                AggregateRequest(
                    metrics = setOf(StepsRecord.COUNT_TOTAL),
                    timeRangeFilter = TimeRangeFilter.between(window.start, window.end),
                ),
            )[StepsRecord.COUNT_TOTAL]
}
