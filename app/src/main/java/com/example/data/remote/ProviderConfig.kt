package com.example.data.remote

import com.example.BuildConfig
import com.example.domain.model.ProviderCatalogItem
import java.net.URI

object ProviderConfig {
    val twilioAccountSid: String
        get() = BuildConfig.TWILIO_ACCOUNT_SID.trim()

    val twilioAuthToken: String
        get() = BuildConfig.TWILIO_AUTH_TOKEN.trim()

    val twilioVerifyServiceSid: String
        get() = BuildConfig.TWILIO_VERIFY_SERVICE_SID.trim()

    val emailApiUrl: String
        get() = BuildConfig.EMAIL_OTP_API_URL.trim()

    val emailApiKey: String
        get() = BuildConfig.EMAIL_OTP_API_KEY.trim()

    private fun isRealValue(value: String): Boolean =
        value.isNotBlank() && !value.startsWith("YOUR_")

    val isTwilioVerifyConfigured: Boolean
        get() = isRealValue(twilioAccountSid) &&
            isRealValue(twilioAuthToken) &&
            isRealValue(twilioVerifyServiceSid) &&
            twilioAccountSid.startsWith("AC") &&
            twilioVerifyServiceSid.startsWith("VA")

    val isEmailApiConfigured: Boolean
        get() = isRealValue(emailApiUrl) &&
            isValidHttpsEndpoint(emailApiUrl) &&
            isRealValue(emailApiKey)

    fun isValidHttpsEndpoint(rawUrl: String): Boolean {
        if (rawUrl.isBlank()) return false
        return try {
            val uri = URI(rawUrl)
            uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()
        } catch (_: Exception) {
            false
        }
    }

    fun catalog(): List<ProviderCatalogItem> = listOf(
        ProviderCatalogItem(
            id = "demo_local",
            name = "Secure Demo Simulator",
            channelLabel = "SMS & Email (Local)",
            pricingLabel = "Free • Testing Only",
            keysRequired = "No API key required",
            notes = "Generates cryptographically random 6-digit codes on-device after ownership consent. No real SMS or email is sent.",
            isConfigured = true
        ),
        ProviderCatalogItem(
            id = "twilio_verify",
            name = "Twilio Verify v2",
            channelLabel = "SMS & Email",
            pricingLabel = "Paid per verification (+ carrier fee)",
            keysRequired = "TWILIO_ACCOUNT_SID, TWILIO_AUTH_TOKEN, TWILIO_VERIFY_SERVICE_SID",
            notes = "Free trial restricts delivery to verified numbers. Global SMS requires A2P 10DLC (US), DLT (India), or sender ID registration.",
            isConfigured = isTwilioVerifyConfigured
        ),
        ProviderCatalogItem(
            id = "custom_email_api",
            name = "Custom Email OTP Backend",
            channelLabel = "Email (HTTPS Proxy)",
            pricingLabel = "Depends on provider (SendGrid / SES / Postmark)",
            keysRequired = "EMAIL_OTP_API_URL (HTTPS), EMAIL_OTP_API_KEY",
            notes = "Recommended production architecture: proxy transactional emails (SendGrid, Amazon SES, Resend) through your secured backend server.",
            isConfigured = isEmailApiConfigured
        ),
        ProviderCatalogItem(
            id = "firebase_phone_auth",
            name = "Firebase Phone Auth",
            channelLabel = "SMS (Optional Upgrade)",
            pricingLabel = "Blaze pay-as-you-go plan required",
            keysRequired = "Firebase project + Play Integrity / reCAPTCHA",
            notes = "Managed SMS OTP with built-in abuse protection. Subject to regional SMS pricing, daily quotas, and fraud rules.",
            isConfigured = false
        ),
        ProviderCatalogItem(
            id = "aws_sns",
            name = "Amazon SNS / End User Messaging",
            channelLabel = "SMS (Via Backend)",
            pricingLabel = "Paid per SMS by destination country",
            keysRequired = "Backend IAM credentials (never inside APK)",
            notes = "Requires spending limits, origination numbers, and carrier compliance per country. Never embed AWS secret keys in mobile apps.",
            isConfigured = false
        )
    )
}
