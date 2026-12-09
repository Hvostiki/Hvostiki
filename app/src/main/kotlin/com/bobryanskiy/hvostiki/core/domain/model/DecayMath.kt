package com.bobryanskiy.hvostiki.core.domain.model

object DecayMath {
    const val MS_PER_SECOND = 1000L

    fun points(anchor: Long, now: Long, secondsPerPoint: Long): Int =
        (((now - anchor) / MS_PER_SECOND) / secondsPerPoint).toInt().coerceAtLeast(0)

    fun consumedMs(anchor: Long, now: Long, secondsPerPoint: Long): Long =
        points(anchor, now, secondsPerPoint).toLong() * secondsPerPoint * MS_PER_SECOND
}
