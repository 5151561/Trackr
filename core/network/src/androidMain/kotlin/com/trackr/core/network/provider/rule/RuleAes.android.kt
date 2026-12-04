package com.trackr.core.network.provider.rule

import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

// 只做无填充解密，PKCS7 填充由 RuleCodec.stripPkcs7 统一严格检查
internal actual fun platformAesDecrypt(
    mode: RuleCodec.AesMode,
    key: ByteArray,
    iv: ByteArray?,
    data: ByteArray
): ByteArray {
    val spec = SecretKeySpec(key, "AES")
    val cipher = when (mode) {
        RuleCodec.AesMode.ECB -> Cipher.getInstance("AES/ECB/NoPadding").apply {
            init(Cipher.DECRYPT_MODE, spec)
        }
        RuleCodec.AesMode.CBC -> Cipher.getInstance("AES/CBC/NoPadding").apply {
            init(Cipher.DECRYPT_MODE, spec, IvParameterSpec(requireNotNull(iv)))
        }
    }
    return cipher.doFinal(data)
}
