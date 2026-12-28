package com.trackr.data.repository

import android.content.Context
import android.location.Geocoder
import com.trackr.core.data.repository.PlatformGeocoder
import java.util.Locale

/** 系统 Geocoder 逆地理兜底 */
internal class AndroidGeocoder(context: Context) : PlatformGeocoder {
    private val appContext: Context = context.applicationContext ?: context

    override suspend fun locate(wgsLat: Double, wgsLng: Double): Pair<String?, String?>? {
        if (!Geocoder.isPresent()) return null
        @Suppress("DEPRECATION")
        val address = Geocoder(appContext, Locale.CHINA)
            .getFromLocation(wgsLat, wgsLng, 1)
            ?.firstOrNull()
            ?: return null
        val city = address.locality ?: address.subAdminArea ?: address.adminArea
        val district = address.subLocality?.takeIf { it.isNotBlank() }
            ?: address.subAdminArea?.takeIf { it.isNotBlank() && it != city }
        return city to district
    }
}
