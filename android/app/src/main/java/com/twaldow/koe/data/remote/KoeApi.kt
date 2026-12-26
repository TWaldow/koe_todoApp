package com.twaldow.koe.data.remote

import com.twaldow.koe.data.remote.dto.CompletionDayDto
import com.twaldow.koe.data.remote.dto.CorrectRequest
import com.twaldow.koe.data.remote.dto.CorrectResponse
import com.twaldow.koe.data.remote.dto.FolderCreateRequest
import com.twaldow.koe.data.remote.dto.FolderDto
import com.twaldow.koe.data.remote.dto.FolderOrderRequest
import com.twaldow.koe.data.remote.dto.FolderUpdateRequest
import com.twaldow.koe.data.remote.dto.HealthDto
import com.twaldow.koe.data.remote.dto.PlanRequest
import com.twaldow.koe.data.remote.dto.ProfileDto
import com.twaldow.koe.data.remote.dto.ProfileUpdateRequest
import com.twaldow.koe.data.remote.dto.SettingsDto
import com.twaldow.koe.data.remote.dto.SettingsUpdateRequest
import com.twaldow.koe.data.remote.dto.TodoCreateRequest
import com.twaldow.koe.data.remote.dto.TodoDto
import com.twaldow.koe.data.remote.dto.TodoUpdateRequest
import com.twaldow.koe.data.remote.dto.VoiceRequest
import com.twaldow.koe.data.remote.dto.VoiceResponse
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface KoeApi {

    @GET("folders")
    suspend fun getFolders(): List<FolderDto>

    @POST("folders")
    suspend fun createFolder(@Body body: FolderCreateRequest): FolderDto

    @PUT("folders/order")
    suspend fun reorderFolders(@Body body: FolderOrderRequest): List<FolderDto>

    @PATCH("folders/{id}")
    suspend fun updateFolder(@Path("id") id: Int, @Body body: FolderUpdateRequest): FolderDto

    @DELETE("folders/{id}")
    suspend fun deleteFolder(@Path("id") id: Int, @Query("todos") todos: String = "move")

    @GET("todos")
    suspend fun getTodosForFolder(@Query("folder_id") folderId: Int): List<TodoDto>

    @GET("todos")
    suspend fun getRoutineTodos(@Query("view") view: String = "routine"): List<TodoDto>

    @GET("todos/urgent")
    suspend fun getUrgentTodos(
        @Query("folder_id") folderId: Int? = null,
        @Query("within_days") withinDays: Int? = null,
    ): List<TodoDto>

    @GET("todos/planned")
    suspend fun getPlannedTodos(@Query("day") day: String): List<TodoDto>

    @GET("stats/completions")
    suspend fun getCompletionCounts(@Query("days") days: Int): List<CompletionDayDto>

    @GET("todos/suggestions")
    suspend fun getSuggestions(): List<TodoDto>

    @GET("todos/open")
    suspend fun getOpenTodos(): List<TodoDto>

    @POST("todos/{id}/plan")
    suspend fun planTodo(@Path("id") id: Int, @Body body: PlanRequest): TodoDto

    @POST("todos")
    suspend fun createTodo(@Body body: TodoCreateRequest): TodoDto

    @PATCH("todos/{id}")
    suspend fun updateTodo(@Path("id") id: Int, @Body body: TodoUpdateRequest): TodoDto

    @DELETE("todos/{id}")
    suspend fun deleteTodo(@Path("id") id: Int)

    @POST("todos/{id}/complete")
    suspend fun completeTodo(@Path("id") id: Int): TodoDto

    @POST("todos/{id}/uncomplete")
    suspend fun uncompleteTodo(@Path("id") id: Int): TodoDto

    @POST("voice-todos")
    suspend fun createVoiceTodos(@Body body: VoiceRequest): VoiceResponse

    @POST("voice-todos/correct")
    suspend fun correctVoiceText(@Body body: CorrectRequest): CorrectResponse

    @GET("settings")
    suspend fun getSettings(): SettingsDto

    @PATCH("settings")
    suspend fun updateSettings(@Body body: SettingsUpdateRequest): SettingsDto

    /** Mit explizitem [auth]: prüft einen noch nicht gespeicherten Profil-Code beim Einstieg. */
    @GET("profiles/me")
    suspend fun getMe(@Header("Authorization") auth: String): ProfileDto

    /** Eigenes Profil mit dem gespeicherten Profil-Code (Standard-Header). */
    @GET("profiles/me")
    suspend fun getProfile(): ProfileDto

    @PATCH("profiles/me")
    suspend fun updateProfile(@Body body: ProfileUpdateRequest): ProfileDto

    @GET("health")
    suspend fun getHealth(): HealthDto
}
