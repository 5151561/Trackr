package com.trackr.core.data.theme

import com.trackr.core.model.ColorTokenKeys
import com.trackr.core.model.CustomColorThemeLibrary
import com.trackr.core.model.SavedColorTheme
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/**
 * 导入主题 JSON 的解析结果。
 */
sealed interface ThemeJsonImportResult {
    data class Success(
        val name: String,
        val formatLabel: String,
        val light: Map<String, Int>,
        val dark: Map<String, Int>,
        val trackrLight: Map<String, Int>,
        val trackrDark: Map<String, Int>,
        val ignoredInvalidCount: Int = 0,
    ) : ThemeJsonImportResult {
        val totalCount: Int get() = light.size + dark.size + trackrLight.size + trackrDark.size
        val hasTrackrTokens: Boolean get() = trackrLight.isNotEmpty() || trackrDark.isNotEmpty()
    }

    data class Error(val message: String) : ThemeJsonImportResult
}

/**
 * 自定义配色库的持久化编解码，以及 Trackr JSON v1 / Google Material Theme Builder JSON 的导入导出。
 */
object CustomColorThemeCodec {

    private val persistenceJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
        explicitNulls = false
    }

    private val prettyJson = Json {
        prettyPrint = true
        encodeDefaults = true
    }

    fun encodeLibrary(library: CustomColorThemeLibrary): String =
        persistenceJson.encodeToString(CustomColorThemeLibrary.serializer(), library.normalized())

    fun decodeLibrary(raw: String?): CustomColorThemeLibrary {
        if (raw.isNullOrBlank()) return CustomColorThemeLibrary()
        return runCatching {
            persistenceJson.decodeFromString(CustomColorThemeLibrary.serializer(), raw).normalized()
        }.getOrElse { CustomColorThemeLibrary() }
    }

    /**
     * 解析用户导入的主题 JSON：
     * 1. 自动识别 Google Material Theme Builder 导出的 `material-theme.json`（含 `schemes.light` / `schemes.dark`）；
     * 2. 自动识别 Trackr 主题配置 v1（`format = "trackr-theme"`，`light` / `dark` + 可选 `trackr.light` / `trackr.dark`）；
     * 3. 兼容仅包含顶层 `light` / `dark` 对象的通用色板 JSON。
     */
    fun parseThemeJson(raw: String, fallbackName: String? = null): ThemeJsonImportResult {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            return ThemeJsonImportResult.Error("JSON 内容为空")
        }
        val root = try {
            persistenceJson.parseToJsonElement(trimmed).jsonObject
        } catch (e: Exception) {
            return ThemeJsonImportResult.Error("JSON 格式无效：${e.message ?: "无法解析"}")
        }

        val light = linkedMapOf<String, Int>()
        val dark = linkedMapOf<String, Int>()
        val trackrLight = linkedMapOf<String, Int>()
        val trackrDark = linkedMapOf<String, Int>()
        var invalidCount = 0

        fun absorbM3(obj: JsonObject?, target: MutableMap<String, Int>) {
            if (obj == null) return
            for ((k, v) in obj) {
                if (k !in ColorTokenKeys.m3KeySet) continue
                val hex = (v as? JsonPrimitive)?.contentOrNull
                val rgb = parseColorHex(hex)
                if (rgb != null) target[k] = rgb else invalidCount++
            }
        }

        fun absorbTrackr(obj: JsonObject?, target: MutableMap<String, Int>) {
            if (obj == null) return
            for ((k, v) in obj) {
                if (k !in ColorTokenKeys.trackrKeySet) continue
                val hex = (v as? JsonPrimitive)?.contentOrNull
                val rgb = parseColorHex(hex)
                if (rgb != null) target[k] = rgb else invalidCount++
            }
        }

        val schemesObj = root["schemes"] as? JsonObject
        val lightObj = root["light"] as? JsonObject
        val darkObj = root["dark"] as? JsonObject
        val trackrObj = root["trackr"] as? JsonObject

        val formatLabel: String
        val rawName = (root["name"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()

        when {
            schemesObj != null && (schemesObj["light"] is JsonObject || schemesObj["dark"] is JsonObject) -> {
                formatLabel = "Material Theme Builder"
                absorbM3(schemesObj["light"] as? JsonObject, light)
                absorbM3(schemesObj["dark"] as? JsonObject, dark)
                // 也容错支持在 MTB JSON 同级附加 trackr 字段
                absorbTrackr(trackrObj?.get("light") as? JsonObject, trackrLight)
                absorbTrackr(trackrObj?.get("dark") as? JsonObject, trackrDark)
            }
            lightObj != null || darkObj != null || trackrObj != null -> {
                val fmt = (root["format"] as? JsonPrimitive)?.contentOrNull
                formatLabel = if (fmt == "trackr-theme") "Trackr JSON v1" else "自定义色板 JSON"
                absorbM3(lightObj, light)
                absorbM3(darkObj, dark)
                // 若用户直接把 go/warn/walk 写在 light/dark 顶层，也友好接纳
                absorbTrackr(lightObj, trackrLight)
                absorbTrackr(darkObj, trackrDark)
                absorbTrackr(trackrObj?.get("light") as? JsonObject, trackrLight)
                absorbTrackr(trackrObj?.get("dark") as? JsonObject, trackrDark)
            }
            else -> {
                return ThemeJsonImportResult.Error("未找到 schemes.light/dark 或 light/dark 颜色字段")
            }
        }

        val total = light.size + dark.size + trackrLight.size + trackrDark.size
        if (total == 0) {
            return ThemeJsonImportResult.Error("未解析到任何有效的 #RRGGBB 颜色 Token")
        }

        val seedHint = (root["seed"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        val resolvedName = when {
            rawName.isNotEmpty() -> rawName
            !fallbackName.isNullOrBlank() -> fallbackName.removeSuffix(".json").trim().ifEmpty { "导入的配色" }
            seedHint.isNotEmpty() -> "MTB 配色 ($seedHint)"
            else -> "导入的配色"
        }

        return ThemeJsonImportResult.Success(
            name = resolvedName,
            formatLabel = formatLabel,
            light = light,
            dark = dark,
            trackrLight = trackrLight,
            trackrDark = trackrDark,
            ignoredInvalidCount = invalidCount,
        )
    }

    /**
     * 导出为 Trackr 原生主题 JSON v1。
     * @param fullExport true 导出合并基准色后的完整 Token 表；false 仅导出用户修改过的覆写项。
     */
    fun exportTrackrJson(
        theme: SavedColorTheme,
        baseLight: Map<String, Int>,
        baseDark: Map<String, Int>,
        baseTrackrLight: Map<String, Int>,
        baseTrackrDark: Map<String, Int>,
        fullExport: Boolean,
    ): String {
        val lightOut = if (fullExport) baseLight + theme.light else theme.light
        val darkOut = if (fullExport) baseDark + theme.dark else theme.dark
        val trackrLightOut = if (fullExport) baseTrackrLight + theme.trackrLight else theme.trackrLight
        val trackrDarkOut = if (fullExport) baseTrackrDark + theme.trackrDark else theme.trackrDark

        val root = buildJsonObject {
            put("format", "trackr-theme")
            put("schemaVersion", 1)
            put("name", theme.name)
            putJsonObject("light") {
                for (k in ColorTokenKeys.m3Keys) {
                    lightOut[k]?.let { put(k, formatRgbHex(it)) }
                }
            }
            putJsonObject("dark") {
                for (k in ColorTokenKeys.m3Keys) {
                    darkOut[k]?.let { put(k, formatRgbHex(it)) }
                }
            }
            if (trackrLightOut.isNotEmpty() || trackrDarkOut.isNotEmpty()) {
                putJsonObject("trackr") {
                    putJsonObject("light") {
                        for (k in ColorTokenKeys.trackrKeys) {
                            trackrLightOut[k]?.let { put(k, formatRgbHex(it)) }
                        }
                    }
                    putJsonObject("dark") {
                        for (k in ColorTokenKeys.trackrKeys) {
                            trackrDarkOut[k]?.let { put(k, formatRgbHex(it)) }
                        }
                    }
                }
            }
        }
        return prettyJson.encodeToString(JsonObject.serializer(), root)
    }

    /**
     * 导出为 Google Material Theme Builder 兼容格式（`schemes.light` / `schemes.dark`）。
     */
    fun exportMtbJson(
        theme: SavedColorTheme,
        baseLight: Map<String, Int>,
        baseDark: Map<String, Int>,
    ): String {
        val lightOut = baseLight + theme.light
        val darkOut = baseDark + theme.dark
        val seedHex = lightOut["primary"]?.let(::formatRgbHex) ?: "#1F5FD6"
        val root = buildJsonObject {
            put("description", "Exported from Trackr (${theme.name})")
            put("seed", seedHex)
            putJsonObject("schemes") {
                putJsonObject("light") {
                    for (k in ColorTokenKeys.m3Keys) {
                        lightOut[k]?.let { put(k, formatRgbHex(it)) }
                    }
                }
                putJsonObject("dark") {
                    for (k in ColorTokenKeys.m3Keys) {
                        darkOut[k]?.let { put(k, formatRgbHex(it)) }
                    }
                }
            }
        }
        return prettyJson.encodeToString(JsonObject.serializer(), root)
    }

    fun formatRgbHex(rgb: Int): String {
        val masked = rgb and 0xFFFFFF
        return "#" + masked.toString(16).uppercase().padStart(6, '0')
    }

    /**
     * 解析 `#RRGGBB`、`RRGGBB` 或 `#AARRGGBB`（取低 24 位 RGB）。无效返回 null。
     */
    fun parseColorHex(raw: String?): Int? {
        if (raw == null) return null
        val cleaned = raw.trim().removePrefix("#")
        val hex6 = when (cleaned.length) {
            6 -> cleaned
            8 -> cleaned.substring(2) // #AARRGGBB -> RRGGBB
            else -> return null
        }
        return hex6.toIntOrNull(16)?.takeIf { it in 0..0xFFFFFF }
    }
}
