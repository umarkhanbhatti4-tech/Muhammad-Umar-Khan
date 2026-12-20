package com.example.data.repository

import com.example.core.security.OtpCrypto
import com.example.data.local.RateLimitEventEntity
import com.example.data.local.VerificationDao
import com.example.data.local.VerificationTransactionEntity
import com.example.data.remote.EmailOtpSendRequest
import com.example.data.remote.EmailOtpVerifyRequest
import com.example.data.remote.ProviderConfig
import com.example.data.remote.RemoteApiFactory
import com.example.domain.model.Country
import com.example.domain.model.OtpChallenge
import com.example.domain.model.OtpError
import com.example.domain.model.OtpErrorType
import com.example.domain.model.TransactionStatus
import com.example.domain.model.VerificationChannel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import java.io.IOException

sealed class SendOtpResult {
    data class Success(
        val challenge: OtpChallenge,
        val cooldownSeconds: Int,
        val remainingQuota: Int
    ) : SendOtpResult()

    data class Failure(
        val error: OtpError,
        val remainingQuota: Int
    ) : SendOtpResult()
}

sealed class VerifyOtpResult {
    data class Success(val transactionId: String) : VerifyOtpResult()
    data class Failure(
        val error: OtpError,
        val updatedChallenge: OtpChallenge?
    ) : VerifyOtpResult()
}

class VerificationRepository(
    private val dao: VerificationDao,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    val transactions: Flow<List<VerificationTransactionEntity>> = dao.observeAllTransactions()

    fun observeGlobalRecentCount(): Flow<Int> =
        dao.observeGlobalRecentCount(clock() - RATE_WINDOW_MILLIS)

    suspend fun getRemainingQuotaForContact(normalizedContact: String): Int {
        val now = clock()
        val hash = OtpCrypto.hashIdentifier(normalizedContact)
        val events = dao.getRecentEventTimestamps(hash, now - RATE_WINDOW_MILLIS)
        return (MAX_REQUESTS_PER_WINDOW - events.size).coerceAtLeast(0)
    }

    suspend fun sendOtp(
        channel: VerificationChannel,
        country: Country?,
        rawInput: String,
        consentConfirmed: Boolean,
        isDemoMode: Boolean,
        languageCode: String
    ): SendOtpResult {
        val start = clock()

        if (!consentConfirmed) {
            return SendOtpResult.Failure(
                OtpError(
                    type = OtpErrorType.CONSENT_REQUIRED,
                    message = "Please confirm you own or are authorized to verify this contact method.",
                    retryable = false
                ),
                remainingQuota = MAX_REQUESTS_PER_WINDOW
            )
        }

        val normalized: String
        val masked: String
        if (channel == VerificationChannel.SMS) {
            val activeCountry = country ?: Country(
                "US", "United States", "+1", "🇺🇸", 10, 10, "415 555 0198", "North America"
            )
            val cleanDigits = rawInput.filter { it.isDigit() }
            if (!OtpCrypto.isValidPhone(activeCountry, cleanDigits)) {
                return SendOtpResult.Failure(
                    OtpError(
                        type = OtpErrorType.INVALID_PHONE,
                        message = "Enter ${activeCountry.minDigits}–${activeCountry.maxDigits} digits for ${activeCountry.name} (${activeCountry.dialCode}).",
                        retryable = false
                    ),
                    remainingQuota = MAX_REQUESTS_PER_WINDOW
                )
            }
            normalized = activeCountry.toE164(cleanDigits)
            masked = OtpCrypto.maskPhone(activeCountry, cleanDigits)
        } else {
            val trimmed = rawInput.trim()
            if (!OtpCrypto.isValidEmail(trimmed)) {
                return SendOtpResult.Failure(
                    OtpError(
                        type = OtpErrorType.INVALID_EMAIL,
                        message = "Enter a valid email address (for example: name@domain.com).",
                        retryable = false
                    ),
                    remainingQuota = MAX_REQUESTS_PER_WINDOW
                )
            }
            normalized = trimmed.lowercase()
            masked = OtpCrypto.maskEmail(trimmed)
        }

        // Persistent rate limiting check
        dao.pruneOldRateLimitEvents(start - RATE_WINDOW_MILLIS * 2)
        val contactHash = OtpCrypto.hashIdentifier("${channel.name}:$normalized")
        val recentTimestamps = dao.getRecentEventTimestamps(contactHash, start - RATE_WINDOW_MILLIS)
        val remainingBefore = (MAX_REQUESTS_PER_WINDOW - recentTimestamps.size).coerceAtLeast(0)

        if (recentTimestamps.size >= MAX_REQUESTS_PER_WINDOW) {
            val oldest = recentTimestamps.lastOrNull() ?: start
            val retryAfter = (((oldest + RATE_WINDOW_MILLIS) - start) / 1000L).toInt().coerceAtLeast(1)
            val txId = OtpCrypto.generateTransactionId()
            dao.insertTransaction(
                VerificationTransactionEntity(
                    transactionId = txId,
                    channel = channel.name,
                    maskedContact = masked,
                    countryIso = country?.isoCode,
                    providerName = if (isDemoMode) DEMO_PROVIDER else LIVE_PROVIDER_LABEL,
                    status = TransactionStatus.RATE_LIMITED.name,
                    isDemo = isDemoMode,
                    attemptsUsed = 0,
                    latencyMs = clock() - start,
                    errorCode = "HTTP_429",
                    errorMessage = "Rate limit reached ($MAX_REQUESTS_PER_WINDOW requests per 15 min). Try again in ${retryAfter}s.",
                    timestampMillis = start
                )
            )
            return SendOtpResult.Failure(
                OtpError(
                    type = OtpErrorType.RATE_LIMITED,
                    message = "Too many OTP requests for this contact. Retry in ${retryAfter}s.",
                    retryable = true,
                    retryAfterSeconds = retryAfter,
                    code = "RATE_LIMIT_429"
                ),
                remainingQuota = 0
            )
        }

        // Progressive cooldown between consecutive sends
        val lastTimestamp = recentTimestamps.firstOrNull()
        if (lastTimestamp != null) {
            val requiredCooldownSec = cooldownForAttemptCount(recentTimestamps.size)
            val elapsedSec = ((start - lastTimestamp) / 1000L).toInt()
            if (elapsedSec < requiredCooldownSec) {
                val waitSec = requiredCooldownSec - elapsedSec
                return SendOtpResult.Failure(
                    OtpError(
                        type = OtpErrorType.COOLDOWN_ACTIVE,
                        message = "Please wait ${waitSec}s before requesting another code.",
                        retryable = true,
                        retryAfterSeconds = waitSec,
                        code = "COOLDOWN"
                    ),
                    remainingQuota = remainingBefore
                )
            }
        }

        val txId = OtpCrypto.generateTransactionId()

        if (isDemoMode) {
            // Brief realistic network dispatch feel
            delay(450)
            val code = OtpCrypto.generateSixDigitOtp()
            val salt = OtpCrypto.generateSalt()
            val otpHash = OtpCrypto.hashWithSalt(code, salt)
            val now = clock()
            val cooldown = cooldownForAttemptCount(recentTimestamps.size + 1)

            dao.insertRateLimitEvent(RateLimitEventEntity(contactHash = contactHash, timestampMillis = now))
            dao.insertTransaction(
                VerificationTransactionEntity(
                    transactionId = txId,
                    channel = channel.name,
                    maskedContact = masked,
                    countryIso = if (channel == VerificationChannel.SMS) country?.isoCode else null,
                    providerName = DEMO_PROVIDER,
                    status = TransactionStatus.SENT.name,
                    isDemo = true,
                    attemptsUsed = 0,
                    latencyMs = now - start,
                    errorCode = null,
                    errorMessage = null,
                    timestampMillis = now
                )
            )

            val challenge = OtpChallenge(
                transactionId = txId,
                channel = channel,
                maskedContact = masked,
                contactHash = contactHash,
                countryIso = if (channel == VerificationChannel.SMS) country?.isoCode else null,
                providerName = DEMO_PROVIDER,
                isDemo = true,
                createdAtMillis = now,
                expiresAtMillis = now + OTP_TTL_MILLIS,
                attemptsUsed = 0,
                maxAttempts = MAX_CODE_ATTEMPTS,
                salt = salt,
                otpHash = otpHash,
                demoCodeForOwnerOnly = code
            )
            return SendOtpResult.Success(
                challenge = challenge,
                cooldownSeconds = cooldown,
                remainingQuota = (MAX_REQUESTS_PER_WINDOW - (recentTimestamps.size + 1)).coerceAtLeast(0)
            )
        }

        // Live provider execution — never fakes success if credentials are missing!
        return sendViaLiveProvider(
            txId = txId,
            channel = channel,
            country = country,
            normalizedContact = normalized,
            maskedContact = masked,
            contactHash = contactHash,
            languageCode = languageCode,
            previousRequestsCount = recentTimestamps.size,
            startMillis = start
        )
    }

    private suspend fun sendViaLiveProvider(
        txId: String,
        channel: VerificationChannel,
        country: Country?,
        normalizedContact: String,
        maskedContact: String,
        contactHash: String,
        languageCode: String,
        previousRequestsCount: Int,
        startMillis: Long
    ): SendOtpResult {
        val remaining = (MAX_REQUESTS_PER_WINDOW - previousRequestsCount).coerceAtLeast(0)

        if (channel == VerificationChannel.SMS) {
            if (!ProviderConfig.isTwilioVerifyConfigured) {
                return recordConfigError(
                    txId = txId,
                    channel = channel,
                    countryIso = country?.isoCode,
                    masked = maskedContact,
                    provider = "Twilio Verify v2",
                    message = "Live SMS provider not configured. Add TWILIO_ACCOUNT_SID, TWILIO_AUTH_TOKEN, and TWILIO_VERIFY_SERVICE_SID in AI Studio Secrets or enable Demo Mode.",
                    remaining = remaining,
                    startMillis = startMillis
                )
            }
            return try {
                val auth = OtpCrypto.buildBasicAuthHeader(
                    ProviderConfig.twilioAccountSid,
                    ProviderConfig.twilioAuthToken
                )
                val response = RemoteApiFactory.twilioVerifyApi.sendVerification(
                    authHeader = auth,
                    serviceSid = ProviderConfig.twilioVerifyServiceSid,
                    to = normalizedContact,
                    channel = "sms"
                )
                val now = clock()
                if (response.isSuccessful) {
                    dao.insertRateLimitEvent(RateLimitEventEntity(contactHash = contactHash, timestampMillis = now))
                    dao.insertTransaction(
                        VerificationTransactionEntity(
                            transactionId = txId,
                            channel = channel.name,
                            maskedContact = maskedContact,
                            countryIso = country?.isoCode,
                            providerName = "Twilio Verify v2",
                            status = TransactionStatus.SENT.name,
                            isDemo = false,
                            attemptsUsed = 0,
                            latencyMs = now - startMillis,
                            errorCode = null,
                            errorMessage = null,
                            timestampMillis = now
                        )
                    )
                    val challenge = OtpChallenge(
                        transactionId = txId,
                        channel = channel,
                        maskedContact = maskedContact,
                        contactHash = contactHash,
                        countryIso = country?.isoCode,
                        providerName = "Twilio Verify v2",
                        isDemo = false,
                        createdAtMillis = now,
                        expiresAtMillis = now + OTP_TTL_MILLIS,
                        salt = OtpCrypto.generateSalt(),
                        otpHash = normalizedContact // used strictly for server check key in memory
                    )
                    SendOtpResult.Success(
                        challenge = challenge,
                        cooldownSeconds = cooldownForAttemptCount(previousRequestsCount + 1),
                        remainingQuota = (MAX_REQUESTS_PER_WINDOW - (previousRequestsCount + 1)).coerceAtLeast(0)
                    )
                } else {
                    val code = "HTTP_${response.code()}"
                    val msg = "Twilio rejected the request ($code). Check trial number verification, region permissions, or carrier compliance."
                    recordFailureTx(txId, channel, country?.isoCode, maskedContact, "Twilio Verify v2", code, msg, startMillis)
                    SendOtpResult.Failure(OtpError(OtpErrorType.PROVIDER_REJECTED, msg, retryable = true, code = code), remaining)
                }
            } catch (_: IOException) {
                val msg = "Network error while contacting Twilio Verify. Check your internet connection and retry."
                recordFailureTx(txId, channel, country?.isoCode, maskedContact, "Twilio Verify v2", "NETWORK_IO", msg, startMillis)
                SendOtpResult.Failure(OtpError(OtpErrorType.NETWORK_ERROR, msg, retryable = true, code = "NETWORK_IO"), remaining)
            } catch (_: Exception) {
                val msg = "Unexpected error communicating with the SMS provider."
                recordFailureTx(txId, channel, country?.isoCode, maskedContact, "Twilio Verify v2", "PROVIDER_ERR", msg, startMillis)
                SendOtpResult.Failure(OtpError(OtpErrorType.PROVIDER_REJECTED, msg, retryable = true, code = "PROVIDER_ERR"), remaining)
            }
        } else {
            if (!ProviderConfig.isEmailApiConfigured && !ProviderConfig.isTwilioVerifyConfigured) {
                return recordConfigError(
                    txId = txId,
                    channel = channel,
                    countryIso = null,
                    masked = maskedContact,
                    provider = "Email OTP API",
                    message = "Live Email OTP provider not configured. Add EMAIL_OTP_API_URL (HTTPS) and EMAIL_OTP_API_KEY (or Twilio Verify credentials) in AI Studio Secrets, or enable Demo Mode.",
                    remaining = remaining,
                    startMillis = startMillis
                )
            }
            return try {
                val providerUsed = if (ProviderConfig.isEmailApiConfigured) "Custom Email API" else "Twilio Verify Email"
                val responseSuccess: Boolean
                val errorCode: String?
                if (ProviderConfig.isEmailApiConfigured) {
                    val sendUrl = ProviderConfig.emailApiUrl.trimEnd('/') + "/send"
                    val res = RemoteApiFactory.emailOtpApi.sendEmailOtp(
                        fullUrl = sendUrl,
                        bearerAuth = "Bearer ${ProviderConfig.emailApiKey}",
                        body = EmailOtpSendRequest(
                            email = normalizedContact,
                            locale = languageCode,
                            transactionId = txId
                        )
                    )
                    responseSuccess = res.isSuccessful && (res.body()?.ok != false)
                    errorCode = if (responseSuccess) null else "HTTP_${res.code()}"
                } else {
                    val auth = OtpCrypto.buildBasicAuthHeader(
                        ProviderConfig.twilioAccountSid,
                        ProviderConfig.twilioAuthToken
                    )
                    val res = RemoteApiFactory.twilioVerifyApi.sendVerification(
                        authHeader = auth,
                        serviceSid = ProviderConfig.twilioVerifyServiceSid,
                        to = normalizedContact,
                        channel = "email"
                    )
                    responseSuccess = res.isSuccessful
                    errorCode = if (responseSuccess) null else "HTTP_${res.code()}"
                }

                val now = clock()
                if (responseSuccess) {
                    dao.insertRateLimitEvent(RateLimitEventEntity(contactHash = contactHash, timestampMillis = now))
                    dao.insertTransaction(
                        VerificationTransactionEntity(
                            transactionId = txId,
                            channel = channel.name,
                            maskedContact = maskedContact,
                            countryIso = null,
                            providerName = providerUsed,
                            status = TransactionStatus.SENT.name,
                            isDemo = false,
                            attemptsUsed = 0,
                            latencyMs = now - startMillis,
                            errorCode = null,
                            errorMessage = null,
                            timestampMillis = now
                        )
                    )
                    val challenge = OtpChallenge(
                        transactionId = txId,
                        channel = channel,
                        maskedContact = maskedContact,
                        contactHash = contactHash,
                        countryIso = null,
                        providerName = providerUsed,
                        isDemo = false,
                        createdAtMillis = now,
                        expiresAtMillis = now + OTP_TTL_MILLIS,
                        salt = OtpCrypto.generateSalt(),
                        otpHash = normalizedContact
                    )
                    SendOtpResult.Success(
                        challenge = challenge,
                        cooldownSeconds = cooldownForAttemptCount(previousRequestsCount + 1),
                        remainingQuota = (MAX_REQUESTS_PER_WINDOW - (previousRequestsCount + 1)).coerceAtLeast(0)
                    )
                } else {
                    val code = errorCode ?: "REJECTED"
                    val msg = "Email OTP provider rejected the request ($code). Verify sender domain, API key, and plan quota."
                    recordFailureTx(txId, channel, null, maskedContact, providerUsed, code, msg, startMillis)
                    SendOtpResult.Failure(OtpError(OtpErrorType.PROVIDER_REJECTED, msg, retryable = true, code = code), remaining)
                }
            } catch (_: IOException) {
                val msg = "Network error while contacting the Email OTP provider. Please retry."
                recordFailureTx(txId, channel, null, maskedContact, "Email OTP API", "NETWORK_IO", msg, startMillis)
                SendOtpResult.Failure(OtpError(OtpErrorType.NETWORK_ERROR, msg, retryable = true, code = "NETWORK_IO"), remaining)
            } catch (_: Exception) {
                val msg = "Unexpected error communicating with the Email OTP provider."
                recordFailureTx(txId, channel, null, maskedContact, "Email OTP API", "PROVIDER_ERR", msg, startMillis)
                SendOtpResult.Failure(OtpError(OtpErrorType.PROVIDER_REJECTED, msg, retryable = true, code = "PROVIDER_ERR"), remaining)
            }
        }
    }

    suspend fun verifyOtp(
        challenge: OtpChallenge,
        enteredCode: String
    ): VerifyOtpResult {
        val cleanCode = enteredCode.filter { it.isDigit() }
        val now = clock()

        if (now > challenge.expiresAtMillis) {
            dao.updateTransactionStatus(
                transactionId = challenge.transactionId,
                status = TransactionStatus.EXPIRED.name,
                attemptsUsed = challenge.attemptsUsed,
                errorCode = "OTP_EXPIRED",
                errorMessage = "Verification code expired after 5 minutes."
            )
            return VerifyOtpResult.Failure(
                error = OtpError(
                    type = OtpErrorType.EXPIRED_CODE,
                    message = "This verification code has expired. Request a new code.",
                    retryable = true,
                    code = "OTP_EXPIRED"
                ),
                updatedChallenge = null
            )
        }

        if (challenge.attemptsUsed >= challenge.maxAttempts) {
            dao.updateTransactionStatus(
                transactionId = challenge.transactionId,
                status = TransactionStatus.FAILED.name,
                attemptsUsed = challenge.attemptsUsed,
                errorCode = "MAX_ATTEMPTS",
                errorMessage = "Maximum verification attempts reached."
            )
            return VerifyOtpResult.Failure(
                error = OtpError(
                    type = OtpErrorType.MAX_ATTEMPTS,
                    message = "Maximum attempts reached. Request a new verification code.",
                    retryable = true,
                    code = "MAX_ATTEMPTS"
                ),
                updatedChallenge = null
            )
        }

        val nextAttempts = challenge.attemptsUsed + 1

        if (challenge.isDemo) {
            delay(320)
            val candidateHash = OtpCrypto.hashWithSalt(cleanCode, challenge.salt)
            val matches = cleanCode.length == 6 && OtpCrypto.constantTimeEquals(challenge.otpHash, candidateHash)
            return if (matches) {
                dao.updateTransactionStatus(
                    transactionId = challenge.transactionId,
                    status = TransactionStatus.VERIFIED.name,
                    attemptsUsed = nextAttempts,
                    errorCode = null,
                    errorMessage = null
                )
                VerifyOtpResult.Success(challenge.transactionId)
            } else {
                handleInvalidAttempt(challenge, nextAttempts)
            }
        }

        // Live verification check
        return try {
            val approved: Boolean
            if (challenge.providerName == "Custom Email API") {
                val verifyUrl = ProviderConfig.emailApiUrl.trimEnd('/') + "/verify"
                val res = RemoteApiFactory.emailOtpApi.verifyEmailOtp(
                    fullUrl = verifyUrl,
                    bearerAuth = "Bearer ${ProviderConfig.emailApiKey}",
                    body = EmailOtpVerifyRequest(
                        email = challenge.otpHash,
                        code = cleanCode,
                        transactionId = challenge.transactionId
                    )
                )
                approved = res.isSuccessful && (res.body()?.ok == true || res.body()?.status == "approved")
            } else {
                val auth = OtpCrypto.buildBasicAuthHeader(
                    ProviderConfig.twilioAccountSid,
                    ProviderConfig.twilioAuthToken
                )
                val res = RemoteApiFactory.twilioVerifyApi.checkVerification(
                    authHeader = auth,
                    serviceSid = ProviderConfig.twilioVerifyServiceSid,
                    to = challenge.otpHash,
                    code = cleanCode
                )
                approved = res.isSuccessful && res.body()?.status.equals("approved", ignoreCase = true)
            }

            if (approved) {
                dao.updateTransactionStatus(
                    transactionId = challenge.transactionId,
                    status = TransactionStatus.VERIFIED.name,
                    attemptsUsed = nextAttempts,
                    errorCode = null,
                    errorMessage = null
                )
                VerifyOtpResult.Success(challenge.transactionId)
            } else {
                handleInvalidAttempt(challenge, nextAttempts)
            }
        } catch (_: IOException) {
            VerifyOtpResult.Failure(
                error = OtpError(
                    type = OtpErrorType.NETWORK_ERROR,
                    message = "Unable to verify code due to a network error. Please retry.",
                    retryable = true,
                    code = "NETWORK_IO"
                ),
                updatedChallenge = challenge
            )
        } catch (_: Exception) {
            VerifyOtpResult.Failure(
                error = OtpError(
                    type = OtpErrorType.PROVIDER_REJECTED,
                    message = "Provider could not validate the code right now. Please retry.",
                    retryable = true,
                    code = "PROVIDER_ERR"
                ),
                updatedChallenge = challenge
            )
        }
    }

    suspend fun clearHistory() {
        dao.clearAllTransactions()
    }

    private suspend fun handleInvalidAttempt(
        challenge: OtpChallenge,
        nextAttempts: Int
    ): VerifyOtpResult.Failure {
        val exhausted = nextAttempts >= challenge.maxAttempts
        if (exhausted) {
            dao.updateTransactionStatus(
                transactionId = challenge.transactionId,
                status = TransactionStatus.FAILED.name,
                attemptsUsed = nextAttempts,
                errorCode = "MAX_ATTEMPTS",
                errorMessage = "Challenge invalidated after ${challenge.maxAttempts} wrong attempts."
            )
            return VerifyOtpResult.Failure(
                error = OtpError(
                    type = OtpErrorType.MAX_ATTEMPTS,
                    message = "Too many incorrect attempts. Please request a fresh code.",
                    retryable = true,
                    code = "MAX_ATTEMPTS"
                ),
                updatedChallenge = null
            )
        }
        val updated = challenge.copy(attemptsUsed = nextAttempts)
        dao.updateTransactionStatus(
            transactionId = challenge.transactionId,
            status = TransactionStatus.SENT.name,
            attemptsUsed = nextAttempts,
            errorCode = "WRONG_CODE",
            errorMessage = "Incorrect code entered (${updated.attemptsRemaining} attempts left)."
        )
        return VerifyOtpResult.Failure(
            error = OtpError(
                type = OtpErrorType.WRONG_CODE,
                message = "Incorrect verification code. ${updated.attemptsRemaining} attempts remaining.",
                retryable = true,
                code = "WRONG_CODE"
            ),
            updatedChallenge = updated
        )
    }

    private suspend fun recordConfigError(
        txId: String,
        channel: VerificationChannel,
        countryIso: String?,
        masked: String,
        provider: String,
        message: String,
        remaining: Int,
        startMillis: Long
    ): SendOtpResult.Failure {
        dao.insertTransaction(
            VerificationTransactionEntity(
                transactionId = txId,
                channel = channel.name,
                maskedContact = masked,
                countryIso = countryIso,
                providerName = provider,
                status = TransactionStatus.CONFIG_ERROR.name,
                isDemo = false,
                attemptsUsed = 0,
                latencyMs = clock() - startMillis,
                errorCode = "MISSING_KEYS",
                errorMessage = message,
                timestampMillis = startMillis
            )
        )
        return SendOtpResult.Failure(
            error = OtpError(
                type = OtpErrorType.PROVIDER_NOT_CONFIGURED,
                message = message,
                retryable = false,
                code = "MISSING_KEYS"
            ),
            remainingQuota = remaining
        )
    }

    private suspend fun recordFailureTx(
        txId: String,
        channel: VerificationChannel,
        countryIso: String?,
        masked: String,
        provider: String,
        errorCode: String,
        errorMessage: String,
        startMillis: Long
    ) {
        dao.insertTransaction(
            VerificationTransactionEntity(
                transactionId = txId,
                channel = channel.name,
                maskedContact = masked,
                countryIso = countryIso,
                providerName = provider,
                status = TransactionStatus.FAILED.name,
                isDemo = false,
                attemptsUsed = 0,
                latencyMs = clock() - startMillis,
                errorCode = errorCode,
                errorMessage = errorMessage,
                timestampMillis = startMillis
            )
        )
    }

    private fun cooldownForAttemptCount(countInWindow: Int): Int = when {
        countInWindow <= 1 -> 30
        countInWindow == 2 -> 60
        else -> 120
    }

    companion object {
        const val DEMO_PROVIDER = "VeriGlobe Demo Simulator"
        const val LIVE_PROVIDER_LABEL = "Authorized Provider"
        const val MAX_REQUESTS_PER_WINDOW = 5
        const val RATE_WINDOW_MILLIS = 15 * 60 * 1000L
        const val OTP_TTL_MILLIS = 5 * 60 * 1000L
        const val MAX_CODE_ATTEMPTS = 3
    }
}
