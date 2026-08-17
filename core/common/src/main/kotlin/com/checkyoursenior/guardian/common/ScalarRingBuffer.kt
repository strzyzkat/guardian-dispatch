package com.checkyoursenior.guardian.common

class ScalarRingBuffer(val capacity: Int) {
    init {
        require(capacity > 0) { "capacity must be positive, was $capacity" }
    }

    private val timestamps = LongArray(capacity)
    private val values = FloatArray(capacity)
    private val scratch = FloatArray(capacity)

    private var head = 0

    var size: Int = 0
        private set

    var outOfOrderCount: Int = 0
        private set

    var samplesAdded: Long = 0L
        private set

    val outOfOrderRatio: Float
        get() = if (samplesAdded == 0L) 0f else outOfOrderCount.toFloat() / samplesAdded

    private var lastTimestamp = Long.MIN_VALUE

    val newestTimestampNanos: Long
        get() = if (size == 0) Long.MIN_VALUE else timestamps[indexOf(size - 1)]

    val oldestTimestampNanos: Long
        get() = if (size == 0) Long.MIN_VALUE else timestamps[indexOf(0)]

    val newestValue: Float
        get() = if (size == 0) Float.NaN else values[indexOf(size - 1)]

    fun add(timestampNanos: Long, value: Float) {
        if (size > 0 && timestampNanos < lastTimestamp) outOfOrderCount++
        samplesAdded++
        lastTimestamp = timestampNanos

        timestamps[head] = timestampNanos
        values[head] = value

        head = if (head + 1 == capacity) 0 else head + 1
        if (size < capacity) size++
    }

    fun clear() {
        head = 0
        size = 0
        outOfOrderCount = 0
        samplesAdded = 0L
        lastTimestamp = Long.MIN_VALUE
    }

    fun timestampAt(i: Int): Long = timestamps[indexOf(i)]

    fun valueAt(i: Int): Float = values[indexOf(i)]

    inline fun forEachInWindow(from: Long, to: Long, action: (Long, Float) -> Unit) {
        for (i in 0 until size) {
            val t = timestampAt(i)
            if (t in from..to) action(t, valueAt(i))
        }
    }

    fun countInWindow(from: Long, to: Long): Int {
        var n = 0
        for (i in 0 until size) {
            if (timestampAt(i) in from..to) n++
        }
        return n
    }

    fun medianInWindow(from: Long, to: Long): Float {
        var n = 0
        for (i in 0 until size) {
            val t = timestampAt(i)
            if (t in from..to) {
                val v = valueAt(i)
                if (!v.isNaN()) scratch[n++] = v
            }
        }
        if (n == 0) return Float.NaN
        java.util.Arrays.sort(scratch, 0, n)
        val mid = n / 2
        return if (n % 2 == 1) scratch[mid] else (scratch[mid - 1] + scratch[mid]) / 2f
    }

    private fun indexOf(i: Int): Int {
        if (i < 0 || i >= size) {
            throw IndexOutOfBoundsException("index $i out of bounds for size $size")
        }
        val start = if (size < capacity) 0 else head
        val p = start + i
        return if (p >= capacity) p - capacity else p
    }
}
