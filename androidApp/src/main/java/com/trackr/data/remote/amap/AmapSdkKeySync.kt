package com.trackr.data.remote.amap

import com.trackr.core.data.repository.AmapKeyRepository
import com.trackr.core.domain.platform.AmapSdkKeyApplier
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/**
 * 监听 Android 槽的高德 Key 变化并重新注入高德 SDK。
 *
 * 所有 Key 修改均经由 [AmapKeyRepository] 写入，因此在应用级统一收集一次。
 * 启动时（已同意隐私说明的情况下）由 `TrackrApp` 通过 `MapSdkInitializer.initialize` 注入初始值，这里跳过当前值。
 */
class AmapSdkKeySync(
    private val amapKeys: AmapKeyRepository,
    private val applier: AmapSdkKeyApplier,
    private val appScope: CoroutineScope,
    /** 注入 SDK 的线程：和原来一样在主线程；测试可替换 */
    private val dispatcher: CoroutineDispatcher = Dispatchers.Main.immediate
) {

    private var job: Job? = null

    /** 开始收集；重复调用不会开第二个收集 */
    fun start() {
        if (job?.isActive == true) return
        job = appScope.launch(dispatcher) {
            amapKeys.androidKey
                .drop(1)
                .collect { key ->
                    if (amapKeys.privacyConsent.value == true) {
                        runCatching { applier.apply(key) }
                    }
                }
        }
    }
}
