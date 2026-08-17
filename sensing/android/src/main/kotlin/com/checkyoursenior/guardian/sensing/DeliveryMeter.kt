package com.checkyoursenior.guardian.sensing

class DeliveryMeter {
    var deliveries: Long = 0L
        private set

    var samples: Long = 0L
        private set

    private var lastArrivalNanos = UNSET
    private var currentBatchSize = 0
    private var closedMin = Int.MAX_VALUE
    private var closedMax = 0

    val minBatchSize: Int
        get() = when {
            currentBatchSize == 0 -> if (closedMin == Int.MAX_VALUE) 0 else closedMin
            else -> minOf(closedMin, currentBatchSize)
        }

    val maxBatchSize: Int
        get() = maxOf(closedMax, currentBatchSize)

    val meanBatchSize: Float
        get() = if (deliveries == 0L) 0f else samples.toFloat() / deliveries

    fun record(arrivalNanos: Long, expectedPeriodNanos: Long) {
        val threshold = (expectedPeriodNanos.coerceAtLeast(1L)) / 2
        val newDelivery = lastArrivalNanos == UNSET || arrivalNanos - lastArrivalNanos > threshold
        if (newDelivery) {
            closeBatch()
            deliveries++
            currentBatchSize = 1
        } else {
            currentBatchSize++
        }
        lastArrivalNanos = arrivalNanos
        samples++
    }

    fun reset() {
        deliveries = 0L
        samples = 0L
        lastArrivalNanos = UNSET
        currentBatchSize = 0
        closedMin = Int.MAX_VALUE
        closedMax = 0
    }

    private fun closeBatch() {
        if (currentBatchSize == 0) return
        if (currentBatchSize < closedMin) closedMin = currentBatchSize
        if (currentBatchSize > closedMax) closedMax = currentBatchSize
    }

    private companion object {
        const val UNSET = Long.MIN_VALUE
    }
}
