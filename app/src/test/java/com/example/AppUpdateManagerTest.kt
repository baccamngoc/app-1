package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.update.AppUpdateManager
import com.example.update.ReleaseUpdateInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.security.MessageDigest

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppUpdateManagerTest {

  @Test
  fun normalizeRepoSlug_handlesUrlsAndPlainSlugs() {
    assertEquals("alice/mucgiay", AppUpdateManager.normalizeRepoSlug("alice/mucgiay"))
    assertEquals("alice/mucgiay", AppUpdateManager.normalizeRepoSlug("https://github.com/alice/mucgiay"))
    assertEquals("alice/mucgiay", AppUpdateManager.normalizeRepoSlug("https://github.com/alice/mucgiay.git/"))
    assertEquals("", AppUpdateManager.normalizeRepoSlug("invalid"))
  }

  @Test
  fun semverHelpers_parseAndCompareCorrectly() {
    assertEquals(10203, AppUpdateManager.parseSemverCode("v1.2.3"))
    assertTrue(AppUpdateManager.compareSemver("1.10.0", "1.2.0") > 0)
    assertEquals(0, AppUpdateManager.compareSemver("v1.0.0", "1.0.0"))
  }

  @Test
  fun findVerifiedCachedApk_reusesExactMatchAndRejectsMismatch() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val manager = AppUpdateManager(context)
    manager.clearCachedUpdates()

    val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
    val apkFile = File(updatesDir, "MucGiay-v99.apk")
    val bytes = "mock-apk-payload-v99".toByteArray()
    apkFile.writeBytes(bytes)
    val sha =
      MessageDigest.getInstance("SHA-256")
        .digest(bytes)
        .joinToString("") { "%02x".format(it) }

    val matchingInfo =
      ReleaseUpdateInfo(
        versionCode = 99,
        versionName = "2.0.0",
        apkUrl = "https://example.com/app.apk",
        apkFileName = "MucGiay-v2.0.0.apk",
        sha256 = sha,
        sizeBytes = bytes.size.toLong(),
        releaseNotes = "",
        releasePageUrl = "https://example.com/releases",
        publishedAt = "",
      )
    assertNotNull(manager.findVerifiedCachedApk(matchingInfo))

    val wrongHashInfo = matchingInfo.copy(sha256 = "0000")
    assertNull(manager.findVerifiedCachedApk(wrongHashInfo))

    manager.clearCachedUpdates()
  }

  @Test
  fun createShareApkIntent_wrapsSendIntentWithApkMimeAndReadPermission() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val manager = AppUpdateManager(context)
    val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
    val dummyApk = File(updatesDir, "MucGiay-share-test.apk").apply { writeBytes(byteArrayOf(1, 2, 3)) }

    val chooser = manager.createShareApkIntent(dummyApk)
    assertEquals(android.content.Intent.ACTION_CHOOSER, chooser.action)
    val inner =
      @Suppress("DEPRECATION")
      chooser.getParcelableExtra<android.content.Intent>(android.content.Intent.EXTRA_INTENT)
    assertNotNull(inner)
    assertEquals(android.content.Intent.ACTION_SEND, inner?.action)
    assertEquals("application/vnd.android.package-archive", inner?.type)
    assertTrue((inner?.flags ?: 0) and android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)

    manager.clearCachedUpdates()
  }
}
