package com.trackr.core.data.local

import com.trackr.core.model.ComponentSlot
import com.trackr.core.model.ComponentStyle
import com.trackr.core.model.IconPackStyle
import com.trackr.core.model.RouteRailStyle
import com.trackr.core.model.TabBarStyle
import com.trackr.core.model.UxProfile
import com.trackr.core.model.VisualStyle
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/**
 * [UxProfile] 的字段级容错 JSON 编解码器（Android 与 iOS 仓库共用）。
 *
 * 兼容策略：
 * - 未知字段直接忽略；
 * - 未知可选覆写枚举值单字段回退为 `null`，保留其他已识别字段；
 * - 未知 `base_style` 回退为 [VisualStyle.Material]，保留其他已识别覆写；
 * - 仅整份 JSON 语法损坏或非对象时整体回退为 [UxProfile.MaterialDefault]。
 */
object UxProfileCodec {
    @OptIn(ExperimentalSerializationApi::class)
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    fun encode(profile: UxProfile): String = json.encodeToString(UxProfile.serializer(), profile)

    fun decode(raw: String?): UxProfile {
        if (raw.isNullOrBlank()) return UxProfile.MaterialDefault
        val obj = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull()
            ?: return UxProfile.MaterialDefault

        val baseStyle = obj.decodeEnumOrNull("base_style", VisualStyle.serializer())
            ?: VisualStyle.Material
        val tabBar = obj.decodeEnumOrNull("tab_bar", TabBarStyle.serializer())
        val routeRail = obj.decodeEnumOrNull("route_rail", RouteRailStyle.serializer())
        val iconPack = obj.decodeEnumOrNull("icon_pack", IconPackStyle.serializer())
        val sharedElements = obj.decodeBooleanOrNull("shared_elements")
        val microMotion = obj.decodeBooleanOrNull("micro_motion")

        // 各槽分别解码。未知组件或变体不能抹掉其他选择。
        val components = (obj["components"] as? JsonObject)?.let { choices ->
            buildMap {
                for (key in choices.keys) {
                    val slot = runCatching {
                        json.decodeFromJsonElement(ComponentSlot.serializer(), JsonPrimitive(key))
                    }.getOrNull() ?: continue
                    val style = choices.decodeEnumOrNull(key, ComponentStyle.serializer()) ?: continue
                    put(slot, style)
                }
            }
        }.orEmpty()
        return UxProfile(
            appearanceOverride = obj.decodeEnumOrNull("appearance", VisualStyle.serializer()),
            paletteOverride = obj.decodeEnumOrNull("palette", VisualStyle.serializer()),
            components = components,
            baseStyle = baseStyle,
            tabBarOverride = tabBar,
            routeRailOverride = routeRail,
            iconPackOverride = iconPack,
            sharedElementsOverride = sharedElements,
            microMotionOverride = microMotion,
        )
    }

    private fun <T> JsonObject.decodeEnumOrNull(key: String, serializer: KSerializer<T>): T? {
        val primitive = this[key] as? JsonPrimitive ?: return null
        if (!primitive.isString) return null
        return runCatching { json.decodeFromJsonElement(serializer, primitive) }.getOrNull()
    }

    private fun JsonObject.decodeBooleanOrNull(key: String): Boolean? {
        val primitive = this[key] as? JsonPrimitive ?: return null
        if (primitive.isString) return null
        return when (primitive.content) {
            "true" -> true
            "false" -> false
            else -> null
        }
    }
}
