package com.checkyoursenior.guardian.data.health

import androidx.activity.result.contract.ActivityResultContract
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.StepsRecord

object HealthPermissions {
    val HEART_RATE: String = HealthPermission.getReadPermission(HeartRateRecord::class)

    val STEPS: String = HealthPermission.getReadPermission(StepsRecord::class)

    val REQUESTED: Set<String> = setOf(HEART_RATE, STEPS)

    fun requestContract(): ActivityResultContract<Set<String>, Set<String>> =
        PermissionController.createRequestPermissionResultContract()
}
