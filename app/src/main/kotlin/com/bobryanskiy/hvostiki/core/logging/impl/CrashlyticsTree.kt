package com.bobryanskiy.hvostiki.core.logging.impl

import android.util.Log
import com.google.firebase.crashlytics.FirebaseCrashlytics
import timber.log.Timber

class CrashlyticsTree : Timber.Tree() {
    override fun log(priority: Int, tag: String?, message: String, t: Throwable?) {
        if (priority < Log.INFO) return
        val crashlytics = FirebaseCrashlytics.getInstance()
        crashlytics.log("${tag.orEmpty()}: $message")
        if (t != null && priority >= Log.ERROR) crashlytics.recordException(t)
    }
}
