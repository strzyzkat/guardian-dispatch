package com.checkyoursenior.guardian.common

class RingBuffer3f(val capacity: Int) {
    init {
        require(capacity > 0) { "capacity must be positive, was $capacity" }
    }

    private val timestamps = LongArray(capacity)
    private val v0 = FloatArray(capacity)
    private val v1 = FloatArray(capacity)
    private val v2 = FloatArray(capacity)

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

    fun add(timestampNanos: Long, x: Float, y: Float, z: Float) {
        if (size > 0 && timestampNanos < lastTimestamp) outOfOrderCount++
        samplesAdded++
        lastTimestamp = timestampNanos

        timestamps[head] = timestampNanos
        v0[head] = x
        v1[head] = y
        v2[head] = z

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

    fun v0At(i: Int): Float = v0[indexOf(i)]

    fun v1At(i: Int): Float = v1[indexOf(i)]

    fun v2At(i: Int): Float = v2[indexOf(i)]

    inline fun forEachInWindow(from: Long, to: Long, action: (Long, Float, Float, Float) -> Unit) {
        for (i in 0 until size) {
            val t = timestampAt(i)
            if (t in from..to) action(t, v0At(i), v1At(i), v2At(i))
        }
    }

    fun countInWindow(from: Long, to: Long): Int {
        var n = 0
        for (i in 0 until size) {
            if (timestampAt(i) in from..to) n++
        }
        return n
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
