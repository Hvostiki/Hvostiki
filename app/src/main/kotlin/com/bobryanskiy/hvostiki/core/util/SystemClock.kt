package com.bobryanskiy.hvostiki.core.util

import com.bobryanskiy.hvostiki.core.domain.util.Clock
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SystemClock @Inject constructor() : Clock {
    override fun currentTimeMillis(): Long = System.currentTimeMillis()
}
