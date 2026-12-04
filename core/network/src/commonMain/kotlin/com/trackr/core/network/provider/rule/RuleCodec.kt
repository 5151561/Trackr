package com.trackr.core.network.provider.rule

import kotlinx.io.IOException
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlin.io.encoding.Base64

/**
 * 规则的响应预处理与编解码（见 docs/rule-schema-v1.md §3.3、§3.4）。
 *
 * 只提供固定的几种运算：剥前后缀、Base64 / 十六进制、AES（ECB / CBC，PKCS7 填充）、UTF-8、JSON 解析，
 * 以及模板里的 md5 / sha256 / base64。用哪种、参数是什么全由规则声明，不执行任何脚本。
 */
internal object RuleCodec {

    const val MAX_RESPONSE_STEPS = 8
    const val MAX_DECODE_OPS = 8

    // ---- 剥前后缀 ----

    /** 按 [ExtractStep] 截取响应文本：先按开始标记截掉前面，再按结束标记截掉后面；标记找不到直接报错 */
    fun extract(text: String, step: ExtractStep): String {
        var s = text
        step.after?.let { marker ->
            val i = s.indexOf(marker)
            if (i < 0) throw IOException("响应里找不到 extract.after 标记「$marker」")
            s = s.substring(i + marker.length)
        }
        step.afterLast?.let { marker ->
            val i = s.lastIndexOf(marker)
            if (i < 0) throw IOException("响应里找不到 extract.afterLast 标记「$marker」")
            s = s.substring(i + marker.length)
        }
        step.before?.let { marker ->
            val i = s.indexOf(marker)
            if (i < 0) throw IOException("响应里找不到 extract.before 标记「$marker」")
            s = s.substring(0, i)
        }
        step.beforeLast?.let { marker ->
            val i = s.lastIndexOf(marker)
            if (i < 0) throw IOException("响应里找不到 extract.beforeLast 标记「$marker」")
            s = s.substring(0, i)
        }
        return s
    }

    /** 静态校验一个 extract 步骤；合法返回 null */
    fun validateExtract(step: ExtractStep): String? {
        val starts = listOfNotNull(step.after, step.afterLast)
        val ends = listOfNotNull(step.before, step.beforeLast)
        if (starts.isEmpty() && ends.isEmpty()) return "extract 至少要写 after / afterLast / before / beforeLast 中的一个"
        if (starts.size > 1) return "extract 的 after 和 afterLast 只能写一个"
        if (ends.size > 1) return "extract 的 before 和 beforeLast 只能写一个"
        if ((starts + ends).any { it.isEmpty() }) return "extract 的标记不能是空字符串"
        return null
    }

    // ---- 解码步骤 ----

    enum class AesMode { ECB, CBC }

    enum class BytesEncoding { UTF8, HEX, BASE64 }

    sealed interface Op {
        data object Base64Decode : Op
        data object HexDecode : Op
        data object Utf8 : Op
        data object Json : Op
        data class Aes(
            val mode: AesMode,
            val key: String,
            val keyEncoding: BytesEncoding,
            val iv: String?,
            val ivEncoding: BytesEncoding
        ) : Op
    }

    private enum class Kind { TEXT, BYTES, JSON }

    /**
     * 把 `decode.steps` 解析成运算列表，并按类型走一遍：起点是字符串，`base64` / `hex` 把字符串变字节，
     * `aes` 字节进字节出，`utf8` 字节变字符串，`json` 必须是最后一步。不合法时抛 [IllegalArgumentException]（中文原因）。
     */
    fun parseOps(steps: List<JsonElement>): List<Op> {
        if (steps.isEmpty()) throw IllegalArgumentException("decode.steps 不能为空")
        if (steps.size > MAX_DECODE_OPS) throw IllegalArgumentException("decode.steps 最多 $MAX_DECODE_OPS 步")
        val ops = steps.map(::parseOp)
        var kind = Kind.TEXT
        ops.forEachIndexed { i, op ->
            val where = "decode.steps[$i]"
            kind = when (op) {
                Op.Base64Decode, Op.HexDecode -> {
                    if (kind != Kind.TEXT) throw IllegalArgumentException("$where：base64 / hex 的输入必须是字符串")
                    Kind.BYTES
                }
                is Op.Aes -> {
                    if (kind != Kind.BYTES) throw IllegalArgumentException("$where：aes 的输入必须是字节（前面先写 base64 或 hex）")
                    Kind.BYTES
                }
                Op.Utf8 -> {
                    if (kind != Kind.BYTES) throw IllegalArgumentException("$where：utf8 的输入必须是字节")
                    Kind.TEXT
                }
                Op.Json -> {
                    if (kind == Kind.JSON) throw IllegalArgumentException("$where：json 只能出现一次")
                    Kind.JSON
                }
            }
        }
        if (kind != Kind.JSON) throw IllegalArgumentException("decode.steps 的最后一步必须是 json")
        return ops
    }

    private fun parseOp(el: JsonElement): Op {
        if (el is JsonPrimitive && el.isString) {
            return when (el.content.trim().lowercase()) {
                "base64" -> Op.Base64Decode
                "hex" -> Op.HexDecode
                "utf8" -> Op.Utf8
                "json" -> Op.Json
                else -> throw IllegalArgumentException("不支持的解码步骤「${el.content}」（支持 base64 / hex / utf8 / json / aes）")
            }
        }
        val obj = el as? JsonObject
            ?: throw IllegalArgumentException("解码步骤必须是字符串或 {\"aes\": {...}}")
        if (obj.keys != setOf("aes")) throw IllegalArgumentException("对象形式的解码步骤只支持 aes")
        val aes = obj["aes"] as? JsonObject ?: throw IllegalArgumentException("aes 的值必须是对象")
        fun str(name: String): String? = (aes[name] as? JsonPrimitive)?.contentOrNull
        val unknown = aes.keys - setOf("mode", "padding", "key", "keyEncoding", "iv", "ivEncoding")
        if (unknown.isNotEmpty()) throw IllegalArgumentException("aes 不认识的字段：${unknown.joinToString()}")
        val mode = when (str("mode")?.trim()?.uppercase()) {
            "ECB" -> AesMode.ECB
            "CBC" -> AesMode.CBC
            else -> throw IllegalArgumentException("aes.mode 只支持 ECB 或 CBC")
        }
        val padding = str("padding")?.trim()?.uppercase()?.replace("-", "")
        if (padding != null && padding != "PKCS7" && padding != "PKCS5") {
            throw IllegalArgumentException("aes.padding 只支持 PKCS7")
        }
        val key = str("key")?.takeIf { it.isNotEmpty() } ?: throw IllegalArgumentException("aes.key 不能为空")
        val iv = str("iv")?.takeIf { it.isNotEmpty() }
        if (mode == AesMode.CBC && iv == null) throw IllegalArgumentException("aes.mode 为 CBC 时必须提供 iv")
        if (mode == AesMode.ECB && iv != null) throw IllegalArgumentException("aes.mode 为 ECB 时不能写 iv")
        RuleTemplate.validate(key)?.let { throw IllegalArgumentException("aes.key：$it") }
        iv?.let { t -> RuleTemplate.validate(t)?.let { throw IllegalArgumentException("aes.iv：$it") } }
        val op = Op.Aes(
            mode = mode,
            key = key,
            keyEncoding = parseEncoding(str("keyEncoding"), "aes.keyEncoding"),
            iv = iv,
            ivEncoding = parseEncoding(str("ivEncoding"), "aes.ivEncoding")
        )
        // 不含模板变量的密钥 / IV 在导入时就检查长度
        if (!key.contains("{{")) checkKeyLength(encodeBytes(key, op.keyEncoding, "aes.key"))
        if (iv != null && !iv.contains("{{")) checkIvLength(encodeBytes(iv, op.ivEncoding, "aes.iv"))
        return op
    }

    private fun parseEncoding(raw: String?, where: String): BytesEncoding = when (raw?.trim()?.lowercase()) {
        null, "utf8", "utf-8" -> BytesEncoding.UTF8
        "hex" -> BytesEncoding.HEX
        "base64" -> BytesEncoding.BASE64
        else -> throw IllegalArgumentException("$where 只支持 utf8 / hex / base64")
    }

    /** 模板里引用到的变量（静态审计用） */
    fun templateVariables(ops: List<Op>): Set<String> = ops.filterIsInstance<Op.Aes>()
        .flatMapTo(HashSet()) { RuleTemplate.extractVariables(it.key) + it.iv?.let(RuleTemplate::extractVariables).orEmpty() }

    /**
     * 执行一个 decode 步骤：取 [step] 的 path 处的字符串，按 [ops] 逐步变换，结果作为新的响应根节点。
     * 密钥 / IV 模板用 [vars] 渲染。失败抛 [IOException]。
     */
    fun decode(root: JsonElement, step: DecodeStep, ops: List<Op>, vars: Map<String, String?>): JsonElement {
        val node = RuleJsonPath.selectFirst(root, step.path)
        val start = (node as? JsonPrimitive)?.takeIf { it.isString }?.content
            ?: throw IOException("decode.path「${step.path}」没有取到字符串")
        var text: String? = start
        var bytes: ByteArray? = null
        for (op in ops) {
            when (op) {
                Op.Base64Decode -> { bytes = decodeBase64(text!!, "decode"); text = null }
                Op.HexDecode -> { bytes = decodeHex(text!!, "decode"); text = null }
                is Op.Aes -> bytes = aesDecrypt(op, bytes!!, vars)
                Op.Utf8 -> { text = bytes!!.decodeToString(); bytes = null }
                Op.Json -> {
                    val input = text ?: bytes!!.decodeToString()
                    if (input.length > RuleValidator.MAX_RESPONSE_BYTES) {
                        throw IOException("解码后的内容超过 ${RuleValidator.MAX_RESPONSE_BYTES / (1024 * 1024)} MB 上限")
                    }
                    return try {
                        RuleValidator.ruleJson.parseToJsonElement(input)
                    } catch (e: Exception) {
                        val hint = if (ops.any { it is Op.Aes }) "（可能是 AES 密钥不对）" else ""
                        throw IOException("解码后的内容不是合法 JSON$hint：${e.message}", e)
                    }
                }
            }
            bytes?.let {
                if (it.size > RuleValidator.MAX_RESPONSE_BYTES) {
                    throw IOException("解码后的内容超过 ${RuleValidator.MAX_RESPONSE_BYTES / (1024 * 1024)} MB 上限")
                }
            }
        }
        throw IOException("decode.steps 的最后一步必须是 json")
    }

    private fun aesDecrypt(op: Op.Aes, data: ByteArray, vars: Map<String, String?>): ByteArray {
        val key = try {
            encodeBytes(RuleTemplate.render(op.key, vars), op.keyEncoding, "aes.key").also(::checkKeyLength)
        } catch (e: IllegalArgumentException) {
            throw IOException(e.message ?: "aes.key 非法", e)
        }
        val iv = op.iv?.let { tpl ->
            try {
                encodeBytes(RuleTemplate.render(tpl, vars), op.ivEncoding, "aes.iv").also(::checkIvLength)
            } catch (e: IllegalArgumentException) {
                throw IOException(e.message ?: "aes.iv 非法", e)
            }
        }
        if (data.isEmpty() || data.size % AES_BLOCK != 0) {
            throw IOException("AES 密文长度（${data.size} 字节）不是 16 的整数倍")
        }
        val raw = try {
            platformAesDecrypt(op.mode, key, iv, data)
        } catch (e: Exception) {
            throw IOException("AES 解密失败：密钥、模式或 IV 可能不对", e)
        }
        return stripPkcs7(raw)
            ?: throw IOException("AES 解密失败：填充不对，密钥、模式或 IV 可能不对")
    }

    /**
     * 严格去掉 PKCS7 填充：最后 n 个字节都必须等于 n（1..16）。
     * 平台层只做无填充解密，填充在这里统一检查，因为 CommonCrypto 只看最后一个字节，
     * 密钥错了也常常「解密成功」，和 JCE 的行为不一致。
     */
    internal fun stripPkcs7(plain: ByteArray): ByteArray? {
        if (plain.isEmpty() || plain.size % AES_BLOCK != 0) return null
        val pad = plain.last().toInt() and 0xFF
        if (pad !in 1..AES_BLOCK) return null
        for (i in plain.size - pad until plain.size) {
            if ((plain[i].toInt() and 0xFF) != pad) return null
        }
        return plain.copyOf(plain.size - pad)
    }

    private fun checkKeyLength(key: ByteArray) {
        if (key.size != 16 && key.size != 24 && key.size != 32) {
            throw IllegalArgumentException("aes.key 长度必须是 16 / 24 / 32 字节（当前 ${key.size}）")
        }
    }

    private fun checkIvLength(iv: ByteArray) {
        if (iv.size != AES_BLOCK) throw IllegalArgumentException("aes.iv 长度必须是 16 字节（当前 ${iv.size}）")
    }

    private fun encodeBytes(value: String, encoding: BytesEncoding, where: String): ByteArray = when (encoding) {
        BytesEncoding.UTF8 -> value.encodeToByteArray()
        BytesEncoding.HEX -> try { decodeHex(value, where) } catch (e: IOException) { throw IllegalArgumentException(e.message, e) }
        BytesEncoding.BASE64 -> try { decodeBase64(value, where) } catch (e: IOException) { throw IllegalArgumentException(e.message, e) }
    }

    private const val AES_BLOCK = 16

    // ---- 基础编码 ----

    private val base64Lenient = Base64.Default.withPadding(Base64.PaddingOption.PRESENT_OPTIONAL)

    fun decodeBase64(text: String, where: String): ByteArray {
        val clean = if (text.any { it.isWhitespace() }) text.filterNot { it.isWhitespace() } else text
        return try {
            base64Lenient.decode(clean)
        } catch (e: IllegalArgumentException) {
            throw IOException("$where：不是合法的 Base64", e)
        }
    }

    fun encodeBase64(bytes: ByteArray): String = Base64.Default.encode(bytes)

    fun decodeHex(text: String, where: String): ByteArray {
        val clean = if (text.any { it.isWhitespace() }) text.filterNot { it.isWhitespace() } else text
        if (clean.length % 2 != 0) throw IOException("$where：十六进制长度必须是偶数")
        return ByteArray(clean.length / 2) { i ->
            val hi = clean[i * 2].digitToIntOrNull(16)
            val lo = clean[i * 2 + 1].digitToIntOrNull(16)
            if (hi == null || lo == null) throw IOException("$where：不是合法的十六进制")
            ((hi shl 4) or lo).toByte()
        }
    }

    /** 纯 Kotlin MD5（RFC 1321），输出 32 位小写十六进制；只用于接口签名，不作安全用途 */
    fun md5Hex(input: ByteArray): String {
        val bitLen = input.size.toLong() * 8
        val padLen = ((56 - (input.size + 1) % 64) + 64) % 64
        val msg = ByteArray(input.size + 1 + padLen + 8)
        input.copyInto(msg)
        msg[input.size] = 0x80.toByte()
        for (i in 0 until 8) msg[msg.size - 8 + i] = (bitLen ushr (8 * i)).toByte()

        var a0 = 0x67452301
        var b0 = 0xefcdab89.toInt()
        var c0 = 0x98badcfe.toInt()
        var d0 = 0x10325476
        val m = IntArray(16)
        var offset = 0
        while (offset < msg.size) {
            for (i in 0 until 16) {
                val j = offset + i * 4
                m[i] = (msg[j].toInt() and 0xFF) or
                    ((msg[j + 1].toInt() and 0xFF) shl 8) or
                    ((msg[j + 2].toInt() and 0xFF) shl 16) or
                    ((msg[j + 3].toInt() and 0xFF) shl 24)
            }
            var a = a0; var b = b0; var c = c0; var d = d0
            for (i in 0 until 64) {
                val f: Int
                val g: Int
                when (i / 16) {
                    0 -> { f = (b and c) or (b.inv() and d); g = i }
                    1 -> { f = (d and b) or (d.inv() and c); g = (5 * i + 1) % 16 }
                    2 -> { f = b xor c xor d; g = (3 * i + 5) % 16 }
                    else -> { f = c xor (b or d.inv()); g = (7 * i) % 16 }
                }
                val sum = f + a + MD5_K[i] + m[g]
                a = d; d = c; c = b
                b += sum.rotateLeft(MD5_S[i])
            }
            a0 += a; b0 += b; c0 += c; d0 += d
            offset += 64
        }
        val hex = "0123456789abcdef"
        val out = StringBuilder(32)
        for (word in intArrayOf(a0, b0, c0, d0)) {
            for (byte in 0 until 4) {
                val v = (word ushr (8 * byte)) and 0xFF
                out.append(hex[v ushr 4]).append(hex[v and 0xF])
            }
        }
        return out.toString()
    }

    private val MD5_S = intArrayOf(
        7, 12, 17, 22, 7, 12, 17, 22, 7, 12, 17, 22, 7, 12, 17, 22,
        5, 9, 14, 20, 5, 9, 14, 20, 5, 9, 14, 20, 5, 9, 14, 20,
        4, 11, 16, 23, 4, 11, 16, 23, 4, 11, 16, 23, 4, 11, 16, 23,
        6, 10, 15, 21, 6, 10, 15, 21, 6, 10, 15, 21, 6, 10, 15, 21
    )

    private val MD5_K = longArrayOf(
        0xd76aa478, 0xe8c7b756, 0x242070db, 0xc1bdceee, 0xf57c0faf, 0x4787c62a, 0xa8304613, 0xfd469501,
        0x698098d8, 0x8b44f7af, 0xffff5bb1, 0x895cd7be, 0x6b901122, 0xfd987193, 0xa679438e, 0x49b40821,
        0xf61e2562, 0xc040b340, 0x265e5a51, 0xe9b6c7aa, 0xd62f105d, 0x02441453, 0xd8a1e681, 0xe7d3fbc8,
        0x21e1cde6, 0xc33707d6, 0xf4d50d87, 0x455a14ed, 0xa9e3e905, 0xfcefa3f8, 0x676f02d9, 0x8d2a4c8a,
        0xfffa3942, 0x8771f681, 0x6d9d6122, 0xfde5380c, 0xa4beea44, 0x4bdecfa9, 0xf6bb4b60, 0xbebfbc70,
        0x289b7ec6, 0xeaa127fa, 0xd4ef3085, 0x04881d05, 0xd9d4d039, 0xe6db99e5, 0x1fa27cf8, 0xc4ac5665,
        0xf4292244, 0x432aff97, 0xab9423a7, 0xfc93a039, 0x655b59c3, 0x8f0ccc92, 0xffeff47d, 0x85845dd1,
        0x6fa87e4f, 0xfe2ce6e0, 0xa3014314, 0x4e0811a1, 0xf7537e82, 0xbd3af235, 0x2ad7d2bb, 0xeb86d391
    ).let { arr -> IntArray(arr.size) { arr[it].toInt() } }
}

/**
 * 平台 AES 解密（PKCS7 填充）。Android 用 `javax.crypto`，iOS 用 CommonCrypto。
 * 调用方已检查密钥 16/24/32 字节、IV 16 字节、密文非空且是 16 的整数倍；填充不对时抛异常。
 */
internal expect fun platformAesDecrypt(
    mode: RuleCodec.AesMode,
    key: ByteArray,
    iv: ByteArray?,
    data: ByteArray
): ByteArray
