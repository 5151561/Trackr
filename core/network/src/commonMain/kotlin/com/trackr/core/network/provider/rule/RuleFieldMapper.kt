package com.trackr.core.network.provider.rule

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlin.math.roundToInt

/**
 * 将 [FieldRule] 应用到单个 JSON 元素，产出基础类型字段值。
 */
internal object RuleFieldMapper {

    fun readString(
        element: JsonElement,
        rule: FieldRule?,
        fallback: String = ""
    ): String {
        if (rule == null) return fallback
        if (!rule.template.isNullOrEmpty()) {
            val vars = collectObjectVars(element)
            // 模板引用的字段缺一个就不用模板（否则会得到 "-" 这类残缺字符串），继续走 paths / default / fallback
            val complete = RuleTemplate.extractVariables(rule.template).all { !vars[it].isNullOrEmpty() }
            if (complete) {
                val rendered = RuleTemplate.render(rule.template, vars)
                if (rendered.isNotEmpty()) return applyValueMap(rendered, rule)
            }
        }
        val raw = extractRawString(element, rule)
        if (raw != null) {
            val mapped = applyValueMap(raw, rule)
            if (mapped.isNotEmpty()) return mapped
        }
        return rule.default?.content ?: fallback
    }

    fun readStringOrNull(element: JsonElement, rule: FieldRule?): String? =
        readString(element, rule, "").takeIf { it.isNotBlank() }

    fun readDouble(
        element: JsonElement,
        rule: FieldRule?,
        fallback: Double = 0.0
    ): Double {
        if (rule == null) return fallback
        val raw = extractRawString(element, rule)
        val parsed = raw?.trim()?.toDoubleOrNull()
        if (parsed != null && parsed.isFinite()) {
            return applyScaleOffset(parsed, rule)
        }
        return rule.default?.doubleOrNull ?: fallback
    }

    fun readDoubleOrNull(element: JsonElement, rule: FieldRule?): Double? {
        if (rule == null) return null
        val raw = extractRawString(element, rule)
        val parsed = raw?.trim()?.toDoubleOrNull()
        if (parsed != null && parsed.isFinite()) {
            return applyScaleOffset(parsed, rule)
        }
        return rule.default?.doubleOrNull
    }

    fun readInt(
        element: JsonElement,
        rule: FieldRule?,
        fallback: Int = 0
    ): Int {
        if (rule == null) return fallback
        val raw = extractRawString(element, rule)
        if (raw != null) {
            val mapped = applyValueMap(raw.trim(), rule)
            val asDouble = mapped.toDoubleOrNull()
            if (asDouble != null && asDouble.isFinite()) {
                return applyScaleOffset(asDouble, rule).roundToInt()
            }
        }
        return rule.default?.intOrNull ?: rule.default?.doubleOrNull?.roundToInt() ?: fallback
    }

    fun readIntOrNull(element: JsonElement, rule: FieldRule?): Int? {
        if (rule == null) return null
        val raw = extractRawString(element, rule)
        if (raw != null) {
            val mapped = applyValueMap(raw.trim(), rule)
            val asDouble = mapped.toDoubleOrNull()
            if (asDouble != null && asDouble.isFinite()) {
                return applyScaleOffset(asDouble, rule).roundToInt()
            }
        }
        return rule.default?.intOrNull ?: rule.default?.doubleOrNull?.roundToInt()
    }

    fun readBoolean(
        element: JsonElement,
        rule: FieldRule?,
        fallback: Boolean = false
    ): Boolean {
        if (rule == null) return fallback
        val raw = extractRawString(element, rule)?.trim()
        if (raw != null) {
            if (rule.equals != null) {
                return raw.equals(rule.equals, ignoreCase = true)
            }
            if (rule.trueValues.isNotEmpty()) {
                return rule.trueValues.any { it.equals(raw, ignoreCase = true) }
            }
            val mapped = applyValueMap(raw, rule)
            when (mapped.lowercase()) {
                "true", "1", "yes" -> return true
                "false", "0", "no", "" -> return false
            }
        }
        return rule.default?.booleanOrNull ?: fallback
    }

    private fun extractRawString(element: JsonElement, rule: FieldRule): String? {
        var found: String? = null
        for (path in rule.paths) {
            val node = RuleJsonPath.selectFirst(element, path) ?: continue
            val text = elementToString(node) ?: continue
            if (text.isNotEmpty()) {
                found = text
                break
            }
        }
        if (found == null) return null
        val delimiter = rule.split
        if (!delimiter.isNullOrEmpty()) {
            val parts = found.split(delimiter)
            val idx = rule.index ?: 0
            val resolved = if (idx < 0) parts.size + idx else idx
            return parts.getOrNull(resolved)?.trim()
        }
        return found
    }

    private fun elementToString(element: JsonElement): String? = when (element) {
        is JsonNull -> null
        is JsonPrimitive -> element.content
        else -> element.toString()
    }

    private fun applyScaleOffset(value: Double, rule: FieldRule): Double {
        var result = value
        if (rule.scale != null) result *= rule.scale
        if (rule.offset != null) result += rule.offset
        return result
    }

    private fun applyValueMap(value: String, rule: FieldRule): String =
        if (rule.valueMap.isEmpty()) value else rule.valueMap[value] ?: value

    private fun collectObjectVars(element: JsonElement): Map<String, String?> {
        val obj = element as? JsonObject ?: return emptyMap()
        val out = HashMap<String, String?>(obj.size)
        for ((k, v) in obj) {
            if (v is JsonPrimitive && v !is JsonNull) {
                out[k] = v.content
            }
        }
        return out
    }
}
