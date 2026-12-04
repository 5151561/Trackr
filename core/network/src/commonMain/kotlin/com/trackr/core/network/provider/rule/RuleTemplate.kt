package com.trackr.core.network.provider.rule

/**
 * 纯字符串模板渲染器，只支持 `{{var}}` 和一个过滤器：`|url`、`|json`、`|md5`、`|sha256`、`|base64`，
 * 不执行任何脚本或表达式。md5 / sha256 输出小写十六进制，base64 按 UTF-8 编码。
 */
internal object RuleTemplate {

    private val PLACEHOLDER = Regex("""\{\{\s*([a-zA-Z0-9_.-]+)(?:\s*\|\s*([a-zA-Z0-9]+))?\s*\}\}""")

    val FILTERS = setOf("url", "json", "md5", "sha256", "base64")

    fun render(template: String, vars: Map<String, String?>): String =
        PLACEHOLDER.replace(template) { match ->
            val name = match.groupValues[1]
            val filter = match.groupValues[2].lowercase()
            val raw = vars[name].orEmpty()
            when (filter) {
                "" -> raw
                "url" -> urlEncode(raw)
                "json" -> jsonEscape(raw)
                "md5" -> RuleCodec.md5Hex(raw.encodeToByteArray())
                "sha256" -> RuleValidator.sha256Hex(raw.encodeToByteArray())
                "base64" -> RuleCodec.encodeBase64(raw.encodeToByteArray())
                else -> raw
            }
        }

    /** 提取模板里引用的全部变量名（用于静态隐私审计与安全校验） */
    fun extractVariables(template: String): Set<String> =
        PLACEHOLDER.findAll(template).map { it.groupValues[1] }.toSet()

    /** 检查模板中是否存在非法占位符或不支持的过滤器，合法返回 null */
    fun validate(template: String): String? {
        var idx = 0
        while (idx < template.length) {
            val open = template.indexOf("{{", idx)
            if (open < 0) break
            val close = template.indexOf("}}", open + 2)
            if (close < 0) return "模板缺少闭合标记 '}}'"
            val inner = template.substring(open, close + 2)
            val m = PLACEHOLDER.matchEntire(inner)
                ?: return "模板占位符语法非法：$inner"
            val filter = m.groupValues[2].lowercase()
            if (filter.isNotEmpty() && filter !in FILTERS) {
                return "不支持的模板过滤器 '|$filter'（仅支持 ${FILTERS.joinToString(" ") { "|$it" }}）"
            }
            idx = close + 2
        }
        return null
    }

    /** RFC 3986 UTF-8 百分号编码（纯 Kotlin，跨 Android / iOS） */
    fun urlEncode(value: String): String {
        val bytes = value.encodeToByteArray()
        val sb = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            val u = b.toInt() and 0xFF
            val isUnreserved = (u in 'A'.code..'Z'.code) ||
                (u in 'a'.code..'z'.code) ||
                (u in '0'.code..'9'.code) ||
                u == '-'.code || u == '_'.code || u == '.'.code || u == '~'.code
            if (isUnreserved) {
                sb.append(u.toChar())
            } else {
                sb.append('%')
                sb.append(HEX_CHARS[u ushr 4])
                sb.append(HEX_CHARS[u and 0x0F])
            }
        }
        return sb.toString()
    }

    /** JSON 字符串内部值转义（不含外层引号） */
    fun jsonEscape(value: String): String {
        val sb = StringBuilder(value.length + 8)
        for (ch in value) {
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (ch.code < 0x20) {
                    sb.append("\\u")
                    val hex = ch.code.toString(16).padStart(4, '0')
                    sb.append(hex)
                } else {
                    sb.append(ch)
                }
            }
        }
        return sb.toString()
    }

    private const val HEX_CHARS = "0123456789ABCDEF"
}
