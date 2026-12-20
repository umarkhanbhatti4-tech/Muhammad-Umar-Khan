package com.example

import com.example.core.security.OtpCrypto
import com.example.data.remote.ProviderConfig
import com.example.domain.model.CountryCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun otpGenerator_producesSixDigits() {
        repeat(20) {
            val code = OtpCrypto.generateSixDigitOtp()
            assertEquals(6, code.length)
            assertTrue(code.all { it.isDigit() })
        }
    }

    @Test
    fun saltedHash_constantTimeCompare() {
        val code = OtpCrypto.generateSixDigitOtp()
        val salt = OtpCrypto.generateSalt()
        val expectedHash = OtpCrypto.hashWithSalt(code, salt)
        assertTrue(OtpCrypto.constantTimeEquals(expectedHash, OtpCrypto.hashWithSalt(code, salt)))
        assertFalse(OtpCrypto.constantTimeEquals(expectedHash, OtpCrypto.hashWithSalt("000000", salt)))
    }

    @Test
    fun masking_hidesSensitiveCharacters() {
        val us = CountryCatalog.findByIso("US")
        val maskedPhone = OtpCrypto.maskPhone(us, "4155550198")
        assertTrue(maskedPhone.startsWith("+1 "))
        assertTrue(maskedPhone.endsWith("98"))
        assertFalse(maskedPhone.contains("415555"))

        val maskedEmail = OtpCrypto.maskEmail("alex.morgan@example.com")
        assertTrue(maskedEmail.startsWith("a"))
        assertTrue(maskedEmail.endsWith("@example.com"))
        assertFalse(maskedEmail.contains("morgan"))
    }

    @Test
    fun validation_acceptsValidAndRejectsInvalidInputs() {
        val pk = CountryCatalog.findByIso("PK")
        assertTrue(OtpCrypto.isValidPhone(pk, "3001234567"))
        assertFalse(OtpCrypto.isValidPhone(pk, "12345"))

        assertTrue(OtpCrypto.isValidEmail("user@company.org"))
        assertFalse(OtpCrypto.isValidEmail("invalid-email"))

        assertTrue(ProviderConfig.isValidHttpsEndpoint("https://api.example.com/otp"))
        assertFalse(ProviderConfig.isValidHttpsEndpoint("http://insecure.example.com/otp"))
    }
}
