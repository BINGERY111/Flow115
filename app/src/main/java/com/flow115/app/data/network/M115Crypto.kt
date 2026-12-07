package com.flow115.app.data.network

import java.math.BigInteger
import java.security.MessageDigest
import java.util.Base64
import kotlin.math.min

/**
 * 115 proapi.115.com/app/chrome/downurl 请求与响应加解密工具，用于拉取原画直链。
 */
object M115Crypto {
    data class EncodedPayload(val data: String, val key: IntArray)

    private val gKts = intArrayOf(
        240, 229, 105, 174, 191, 220, 191, 138, 26, 69, 232, 190, 125, 166, 115, 184,
        222, 143, 231, 196, 69, 218, 134, 196, 155, 100, 139, 20, 106, 180, 241, 170,
        56, 1, 53, 158, 38, 105, 44, 134, 0, 107, 79, 165, 54, 52, 98, 166,
        42, 150, 104, 24, 242, 74, 253, 189, 107, 151, 143, 77, 143, 137, 19, 183,
        108, 142, 147, 237, 14, 13, 72, 62, 215, 47, 136, 216, 254, 254, 126, 134,
        80, 149, 79, 209, 235, 131, 38, 52, 219, 102, 123, 156, 126, 157, 122, 129,
        50, 234, 182, 51, 222, 58, 169, 89, 52, 102, 59, 170, 186, 129, 96, 72,
        185, 213, 129, 156, 248, 108, 132, 119, 255, 84, 120, 38, 95, 190, 232, 30,
        54, 159, 52, 128, 92, 69, 44, 155, 118, 213, 27, 143, 204, 195, 184, 245
    )

    private val gKeyShort = intArrayOf(0x29, 0x23, 0x21, 0x5E)
    private val gKeyLong = intArrayOf(120, 6, 173, 76, 51, 134, 93, 24, 76, 1, 63, 70)

    private val rsaModulus = BigInteger(
        "8686980c0f5a24c4b9d43020cd2c22703ff3f450756529058b1cf88f09b8602136477198a6e2683149659bd122c33592fdb5ad47944ad1ea4d36c6b172aad6338c3bb6ac6227502d010993ac967d1aef00f0c8e038de2e4d3bc2ec368af2e9f10a6f1eda4f7262f136420c07c331b871bf139f74f3010e3c4fe57df3afb71683",
        16
    )
    private val rsaExponent = BigInteger("10001", 16)

    fun encode(pickCode: String, timestampSec: Long): EncodedPayload {
        val rawJson = """{"pickcode":"$pickCode"}"""
        val key = asciiToInts(md5("!@###@#${timestampSec}DFDR@#@#"))
        val payloadBytes = asciiToInts(rawJson)
        val encrypted = symEncode(payloadBytes, key, null)
        val merged = IntArray(16 + encrypted.size)
        for (i in 0 until 16) merged[i] = key[i]
        for (i in encrypted.indices) merged[16 + i] = encrypted[i]
        return EncodedPayload(asymEncode(merged), key)
    }

    fun decode(encodedBase64: String, key: IntArray): String {
        val decodedBytes = Base64.getDecoder().decode(encodedBase64)
        val unsigned = IntArray(decodedBytes.size) { decodedBytes[it].toInt() and 0xFF }
        val decrypted = asymDecode(unsigned)
        if (decrypted.size <= 16) return ""
        val key2 = decrypted.copyOfRange(0, 16)
        val body = decrypted.copyOfRange(16, decrypted.size)
        val plain = symDecode(body, key, key2)
        return intsToAscii(plain)
    }

    private fun symEncode(src: IntArray, key1: IntArray, key2: IntArray?): IntArray {
        val k1 = deriveKey(4, key1)
        val k2 = deriveKey(12, key2)
        val step1 = xorCipher(src, k1)
        step1.reverse()
        return xorCipher(step1, k2)
    }

    private fun symDecode(src: IntArray, key1: IntArray, key2: IntArray): IntArray {
        val k1 = deriveKey(4, key1)
        val k2 = deriveKey(12, key2)
        val step1 = xorCipher(src, k2)
        step1.reverse()
        return xorCipher(step1, k1)
    }

    private fun deriveKey(length: Int, key: IntArray?): IntArray {
        if (key == null) return if (length == 12) gKeyLong else gKeyShort
        return IntArray(length) { i ->
            ((key[i] + gKts[length * i]) and 0xFF) xor gKts[length * (length - 1 - i)]
        }
    }

    private fun xorCipher(src: IntArray, key: IntArray): IntArray {
        val length = src.size
        val keyLen = key.size
        val mod4 = length % 4
        val out = IntArray(length)
        for (i in 0 until mod4) {
            out[i] = src[i] xor key[i % keyLen]
        }
        for (i in mod4 until length) {
            out[i] = src[i] xor key[(i - mod4) % keyLen]
        }
        return out
    }

    private fun asymEncode(src: IntArray): String {
        val blockSize = 117
        val hexBuilder = StringBuilder()
        var offset = 0
        while (offset < src.size) {
            val end = min(offset + blockSize, src.size)
            val slice = src.copyOfRange(offset, end)
            hexBuilder.append(rsaEncryptBlock(slice))
            offset += blockSize
        }
        val bytes = hexToBytes(hexBuilder.toString())
        return Base64.getEncoder().encodeToString(bytes)
    }

    private fun asymDecode(src: IntArray): IntArray {
        val blockSize = 128
        val result = ArrayList<Int>()
        var offset = 0
        while (offset < src.size) {
            val end = min(offset + blockSize, src.size)
            val slice = src.copyOfRange(offset, end)
            val plain = rsaDecryptBlock(slice)
            for (v in plain) result.add(v)
            offset += blockSize
        }
        return result.toIntArray()
    }

    private fun rsaEncryptBlock(block: IntArray): String {
        val padded = IntArray(128)
        var n = 128
        for (i in block.indices.reversed()) {
            padded[--n] = block[i]
        }
        padded[--n] = 0
        while (n > 2) {
            padded[--n] = 0xFF
        }
        padded[--n] = 2
        padded[--n] = 0
        val m = BigInteger(intsToHex(padded), 16)
        val c = m.modPow(rsaExponent, rsaModulus)
        return c.toString(16).padStart(256, '0')
    }

    private fun rsaDecryptBlock(block: IntArray): IntArray {
        val a = BigInteger(intsToHex(block), 16)
        val c = a.modPow(rsaExponent, rsaModulus)
        var hex = c.toString(16)
        if (hex.length % 2 != 0) hex = "0$hex"
        val bytes = hexToBytes(hex)
        var idx = 1
        while (idx < bytes.size && bytes[idx].toInt() != 0) {
            idx++
        }
        val start = idx + 1
        if (start >= bytes.size) return IntArray(0)
        return IntArray(bytes.size - start) { bytes[start + it].toInt() and 0xFF }
    }

    private fun asciiToInts(str: String): IntArray = IntArray(str.length) { str[it].code and 0xFF }

    private fun intsToAscii(arr: IntArray): String = buildString(arr.size) {
        for (v in arr) append((v and 0xFF).toChar())
    }

    private fun intsToHex(arr: IntArray): String = buildString(arr.size * 2) {
        for (v in arr) append("%02x".format(v and 0xFF))
    }

    private fun hexToBytes(hex: String): ByteArray {
        val len = hex.length / 2
        val out = ByteArray(len)
        for (i in 0 until len) {
            out[i] = hex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
        return out
    }

    private fun md5(input: String): String {
        val md = MessageDigest.getInstance("MD5")
        return BigInteger(1, md.digest(input.toByteArray(Charsets.UTF_8)))
            .toString(16)
            .padStart(32, '0')
    }
}
