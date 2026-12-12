package com.bobryanskiy.hvostiki.core.util

import com.bobryanskiy.hvostiki.core.domain.util.IdGenerator
import java.util.UUID
import javax.inject.Inject

class UuidIdGenerator @Inject constructor() : IdGenerator {
    override fun generate(): String = UUID.randomUUID().toString()
}
