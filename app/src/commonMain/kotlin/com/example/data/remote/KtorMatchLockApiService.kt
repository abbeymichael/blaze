package com.example.data.remote

import io.ktor.client.HttpClient
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.delete
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

object ApiDefaults {
    const val LIVE_BASE_URL = "https://match.exchosoft.com"

    fun normalizeBaseUrl(raw: String = LIVE_BASE_URL): String {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isBlank()) return "$LIVE_BASE_URL/"
        val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "https://$trimmed"
        }
        return "$withScheme/"
    }
}

class KtorMatchLockApiService(
    private val httpClient: HttpClient = createDefaultHttpClient(),
    private val baseUrlProvider: () -> String = { ApiDefaults.LIVE_BASE_URL },
    private val tokenProvider: () -> String? = { null }
) {
    companion object {
        fun createDefaultHttpClient(): HttpClient {
            return HttpClient {
                install(ContentNegotiation) {
                    json(Json {
                        ignoreUnknownKeys = true
                        isLenient = true
                        encodeDefaults = true
                    })
                }
            }
        }
    }

    private fun baseUrl(): String = ApiDefaults.normalizeBaseUrl(baseUrlProvider())

    private fun url(path: String): String {
        val cleanPath = path.trimStart('/')
        return "${baseUrl()}$cleanPath"
    }

    private suspend fun executeOrThrow(block: suspend () -> HttpResponse): String {
        val response = block()
        val text = response.bodyAsText()
        if (response.status.isSuccess()) {
            return text
        }
        throw ApiErrorParser.parse(response.status.value, text)
    }

    private fun HttpRequestBuilder.applyAuth() {
        header("Accept", "application/json")
        val token = tokenProvider()?.trim()
        if (!token.isNullOrBlank()) {
            header("Authorization", "Bearer $token")
        }
    }

    // 01. Lookups
    suspend fun getLookups(): String = executeOrThrow {
        httpClient.get(url("api/v1/lookups")) { applyAuth() }
    }

    suspend fun getDistrictsForRegion(regionCode: String): String = executeOrThrow {
        httpClient.get(url("api/v1/lookups/regions/$regionCode/districts")) { applyAuth() }
    }

    suspend fun searchCitiesInDistrict(districtCode: String, query: String? = null): String = executeOrThrow {
        httpClient.get(url("api/v1/lookups/districts/$districtCode/cities")) {
            applyAuth()
            if (!query.isNullOrBlank()) {
                parameter("q", query)
            }
        }
    }

    suspend fun submitMissingCity(request: CreateCityRequest): String = executeOrThrow {
        httpClient.post(url("api/v1/lookups/cities")) {
            applyAuth()
            contentType(ContentType.Application.Json)
            setBody(request)
        }
    }

    // 02. Auth
    suspend fun register(request: RegisterRequest): String = executeOrThrow {
        httpClient.post(url("api/v1/auth/register")) {
            applyAuth()
            contentType(ContentType.Application.Json)
            setBody(request)
        }
    }

    suspend fun login(request: LoginRequest): String = executeOrThrow {
        httpClient.post(url("api/v1/auth/login")) {
            applyAuth()
            contentType(ContentType.Application.Json)
            setBody(request)
        }
    }

    suspend fun logout(): String = executeOrThrow {
        httpClient.post(url("api/v1/auth/logout")) { applyAuth() }
    }

    suspend fun refreshFirebaseToken(): String = executeOrThrow {
        httpClient.post(url("api/v1/auth/firebase-token")) { applyAuth() }
    }

    suspend fun getMe(): String = executeOrThrow {
        httpClient.get(url("api/v1/me")) { applyAuth() }
    }

    suspend fun getAuthMe(): String = executeOrThrow {
        httpClient.get(url("api/v1/auth/me")) { applyAuth() }
    }

    // 03. Verification
    suspend fun requestPhoneOtp(request: RequestOtpRequest): String = executeOrThrow {
        httpClient.post(url("api/v1/verification/phone/request-otp")) {
            applyAuth()
            contentType(ContentType.Application.Json)
            setBody(request)
        }
    }

    suspend fun verifyPhoneAndAge(request: VerifyPhoneRequest): String = executeOrThrow {
        httpClient.post(url("api/v1/verification/phone/verify")) {
            applyAuth()
            contentType(ContentType.Application.Json)
            setBody(request)
        }
    }

    suspend fun uploadSelfie(imageBytes: ByteArray, fileName: String = "selfie.jpg"): String = executeOrThrow {
        httpClient.post(url("api/v1/verification/selfie")) {
            applyAuth()
            setBody(
                MultiPartFormDataContent(
                    formData {
                        append("image", imageBytes, Headers.build {
                            append(HttpHeaders.ContentType, "image/jpeg")
                            append(HttpHeaders.ContentDisposition, "filename=\"$fileName\"")
                        })
                    }
                )
            )
        }
    }

    suspend fun getVerificationStatus(): String = executeOrThrow {
        httpClient.get(url("api/v1/verification/status")) { applyAuth() }
    }

    // 04. Profile Wizard
    suspend fun saveWizardDraft(request: WizardDraftRequest): String = executeOrThrow {
        httpClient.patch(url("api/v1/me/wizard-draft")) {
            applyAuth()
            contentType(ContentType.Application.Json)
            setBody(request)
        }
    }

    suspend fun uploadHiddenPhoto(photoBytes: ByteArray, fileName: String = "photo.jpg"): String = executeOrThrow {
        httpClient.post(url("api/v1/me/hidden-photo")) {
            applyAuth()
            setBody(
                MultiPartFormDataContent(
                    formData {
                        append("photo", photoBytes, Headers.build {
                            append(HttpHeaders.ContentType, "image/jpeg")
                            append(HttpHeaders.ContentDisposition, "filename=\"$fileName\"")
                        })
                    }
                )
            )
        }
    }

    suspend fun lockProfile(): String = executeOrThrow {
        httpClient.post(url("api/v1/me/lock-profile")) { applyAuth() }
    }

    suspend fun lifetimeReset(): String = executeOrThrow {
        httpClient.post(url("api/v1/me/lifetime-reset")) { applyAuth() }
    }

    // 05. Batch & Decisions
    suspend fun getBatch(): String = executeOrThrow {
        httpClient.get(url("api/v1/batch")) { applyAuth() }
    }

    suspend fun decideOnBatchProfile(batchProfileId: String, request: BatchDecisionRequest): String = executeOrThrow {
        httpClient.post(url("api/v1/batch/$batchProfileId/decision")) {
            applyAuth()
            contentType(ContentType.Application.Json)
            setBody(request)
        }
    }

    // 06. Rooms
    suspend fun getRooms(): String = executeOrThrow {
        httpClient.get(url("api/v1/rooms")) { applyAuth() }
    }

    suspend fun getRoom(roomId: String): String = executeOrThrow {
        httpClient.get(url("api/v1/rooms/$roomId")) { applyAuth() }
    }

    suspend fun markRevealSeen(roomId: String): String = executeOrThrow {
        httpClient.post(url("api/v1/rooms/$roomId/reveal-seen")) { applyAuth() }
    }

    suspend fun ackRelayEvents(roomId: String, request: AckRelayRequest): String = executeOrThrow {
        httpClient.post(url("api/v1/rooms/$roomId/relay/ack")) {
            applyAuth()
            contentType(ContentType.Application.Json)
            setBody(request)
        }
    }

    suspend fun sendShortNote(roomId: String, request: SendShortNoteRequest): String = executeOrThrow {
        httpClient.post(url("api/v1/rooms/$roomId/notes")) {
            applyAuth()
            contentType(ContentType.Application.Json)
            setBody(request)
        }
    }

    suspend fun sendQuestionCard(roomId: String, request: SendQuestionRequest): String = executeOrThrow {
        httpClient.post(url("api/v1/rooms/$roomId/questions")) {
            applyAuth()
            contentType(ContentType.Application.Json)
            setBody(request)
        }
    }

    suspend fun sendPhotoRequest(roomId: String): String = executeOrThrow {
        httpClient.post(url("api/v1/rooms/$roomId/photo-requests")) { applyAuth() }
    }

    suspend fun respondToPhotoRequest(roomId: String, cardId: String, request: RespondPhotoRequestBody): String = executeOrThrow {
        httpClient.post(url("api/v1/rooms/$roomId/photo-requests/$cardId/respond")) {
            applyAuth()
            contentType(ContentType.Application.Json)
            setBody(request)
        }
    }

    suspend fun uploadOneTimePhoto(
        roomId: String,
        photoBytes: ByteArray,
        fileName: String = "photo.jpg",
        capturedLive: Boolean = true
    ): String = executeOrThrow {
        httpClient.post(url("api/v1/rooms/$roomId/one-time-photos")) {
            applyAuth()
            setBody(
                MultiPartFormDataContent(
                    formData {
                        append("photo", photoBytes, Headers.build {
                            append(HttpHeaders.ContentType, "image/jpeg")
                            append(HttpHeaders.ContentDisposition, "filename=\"$fileName\"")
                        })
                        append("captured_live", if (capturedLive) "1" else "0")
                    }
                )
            )
        }
    }

    suspend fun openOneTimePhoto(roomId: String, photoId: String): OneTimePhotoOpenResult {
        val response = httpClient.post(url("api/v1/rooms/$roomId/one-time-photos/$photoId/open")) {
            applyAuth()
            header("Accept", "image/jpeg, application/json")
        }
        if (!response.status.isSuccess()) {
            val text = response.bodyAsText()
            throw ApiErrorParser.parse(response.status.value, text)
        }
        val flagged = response.headers["X-Flagged-Explicit"]?.toBoolean() ?: false
        val bytes = response.bodyAsBytes()
        return OneTimePhotoOpenResult(
            jpegBytes = bytes,
            flaggedExplicit = flagged
        )
    }

    suspend fun requestTimeExtension(roomId: String): String = executeOrThrow {
        httpClient.post(url("api/v1/rooms/$roomId/time-extension")) { applyAuth() }
    }

    suspend fun respondToTimeExtension(roomId: String, cardId: String, request: RespondExtensionRequest): String = executeOrThrow {
        httpClient.post(url("api/v1/rooms/$roomId/time-extension/$cardId/respond")) {
            applyAuth()
            contentType(ContentType.Application.Json)
            setBody(request)
        }
    }

    suspend fun updatePrivateStand(roomId: String, request: UpdateStandRequest): String = executeOrThrow {
        httpClient.put(url("api/v1/rooms/$roomId/stand")) {
            applyAuth()
            contentType(ContentType.Application.Json)
            setBody(request)
        }
    }

    suspend fun submitHandover(roomId: String, request: HandoverRequest): String = executeOrThrow {
        httpClient.post(url("api/v1/rooms/$roomId/handover")) {
            applyAuth()
            contentType(ContentType.Application.Json)
            setBody(request)
        }
    }

    // 07. Devices, cooling off & reports
    suspend fun registerDevice(request: RegisterDeviceRequest): String = executeOrThrow {
        httpClient.put(url("api/v1/me/device")) {
            applyAuth()
            contentType(ContentType.Application.Json)
            setBody(request)
        }
    }

    suspend fun restoreCoolingOff(): String = executeOrThrow {
        httpClient.post(url("api/v1/me/cooling-off/restore")) { applyAuth() }
    }

    suspend fun submitReport(request: CreateReportRequest): String = executeOrThrow {
        httpClient.post(url("api/v1/reports")) {
            applyAuth()
            contentType(ContentType.Application.Json)
            setBody(request)
        }
    }

    suspend fun getMyReports(): String = executeOrThrow {
        httpClient.get(url("api/v1/reports/mine")) { applyAuth() }
    }

    suspend fun deleteAccount(): String = executeOrThrow {
        httpClient.delete(url("api/v1/me")) { applyAuth() }
    }
}

object ApiErrorParser {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun parse(httpStatus: Int, rawBody: String?): ApiException {
        val parsed = rawBody?.takeIf { it.isNotBlank() }?.let { body ->
            runCatching { json.decodeFromString<ApiErrorEnvelope>(body) }.getOrNull()
        }

        val code = parsed?.code
            ?: when (httpStatus) {
                401 -> "UNAUTHENTICATED"
                403 -> "FORBIDDEN"
                409 -> "CONFLICT"
                410 -> "GONE"
                422 -> "VALIDATION_ERROR"
                429 -> "TOO_MANY_REQUESTS"
                503 -> "SERVICE_UNAVAILABLE"
                else -> "HTTP_$httpStatus"
            }

        val fieldErrors = parsed?.errors.orEmpty()
        val firstValidationDetail = fieldErrors.values.firstOrNull()?.firstOrNull()
        val serverMessage = parsed?.message

        val friendlyMessage = when (code) {
            "UNAUTHENTICATED" -> "Your session expired. Please sign in again."
            "AGE_BLOCKED" -> "MatchLock is strictly for adults 18+. This account cannot continue."
            "ACCOUNT_SUSPENDED" -> serverMessage ?: "Your account is currently suspended pending review."
            "PHONE_BLOCKED" -> "This phone number is blocked from verification."
            "VERIFICATION_REQUIRED" -> "Please complete phone, age, and selfie verification first."
            "PROFILE_ALREADY_LOCKED" -> "Your profile is locked and cannot be edited unless you use your one lifetime reset."
            "LIFETIME_RESET_EXHAUSTED" -> "Your one-time lifetime reset has already been used."
            "BATCH_ALREADY_DECIDED" -> "A decision has already been saved for this profile."
            "OTP_INVALID" -> "That verification code is invalid, expired, or has too many attempts."
            "INTEREST_CAP_REACHED" -> "You have reached 3 active interests for this batch."
            "ROOM_CAP_REACHED" -> "You already have 3 active introduction rooms. Decide in one before opening another."
            "LOCALITY_MISMATCH" -> "Your selected district or city does not match the chosen region."
            "PROFILE_INCOMPLETE" -> serverMessage ?: "Please finish all required profile answers and choose 1 or 2 priority topics."
            "PROFILE_PHOTO_INCOMPLETE" -> "Please upload a hidden portrait photo so your snip preview can be generated before locking."
            "EXIT_GUARD_CONTACT_BLOCKED" -> serverMessage ?: "Contact details, URLs, or social handles are not allowed in profile fields or notes."
            "EXIT_GUARD_MONEY_FLAGGED" -> serverMessage ?: "Payment requests or financial details are blocked by MatchLock ExitGuard."
            "OPEN_QUESTION_EXISTS" -> serverMessage ?: "You already have an open question waiting for your match's reply."
            "OPEN_PHOTO_REQUEST_EXISTS" -> serverMessage ?: "There is already an open photo request in this room."
            "PHOTO_REQUEST_COOLDOWN" -> serverMessage ?: "After \"No thanks\", a photo request cannot be sent again for 24 hours."
            "PHOTO_CONSENT_REQUIRED" -> serverMessage ?: "One-time photos can only be sent after a photo request is accepted."
            "EXTENSION_ALREADY_USED" -> serverMessage ?: "Only one 3-day extension can be requested per room."
            "ONE_TIME_PHOTO_CONSUMED" -> "This one-time photo has already been opened and permanently deleted."
            "COOLING_OFF_EXPIRED" -> "Your 7-day cooling-off week elapsed and the account was permanently deleted."
            "PHOTO_DERIVATIVE_FAILED" -> "The server could not generate your blurred snip preview (PHP GD/Imagick unavailable or invalid image)."
            "SMS_PROVIDER_NOT_CONFIGURED" -> "SMS delivery is not configured on the server yet (SMS_GATEWAY_URL)."
            "FIREBASE_NOT_CONFIGURED" -> "Firebase custom token minting is not configured on the server yet."
            "VALIDATION_ERROR" -> firstValidationDetail ?: serverMessage ?: "Please check the entered fields."
            else -> firstValidationDetail ?: serverMessage ?: "Request failed (HTTP $httpStatus)."
        }

        return ApiException(
            httpStatus = httpStatus,
            errorCode = code,
            message = friendlyMessage,
            fieldErrors = fieldErrors
        )
    }
}
