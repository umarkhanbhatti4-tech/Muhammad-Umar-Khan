package com.example.core.security

import com.example.domain.model.Country
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.Locale

object OtpCrypto {
    private val secureRandom = SecureRandom()
    private val emailRegex = Regex("^[A-Za-z0-9._%+-]{1,64}@[A-Za-z0-9.-]{1,253}\\.[A-Za-z]{2,24}$")

    fun generateSixDigitOtp(): String {
        val number = secureRandom.nextInt(1_000_000)
        return String.format(Locale.US, "%06d", number)
    }

    fun generateSalt(): String {
        val bytes = ByteArray(16)
        secureRandom.nextBytes(bytes)
        return bytesToHex(bytes)
    }

    fun hashWithSalt(value: String, salt: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val input = "$salt:$value".toByteArray(Charsets.UTF_8)
        return bytesToHex(digest.digest(input))
    }

    fun hashIdentifier(normalizedContact: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        return bytesToHex(digest.digest(normalizedContact.lowercase(Locale.US).trim().toByteArray(Charsets.UTF_8)))
    }

    fun constantTimeEquals(expectedHash: String, actualHash: String): Boolean {
        return MessageDigest.isEqual(
            expectedHash.toByteArray(Charsets.UTF_8),
            actualHash.toByteArray(Charsets.UTF_8)
        )
    }

    fun maskPhone(country: Country, rawDigits: String): String {
        val clean = rawDigits.filter { it.isDigit() }
        if (clean.length <= 2) return "${country.dialCode} ••••"
        val lastTwo = clean.takeLast(2)
        val maskedCount = (clean.length - 2).coerceIn(4, 8)
        val bullets = "•".repeat(maskedCount)
        return "${country.dialCode} $bullets$lastTwo"
    }

    fun maskEmail(email: String): String {
        val trimmed = email.trim()
        val atIndex = trimmed.indexOf('@')
        if (atIndex <= 0 || atIndex == trimmed.lastIndex) return "•••@•••"
        val local = trimmed.substring(0, atIndex)
        val domain = trimmed.substring(atIndex + 1)
        val visible = local.take(1)
        val hiddenCount = (local.length - 1).coerceIn(3, 6)
        return "$visible${"•".repeat(hiddenCount)}@$domain"
    }

    fun isValidEmail(email: String): Boolean {
        val trimmed = email.trim()
        return trimmed.length <= 254 && emailRegex.matches(trimmed)
    }

    fun isValidPhone(country: Country, rawDigits: String): Boolean {
        val clean = rawDigits.filter { it.isDigit() }
        return country.isValidLength(clean)
    }

    fun buildBasicAuthHeader(username: String, password: String): String {
        val raw = "$username:$password".toByteArray(Charsets.UTF_8)
        val encoded = Base64.getEncoder().encodeToString(raw)
        return "Basic $encoded"
    }

    fun generateTransactionId(): String {
        val bytes = ByteArray(4)
        secureRandom.nextBytes(bytes)
        return "VG-${bytesToHex(bytes).uppercase(Locale.US)}"
    }

    private fun bytesToHex(bytes: ByteArray): String {
        val sb = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            sb.append(String.format(Locale.US, "%02x", b))
        }
        return sb.toString()
    }
}
