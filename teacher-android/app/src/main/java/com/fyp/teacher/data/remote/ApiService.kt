package com.fyp.teacher.data.remote

import com.google.gson.JsonObject
import com.google.gson.annotations.SerializedName
import okhttp3.MultipartBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path

data class LoginBody(val email: String, val password: String)
data class LoginResponse(val token: String)

data class RegisterBody(val email: String, val password: String, val name: String)
data class RegisterResponse(val token: String)

data class StudentRow(
    val id: Long,
    val name: String,
    @SerializedName("roll_no") val rollNo: String,
    @SerializedName("embeddingCount") val embeddingCount: Int? = null,
)

data class StudentListEnvelope(val items: List<StudentRow>)

data class CreateStudentResponse(
    val id: Long,
    @SerializedName("roll_no") val rollNo: String,
    val name: String,
    @SerializedName("acceptedImages") val acceptedImages: Int,
)

data class StudentImageDto(
    @SerializedName("storage_key") val storageKey: String? = null,
    val mime: String? = null,
)

data class StudentEmbeddingDto(
    val dim: Int? = null,
    val model: String? = null,
)

data class StudentDetailDto(
    val id: Long,
    val name: String,
    @SerializedName("roll_no") val rollNo: String,
    val images: List<StudentImageDto>? = null,
    val embeddings: List<StudentEmbeddingDto>? = null,
    @SerializedName("createdAt") val createdAt: String? = null,
)

data class UpdateStudentBody(
    val name: String,
    @SerializedName("roll_no") val rollNo: String,
)

data class UpdateStudentResponse(
    val id: Long,
    val name: String,
    @SerializedName("roll_no") val rollNo: String,
    @SerializedName("embeddingCount") val embeddingCount: Int? = null,
    @SerializedName("imageCount") val imageCount: Int? = null,
)

data class SessionRow(
    val id: Long,
    @SerializedName("session_date") val sessionDate: String?,
    val status: String,
    @SerializedName("detected_count") val detectedCount: Int? = null,
)

data class SessionListEnvelope(val items: List<SessionRow>)

data class SessionDetail(
    val id: Long,
    val status: String,
)

data class CreateSessionBody(
    @SerializedName("session_date") val sessionDate: String? = null,
)

data class AttendanceRecordDto(
    @SerializedName("roll_no") val rollNo: String,
    val name: String? = null,
    val confidence: Double? = null,
)

data class SessionFullDto(
    val id: Long,
    val status: String,
    @SerializedName("session_date") val sessionDate: String? = null,
    @SerializedName("detected_students") val detectedStudents: List<AttendanceRecordDto>? = null,
    @SerializedName("absent_students") val absentStudents: List<AttendanceRecordDto>? = null,
)

data class HealthResponse(
    val ok: Boolean = false,
    val db: String? = null,
)

interface ApiService {
    @GET("health")
    suspend fun health(): Response<HealthResponse>

    @POST("auth/login")
    suspend fun login(@Body body: LoginBody): Response<LoginResponse>

    @POST("auth/register")
    suspend fun register(@Body body: RegisterBody): Response<RegisterResponse>

    @GET("students")
    suspend fun listStudents(
        @Header("Authorization") auth: String,
    ): Response<StudentListEnvelope>

    @GET("students/{id}")
    suspend fun getStudent(
        @Header("Authorization") auth: String,
        @Path("id") studentId: Long,
    ): Response<StudentDetailDto>

    @PATCH("students/{id}")
    suspend fun updateStudent(
        @Header("Authorization") auth: String,
        @Path("id") studentId: Long,
        @Body body: UpdateStudentBody,
    ): Response<UpdateStudentResponse>

    @Multipart
    @POST("students")
    suspend fun createStudent(
        @Header("Authorization") auth: String,
        @Part("name") name: okhttp3.RequestBody,
        @Part("roll_no") rollNo: okhttp3.RequestBody,
        @Part images: List<MultipartBody.Part>,
    ): Response<CreateStudentResponse>

    @GET("sessions")
    suspend fun listSessions(@Header("Authorization") auth: String): Response<SessionListEnvelope>

    @GET("sessions/{id}")
    suspend fun getSession(
        @Header("Authorization") auth: String,
        @Path("id") sessionId: Long,
    ): Response<SessionFullDto>

    @POST("sessions")
    suspend fun createSession(
        @Header("Authorization") auth: String,
        @Body body: CreateSessionBody = CreateSessionBody(),
    ): Response<SessionFullDto>

    @POST("sessions/{id}/live/start")
    suspend fun startLive(
        @Header("Authorization") auth: String,
        @Path("id") sessionId: Long,
    ): Response<SessionDetail>

    @POST("sessions/{id}/live/stop")
    suspend fun stopLive(
        @Header("Authorization") auth: String,
        @Path("id") sessionId: Long,
    ): Response<SessionDetail>

    @Multipart
    @POST("sessions/{id}/capture")
    suspend fun captureSession(
        @Header("Authorization") auth: String,
        @Path("id") sessionId: Long,
        @Part image: MultipartBody.Part,
    ): Response<JsonObject>
}
