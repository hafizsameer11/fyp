package com.fyp.teacher.util

/**
 * Hook for Firebase Crashlytics / Sentry. Replace implementation in production.
 */
object CrashReporting {
    fun recordException(t: Throwable) {
        AppLog.e("crash_report", t)
    }

    fun log(msg: String) {
        AppLog.d("breadcrumb: $msg")
    }
}
