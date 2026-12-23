package com.trackr.data.location

import android.Manifest
import android.app.Application
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import android.os.SystemClock
import androidx.test.core.app.ApplicationProvider
import com.trackr.core.domain.tracking.LocationCadence
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AndroidLocationSourceTest {

    @Test
    fun android12PlusHighAccuracy_keepsGpsAndNetworkAlongsideFused() {
        val enabled = listOf(
            LocationManager.FUSED_PROVIDER,
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER
        )
        val providers = selectTrackingProviders(
            enabled = enabled,
            tier = LocationCadence.Tier.BOARDING_CHECK,
            sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE
        )
        assertEquals(
            listOf(
                LocationManager.FUSED_PROVIDER,
                LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER
            ),
            providers
        )
    }

    @Test
    fun android12PlusBalancedPower_keepsNetworkAlongsideFusedWithoutGps() {
        val enabled = listOf(
            LocationManager.FUSED_PROVIDER,
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER
        )
        val providers = selectTrackingProviders(
            enabled = enabled,
            tier = LocationCadence.Tier.RIDING,
            sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE
        )
        assertEquals(
            listOf(
                LocationManager.FUSED_PROVIDER,
                LocationManager.NETWORK_PROVIDER
            ),
            providers
        )
    }

    @Test
    fun fallsBackToGpsWhenOnlyGpsEnabled() {
        val providers = selectTrackingProviders(
            enabled = listOf(LocationManager.GPS_PROVIDER),
            tier = LocationCadence.Tier.RIDING,
            sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE
        )
        assertEquals(listOf(LocationManager.GPS_PROVIDER), providers)
    }

    /**
     * 回归测试（issue #88）：
     * 手机关闭再重开定位后 lastKnown 可能为空，首页走 currentFixes() 并发监听 fused/network/gps。
     * 每个 provider 必须注册独立的 LocationListener，不能共用同一个实例导致后注册的 gps 顶掉 fused 和 network，
     * 否则室内或 GPS 冷启动未出点时，network/fused 的回调完全收不到。
     */
    @Suppress("DEPRECATION")
    @Test
    fun currentFixes_registersIndependentListenersPerProvider_andReceivesNetworkFix() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        val lm = app.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val shadowLm = shadowOf(lm)
        shadowLm.setLocationEnabled(true)
        shadowLm.setProviderEnabled(LocationManager.FUSED_PROVIDER, true)
        shadowLm.setProviderEnabled(LocationManager.NETWORK_PROVIDER, true)
        shadowLm.setProviderEnabled(LocationManager.GPS_PROVIDER, true)

        val source = AndroidLocationSource(app)
        var receivedLat: Double? = null
        val job = launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
            val fix = withTimeout(2_000L) { source.currentFixes().first() }
            receivedLat = fix.lat
        }

        // 等 callbackFlow 完成监听器注册
        kotlinx.coroutines.yield()
        shadowOf(Looper.getMainLooper()).idle()

        // 三个 provider 应该各自有独立的监听器，而不是全部被最后一个（gps）覆盖成 1 个
        val fusedListeners = shadowLm.getLocationUpdateListeners(LocationManager.FUSED_PROVIDER)
        val networkListeners = shadowLm.getLocationUpdateListeners(LocationManager.NETWORK_PROVIDER)
        val gpsListeners = shadowLm.getLocationUpdateListeners(LocationManager.GPS_PROVIDER)
        assertEquals(1, fusedListeners.size)
        assertEquals(1, networkListeners.size)
        assertEquals(1, gpsListeners.size)
        assertTrue(fusedListeners.first() !== networkListeners.first())
        assertTrue(networkListeners.first() !== gpsListeners.first())

        // 模拟 GPS 尚未冷启动出点，仅 network 返回定位
        val networkLocation = Location(LocationManager.NETWORK_PROVIDER).apply {
            latitude = 31.2304
            longitude = 121.4737
            accuracy = 35f
            elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
        }
        shadowLm.simulateLocation(networkLocation)
        shadowOf(Looper.getMainLooper()).idle()

        job.join()
        assertEquals(31.2304, receivedLat ?: 0.0, 1e-4)

        // 收集结束后所有监听器都已注销
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(0, shadowLm.getLocationUpdateListeners(LocationManager.FUSED_PROVIDER).size)
        assertEquals(0, shadowLm.getLocationUpdateListeners(LocationManager.NETWORK_PROVIDER).size)
        assertEquals(0, shadowLm.getLocationUpdateListeners(LocationManager.GPS_PROVIDER).size)
    }
}
