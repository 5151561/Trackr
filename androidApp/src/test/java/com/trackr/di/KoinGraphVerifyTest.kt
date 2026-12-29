package com.trackr.di

import com.trackr.ui.screens.me.ThemeJsonIoViewModel
import android.app.Application
import android.content.Context
import androidx.lifecycle.SavedStateHandle
import com.trackr.TrackrApp
import com.trackr.core.model.DataSourceType
import com.trackr.core.navigation.ScreenKey
import com.trackr.core.network.provider.ITransitProvider
import com.trackr.ui.screens.linedetail.LineDetailViewModel
import com.trackr.ui.screens.search.SearchViewModel
import com.trackr.ui.screens.stopdetail.ChooseBoardedBusViewModel
import com.trackr.ui.screens.stopdetail.StopDetailViewModel
import kotlinx.coroutines.CoroutineDispatcher
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngine
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import com.trackr.ui.screens.me.ReminderEditViewModel
import org.junit.runner.RunWith
import org.koin.core.annotation.KoinInternalApi
import org.koin.core.context.GlobalContext
import org.koin.core.parameter.ParametersHolder
import org.koin.core.parameter.emptyParametersHolder
import org.koin.core.parameter.parametersOf
import org.koin.dsl.module
import org.koin.test.verify.verify
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.reflect.KClass

/**
 * Koin 没有编译期检查，缺绑定只会在运行时崩。这里两层把关：
 * 1. 静态：对完整的 [appModules] 跑 `verify()`，检查每个定义的构造参数都有绑定；
 * 2. 运行时：在 Robolectric 里用 App 启动时装好的真实 Koin 图，把每个模块的每个定义都实际取一次。
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class KoinGraphVerifyTest {

    /** Koin 不管、由 Android 或调用方提供的类型 */
    private val extraTypes: List<KClass<*>> = listOf(
        Context::class,
        Application::class,
        // HttpClient 的构造参数（Koin 里用 createTrackrHttpClient() 现建）
        HttpClientEngine::class,
        HttpClientConfig::class,
        // verify 会检查所有公开构造函数：TransitProviderCoordinator 主构造函数收 Map，次构造函数收一个 ITransitProvider；
        // Koin 里用次构造函数，传的是 DelegatingCustomTransitProvider（Custom / Rule Provider 收读配置的 lambda，见 Function0）
        Map::class,
        ITransitProvider::class,
        // LiveProgressNotifier 收四个 lambda（读实时通知开关、取下一程线路名、读锁屏开关、读乘车码平台），在模块里现写
        Function0::class,
        Function1::class,
        // AndroidTrackingController 收一个启动前台服务的 lambda（测试替换用，Koin 里用默认值）
        Function2::class,
        // 各功能模块的 ViewModel / 数据层对象：IO 调度器使用构造参数默认值
        CoroutineDispatcher::class,
        // entry 级 ViewModel 的 SavedStateHandle 由 koinViewModel() 从导航 entry 获取
        SavedStateHandle::class
    )

    @Test
    fun appModules_verifyTogether() {
        module { includes(appModules) }.verify(extraTypes = extraTypes)
    }

    /** 带参数的定义：按类型给一份样例参数 */
    private fun parametersFor(type: KClass<*>): ParametersHolder = when (type) {
        LineDetailViewModel::class -> parametersOf(
            ScreenKey.LineDetail(
                cityId = "034",
                lineId = "line-1",
                targetOrder = 3,
                stopId = "stop-3",
                source = DataSourceType.CUSTOM,
                lineName = "1路"
            )
        )
        StopDetailViewModel::class -> parametersOf(
            ScreenKey.StopDetail(
                cityId = "034",
                stopId = "stop-3",
                stopName = "人民广场",
                physicalStId = "",
                namesakeStId = "",
                lat = 31.23,
                lng = 121.47
            )
        )
        // 页面里由 koinViewModel() 从导航 entry 带进来；这里手动给一个
        SearchViewModel::class -> parametersOf(SavedStateHandle())
        ChooseBoardedBusViewModel::class -> parametersOf(ScreenKey.ChooseBoardedBus(sessionId = "s-1"))
        ThemeJsonIoViewModel::class -> parametersOf(ScreenKey.ThemeJsonIo())
        ReminderEditViewModel::class -> parametersOf(ScreenKey.ReminderEdit(reminderId = "rem-1"))
        else -> emptyParametersHolder()
    }

    @OptIn(KoinInternalApi::class)
    @Test
    // 只有运行时校验需要真实应用。保留 Robolectric Main，避免重置调度器和后台预热并发。
    @Config(application = TrackrApp::class)
    fun everyDefinition_resolvesAtRuntime() {
        val koin = GlobalContext.get()
        val definitions = appModules.flatMap { it.mappings.values }.map { it.beanDefinition }.distinct()
        assertTrue("应至少有一个定义", definitions.isNotEmpty())

        for (definition in definitions) {
            val type = definition.primaryType
            val instance: Any? = koin.getOrNull(type, definition.qualifier) { parametersFor(type) }
            assertNotNull("取不到 ${type.qualifiedName}（qualifier=${definition.qualifier}）", instance)
            assertTrue(
                "${type.qualifiedName} 取到的实例类型不对：${instance!!::class.qualifiedName}",
                type.isInstance(instance)
            )
        }
    }
}
