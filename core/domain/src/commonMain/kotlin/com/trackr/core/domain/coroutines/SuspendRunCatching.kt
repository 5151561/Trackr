package com.trackr.core.domain.coroutines

import kotlinx.coroutines.CancellationException

/**
 * 和 runCatching 一样，但协程取消照常往上抛，不包成失败结果。
 */
inline fun <T> suspendRunCatching(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (ce: CancellationException) {
    throw ce
} catch (e: Throwable) {
    Result.failure(e)
}
