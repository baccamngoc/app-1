package com.example.drive

import com.example.model.BookFormat
import com.example.reader.engine.UnifiedArchiveSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.URLDecoder
import java.util.concurrent.TimeUnit

data class DownloadedDrivePayload(
  val stagedFile: File,
  val displayName: String,
)

data class OnlineLinkDescriptor(
  val title: String,
  val fileName: String,
  val format: BookFormat,
  val driveFileId: String,
  val sourceUrl: String,
  val googleDoc: Boolean,
  val sizeBytes: Long,
)

class GoogleDriveUnauthorizedException(message: String) : Exception(message)

class GoogleDriveClient {
  suspend fun listFiles(
    accessToken: String,
    folderId: String = "root",
    searchQuery: String = "",
    browseScope: DriveBrowseScope = DriveBrowseScope.MY_DRIVE,
  ): List<DriveFileItem> =
    withContext(Dispatchers.IO) {
      val query =
        when {
          searchQuery.isNotBlank() -> {
            val escaped = searchQuery.trim().replace("\\", "\\\\").replace("'", "\\'")
            "name contains '$escaped' and trashed = false"
          }
          browseScope == DriveBrowseScope.SHARED_WITH_ME && folderId == "root" -> {
            "sharedWithMe = true and trashed = false"
          }
          else -> {
            val safeFolder = folderId.replace("'", "")
            "'$safeFolder' in parents and trashed = false"
          }
        }

      val url =
        "https://www.googleapis.com/drive/v3/files"
          .toHttpUrlOrNull()!!
          .newBuilder()
          .addQueryParameter("q", query)
          .addQueryParameter(
            "fields",
            "files(id,name,mimeType,size,modifiedTime,shortcutDetails(targetId,targetMimeType))",
          )
          .addQueryParameter("orderBy", "folder,name")
          .addQueryParameter("pageSize", "200")
          .addQueryParameter("supportsAllDrives", "true")
          .addQueryParameter("includeItemsFromAllDrives", "true")
          .build()

      val request =
        Request.Builder()
          .url(url)
          .header("Authorization", "Bearer $accessToken")
          .get()
          .build()

      sharedHttpClient.newCall(request).execute().use { response ->
        val bodyStr = response.body?.string().orEmpty()
        if (response.code == 401) {
          throw GoogleDriveUnauthorizedException("Phiên Google Drive đã hết hạn. Vui lòng kết nối lại.")
        }
        if (!response.isSuccessful) {
          val apiMsg = runCatching {
            JSONObject(bodyStr).optJSONObject("error")?.optString("message")
          }.getOrNull()
          error(
            when (response.code) {
              403 -> apiMsg?.takeIf { it.isNotBlank() }
                ?: "Google Drive API chưa được bật hoặc tài khoản chưa được cấp quyền truy cập Drive."
              else -> apiMsg?.takeIf { it.isNotBlank() }
                ?: "Lỗi tải danh sách Google Drive (HTTP ${response.code})."
            }
          )
        }

        val filesJson = JSONObject(bodyStr).optJSONArray("files") ?: return@withContext emptyList()
        val items = mutableListOf<DriveFileItem>()
        for (i in 0 until filesJson.length()) {
          val obj = filesJson.optJSONObject(i) ?: continue
          val id = obj.optString("id")
          val name = obj.optString("name")
          val rawMime = obj.optString("mimeType")
          val size = obj.optString("size").toLongOrNull() ?: 0L
          if (id.isBlank() || name.isBlank()) continue

          val shortcut = obj.optJSONObject("shortcutDetails")
          val effectiveId =
            if (rawMime == SHORTCUT_MIME) shortcut?.optString("targetId")?.takeIf { it.isNotBlank() } ?: id
            else id
          val effectiveMime =
            if (rawMime == SHORTCUT_MIME) shortcut?.optString("targetMimeType")?.takeIf { it.isNotBlank() } ?: rawMime
            else rawMime

          val isFolder = effectiveMime == FOLDER_MIME
          val isGoogleDoc = effectiveMime == GDOC_MIME
          val ext = name.substringAfterLast('.', "").lowercase()
          val detectedFormat =
            when {
              isFolder -> null
              isGoogleDoc -> BookFormat.DOCX
              else -> BookFormat.fromExtension(ext) ?: formatFromMimeType(effectiveMime)
            }

          if (isFolder || detectedFormat != null) {
            items.add(
              DriveFileItem(
                id = id,
                name = name,
                mimeType = effectiveMime,
                sizeBytes = size,
                isFolder = isFolder,
                format = detectedFormat,
                targetId = if (effectiveId != id) effectiveId else null,
              )
            )
          }
        }
        items.sortedWith { a, b ->
          if (a.isFolder != b.isFolder) {
            if (a.isFolder) -1 else 1
          } else {
            UnifiedArchiveSource.naturalCompare(a.name, b.name)
          }
        }
      }
    }

  suspend fun inspectOnlineLink(
    rawUrl: String,
    accessToken: String?,
  ): OnlineLinkDescriptor =
    withContext(Dispatchers.IO) {
      val cleanUrl = rawUrl.trim()
      require(cleanUrl.startsWith("http://", ignoreCase = true) || cleanUrl.startsWith("https://", ignoreCase = true)) {
        "Vui lòng nhập đường dẫn hợp lệ bắt đầu bằng https://"
      }

      val parsedDrive = extractDriveResource(cleanUrl)
      if (parsedDrive != null) {
        val (fileId, isGoogleDocHint) = parsedDrive
        if (!accessToken.isNullOrBlank()) {
          val meta = fetchDriveMetadata(accessToken, fileId)
          if (meta != null) {
            val isGdoc = isGoogleDocHint || meta.mimeType == GDOC_MIME
            val resolvedName =
              if (isGdoc && !meta.name.endsWith(".docx", ignoreCase = true)) "${meta.name}.docx"
              else meta.name
            val ext = resolvedName.substringAfterLast('.', "").lowercase()
            val fmt =
              if (isGdoc) BookFormat.DOCX
              else BookFormat.fromExtension(ext) ?: formatFromMimeType(meta.mimeType) ?: BookFormat.EPUB
            return@withContext OnlineLinkDescriptor(
              title = resolvedName.substringBeforeLast('.').replace('_', ' ').ifBlank { resolvedName },
              fileName = resolvedName,
              format = fmt,
              driveFileId = fileId,
              sourceUrl = cleanUrl,
              googleDoc = isGdoc,
              sizeBytes = meta.sizeBytes,
            )
          }
        }

        val fallbackName = if (isGoogleDocHint) "tai_lieu_drive_${fileId.take(6)}.docx" else "truyen_drive_${fileId.take(8)}"
        val probeUrl =
          if (isGoogleDocHint) "https://docs.google.com/document/d/$fileId/export?format=docx"
          else "https://drive.usercontent.google.com/download?id=$fileId&export=download&confirm=t"
        val probed = probeUrlHeaders(probeUrl, fallbackName)
        val ext = probed.first.substringAfterLast('.', "").lowercase()
        val fmt =
          if (isGoogleDocHint) BookFormat.DOCX
          else BookFormat.fromExtension(ext) ?: BookFormat.EPUB
        return@withContext OnlineLinkDescriptor(
          title = probed.first.substringBeforeLast('.').replace('_', ' ').ifBlank { "Truyện Google Drive" },
          fileName = probed.first,
          format = fmt,
          driveFileId = fileId,
          sourceUrl = cleanUrl,
          googleDoc = isGoogleDocHint,
          sizeBytes = probed.second,
        )
      }

      val urlPathName =
        cleanUrl.toHttpUrlOrNull()?.pathSegments?.lastOrNull()?.takeIf { it.isNotBlank() }
          ?: "truyen_truc_tuyen"
      val probed = probeUrlHeaders(cleanUrl, urlPathName)
      val ext = probed.first.substringAfterLast('.', "").lowercase()
      val fmt = BookFormat.fromExtension(ext) ?: BookFormat.TXT
      OnlineLinkDescriptor(
        title = probed.first.substringBeforeLast('.').replace('_', ' ').ifBlank { probed.first },
        fileName = probed.first,
        format = fmt,
        driveFileId = "",
        sourceUrl = cleanUrl,
        googleDoc = false,
        sizeBytes = probed.second,
      )
    }

  suspend fun downloadDriveItem(
    accessToken: String,
    item: DriveFileItem,
    stagingFileFactory: (String) -> File,
    onProgress: ((bytesRead: Long, totalBytes: Long) -> Unit)? = null,
  ): DownloadedDrivePayload =
    downloadDriveFileById(
      accessToken = accessToken,
      fileId = item.effectiveId,
      displayName = item.name,
      isGoogleDoc = item.isGoogleDoc,
      sizeHint = item.sizeBytes,
      stagingFileFactory = stagingFileFactory,
      onProgress = onProgress,
    )

  suspend fun downloadDriveFileById(
    accessToken: String,
    fileId: String,
    displayName: String,
    isGoogleDoc: Boolean,
    sizeHint: Long = 0L,
    stagingFileFactory: (String) -> File,
    onProgress: ((bytesRead: Long, totalBytes: Long) -> Unit)? = null,
  ): DownloadedDrivePayload =
    withContext(Dispatchers.IO) {
      val finalName =
        if (isGoogleDoc && !displayName.endsWith(".docx", ignoreCase = true)) {
          "$displayName.docx"
        } else {
          displayName.ifBlank { "drive_file_$fileId" }
        }
      val url =
        if (isGoogleDoc) {
          "https://www.googleapis.com/drive/v3/files/$fileId/export?mimeType=application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        } else {
          "https://www.googleapis.com/drive/v3/files/$fileId?alt=media&supportsAllDrives=true"
        }

      val destFile = stagingFileFactory(finalName)
      try {
        val request =
          Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()

        sharedHttpClient.newCall(request).execute().use { response ->
          if (response.code == 401) {
            throw GoogleDriveUnauthorizedException("Phiên Google Drive đã hết hạn. Vui lòng cấp quyền lại.")
          }
          if (!response.isSuccessful) {
            error("Không thể tải tệp từ Google Drive (HTTP ${response.code}).")
          }
          val body = response.body ?: error("Phản hồi tải xuống từ Google Drive trống.")
          val totalBytes = body.contentLength().takeIf { it > 0L } ?: sizeHint
          body.byteStream().use { input ->
            copyWithProgress(input, destFile, totalBytes, onProgress)
          }
        }
        DownloadedDrivePayload(stagedFile = destFile, displayName = finalName)
      } catch (e: Exception) {
        destFile.delete()
        throw e
      }
    }

  suspend fun downloadFromShareLinkOrUrl(
    rawUrl: String,
    accessToken: String?,
    stagingFileFactory: (String) -> File,
    onProgress: ((bytesRead: Long, totalBytes: Long) -> Unit)? = null,
  ): DownloadedDrivePayload =
    withContext(Dispatchers.IO) {
      val cleanUrl = rawUrl.trim()
      require(cleanUrl.startsWith("http://", ignoreCase = true) || cleanUrl.startsWith("https://", ignoreCase = true)) {
        "Vui lòng nhập đường dẫn hợp lệ bắt đầu bằng https://"
      }

      val parsedDrive = extractDriveResource(cleanUrl)
      if (parsedDrive != null) {
        val (fileId, isGoogleDoc) = parsedDrive
        if (!accessToken.isNullOrBlank()) {
          val authedAttempt = runCatching {
            downloadDriveFileByIdWithToken(accessToken, fileId, isGoogleDoc, stagingFileFactory, onProgress)
          }
          if (authedAttempt.isSuccess) return@withContext authedAttempt.getOrThrow()
        }
        return@withContext downloadPublicDriveLink(fileId, isGoogleDoc, stagingFileFactory, onProgress)
      }

      downloadDirectHttpUrl(cleanUrl, stagingFileFactory, onProgress)
    }

  private fun fetchDriveMetadata(accessToken: String, fileId: String): DriveMetaSnapshot? {
    val metaUrl =
      "https://www.googleapis.com/drive/v3/files/$fileId?fields=id,name,mimeType,size&supportsAllDrives=true"
    val req = Request.Builder().url(metaUrl).header("Authorization", "Bearer $accessToken").get().build()
    return runCatching {
      sharedHttpClient.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) return@use null
        val obj = JSONObject(resp.body?.string().orEmpty())
        val name = obj.optString("name")
        if (name.isBlank()) return@use null
        DriveMetaSnapshot(
          name = name,
          mimeType = obj.optString("mimeType"),
          sizeBytes = obj.optString("size").toLongOrNull() ?: 0L,
        )
      }
    }.getOrNull()
  }

  private fun probeUrlHeaders(url: String, fallbackName: String): Pair<String, Long> {
    val headReq = Request.Builder().url(url).head().build()
    return runCatching {
      sharedHttpClient.newCall(headReq).execute().use { resp ->
        if (!resp.isSuccessful) return@use fallbackName to 0L
        val dispName = parseFileNameFromContentDisposition(resp.header("Content-Disposition"))
        val size = resp.header("Content-Length")?.toLongOrNull() ?: 0L
        (dispName ?: fallbackName) to size
      }
    }.getOrDefault(fallbackName to 0L)
  }

  private fun downloadDriveFileByIdWithToken(
    accessToken: String,
    fileId: String,
    isGoogleDocHint: Boolean,
    stagingFileFactory: (String) -> File,
    onProgress: ((bytesRead: Long, totalBytes: Long) -> Unit)? = null,
  ): DownloadedDrivePayload {
    val meta = fetchDriveMetadata(accessToken, fileId)
    var resolvedName = meta?.name?.takeIf { it.isNotBlank() }
      ?: if (isGoogleDocHint) "drive_doc_$fileId.docx" else "drive_file_$fileId"
    val isGoogleDoc = isGoogleDocHint || meta?.mimeType == GDOC_MIME
    if (isGoogleDoc && !resolvedName.endsWith(".docx", ignoreCase = true)) {
      resolvedName = "$resolvedName.docx"
    }

    val dlUrl =
      if (isGoogleDoc) {
        "https://www.googleapis.com/drive/v3/files/$fileId/export?mimeType=application/vnd.openxmlformats-officedocument.wordprocessingml.document"
      } else {
        "https://www.googleapis.com/drive/v3/files/$fileId?alt=media&supportsAllDrives=true"
      }

    val destFile = stagingFileFactory(resolvedName)
    try {
      val req = Request.Builder().url(dlUrl).header("Authorization", "Bearer $accessToken").get().build()
      sharedHttpClient.newCall(req).execute().use { resp ->
        if (resp.code == 401) {
          throw GoogleDriveUnauthorizedException("Phiên Google Drive đã hết hạn. Vui lòng cấp quyền lại.")
        }
        if (!resp.isSuccessful) error("Không tải được tệp Google Drive (HTTP ${resp.code}).")
        val body = resp.body ?: error("Không có dữ liệu từ Google Drive.")
        val totalBytes = body.contentLength().takeIf { it > 0L } ?: (meta?.sizeBytes ?: 0L)
        body.byteStream().use { input ->
          copyWithProgress(input, destFile, totalBytes, onProgress)
        }
      }
      return DownloadedDrivePayload(destFile, resolvedName)
    } catch (e: Exception) {
      destFile.delete()
      throw e
    }
  }

  private fun downloadPublicDriveLink(
    fileId: String,
    isGoogleDoc: Boolean,
    stagingFileFactory: (String) -> File,
    onProgress: ((bytesRead: Long, totalBytes: Long) -> Unit)? = null,
  ): DownloadedDrivePayload {
    val downloadUrl =
      if (isGoogleDoc) {
        "https://docs.google.com/document/d/$fileId/export?format=docx"
      } else {
        "https://drive.usercontent.google.com/download?id=$fileId&export=download&confirm=t"
      }
    val fallbackUrl = "https://drive.google.com/uc?export=download&confirm=t&id=$fileId"

    val firstTry = runCatching {
      executePublicDownload(
        downloadUrl,
        if (isGoogleDoc) "tai_lieu_drive.docx" else "truyen_drive_$fileId",
        stagingFileFactory,
        allowHtmlContent = false,
        onProgress = onProgress,
      )
    }
    if (firstTry.isSuccess) return firstTry.getOrThrow()

    if (!isGoogleDoc) {
      val secondTry = runCatching {
        executePublicDownload(
          fallbackUrl,
          "truyen_drive_$fileId",
          stagingFileFactory,
          allowHtmlContent = false,
          onProgress = onProgress,
        )
      }
      if (secondTry.isSuccess) return secondTry.getOrThrow()
    }

    error(
      "Không tải được liên kết Google Drive này. Hãy bật quyền 'Bất kỳ ai có đường liên kết' trên Drive hoặc dùng mục 'Duyệt Google Drive trong app'."
    )
  }

  private fun downloadDirectHttpUrl(
    url: String,
    stagingFileFactory: (String) -> File,
    onProgress: ((bytesRead: Long, totalBytes: Long) -> Unit)? = null,
  ): DownloadedDrivePayload {
    val fallbackName = url.toHttpUrlOrNull()?.pathSegments?.lastOrNull()?.takeIf { it.isNotBlank() } ?: "truyen_tai_ve"
    return executePublicDownload(
      url,
      fallbackName,
      stagingFileFactory,
      allowHtmlContent = true,
      onProgress = onProgress,
    )
  }

  private fun executePublicDownload(
    url: String,
    fallbackName: String,
    stagingFileFactory: (String) -> File,
    allowHtmlContent: Boolean = false,
    onProgress: ((bytesRead: Long, totalBytes: Long) -> Unit)? = null,
  ): DownloadedDrivePayload {
    val req = Request.Builder().url(url).get().build()
    sharedHttpClient.newCall(req).execute().use { response ->
      if (!response.isSuccessful) {
        error("Không thể tải tệp từ liên kết (HTTP ${response.code}).")
      }
      val contentType = response.header("Content-Type").orEmpty().lowercase()
      val dispositionName = parseFileNameFromContentDisposition(response.header("Content-Disposition"))
      val finalName = dispositionName ?: fallbackName

      if (!allowHtmlContent && contentType.contains("text/html") && !finalName.endsWith(".html", ignoreCase = true)) {
        error("Liên kết yêu cầu đăng nhập hoặc trang xác nhận Google Drive.")
      }

      val destFile = stagingFileFactory(finalName)
      try {
        val body = response.body ?: error("Tệp tải về trống.")
        val totalBytes = body.contentLength().takeIf { it > 0L } ?: 0L
        body.byteStream().use { input ->
          copyWithProgress(input, destFile, totalBytes, onProgress)
        }
        if (destFile.length() == 0L) error("Tệp tải về có kích thước 0 byte.")
        return DownloadedDrivePayload(destFile, finalName)
      } catch (e: Exception) {
        destFile.delete()
        throw e
      }
    }
  }

  private fun copyWithProgress(
    input: InputStream,
    destFile: File,
    totalBytes: Long,
    onProgress: ((bytesRead: Long, totalBytes: Long) -> Unit)?,
  ) {
    val buffer = ByteArray(IO_BUFFER_SIZE)
    var downloaded = 0L
    var lastReportedBytes = 0L
    FileOutputStream(destFile).use { output ->
      while (true) {
        val read = input.read(buffer)
        if (read <= 0) break
        output.write(buffer, 0, read)
        downloaded += read
        if (onProgress != null && (downloaded - lastReportedBytes >= PROGRESS_STEP_BYTES || (totalBytes > 0L && downloaded >= totalBytes))) {
          lastReportedBytes = downloaded
          onProgress(downloaded, totalBytes)
        }
      }
      output.flush()
    }
    onProgress?.invoke(downloaded, maxOf(totalBytes, downloaded))
  }

  private fun extractDriveResource(url: String): Pair<String, Boolean>? {
    val docsMatch = Regex("docs\\.google\\.com/document/d/([a-zA-Z0-9_-]{10,})").find(url)
    if (docsMatch != null) return docsMatch.groupValues[1] to true

    val filePathMatch = Regex("drive\\.google\\.com/file/d/([a-zA-Z0-9_-]{10,})").find(url)
    if (filePathMatch != null) return filePathMatch.groupValues[1] to false

    val httpUrl = url.toHttpUrlOrNull() ?: return null
    val host = httpUrl.host.lowercase()
    if (host.contains("drive.google.com") || host.contains("drive.usercontent.google.com")) {
      val idParam = httpUrl.queryParameter("id")?.takeIf { it.length >= 10 }
      if (idParam != null) return idParam to false
    }
    return null
  }

  private fun parseFileNameFromContentDisposition(header: String?): String? {
    if (header.isNullOrBlank()) return null
    val utf8Match = Regex("filename\\*=UTF-8''([^;]+)", RegexOption.IGNORE_CASE).find(header)
    if (utf8Match != null) {
      return runCatching { URLDecoder.decode(utf8Match.groupValues[1].trim('"', ' '), "UTF-8") }.getOrNull()
    }
    val plainMatch = Regex("filename=\"?([^\";]+)\"?", RegexOption.IGNORE_CASE).find(header)
    return plainMatch?.groupValues?.getOrNull(1)?.trim()
  }

  private fun formatFromMimeType(mimeType: String): BookFormat? =
    when (mimeType.lowercase()) {
      "application/epub+zip" -> BookFormat.EPUB
      "application/x-mobipocket-ebook", "application/x-mobi8-ebook" -> BookFormat.MOBI
      "application/vnd.amazon.ebook", "application/vnd.amazon.mobi8-ebook" -> BookFormat.AZW3
      "application/pdf" -> BookFormat.PDF
      "application/vnd.openxmlformats-officedocument.wordprocessingml.document" -> BookFormat.DOCX
      "application/msword" -> BookFormat.DOC
      "text/plain", "text/markdown" -> BookFormat.TXT
      "text/html", "application/xhtml+xml" -> BookFormat.HTML
      "application/zip", "application/x-zip-compressed" -> BookFormat.ZIP
      "application/vnd.comicbook+zip", "application/x-cbz" -> BookFormat.CBZ
      "application/x-7z-compressed" -> BookFormat.SEVEN_Z
      "application/x-rar-compressed", "application/vnd.rar", "application/x-cbr", "application/vnd.comicbook-rar" ->
        BookFormat.RAR
      else -> null
    }

  private data class DriveMetaSnapshot(
    val name: String,
    val mimeType: String,
    val sizeBytes: Long,
  )

  companion object {
    private const val FOLDER_MIME = "application/vnd.google-apps.folder"
    private const val GDOC_MIME = "application/vnd.google-apps.document"
    private const val SHORTCUT_MIME = "application/vnd.google-apps.shortcut"
    private const val IO_BUFFER_SIZE = 131_072 // 128 KB streaming buffer
    private const val PROGRESS_STEP_BYTES = 98_304L // ~96 KB UI update interval

    private val sharedDispatcher =
      Dispatcher().apply {
        maxRequests = 16
        maxRequestsPerHost = 8
      }

    internal val sharedHttpClient: OkHttpClient =
      OkHttpClient.Builder()
        .dispatcher(sharedDispatcher)
        .connectionPool(ConnectionPool(8, 3, TimeUnit.MINUTES))
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()
  }
}
