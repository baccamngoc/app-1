package com.example

import com.example.model.BookFormat
import com.example.network.ReadingStatsBody
import com.example.network.StoryItem
import com.example.network.StoryListResponse
import com.example.network.SyncUserBody
import com.example.network.TruyenApiClient
import com.example.network.TruyenApiService
import com.example.network.UserRankResponse
import com.example.network.ViewBody
import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.http.GET
import retrofit2.http.POST

class TruyenApiClientTest {

  private val gson = Gson()

  @Test
  fun gsonParsesStoryAndUserRankPayloads() {
    val storyJson =
      """
      {
        "success": true,
        "data": [
          {
            "id": 7,
            "title": "Tây Du Ký",
            "author": "Ngô Thừa Ân",
            "cover_url": "https://cdn.example.com/tdk.jpg",
            "file_url": "https://cdn.example.com/books/tay-du-ky.epub",
            "total_views": 120,
            "period_views": 35
          }
        ]
      }
      """.trimIndent()

    val storyResponse = gson.fromJson(storyJson, StoryListResponse::class.java)
    assertTrue(storyResponse.success)
    assertEquals(1, storyResponse.data.size)
    val item: StoryItem = storyResponse.data.first()
    assertEquals(7, item.id)
    assertEquals("Tây Du Ký", item.title)
    assertEquals("Ngô Thừa Ân", item.author)
    assertEquals("https://cdn.example.com/books/tay-du-ky.epub", item.file_url)
    assertEquals(120, item.total_views)
    assertEquals(35, item.period_views)
    assertEquals(BookFormat.EPUB, BookFormat.fromExtension(item.file_url.substringAfterLast('.')))

    val rankJson =
      """
      {
        "success": true,
        "data": [
          {
            "uid": "google_uid_1",
            "display_name": "Độc Giả A",
            "avatar_url": "https://lh3.googleusercontent.com/a/avatar",
            "points": 42,
            "read_minutes": 135,
            "books_read": 4
          },
          {
            "uid": "google_uid_2",
            "display_name": "Độc Giả B",
            "avatar_url": null,
            "points": 10
          }
        ]
      }
      """.trimIndent()
    val userRankResponse = gson.fromJson(rankJson, UserRankResponse::class.java)
    assertTrue(userRankResponse.success)
    assertEquals(2, userRankResponse.data.size)
    assertEquals(42, userRankResponse.data[0].points)
    assertEquals("google_uid_1", userRankResponse.data[0].uid)
    assertEquals(135, userRankResponse.data[0].read_minutes)
    assertEquals(4, userRankResponse.data[0].books_read)
    assertEquals(0, userRankResponse.data[1].read_minutes)
    assertEquals(0, userRankResponse.data[1].books_read)
  }

  @Test
  fun requestBodiesSerializeExpectedSnakeCaseFields() {
    val syncJson =
      gson.toJson(
        SyncUserBody(
          uid = "u1",
          email = "reader@example.com",
          display_name = "Reader",
          avatar_url = "https://example.com/a.png",
        )
      )
    assertTrue(syncJson.contains("\"display_name\":\"Reader\""))
    assertTrue(syncJson.contains("\"avatar_url\":\"https://example.com/a.png\""))

    val viewJson = gson.toJson(ViewBody(story_id = 99, uid = "u1"))
    assertTrue(viewJson.contains("\"story_id\":99"))
    assertTrue(viewJson.contains("\"uid\":\"u1\""))

    val statsJson =
      gson.toJson(
        ReadingStatsBody(
          uid = "u1",
          read_minutes_delta = 18,
          books_read_delta = 1,
          book_key = "hash_abc",
        )
      )
    assertTrue(statsJson.contains("\"uid\":\"u1\""))
    assertTrue(statsJson.contains("\"read_minutes_delta\":18"))
    assertTrue(statsJson.contains("\"books_read_delta\":1"))
    assertTrue(statsJson.contains("\"book_key\":\"hash_abc\""))
  }

  @Test
  fun serviceExposesExpectedEndpointsAndLazyClient() {
    assertNotNull(TruyenApiClient.service)

    val methods = TruyenApiService::class.java.declaredMethods.associateBy { it.name }
    assertEquals(
      "api/stories/new",
      methods.getValue("getNewStories").getAnnotation(GET::class.java)?.value,
    )
    assertEquals(
      "api/stories/rank",
      methods.getValue("getStoryRank").getAnnotation(GET::class.java)?.value,
    )
    assertEquals(
      "api/users/rank",
      methods.getValue("getUserRank").getAnnotation(GET::class.java)?.value,
    )
    assertEquals(
      "api/users/sync",
      methods.getValue("syncGoogleUser").getAnnotation(POST::class.java)?.value,
    )
    assertEquals(
      "api/stories/view",
      methods.getValue("recordStoryView").getAnnotation(POST::class.java)?.value,
    )
    assertEquals(
      "api/users/reading-stats",
      methods.getValue("recordReadingStats").getAnnotation(POST::class.java)?.value,
    )
  }
}
