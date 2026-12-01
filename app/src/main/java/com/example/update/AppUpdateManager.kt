package com.example.update

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.drive.GoogleDriveClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest

data class ReleaseUpdateInfo(
  val versionCode: Int,
  val versionName: String,
  val apkUrl: String,
  val apkFileName: String,
  val sha256: String,
  val sizeBytes: Long,
  val releaseNotes: String,
  val releasePageUrl: String,
  val publishedAt: String,
)

sealed interface AppUpdateCheckResult {
  data class UpdateAvailable(
    val info: ReleaseUpdateInfo,
    val alreadyDownloaded: Boolean,
  ) : AppUpdateCheckResult

  data class UpToDate(
    val currentVersionName: String,
    val currentVersionCode: Int,
  ) : AppUpdateCheckResult
}

class AppUpdateManager(
  private val appContext: Context,
) {
  private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  private val updatesDir: File = File(appContext.cacheDir, "updates").apply { mkdirs() }

  val currentVersionName: String
    get() = BuildConfig.VERSION_NAME

  val currentVersionCode: Int
    get() = BuildConfig.VERSION_CODE

  fun getConfiguredRepo(): String {
    val saved = prefs.getString(KEY_REPO_SLUG, "").orEmpty().trim()
    if (saved.isNotBlank()) return saved
    return BuildConfig.GITHUB_UPDATE_REPO.trim()
  }

  fun setConfiguredRepo(rawInput: String): String {
    val normalized = normalizeRepoSlug(rawInput)
    prefs.edit().putString(KEY_REPO_SLUG, normalized).apply()
    return normalized
  }

  fun getReleasesPageUrl(repoSlug: String = getConfiguredRepo()): String? {
    val clean = normalizeRepoSlug(repoSlug)
    if (clean.isBlank()) return null
    return "https://github.com/$clean/releases"
  }

  fun shouldAutoCheck(): Boolean {
    if (getConfiguredRepo().isBlank()) return false
    val lastCheck = prefs.getLong(KEY_LAST_CHECK_MS, 0L)
    return (System.currentTimeMillis() - lastCheck) >= AUTO_CHECK_INTERVAL_MS
  }

  fun markCheckedNow() {
    prefs.edit().putLong(KEY_LAST_CHECK_MS, System.currentTimeMillis()).apply()
  }

  suspend fun checkForUpdate(repoSlugInput: String = getConfiguredRepo()): AppUpdateCheckResult =
    withContext(Dispatchers.IO) {
      val repoSlug = normalizeRepoSlug(repoSlugInput)
      require(repoSlug.contains('/')) {
        "Vui lòng nhập tên repo GitHub hợp lệ theo dạng owner/repo."
      }

      val apiUrl = "https://api.github.com/repos/$repoSlug/releases/latest"
      val request =
        Request.Builder()
          .url(apiUrl)
          .header("Accept", "application/vnd.github+json")
          .header("User-Agent", "MucGiay-Android/${BuildConfig.VERSION_NAME}")
          .get()
          .build()

      val releaseJson =
        GoogleDriveClient.sharedHttpClient.newCall(request).execute().use { response ->
          val body = response.body?.string().orEmpty()
          when {
            response.code == 404 ->
              error("Chưa tìm thấy bản phát hành (Release) nào tại github.com/$repoSlug.")
            response.code == 403 ->
              error("GitHub API tạm giới hạn lượt truy vấn. Vui lòng thử lại sau ít phút.")
            !response.isSuccessful ->
              error("Không thể kiểm tra cập nhật từ GitHub (HTTP ${response.code}).")
            else -> JSONObject(body)
          }
        }

      markCheckedNow()

      val tagName = releaseJson.optString("tag_name")
      val releasePageUrl =
        releaseJson.optString("html_url").ifBlank { "https://github.com/$repoSlug/releases" }
      val releaseBody = releaseJson.optString("body").trim()
      val publishedAt = releaseJson.optString("published_at")
      val assets = releaseJson.optJSONArray("assets") ?: JSONArray()

      var versionJsonUrl: String? = null
      var fallbackApkUrl: String? = null
      var fallbackApkName = ""
      var fallbackApkSize = 0L

      for (i in 0 until assets.length()) {
        val asset = assets.optJSONObject(i) ?: continue
        val name = asset.optString("name")
        val dlUrl = asset.optString("browser_download_url")
        if (name.equals("version.json", ignoreCase = true) && dlUrl.isNotBlank()) {
          versionJsonUrl = dlUrl
        } else if (name.endsWith(".apk", ignoreCase = true) && dlUrl.isNotBlank() && fallbackApkUrl == null) {
          fallbackApkUrl = dlUrl
          fallbackApkName = name
          fallbackApkSize = asset.optLong("size", 0L)
        }
      }

      val remoteInfo =
        if (!versionJsonUrl.isNullOrBlank()) {
          fetchVersionJson(
            url = versionJsonUrl,
            fallbackApkUrl = fallbackApkUrl.orEmpty(),
            fallbackApkName = fallbackApkName,
            fallbackSize = fallbackApkSize,
            fallbackNotes = releaseBody,
            releasePageUrl = releasePageUrl,
            publishedAt = publishedAt,
          )
        } else {
          val url = fallbackApkUrl
            ?: error("Bản phát hành $tagName trên GitHub chưa đính kèm tệp .apk.")
          val cleanVer = tagName.trimStart('v', 'V').ifBlank { "1.0.0" }
          val derivedCode = parseSemverCode(cleanVer)
          ReleaseUpdateInfo(
            versionCode = derivedCode,
            versionName = cleanVer,
            apkUrl = url,
            apkFileName = fallbackApkName.ifBlank { "MucGiay-v$cleanVer.apk" },
            sha256 = "",
            sizeBytes = fallbackApkSize,
            releaseNotes = releaseBody,
            releasePageUrl = releasePageUrl,
            publishedAt = publishedAt,
          )
        }

      if (isNewerRelease(remoteInfo)) {
        val alreadyReady = findVerifiedCachedApk(remoteInfo) != null
        AppUpdateCheckResult.UpdateAvailable(
          info = remoteInfo,
          alreadyDownloaded = alreadyReady,
        )
      } else {
        cleanStaleApks(keepFileName = null)
        AppUpdateCheckResult.UpToDate(
          currentVersionName = currentVersionName,
          currentVersionCode = currentVersionCode,
        )
      }
    }

  private fun fetchVersionJson(
    url: String,
    fallbackApkUrl: String,
    fallbackApkName: String,
    fallbackSize: Long,
    fallbackNotes: String,
    releasePageUrl: String,
    publishedAt: String,
  ): ReleaseUpdateInfo {
    val request =
      Request.Builder()
        .url(url)
        .header("User-Agent", "MucGiay-Android/${BuildConfig.VERSION_NAME}")
        .get()
        .build()

    return GoogleDriveClient.sharedHttpClient.newCall(request).execute().use { response ->
      if (!response.isSuccessful) {
        error("Không đọc được version.json từ bản phát hành (HTTP ${response.code}).")
      }
      val json = JSONObject(response.body?.string().orEmpty())
      val versionName = json.optString("versionName").ifBlank { "1.0.0" }
      val versionCode = json.optInt("versionCode", parseSemverCode(versionName))
      ReleaseUpdateInfo(
        versionCode = versionCode,
        versionName = versionName,
        apkUrl = json.optString("apkUrl").ifBlank { fallbackApkUrl },
        apkFileName = json.optString("apkFileName").ifBlank {
          fallbackApkName.ifBlank { "MucGiay-v$versionName.apk" }
        },
        sha256 = json.optString("sha256").trim().lowercase(),
        sizeBytes = json.optLong("sizeBytes", fallbackSize),
        releaseNotes = json.optString("releaseNotes").ifBlank { fallbackNotes },
        releasePageUrl = releasePageUrl,
        publishedAt = json.optString("publishedAt").ifBlank { publishedAt },
      )
    }
  }

  /**
   * Downloads the update APK only when it is missing or differs from the expected target version.
   * Existing verified APK files are reused directly without re-downloading.
   */
  suspend fun downloadOrReuseApk(
    info: ReleaseUpdateInfo,
    onProgress: (bytesRead: Long, totalBytes: Long) -> Unit,
  ): File =
    withContext(Dispatchers.IO) {
      findVerifiedCachedApk(info)?.let { cached ->
        cleanStaleApks(keepFileName = cached.name)
        return@withContext cached
      }

      require(info.apkUrl.isNotBlank()) { "Không có đường dẫn tải tệp APK." }
      updatesDir.mkdirs()
      val targetName = targetApkFileName(info)
      val targetFile = File(updatesDir, targetName)
      val partFile = File(updatesDir, "$targetName.part")
      if (partFile.exists()) partFile.delete()

      val request =
        Request.Builder()
          .url(info.apkUrl)
          .header("User-Agent", "MucGiay-Android/${BuildConfig.VERSION_NAME}")
          .get()
          .build()

      GoogleDriveClient.sharedHttpClient.newCall(request).execute().use { response ->
        if (!response.isSuccessful) {
          error("Tải bản cập nhật thất bại (HTTP ${response.code}).")
        }
        val body = response.body ?: error("Tệp APK tải về bị trống.")
        val total = body.contentLength().takeIf { it > 0L } ?: info.sizeBytes

        body.byteStream().use { input ->
          FileOutputStream(partFile).use { output ->
            val buffer = ByteArray(IO_BUFFER_SIZE)
            var bytesRead = 0L
            var lastEmitBytes = 0L
            onProgress(0L, total)
            while (true) {
              val read = input.read(buffer)
              if (read < 0) break
              output.write(buffer, 0, read)
              bytesRead += read
              if (bytesRead - lastEmitBytes >= PROGRESS_STEP_BYTES) {
                lastEmitBytes = bytesRead
                onProgress(bytesRead, total)
              }
            }
            output.flush()
            onProgress(bytesRead, if (total > 0L) total else bytesRead)
          }
        }
      }

      if (!partFile.exists() || partFile.length() == 0L) {
        partFile.delete()
        error("Tệp APK tải về không hợp lệ.")
      }
      if (info.sha256.isNotBlank()) {
        val actualHash = sha256OfFile(partFile)
        if (!actualHash.equals(info.sha256, ignoreCase = true)) {
          partFile.delete()
          error("Tệp APK không khớp mã kiểm tra SHA-256. Vui lòng thử tải lại.")
        }
      }

      if (targetFile.exists()) targetFile.delete()
      if (!partFile.renameTo(targetFile)) {
        partFile.copyTo(targetFile, overwrite = true)
        partFile.delete()
      }
      cleanStaleApks(keepFileName = targetFile.name)
      targetFile
    }

  fun findVerifiedCachedApk(info: ReleaseUpdateInfo): File? {
    val candidate = File(updatesDir, targetApkFileName(info))
    if (!candidate.exists() || candidate.length() <= 0L) return null
    if (info.sizeBytes > 0L && candidate.length() != info.sizeBytes) return null
    if (info.sha256.isNotBlank() && !sha256OfFile(candidate).equals(info.sha256, ignoreCase = true)) {
      return null
    }
    return candidate
  }

  fun canInstallPackages(): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      appContext.packageManager.canRequestPackageInstalls()
    } else {
      true
    }

  fun createUnknownSourcesSettingsIntent(): Intent =
    Intent(
      Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
      Uri.parse("package:${appContext.packageName}"),
    )

  fun createInstallApkIntent(apkFile: File): Intent {
    val contentUri =
      FileProvider.getUriForFile(
        appContext,
        "${appContext.packageName}.fileprovider",
        apkFile,
      )
    return Intent(Intent.ACTION_VIEW).apply {
      setDataAndType(contentUri, APK_MIME_TYPE)
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
  }

  /**
   * Copies the currently installed APK to cacheDir/updates/ only if missing or size differs,
   * allowing direct sharing of the live .apk installer to another Android phone.
   */
  suspend fun prepareSelfApkForShare(): File =
    withContext(Dispatchers.IO) {
      val appInfo = appContext.applicationInfo
      val sourcePath = appInfo.publicSourceDir?.takeIf { it.isNotBlank() } ?: appInfo.sourceDir
      val sourceFile = File(sourcePath)
      require(sourceFile.exists() && sourceFile.length() > 0L) {
        "Không tìm thấy tệp APK đang cài trên thiết bị."
      }

      updatesDir.mkdirs()
      val targetName = "MucGiay-v${currentVersionName}-${currentVersionCode}-share.apk"
      val targetFile = File(updatesDir, targetName)
      if (targetFile.exists() && targetFile.length() == sourceFile.length()) {
        return@withContext targetFile
      }

      updatesDir.listFiles()?.forEach { file ->
        if (file.name.endsWith("-share.apk") && file.name != targetName) {
          file.delete()
        }
      }

      val tempFile = File(updatesDir, "$targetName.part")
      if (tempFile.exists()) tempFile.delete()
      FileInputStream(sourceFile).use { input ->
        FileOutputStream(tempFile).use { output ->
          val buffer = ByteArray(IO_BUFFER_SIZE)
          while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            output.write(buffer, 0, read)
          }
          output.flush()
        }
      }
      if (targetFile.exists()) targetFile.delete()
      if (!tempFile.renameTo(targetFile)) {
        tempFile.copyTo(targetFile, overwrite = true)
        tempFile.delete()
      }
      targetFile
    }

  fun createShareApkIntent(apkFile: File): Intent {
    val contentUri =
      FileProvider.getUriForFile(
        appContext,
        "${appContext.packageName}.fileprovider",
        apkFile,
      )
    val sendIntent =
      Intent(Intent.ACTION_SEND).apply {
        type = APK_MIME_TYPE
        putExtra(Intent.EXTRA_STREAM, contentUri)
        putExtra(Intent.EXTRA_SUBJECT, "Mực Giấy v$currentVersionName.apk")
        putExtra(
          Intent.EXTRA_TEXT,
          "Tệp cài đặt ứng dụng đọc truyện Mực Giấy v$currentVersionName cho Android.",
        )
        clipData = ClipData.newRawUri("MucGiay.apk", contentUri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
    return Intent.createChooser(sendIntent, "Gửi tệp APK Mực Giấy").apply {
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
  }

  fun clearCachedUpdates() {
    updatesDir.listFiles()?.forEach { it.delete() }
  }

  private fun cleanStaleApks(keepFileName: String?) {
    updatesDir.listFiles()?.forEach { file ->
      if (file.name != keepFileName) {
        file.delete()
      }
    }
  }

  private fun targetApkFileName(info: ReleaseUpdateInfo): String =
    "MucGiay-v${info.versionCode}.apk"

  private fun isNewerRelease(remote: ReleaseUpdateInfo): Boolean {
    if (remote.versionCode > currentVersionCode) return true
    if (remote.versionCode < currentVersionCode) return false
    return compareSemver(remote.versionName, currentVersionName) > 0
  }

  companion object {
    private const val PREFS_NAME = "mucgiay_update_prefs"
    private const val KEY_REPO_SLUG = "github_repo_slug"
    private const val KEY_LAST_CHECK_MS = "last_update_check_ms"
    private const val AUTO_CHECK_INTERVAL_MS = 24L * 60L * 60L * 1000L
    private const val IO_BUFFER_SIZE = 131_072
    private const val PROGRESS_STEP_BYTES = 98_304L
    private const val APK_MIME_TYPE = "application/vnd.android.package-archive"

    fun normalizeRepoSlug(raw: String): String {
      val trimmed = raw.trim().removeSuffix("/")
      if (trimmed.isBlank()) return ""
      val withoutHost =
        trimmed
          .removePrefix("https://github.com/")
          .removePrefix("http://github.com/")
          .removePrefix("github.com/")
          .removeSuffix(".git")
      val parts = withoutHost.split('/').filter { it.isNotBlank() }
      return if (parts.size >= 2) "${parts[0]}/${parts[1]}" else ""
    }

    internal fun parseSemverCode(versionName: String): Int {
      val nums =
        versionName
          .trimStart('v', 'V')
          .substringBefore('-')
          .split('.')
          .mapNotNull { it.toIntOrNull() }
      val major = nums.getOrElse(0) { 1 }.coerceIn(0, 99)
      val minor = nums.getOrElse(1) { 0 }.coerceIn(0, 99)
      val patch = nums.getOrElse(2) { 0 }.coerceIn(0, 99)
      return major * 10000 + minor * 100 + patch
    }

    internal fun compareSemver(left: String, right: String): Int {
      val a = left.trimStart('v', 'V').substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
      val b = right.trimStart('v', 'V').substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
      val maxLen = maxOf(a.size, b.size)
      for (i in 0 until maxLen) {
        val av = a.getOrElse(i) { 0 }
        val bv = b.getOrElse(i) { 0 }
        if (av != bv) return av.compareTo(bv)
      }
      return 0
    }

    private fun sha256OfFile(file: File): String {
      val digest = MessageDigest.getInstance("SHA-256")
      val buf = ByteArray(65_536)
      FileInputStream(file).use { input ->
        while (true) {
          val read = input.read(buf)
          if (read < 0) break
          digest.update(buf, 0, read)
        }
      }
      return digest.digest().joinToString("") { "%02x".format(it) }
    }
  }
}
