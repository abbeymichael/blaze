package com.example.data.remote

import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.Multipart
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

interface MatchLockApiService {

    // 01. Public lookups & 3-tier Ghana localities
    @GET("api/v1/lookups")
    suspend fun getLookups(): Response<ResponseBody>

    @GET("api/v1/lookups/regions/{regionCode}/districts")
    suspend fun getDistrictsForRegion(
        @Path("regionCode") regionCode: String
    ): Response<ResponseBody>

    @GET("api/v1/lookups/districts/{districtCode}/cities")
    suspend fun searchCitiesInDistrict(
        @Path("districtCode") districtCode: String,
        @Query("q") query: String? = null
    ): Response<ResponseBody>

    @POST("api/v1/lookups/cities")
    suspend fun submitMissingCity(
        @Body request: CreateCityRequest
    ): Response<ResponseBody>

    // 02. Authentication & Firebase custom token
    @POST("api/v1/auth/register")
    suspend fun register(
        @Body request: RegisterRequest
    ): Response<ResponseBody>

    @POST("api/v1/auth/login")
    suspend fun login(
        @Body request: LoginRequest
    ): Response<ResponseBody>

    @POST("api/v1/auth/logout")
    suspend fun logout(): Response<ResponseBody>

    @POST("api/v1/auth/firebase-token")
    suspend fun refreshFirebaseToken(): Response<ResponseBody>

    @GET("api/v1/me")
    suspend fun getMe(): Response<ResponseBody>

    @GET("api/v1/auth/me")
    suspend fun getAuthMe(): Response<ResponseBody>

    // 03. Verification gates
    @POST("api/v1/verification/phone/request-otp")
    suspend fun requestPhoneOtp(
        @Body request: RequestOtpRequest
    ): Response<ResponseBody>

    @POST("api/v1/verification/phone/verify")
    suspend fun verifyPhoneAndAge(
        @Body request: VerifyPhoneRequest
    ): Response<ResponseBody>

    @Multipart
    @POST("api/v1/verification/selfie")
    suspend fun uploadSelfie(
        @Part image: MultipartBody.Part
    ): Response<ResponseBody>

    @GET("api/v1/verification/status")
    suspend fun getVerificationStatus(): Response<ResponseBody>

    // 04. Profile wizard, hidden photo & lock
    @PATCH("api/v1/me/wizard-draft")
    suspend fun saveWizardDraft(
        @Body request: WizardDraftRequest
    ): Response<ResponseBody>

    @Multipart
    @POST("api/v1/me/hidden-photo")
    suspend fun uploadHiddenPhoto(
        @Part photo: MultipartBody.Part
    ): Response<ResponseBody>

    @POST("api/v1/me/lock-profile")
    suspend fun lockProfile(): Response<ResponseBody>

    @POST("api/v1/me/lifetime-reset")
    suspend fun lifetimeReset(): Response<ResponseBody>

    // 05. Curated batch & decisions
    @GET("api/v1/batch")
    suspend fun getBatch(): Response<ResponseBody>

    @POST("api/v1/batch/{batchProfileId}/decision")
    suspend fun decideOnBatchProfile(
        @Path("batchProfileId") batchProfileId: String,
        @Body request: BatchDecisionRequest
    ): Response<ResponseBody>

    // 06. Guided Introduction Rooms & Firebase relay acknowledgement
    @GET("api/v1/rooms")
    suspend fun getRooms(): Response<ResponseBody>

    @GET("api/v1/rooms/{roomId}")
    suspend fun getRoom(
        @Path("roomId") roomId: String
    ): Response<ResponseBody>

    @POST("api/v1/rooms/{roomId}/reveal-seen")
    suspend fun markRevealSeen(
        @Path("roomId") roomId: String
    ): Response<ResponseBody>

    @POST("api/v1/rooms/{roomId}/relay/ack")
    suspend fun ackRelayEvents(
        @Path("roomId") roomId: String,
        @Body request: AckRelayRequest
    ): Response<ResponseBody>

    @POST("api/v1/rooms/{roomId}/notes")
    suspend fun sendShortNote(
        @Path("roomId") roomId: String,
        @Body request: SendShortNoteRequest
    ): Response<ResponseBody>

    @POST("api/v1/rooms/{roomId}/questions")
    suspend fun sendQuestionCard(
        @Path("roomId") roomId: String,
        @Body request: SendQuestionRequest
    ): Response<ResponseBody>

    @POST("api/v1/rooms/{roomId}/photo-requests")
    suspend fun sendPhotoRequest(
        @Path("roomId") roomId: String
    ): Response<ResponseBody>

    @POST("api/v1/rooms/{roomId}/photo-requests/{cardId}/respond")
    suspend fun respondToPhotoRequest(
        @Path("roomId") roomId: String,
        @Path("cardId") cardId: String,
        @Body request: RespondPhotoRequestBody
    ): Response<ResponseBody>

    @Multipart
    @POST("api/v1/rooms/{roomId}/one-time-photos")
    suspend fun uploadOneTimePhoto(
        @Path("roomId") roomId: String,
        @Part photo: MultipartBody.Part,
        @Part("captured_live") capturedLive: RequestBody
    ): Response<ResponseBody>

    @Headers("Accept: image/jpeg, application/json")
    @POST("api/v1/rooms/{roomId}/one-time-photos/{photoId}/open")
    suspend fun openOneTimePhoto(
        @Path("roomId") roomId: String,
        @Path("photoId") photoId: String
    ): Response<ResponseBody>

    @POST("api/v1/rooms/{roomId}/time-extension")
    suspend fun requestTimeExtension(
        @Path("roomId") roomId: String
    ): Response<ResponseBody>

    @POST("api/v1/rooms/{roomId}/time-extension/{cardId}/respond")
    suspend fun respondToTimeExtension(
        @Path("roomId") roomId: String,
        @Path("cardId") cardId: String,
        @Body request: RespondExtensionRequest
    ): Response<ResponseBody>

    @PUT("api/v1/rooms/{roomId}/stand")
    suspend fun updatePrivateStand(
        @Path("roomId") roomId: String,
        @Body request: UpdateStandRequest
    ): Response<ResponseBody>

    @POST("api/v1/rooms/{roomId}/handover")
    suspend fun submitHandover(
        @Path("roomId") roomId: String,
        @Body request: HandoverRequest
    ): Response<ResponseBody>

    // 07. Devices, cooling-off, safety reports & permanent account deletion
    @PUT("api/v1/me/device")
    suspend fun registerDevice(
        @Body request: RegisterDeviceRequest
    ): Response<ResponseBody>

    @POST("api/v1/me/cooling-off/restore")
    suspend fun restoreCoolingOff(): Response<ResponseBody>

    @POST("api/v1/reports")
    suspend fun submitReport(
        @Body request: CreateReportRequest
    ): Response<ResponseBody>

    @GET("api/v1/reports/mine")
    suspend fun getMyReports(): Response<ResponseBody>

    @DELETE("api/v1/me")
    suspend fun deleteAccount(): Response<ResponseBody>
}
