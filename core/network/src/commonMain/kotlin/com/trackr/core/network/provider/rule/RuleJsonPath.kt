package com.trackr.core.network.provider.rule

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject

/**
 * 确定性轻量 JSONPath 子集求值器（纯 Kotlin，无正则回溯，最大深度 16）。
 *
 * 支持语法：
 * - `$`：当前节点
 * - `.field`：对象字段
 * - `['field.name']` / `["field.name"]`：带特殊字符的对象字段
 * - `[0]`、`[-1]`：数组下标（支持负索引）
 * - `[*]`：展开数组全部元素
 *
 * 刻意不支持递归扫描（`..`）与脚本过滤（`[?()]`），保证求值时间线性可控。
 */
internal object RuleJsonPath {

    const val MAX_DEPTH = 16
    const val DEFAULT_MAX_RESULTS = 2_000
    private const val PARSE_CACHE_MAX_ENTRIES = 512

    sealed interface Segment {
        data class Field(val name: String) : Segment
        data class Index(val index: Int) : Segment
        data object Wildcard : Segment
    }

    private class CompiledPath(
        val segments: List<Segment>,
        val hasWildcard: Boolean
    )

    private val cacheLock = SynchronizedObject()
    private val parseCache = LinkedHashMap<String, CompiledPath>(64)

    /** 校验语法；合法返回 null，非法返回中文错误原因 */
    fun validate(expr: String): String? = runCatching { compile(expr) }.exceptionOrNull()?.message

    fun parse(raw: String): List<Segment> = compile(raw).segments

    private fun compile(raw: String): CompiledPath {
        synchronized(cacheLock) {
            parseCache.remove(raw)?.let { hit ->
                parseCache[raw] = hit
                return hit
            }
        }
        val segments = parseUncached(raw)
        val compiled = CompiledPath(
            segments = segments,
            hasWildcard = segments.any { it === Segment.Wildcard }
        )
        synchronized(cacheLock) {
            if (parseCache.size >= PARSE_CACHE_MAX_ENTRIES) {
                val eldest = parseCache.keys.firstOrNull()
                if (eldest != null) parseCache.remove(eldest)
            }
            parseCache[raw] = compiled
        }
        return compiled
    }

    private fun parseUncached(raw: String): List<Segment> {
        val expr = raw.trim()
        if (expr.isEmpty()) throw IllegalArgumentException("JSONPath 不能为空")
        if (!expr.startsWith("$")) throw IllegalArgumentException("JSONPath 必须以 $ 开头：$raw")
        if (expr == "$") return emptyList()

        val segments = ArrayList<Segment>()
        var i = 1
        while (i < expr.length) {
            if (segments.size >= MAX_DEPTH) {
                throw IllegalArgumentException("JSONPath 嵌套深度超过上限（$MAX_DEPTH）：$raw")
            }
            when (expr[i]) {
                '.' -> {
                    i++
                    if (i >= expr.length) throw IllegalArgumentException("JSONPath 结尾不能是 '.'：$raw")
                    if (expr[i] == '.') throw IllegalArgumentException("不支持递归扫描 '..'：$raw")
                    if (expr[i] == '*') {
                        segments.add(Segment.Wildcard)
                        i++
                    } else {
                        val start = i
                        while (i < expr.length && expr[i] != '.' && expr[i] != '[') i++
                        val name = expr.substring(start, i)
                        if (name.isEmpty()) throw IllegalArgumentException("JSONPath 字段名为空：$raw")
                        segments.add(Segment.Field(name))
                    }
                }
                '[' -> {
                    i++
                    if (i >= expr.length) throw IllegalArgumentException("JSONPath 缺少 ']'：$raw")
                    when (expr[i]) {
                        '*' -> {
                            i++
                            if (i >= expr.length || expr[i] != ']') {
                                throw IllegalArgumentException("JSONPath 通配符应为 '[*]'：$raw")
                            }
                            i++
                            segments.add(Segment.Wildcard)
                        }
                        '\'', '"' -> {
                            val quote = expr[i++]
                            val sb = StringBuilder()
                            var closed = false
                            while (i < expr.length) {
                                val c = expr[i++]
                                if (c == '\\' && i < expr.length) {
                                    sb.append(expr[i++])
                                } else if (c == quote) {
                                    closed = true
                                    break
                                } else {
                                    sb.append(c)
                                }
                            }
                            if (!closed || i >= expr.length || expr[i] != ']') {
                                throw IllegalArgumentException("JSONPath 引号字段未正确闭合：$raw")
                            }
                            i++
                            segments.add(Segment.Field(sb.toString()))
                        }
                        '?' -> throw IllegalArgumentException("不支持脚本过滤表达式 '[?()]'：$raw")
                        else -> {
                            val start = i
                            while (i < expr.length && expr[i] != ']') i++
                            if (i >= expr.length) throw IllegalArgumentException("JSONPath 缺少 ']'：$raw")
                            val idxStr = expr.substring(start, i).trim()
                            val idx = idxStr.toIntOrNull()
                                ?: throw IllegalArgumentException("JSONPath 数组下标非法：[$idxStr]（$raw）")
                            i++
                            segments.add(Segment.Index(idx))
                        }
                    }
                }
                else -> throw IllegalArgumentException("JSONPath 语法非法（位置 $i）：$raw")
            }
        }
        return segments
    }

    fun selectAll(
        root: JsonElement,
        expr: String,
        maxResults: Int = DEFAULT_MAX_RESULTS
    ): List<JsonElement> = selectAllCompiled(root, compile(expr), maxResults)

    private fun selectAllCompiled(
        root: JsonElement,
        compiled: CompiledPath,
        maxResults: Int
    ): List<JsonElement> {
        val segments = compiled.segments
        if (segments.isEmpty()) return listOf(root)
        if (!compiled.hasWildcard) {
            return selectSingleChain(root, segments)?.let(::listOf) ?: emptyList()
        }
        var current = listOf(root)
        for (segment in segments) {
            if (current.isEmpty()) break
            val next = ArrayList<JsonElement>()
            for (node in current) {
                when (segment) {
                    is Segment.Field -> {
                        if (node is JsonObject) {
                            node[segment.name]?.takeUnless { it is JsonNull }?.let(next::add)
                        }
                    }
                    is Segment.Index -> {
                        if (node is JsonArray && node.isNotEmpty()) {
                            val resolved = if (segment.index < 0) node.size + segment.index else segment.index
                            if (resolved in node.indices) {
                                node[resolved].takeUnless { it is JsonNull }?.let(next::add)
                            }
                        }
                    }
                    Segment.Wildcard -> {
                        when (node) {
                            is JsonArray -> {
                                for (item in node) {
                                    if (next.size >= maxResults) break
                                    if (item !is JsonNull) next.add(item)
                                }
                            }
                            is JsonObject -> {
                                for (item in node.values) {
                                    if (next.size >= maxResults) break
                                    if (item !is JsonNull) next.add(item)
                                }
                            }
                            else -> Unit
                        }
                    }
                }
                if (next.size >= maxResults) break
            }
            current = next
        }
        return current
    }

    /** 无通配符路径零集合分配直取单值 */
    private fun selectSingleChain(root: JsonElement, segments: List<Segment>): JsonElement? {
        var node: JsonElement = root
        for (i in segments.indices) {
            when (val segment = segments[i]) {
                is Segment.Field -> {
                    val obj = node as? JsonObject ?: return null
                    val next = obj[segment.name] ?: return null
                    if (next is JsonNull) return null
                    node = next
                }
                is Segment.Index -> {
                    val arr = node as? JsonArray ?: return null
                    if (arr.isEmpty()) return null
                    val resolved = if (segment.index < 0) arr.size + segment.index else segment.index
                    if (resolved !in arr.indices) return null
                    val next = arr[resolved]
                    if (next is JsonNull) return null
                    node = next
                }
                Segment.Wildcard -> return null
            }
        }
        return node
    }

    fun selectFirst(root: JsonElement, expr: String): JsonElement? {
        val compiled = compile(expr)
        if (!compiled.hasWildcard) {
            return if (compiled.segments.isEmpty()) root else selectSingleChain(root, compiled.segments)
        }
        return selectAllCompiled(root, compiled, maxResults = 1).firstOrNull()
    }
}
