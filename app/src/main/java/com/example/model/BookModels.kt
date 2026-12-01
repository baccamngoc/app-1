package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.io.Closeable
import java.io.File

enum class BookFormat(val label: String, val extensions: Set<String>) {
  EPUB("EPUB", setOf("epub")),
  MOBI("MOBI", setOf("mobi", "prc")),
  AZW3("AZW3", setOf("azw3", "azw")),
  PDF("PDF", setOf("pdf")),
  DOCX("Word", setOf("docx")),
  DOC("Word", setOf("doc")),
  TXT("TXT", setOf("txt", "md", "log")),
  HTML("HTML", setOf("html", "htm", "xhtml", "fb2")),
  ZIP("ZIP", setOf("zip")),
  CBZ("CBZ", setOf("cbz")),
  SEVEN_Z("7Z", setOf("7z")),
  RAR("RAR", setOf("rar", "cbr"));

  val isArchive: Boolean
    get() = this == ZIP || this == CBZ || this == SEVEN_Z || this == RAR

  companion object {
    fun fromRaw(raw: String?): BookFormat =
      entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: TXT

    fun fromExtension(ext: String): BookFormat? {
      val clean = ext.lowercase().trimStart('.')
      return entries.firstOrNull { clean in it.extensions }
    }
  }
}

enum class ReaderThemeMode(val displayName: String) {
  WARM_PAPER("Giấy Ấm"),
  SEPIA("Giấy Ngà"),
  NIGHT("Ban Đêm"),
  OLED("Đêm OLED");

  val isNight: Boolean
    get() = this == NIGHT || this == OLED

  companion object {
    fun fromRaw(raw: String?): ReaderThemeMode =
      entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: WARM_PAPER
  }
}

enum class ReaderFontFamily(val displayName: String) {
  LITERATA("Literata (Sách)"),
  LORA("Lora (Cổ điển)"),
  BE_VIETNAM_PRO("Be Vietnam (Hiện đại)"),
  PLAYFAIR("Playfair (Trang trọng)");

  companion object {
    fun fromRaw(raw: String?): ReaderFontFamily =
      entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: LITERATA
  }
}

enum class BookSourceType {
  LOCAL,
  DRIVE_FILE,
  URL_LINK;

  companion object {
    fun fromRaw(raw: String?): BookSourceType =
      entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: LOCAL
  }
}

@Keep
@IgnoreExtraProperties
data class CloudBook(
  @DocumentId val id: String = "",
  val userId: String = "",
  val title: String = "",
  val author: String = "",
  val format: String = BookFormat.TXT.name,
  val fileName: String = "",
  val fileHash: String = "",
  val fileSizeBytes: Long = 0L,
  val totalUnits: Long = 1L,
  val currentUnitIndex: Long = 0L,
  val scrollOffset: Long = 0L,
  val progressPercent: Double = 0.0,
  val favorite: Boolean = false,
  val sourceType: String = BookSourceType.LOCAL.name,
  val driveFileId: String = "",
  val sourceUrl: String = "",
  val googleDoc: Boolean = false,
  @ServerTimestamp val lastReadAt: Timestamp? = null,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  val bookFormat: BookFormat
    get() = BookFormat.fromRaw(format)

  val parsedSourceType: BookSourceType
    get() = BookSourceType.fromRaw(sourceType)

  val canFetchOnline: Boolean
    get() = driveFileId.isNotBlank() || sourceUrl.isNotBlank()
}

@Keep
@IgnoreExtraProperties
data class CloudBookmark(
  @DocumentId val id: String = "",
  val userId: String = "",
  val bookId: String = "",
  val unitIndex: Long = 0L,
  val unitTitle: String = "",
  val excerpt: String = "",
  val note: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CloudReaderPreferences(
  @DocumentId val id: String = "",
  val userId: String = "",
  val themeMode: String = ReaderThemeMode.WARM_PAPER.name,
  val fontFamily: String = ReaderFontFamily.LITERATA.name,
  val fontSizeSp: Long = 18L,
  val lineHeightPercent: Long = 165L,
  val horizontalMarginDp: Long = 20L,
  val warmFilterPercent: Long = 8L,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  val parsedThemeMode: ReaderThemeMode
    get() = ReaderThemeMode.fromRaw(themeMode)

  val parsedFontFamily: ReaderFontFamily
    get() = ReaderFontFamily.fromRaw(fontFamily)
}

data class LocalBookEntry(
  val fileHash: String,
  val localFilePath: String,
  val coverImagePath: String? = null,
  val lastAccessedAtMs: Long = System.currentTimeMillis(),
)

data class LibraryBookUi(
  val cloud: CloudBook,
  val localPath: String?,
  val cachedPath: String? = null,
  val coverPath: String?,
) {
  val hasOfflineFile: Boolean
    get() = !localPath.isNullOrBlank() && File(localPath).exists()

  val hasOnlineCache: Boolean
    get() = !cachedPath.isNullOrBlank() && File(cachedPath).exists()

  val hasLocalFile: Boolean
    get() = hasOfflineFile || hasOnlineCache || cloud.canFetchOnline
}

data class StorageStats(
  val offlineBytes: Long = 0L,
  val offlineBookCount: Int = 0,
  val onlineCacheBytes: Long = 0L,
  val onlineCacheCount: Int = 0,
  val coversAndTempBytes: Long = 0L,
) {
  val totalBytes: Long
    get() = offlineBytes + onlineCacheBytes + coversAndTempBytes
}

data class StyledParagraph(
  val text: String,
  val isHeading: Boolean = false,
  val headingLevel: Int = 0,
  val isBold: Boolean = false,
  val isItalic: Boolean = false,
)

sealed interface ReaderUnit {
  val index: Int
  val title: String

  data class TextChapter(
    override val index: Int,
    override val title: String,
    val paragraphs: List<StyledParagraph>,
  ) : ReaderUnit

  data class PdfPage(
    override val index: Int,
    override val title: String,
    val pageNumber: Int,
    val totalPages: Int,
  ) : ReaderUnit

  data class ImagePageRef(
    override val index: Int,
    override val title: String,
    val entryName: String,
  ) : ReaderUnit
}

data class ArchiveEntryItem(
  val entryName: String,
  val displayName: String,
  val sizeBytes: Long,
  val detectedFormat: BookFormat?,
  val isImage: Boolean,
)

interface ArchiveImageStreamDecoder : Closeable {
  suspend fun decodePageBitmap(entryName: String, targetWidthPx: Int): android.graphics.Bitmap?
}

sealed interface LoadedBookContent {
  data class TextChapters(
    val chapters: List<ReaderUnit.TextChapter>,
  ) : LoadedBookContent

  data class PdfDocumentContent(
    val pdfBytes: ByteArray?,
    val file: File?,
    val pageCount: Int,
  ) : LoadedBookContent

  data class ArchiveImageStream(
    val decoder: ArchiveImageStreamDecoder,
    val pages: List<ReaderUnit.ImagePageRef>,
  ) : LoadedBookContent
}
