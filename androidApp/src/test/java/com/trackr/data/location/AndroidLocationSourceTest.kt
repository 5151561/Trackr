package com.trackr.data.location

import android.location.LocationManager
import android.os.Build
import com.trackr.core.domain.tracking.LocationCadence
import org.junit.Assert.assertEquals
import org.junit.Test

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
}
