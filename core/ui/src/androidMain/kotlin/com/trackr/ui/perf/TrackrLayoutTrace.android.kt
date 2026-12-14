package com.trackr.ui.perf

import android.os.Build
import android.os.Trace

internal actual fun isPlatformTraceEnabled(): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        Trace.isEnabled()
    } else {
        true
    }

internal actual fun beginPlatformTrace(sectionName: String) {
    Trace.beginSection(sectionName)
}

internal actual fun endPlatformTrace() {
    Trace.endSection()
}
