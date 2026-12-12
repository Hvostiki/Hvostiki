package com.bobryanskiy.hvostiki.core.domain.util

interface Clock {
    fun currentTimeMillis(): Long
}
