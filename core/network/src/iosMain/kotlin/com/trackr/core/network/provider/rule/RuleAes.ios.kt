@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.trackr.core.network.provider.rule

import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.refTo
import kotlinx.cinterop.value
import platform.CoreCrypto.CCCrypt
import platform.CoreCrypto.kCCAlgorithmAES
import platform.CoreCrypto.kCCDecrypt
import platform.CoreCrypto.kCCOptionECBMode
import platform.CoreCrypto.kCCSuccess
import platform.posix.size_tVar

internal actual fun platformAesDecrypt(
    mode: RuleCodec.AesMode,
    key: ByteArray,
    iv: ByteArray?,
    data: ByteArray
): ByteArray {
    // 只做无填充解密，PKCS7 填充由 RuleCodec.stripPkcs7 统一严格检查
    // （CommonCrypto 自己去填充时只看最后一个字节，密钥错了也常返回成功）
    val options: UInt = when (mode) {
        RuleCodec.AesMode.ECB -> kCCOptionECBMode.convert()
        RuleCodec.AesMode.CBC -> 0u
    }
    val out = ByteArray(data.size)
    memScoped {
        val moved = alloc<size_tVar>()
        val status = CCCrypt(
            kCCDecrypt.convert(),
            kCCAlgorithmAES.convert(),
            options.convert(),
            key.refTo(0),
            key.size.convert(),
            iv?.refTo(0),
            data.refTo(0),
            data.size.convert(),
            out.refTo(0),
            out.size.convert(),
            moved.ptr
        )
        check(status == kCCSuccess.convert<Int>()) { "CCCrypt 解密失败（status=$status）" }
        return out.copyOf(moved.value.convert<Int>())
    }
}
