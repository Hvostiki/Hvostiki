package com.bobryanskiy.hvostiki.core.domain.provider

interface StringProvider {
    fun getString(resId: Int, vararg formatArgs: Any): String
}
