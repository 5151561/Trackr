package com.trackr.core.model

/**
 * 线路请求统一从入口信息还原城市。线路响应只补缺失字段，切换城市后不能把异地收藏改成本地。
 * 旧入口可能只存了区划码、城市名，甚至没有任何城市信息（按当前城市查询）。
 */
fun resolveLineCity(
    selected: TransitCity,
    cityId: String,
    cityName: String,
    mygolbsCityCode: String?,
    line: BusLineDirection? = null
): TransitCity {
    val code = mygolbsCityCode?.takeIf { it.isNotBlank() }
        ?: line?.mygolbsCityCode?.takeIf { it.isNotBlank() }
    val name = cityName.ifBlank { line?.mygolbsCityName.orEmpty() }
    val city = TransitCity(cityId, name, mygolbsCityCode = code)
    val cleanName = ProvinceCityCatalog.cleanCityName(name)
    val selectedCleanName = ProvinceCityCatalog.cleanCityName(selected.cityName)
    val codeConflict = code != null && !selected.mygolbsCityCode.isNullOrBlank() && code != selected.mygolbsCityCode
    val sameCity = when {
        cityId.isNotBlank() && (cityId == selected.cityId || cityId == selected.mygolbsCityCode) -> true
        code != null && (code == selected.mygolbsCityCode || code == selected.cityId) -> true
        !codeConflict && cleanName.isNotBlank() && cleanName == selectedCleanName -> true
        else -> cityId.isBlank() && code == null && name.isBlank()
    }
    if (!sameCity) return city
    return selected.copy(
        cityId = selected.cityId.ifBlank { cityId },
        cityName = selected.cityName.ifBlank { name },
        mygolbsCityCode = selected.mygolbsCityCode?.takeIf { it.isNotBlank() } ?: code
    )
}
