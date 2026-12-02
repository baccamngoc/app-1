package com.example.network

import androidx.annotation.Keep
import com.example.drive.GoogleDriveClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query

@Keep
data class StoryItem(
  val id: Int,
  val title: String,
  val author: String?,
  val cover_url: String?,
  val file_url: String,
  val total_views: Int = 0,
  val period_views: Int = 0,
)

@Keep
data class UserRankItem(
  val uid: String,
  val display_name: String?,
  val avatar_url: String?,
  val points: Int,
  val read_minutes: Int = 0,
  val books_read: Int = 0,
)

@Keep
data class StoryListResponse(
  val success: Boolean,
  val data: List<StoryItem>,
)

@Keep
data class UserRankResponse(
  val success: Boolean,
  val data: List<UserRankItem>,
)

@Keep
data class SyncUserBody(
  val uid: String,
  val email: String,
  val display_name: String?,
  val avatar_url: String?,
)

@Keep
data class ViewBody(
  val story_id: Int,
  val uid: String?,
)

@Keep
data class ReadingStatsBody(
  val uid: String,
  val read_minutes_delta: Int = 0,
  val books_read_delta: Int = 0,
  val book_key: String? = null,
)

interface TruyenApiService {
  @GET("api/stories/new")
  suspend fun getNewStories(@Query("limit") limit: Int = 20): StoryListResponse

  @GET("api/stories/rank")
  suspend fun getStoryRank(@Query("type") type: String = "week"): StoryListResponse // day | week | month | all

  @GET("api/users/rank")
  suspend fun getUserRank(): UserRankResponse

  @POST("api/users/sync")
  suspend fun syncGoogleUser(@Body body: SyncUserBody)

  @POST("api/stories/view")
  suspend fun recordStoryView(@Body body: ViewBody)

  @POST("api/users/reading-stats")
  suspend fun recordReadingStats(@Body body: ReadingStatsBody)
}

object TruyenApiClient {
  private const val BASE_URL = "https://truyen-api.baccamngoc2002.workers.dev/"

  val service: TruyenApiService by lazy {
    Retrofit.Builder()
      .baseUrl(BASE_URL)
      .client(GoogleDriveClient.sharedHttpClient)
      .addConverterFactory(GsonConverterFactory.create())
      .build()
      .create(TruyenApiService::class.java)
  }
}
