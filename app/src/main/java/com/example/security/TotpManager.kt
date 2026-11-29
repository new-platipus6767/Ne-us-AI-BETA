package com.example.security

import java.net.URLEncoder
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.math.pow

object TotpManager {
    private const val BASE32_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
    private const val TIME_STEP_SECONDS = 30L
    private const val DIGITS = 6

    fun generateBase32Secret(byteLength: Int = 20): String {
        val bytes = ByteArray(byteLength)
        SecureRandom().nextBytes(bytes)
        return encodeBase32(bytes)
    }

    fun buildOtpAuthUri(secret: String, accountLabel: String): String {
        val encodedLabel = URLEncoder.encode("NE><US AI:$accountLabel", "UTF-8").replace("+", "%20")
        val encodedIssuer = URLEncoder.encode("NE><US AI", "UTF-8").replace("+", "%20")
        return "otpauth://totp/$encodedLabel?secret=$secret&issuer=$encodedIssuer&digits=$DIGITS&period=$TIME_STEP_SECONDS"
    }

    fun generateCode(base32Secret: String, timeMillis: Long = System.currentTimeMillis()): String {
        val keyBytes = decodeBase32(base32Secret)
        if (keyBytes.isEmpty()) return "000000"
        val counter = (timeMillis / 1000L) / TIME_STEP_SECONDS
        return generateHotp(keyBytes, counter)
    }

    fun secondsRemainingInWindow(timeMillis: Long = System.currentTimeMillis()): Int {
        val elapsed = ((timeMillis / 1000L) % TIME_STEP_SECONDS).toInt()
        return (TIME_STEP_SECONDS.toInt() - elapsed).coerceIn(1, TIME_STEP_SECONDS.toInt())
    }

    fun verifyCode(base32Secret: String, inputCode: String, timeMillis: Long = System.currentTimeMillis()): Boolean {
        val sanitized = inputCode.trim()
        if (sanitized.length != DIGITS || !sanitized.all { it.isDigit() }) return false
        val keyBytes = decodeBase32(base32Secret)
        if (keyBytes.isEmpty()) return false

        val currentCounter = (timeMillis / 1000L) / TIME_STEP_SECONDS
        for (offset in -1L..1L) {
            val expected = generateHotp(keyBytes, currentCounter + offset)
            if (MessageDigest.isEqual(expected.toByteArray(), sanitized.toByteArray())) {
                return true
            }
        }
        return false
    }

    private fun generateHotp(key: ByteArray, counter: Long): String {
        val data = ByteBuffer.allocate(8).putLong(counter).array()
        val mac = Mac.getInstance("HmacSHA1")
        mac.init(SecretKeySpec(key, "HmacSHA1"))
        val hash = mac.doFinal(data)
        val offset = hash.last().toInt() and 0x0F
        val binary = ((hash[offset].toInt() and 0x7F) shl 24) or
            ((hash[offset + 1].toInt() and 0xFF) shl 16) or
            ((hash[offset + 2].toInt() and 0xFF) shl 8) or
            (hash[offset + 3].toInt() and 0xFF)
        val mod = 10.0.pow(DIGITS).toInt()
        return (binary % mod).toString().padStart(DIGITS, '0')
    }

    private fun encodeBase32(bytes: ByteArray): String {
        val sb = StringBuilder()
        var buffer = 0
        var bitsLeft = 0
        for (byte in bytes) {
            buffer = (buffer shl 8) or (byte.toInt() and 0xFF)
            bitsLeft += 8
            while (bitsLeft >= 5) {
                val index = (buffer shr (bitsLeft - 5)) and 0x1F
                sb.append(BASE32_ALPHABET[index])
                bitsLeft -= 5
            }
        }
        if (bitsLeft > 0) {
            val index = (buffer shl (5 - bitsLeft)) and 0x1F
            sb.append(BASE32_ALPHABET[index])
        }
        return sb.toString()
    }

    private fun decodeBase32(input: String): ByteArray {
        val clean = input.uppercase().filter { it in BASE32_ALPHABET }
        if (clean.isEmpty()) return ByteArray(0)
        val out = ArrayList<Byte>()
        var buffer = 0
        var bitsLeft = 0
        for (c in clean) {
            val value = BASE32_ALPHABET.indexOf(c)
            buffer = (buffer shl 5) or value
            bitsLeft += 5
            if (bitsLeft >= 8) {
                out.add(((buffer shr (bitsLeft - 8)) and 0xFF).toByte())
                bitsLeft -= 8
            }
        }
        return out.toByteArray()
    }
}
