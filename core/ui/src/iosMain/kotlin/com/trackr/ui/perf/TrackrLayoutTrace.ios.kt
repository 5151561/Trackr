package com.trackr.ui.perf

internal actual fun isPlatformTraceEnabled(): Boolean = false

internal actual fun beginPlatformTrace(sectionName: String) = Unit

internal actual fun endPlatformTrace() = Unit
