package com.digitalsafety.app.core.util

import android.util.Log
import com.digitalsafety.app.BuildConfig

/**
 * Debug-only logging helper.
 *
 * Emits logs strictly when [BuildConfig.DEBUG] is true so production builds
 * never write diagnostic messages to system logcat.
 * Callers must still avoid passing raw URLs, domains, or exception messages.
 */
object SafeLogger {

    private inline fun emit(logCall: () -> Unit) {
        if (!BuildConfig.DEBUG) return
        try {
            logCall()
        } catch (_: RuntimeException) {
            // Android framework Log is unavailable in plain JVM unit tests.
        }
    }

    fun d(tag: String, message: String) = emit { Log.d(tag, message) }

    fun i(tag: String, message: String) = emit { Log.i(tag, message) }

    fun w(tag: String, message: String) = emit { Log.w(tag, message) }

    fun e(tag: String, message: String) = emit { Log.e(tag, message) }
}
