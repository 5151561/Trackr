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
 *
 * `ctx` 是模板可用的额外变量：映射层算出的命名中间值（`vars`）和请求变量（`req.*`），
 * 由 [RuleMapScope] 组装；模板里同名时它们覆盖元素自身的字段。
 */
internal object RuleFieldMapper {

    fun readString(
        element: JsonElement,
        rule: FieldRule?,
        fallback: String = "",
        ctx: Map<String, String?> = emptyMap()
    ): String {
        if (rule == null) return fallback
        renderTemplate(element, rule, ctx)?.let { return applyValueMap(it, rule) }
        val raw = extractRawString(element, rule)
        if (raw != null) {
            val mapped = applyValueMap(raw, rule)
            if (mapped.isNotEmpty()) return mapped
        }
        return rule.default?.content ?: fallback
    }

    fun readStringOrNull(element: JsonElement, rule: FieldRule?, ctx: Map<String, String?> = emptyMap()): String? =
        readString(element, rule, "", ctx).takeIf { it.isNotBlank() }

    /**
     * 模板引用的变量缺一个就不用模板（否则会得到 "-" 这类残缺字符串），返回 null，
     * 调用方继续走 paths / default / fallback。
     */
    private fun renderTemplate(element: JsonElement, rule: FieldRule, ctx: Map<String, String?>): String? {
        val template = rule.template
        if (template.isNullOrEmpty()) return null
        val vars = collectObjectVars(element)
        if (ctx.isNotEmpty()) vars.putAll(ctx)
        val complete = RuleTemplate.extractVariables(template).all { !vars[it].isNullOrEmpty() }
        if (!complete) return null
        val rendered = RuleTemplate.render(template, vars).takeIf { it.isNotEmpty() } ?: return null
        return pickNumber(rendered, rule)
    }

    private val NUMBER = Regex("-?\\d+(?:\\.\\d+)?")

    /** 写了 `numberAt` 时只留文字里的第几个数字；数字不够时返回 null（当作没取到） */
    private fun pickNumber(text: String, rule: FieldRule): String? {
        val at = rule.numberAt ?: return text
        val numbers = NUMBER.findAll(text).map { it.value }.toList()
        val idx = if (at < 0) numbers.size + at else at
        return numbers.getOrNull(idx)
    }

    /** 模板优先，其次按路径取值（含 split）；数值 / 布尔类字段共用 */
    private fun rawValue(element: JsonElement, rule: FieldRule, ctx: Map<String, String?>): String? =
        renderTemplate(element, rule, ctx) ?: extractRawString(element, rule)

    fun readDouble(
        element: JsonElement,
        rule: FieldRule?,
        fallback: Double = 0.0,
        ctx: Map<String, String?> = emptyMap()
    ): Double {
        if (rule == null) return fallback
        val raw = rawValue(element, rule, ctx)
        val parsed = raw?.trim()?.toDoubleOrNull()
        if (parsed != null && parsed.isFinite()) {
            return applyScaleOffset(parsed, rule)
        }
        return rule.default?.doubleOrNull ?: fallback
    }

    fun readDoubleOrNull(element: JsonElement, rule: FieldRule?, ctx: Map<String, String?> = emptyMap()): Double? {
        if (rule == null) return null
        val raw = rawValue(element, rule, ctx)
        val parsed = raw?.trim()?.toDoubleOrNull()
        if (parsed != null && parsed.isFinite()) {
            return applyScaleOffset(parsed, rule)
        }
        return rule.default?.doubleOrNull
    }

    fun readInt(
        element: JsonElement,
        rule: FieldRule?,
        fallback: Int = 0,
        ctx: Map<String, String?> = emptyMap()
    ): Int {
        if (rule == null) return fallback
        val raw = rawValue(element, rule, ctx)
        if (raw != null) {
            val mapped = applyValueMap(raw.trim(), rule)
            val asDouble = mapped.toDoubleOrNull()
            if (asDouble != null && asDouble.isFinite()) {
                return applyScaleOffset(asDouble, rule).roundToInt()
            }
        }
        return rule.default?.intOrNull ?: rule.default?.doubleOrNull?.roundToInt() ?: fallback
    }

    fun readIntOrNull(element: JsonElement, rule: FieldRule?, ctx: Map<String, String?> = emptyMap()): Int? {
        if (rule == null) return null
        val raw = rawValue(element, rule, ctx)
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
        fallback: Boolean = false,
        ctx: Map<String, String?> = emptyMap()
    ): Boolean {
        if (rule == null) return fallback
        val raw = rawValue(element, rule, ctx)?.trim()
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
            val part = parts.getOrNull(resolved)?.trim() ?: return null
            return pickNumber(part, rule)
        }
        return pickNumber(found, rule)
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

    private fun collectObjectVars(element: JsonElement): MutableMap<String, String?> {
        val obj = element as? JsonObject ?: return HashMap()
        val out = HashMap<String, String?>(obj.size)
        for ((k, v) in obj) {
            if (v is JsonPrimitive && v !is JsonNull) {
                out[k] = v.content
            }
        }
        return out
    }
}

/**
 * 映射时模板可用的额外变量：请求变量（`req.*`）+ 各层 `vars` 算出的命名中间值。
 * 下层继承上层（如站点列表里每条线能用站点那层的 vars），同名时下层覆盖。
 */
internal class RuleMapScope private constructor(private val ctx: Map<String, String?>) {

    /** 在 [element] 上按书写顺序算出 [vars]，后面的可以引用前面的，得到下一层作用域 */
    fun enter(element: JsonElement, vars: Map<String, FieldRule>): RuleMapScope {
        if (vars.isEmpty()) return this
        val next = LinkedHashMap(ctx)
        for ((name, rule) in vars) {
            // 本层算不出来时保留上层的同名值（如 grouped 模式下线路层的值在方向层取不到）
            RuleFieldMapper.readStringOrNull(element, rule, next)?.let { next[name] = it }
        }
        return RuleMapScope(next)
    }

    /** 按 [joins] 给 [element] 找关联元素，把关联元素上算出的值加进作用域；找不到的不加 */
    fun join(element: JsonElement, joins: List<PreparedJoin>): RuleMapScope {
        if (joins.isEmpty()) return this
        var next: LinkedHashMap<String, String?>? = null
        for (j in joins) {
            val key = RuleFieldMapper.readStringOrNull(element, j.rule.on, next ?: ctx)?.trim() ?: continue
            val matched = j.index[key] ?: continue
            val target = next ?: LinkedHashMap(ctx).also { next = it }
            for ((name, rule) in j.rule.vars) {
                RuleFieldMapper.readStringOrNull(matched, rule, target)?.let { target[name] = it }
            }
        }
        return next?.let { RuleMapScope(it) } ?: this
    }

    /** 在响应根 [root] 上为每条关联规则建好索引（每个映射调用建一次） */
    fun prepareJoins(root: JsonElement, rules: List<JoinRule>): List<PreparedJoin> = rules.map { rule ->
        val index = LinkedHashMap<String, JsonElement>()
        for (el in RuleJsonPath.selectAll(root, rule.itemsPath, RuleValidator.MAX_ITEMS)) {
            val k = RuleFieldMapper.readStringOrNull(el, rule.key, ctx)?.trim() ?: continue
            if (k !in index) index[k] = el
        }
        PreparedJoin(rule, index)
    }

    class PreparedJoin(val rule: JoinRule, val index: Map<String, JsonElement>)

    /** 绑定到一个元素上的读取器 */
    fun on(element: JsonElement): RuleFieldReader = RuleFieldReader(element, ctx)

    companion object {
        val EMPTY = RuleMapScope(emptyMap())

        /** 不给映射模板用的请求变量：令牌、用户定位、请求自己的计算变量（可能含签名或密钥） */
        val HIDDEN_REQUEST_VARS = setOf("token", "userLat", "userLng", "lat", "lng")

        /** 从发请求时的变量里挑出可以给映射模板用的，加上 `req.` 前缀 */
        fun ofRequest(requestVars: Map<String, String?>): RuleMapScope = RuleMapScope(
            requestVars.filterKeys { it !in HIDDEN_REQUEST_VARS }.mapKeys { "req.${it.key}" }
        )
    }
}

/** [RuleFieldMapper] 绑定了元素和作用域的简写 */
internal class RuleFieldReader(private val element: JsonElement, private val ctx: Map<String, String?>) {
    fun readString(rule: FieldRule?, fallback: String = "") = RuleFieldMapper.readString(element, rule, fallback, ctx)
    fun readStringOrNull(rule: FieldRule?) = RuleFieldMapper.readStringOrNull(element, rule, ctx)
    fun readDouble(rule: FieldRule?, fallback: Double = 0.0) = RuleFieldMapper.readDouble(element, rule, fallback, ctx)
    fun readDoubleOrNull(rule: FieldRule?) = RuleFieldMapper.readDoubleOrNull(element, rule, ctx)
    fun readInt(rule: FieldRule?, fallback: Int = 0) = RuleFieldMapper.readInt(element, rule, fallback, ctx)
    fun readIntOrNull(rule: FieldRule?) = RuleFieldMapper.readIntOrNull(element, rule, ctx)
    fun readBoolean(rule: FieldRule?, fallback: Boolean = false) = RuleFieldMapper.readBoolean(element, rule, fallback, ctx)
}
