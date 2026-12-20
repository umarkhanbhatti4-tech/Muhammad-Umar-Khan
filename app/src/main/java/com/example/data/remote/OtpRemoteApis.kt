package com.example.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import okhttp3.OkHttpClient
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Url
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class TwilioVerificationResponse(
    @Json(name = "sid") val sid: String? = null,
    @Json(name = "status") val status: String? = null,
    @Json(name = "channel") val channel: String? = null
)

interface TwilioVerifyApi {
    @FormUrlEncoded
    @POST("v2/Services/{serviceSid}/Verifications")
    suspend fun sendVerification(
        @Header("Authorization") authHeader: String,
        @Path("serviceSid") serviceSid: String,
        @Field("To") to: String,
        @Field("Channel") channel: String
    ): Response<TwilioVerificationResponse>

    @FormUrlEncoded
    @POST("v2/Services/{serviceSid}/VerificationCheck")
    suspend fun checkVerification(
        @Header("Authorization") authHeader: String,
        @Path("serviceSid") serviceSid: String,
        @Field("To") to: String,
        @Field("Code") code: String
    ): Response<TwilioVerificationResponse>
}

@JsonClass(generateAdapter = true)
data class EmailOtpSendRequest(
    @Json(name = "email") val email: String,
    @Json(name = "locale") val locale: String,
    @Json(name = "transactionId") val transactionId: String
)

@JsonClass(generateAdapter = true)
data class EmailOtpVerifyRequest(
    @Json(name = "email") val email: String,
    @Json(name = "code") val code: String,
    @Json(name = "transactionId") val transactionId: String
)

@JsonClass(generateAdapter = true)
data class EmailOtpApiResponse(
    @Json(name = "ok") val ok: Boolean = false,
    @Json(name = "status") val status: String? = null,
    @Json(name = "message") val message: String? = null
)

interface CustomEmailOtpApi {
    @POST
    suspend fun sendEmailOtp(
        @Url fullUrl: String,
        @Header("Authorization") bearerAuth: String,
        @Body body: EmailOtpSendRequest
    ): Response<EmailOtpApiResponse>

    @POST
    suspend fun verifyEmailOtp(
        @Url fullUrl: String,
        @Header("Authorization") bearerAuth: String,
        @Body body: EmailOtpVerifyRequest
    ): Response<EmailOtpApiResponse>
}

object RemoteApiFactory {
    // Logging interceptor is intentionally omitted so Authorization headers,
    // phone numbers, email addresses, and OTP codes are never leaked to Logcat.
    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }

    val twilioVerifyApi: TwilioVerifyApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://verify.twilio.com/")
            .client(httpClient)
            .addConverterFactory(MoshiConverterFactory.create())
            .build()
            .create(TwilioVerifyApi::class.java)
    }

    val emailOtpApi: CustomEmailOtpApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://localhost/")
            .client(httpClient)
            .addConverterFactory(MoshiConverterFactory.create())
            .build()
            .create(CustomEmailOtpApi::class.java)
    }
}
