package com.trackr.core.model

/**
 * 换了数据源以后，把旧数据源下选的城市对到新数据源城市表里的同一个城市。
 *
 * 各数据源的 cityId 写法不一样（有的是数字编号，有的是「莆田市」这样的名字），旧城市原样带到新数据源，
 * 请求里填的就是对方认不得的 cityId，什么都查不到。对的顺序：
 * 1. cityId 和名字都一样：本来就是这张表里的城市，原样返回；
 * 2. 6 位区划码一样：名字也对得上的优先（同一个区划码下可能有几条，如「昆明市」和「昆明市（安宁市）」），
 *    名字对不上时只在这个区划码只有一条时采用；
 * 3. 名字去掉「市」等后缀后一样，且只有一条。
 *
 * 都对不上返回 null。
 */
fun List<TransitCity>.findSameCity(old: TransitCity): TransitCity? {
    if (isEmpty()) return null
    firstOrNull { it.cityId == old.cityId && it.cityName == old.cityName }?.let { return it }

    val oldName = ProvinceCityCatalog.cleanCityName(old.cityName)
    val code = old.mygolbsCityCode?.trim()?.takeIf { it.isNotEmpty() }
    if (code != null) {
        val sameCode = filter { it.mygolbsCityCode?.trim() == code }
        if (oldName.isNotBlank()) {
            sameCode.firstOrNull { ProvinceCityCatalog.cleanCityName(it.cityName) == oldName }?.let { return it }
        }
        sameCode.singleOrNull()?.let { return it }
    }
    if (oldName.isBlank()) return null
    return filter { ProvinceCityCatalog.cleanCityName(it.cityName) == oldName }.singleOrNull()
}
