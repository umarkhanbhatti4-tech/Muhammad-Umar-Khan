package com.example.domain.model

enum class VerificationChannel(val label: String) {
    SMS("SMS"),
    EMAIL("EMAIL")
}

enum class TransactionStatus {
    SENT,
    VERIFIED,
    FAILED,
    EXPIRED,
    RATE_LIMITED,
    CONFIG_ERROR
}

enum class OtpErrorType {
    INVALID_PHONE,
    INVALID_EMAIL,
    CONSENT_REQUIRED,
    RATE_LIMITED,
    COOLDOWN_ACTIVE,
    WRONG_CODE,
    EXPIRED_CODE,
    MAX_ATTEMPTS,
    PROVIDER_NOT_CONFIGURED,
    NETWORK_ERROR,
    PROVIDER_REJECTED
}

data class OtpError(
    val type: OtpErrorType,
    val message: String,
    val retryable: Boolean = true,
    val retryAfterSeconds: Int = 0,
    val code: String? = null
)

data class OtpChallenge(
    val transactionId: String,
    val channel: VerificationChannel,
    val maskedContact: String,
    val contactHash: String,
    val countryIso: String?,
    val providerName: String,
    val isDemo: Boolean,
    val createdAtMillis: Long,
    val expiresAtMillis: Long,
    val attemptsUsed: Int = 0,
    val maxAttempts: Int = 3,
    val salt: String,
    val otpHash: String,
    val demoCodeForOwnerOnly: String? = null
) {
    val attemptsRemaining: Int
        get() = (maxAttempts - attemptsUsed).coerceAtLeast(0)
}

data class VerifiedSession(
    val transactionId: String,
    val channel: VerificationChannel,
    val maskedContact: String,
    val countryIso: String?,
    val providerName: String,
    val isDemo: Boolean,
    val verifiedAtMillis: Long
)

data class ProviderCatalogItem(
    val id: String,
    val name: String,
    val channelLabel: String,
    val pricingLabel: String,
    val keysRequired: String,
    val notes: String,
    val isConfigured: Boolean
)
