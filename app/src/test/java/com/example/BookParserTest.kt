package com.example

import com.example.model.BookFormat
import com.example.model.LoadedBookContent
import com.example.reader.engine.EpubParser
import com.example.reader.engine.MobiParser
import com.example.reader.engine.TextAndHtmlParser
import com.example.reader.engine.TextEncodingDetector
import com.example.reader.engine.UnifiedArchiveSource
import com.example.reader.engine.ZipArchiveParser
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BookParserTest {

  @get:Rule val tempFolder = TemporaryFolder()

  @Test
  fun txtParserDetectsVietnameseChaptersAndUtf8Bom() {
    val txtFile = tempFolder.newFile("truyen.txt")
    val content =
      "Chương 1: Khởi đầu\n\nNgày xửa ngày xưa ở một ngôi làng yên bình.\n\nChương 2: Lên đường\n\nCậu bé mang theo cuốn sách cũ."
    val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
    txtFile.writeBytes(bom + content.toByteArray(Charsets.UTF_8))

    val decoded = TextEncodingDetector.decodeBytes(txtFile.readBytes())
    assertTrue(decoded.startsWith("Chương 1"))

    val chapters = TextAndHtmlParser.parse(txtFile, BookFormat.TXT, "Truyện")
    assertEquals(2, chapters.size)
    assertEquals("Chương 1: Khởi đầu", chapters[0].title)
    assertEquals("Chương 2: Lên đường", chapters[1].title)
  }

  @Test
  fun htmlParserStripsTagsAndExtractsHeadings() {
    val htmlFile = tempFolder.newFile("story.html")
    htmlFile.writeText(
      "<html><body><h1>Hồi 1: Gặp gỡ</h1><p>Đoạn văn thứ nhất &amp; thứ hai.</p><h2>Hồi 2: Chia xa</h2><p>Khép lại câu chuyện.</p></body></html>",
      Charsets.UTF_8,
    )

    val chapters = TextAndHtmlParser.parse(htmlFile, BookFormat.HTML, "HTML")
    assertEquals(2, chapters.size)
    assertEquals("Hồi 1: Gặp gỡ", chapters[0].title)
    assertTrue(chapters[0].paragraphs.any { it.text.contains("Đoạn văn thứ nhất & thứ hai.") })
    assertEquals("Hồi 2: Chia xa", chapters[1].title)
  }

  @Test
  fun zipArchiveReadsNestedTextDirectlyWithoutDiskExtraction() {
    val zipFile = tempFolder.newFile("bundle.zip")
    ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
      zos.putNextEntry(ZipEntry("chuong_01.txt"))
      zos.write("Chương 1: Mưa đêm\n\nNội dung đọc thẳng từ ZIP.".toByteArray(Charsets.UTF_8))
      zos.closeEntry()
      zos.putNextEntry(ZipEntry("chuong_02.txt"))
      zos.write("Chương 2: Bình minh\n\nKhông cần giải nén ra máy.".toByteArray(Charsets.UTF_8))
      zos.closeEntry()
    }

    val items = ZipArchiveParser.inspectArchive(zipFile)
    assertEquals(2, items.size)

    val loaded =
      UnifiedArchiveSource.loadArchiveContentDirect(
        file = zipFile,
        format = BookFormat.ZIP,
        fallbackTitle = "Bundle",
        cacheDir = tempFolder.root,
      )
    assertTrue(loaded is LoadedBookContent.TextChapters)
    val chapters = (loaded as LoadedBookContent.TextChapters).chapters
    assertEquals(2, chapters.size)
    assertTrue(chapters[0].paragraphs.any { it.text.contains("đọc thẳng từ ZIP") })
    assertTrue(chapters[1].paragraphs.any { it.text.contains("Không cần giải nén") })
  }

  @Test
  fun sevenZArchiveStreamsNestedStoriesAndImagesDirectlyInMemory() {
    val sevenZFile = tempFolder.newFile("truyen.7z")
    SevenZOutputFile(sevenZFile).use { out ->
      val entry1 = SevenZArchiveEntry().apply { name = "tap1.txt" }
      out.putArchiveEntry(entry1)
      out.write("Chương 1: Đêm tĩnh mịch\n\nĐọc trực tiếp file 7Z.".toByteArray(Charsets.UTF_8))
      out.closeArchiveEntry()

      val entry2 = SevenZArchiveEntry().apply { name = "page_10.jpg" }
      out.putArchiveEntry(entry2)
      out.write(byteArrayOf(1, 2, 3))
      out.closeArchiveEntry()

      val entry3 = SevenZArchiveEntry().apply { name = "page_2.jpg" }
      out.putArchiveEntry(entry3)
      out.write(byteArrayOf(4, 5, 6))
      out.closeArchiveEntry()
    }

    val items = UnifiedArchiveSource.inspectArchive(sevenZFile, BookFormat.SEVEN_Z)
    assertEquals(3, items.size)
    val images = items.filter { it.isImage }
    assertEquals("page_2.jpg", images[0].displayName)
    assertEquals("page_10.jpg", images[1].displayName)

    val loaded =
      UnifiedArchiveSource.loadArchiveContentDirect(
        file = sevenZFile,
        format = BookFormat.SEVEN_Z,
        fallbackTitle = "Truyện 7Z",
        cacheDir = tempFolder.root,
      )
    assertTrue(loaded is LoadedBookContent.TextChapters)
    val chapters = (loaded as LoadedBookContent.TextChapters).chapters
    assertEquals(1, chapters.size)
    assertTrue(chapters[0].paragraphs.any { it.text.contains("Đọc trực tiếp file 7Z") })
  }

  @Test
  fun mobiParserReadsPalmDocLz77AndExthMetadataDirectlyAndInsideZip() {
    val htmlStory =
      "<html><body><h1>Chương 1: Nhập Môn</h1><p>Bảo hộ tộc trưởng phe ta bắt đầu tu luyện.</p>" +
        "<h1>Chương 2: Đột Phá</h1><p>Hành trình mới mở ra trước mắt.</p></body></html>"
    val rawHtmlBytes = htmlStory.toByteArray(Charsets.UTF_8)
    val compressedRec = palmDocCompressUncompressedLiterals(rawHtmlBytes)

    val mobiBytes = buildSyntheticMobiBytes(
      title = "Bảo Hộ Tộc Trưởng Phe Ta",
      author = "Ngạo Vô Thường",
      textLength = rawHtmlBytes.size,
      textRecord = compressedRec,
    )

    val parsed = MobiParser.parseBytes(mobiBytes, "Fallback")
    assertEquals("Bảo Hộ Tộc Trưởng Phe Ta", parsed.title)
    assertEquals("Ngạo Vô Thường", parsed.author)
    assertEquals(2, parsed.chapters.size)
    assertEquals("Chương 1: Nhập Môn", parsed.chapters[0].title)
    assertTrue(parsed.chapters[0].paragraphs.any { it.text.contains("Bảo hộ tộc trưởng phe ta") })

    // Verify reading a .mobi directly inside a .zip without disk extraction
    val zipFile = tempFolder.newFile("mobi_bundle.zip")
    ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
      zos.putNextEntry(ZipEntry("baoho.mobi"))
      zos.write(mobiBytes)
      zos.closeEntry()
    }
    val loaded =
      UnifiedArchiveSource.loadArchiveContentDirect(
        file = zipFile,
        format = BookFormat.ZIP,
        fallbackTitle = "Bundle",
        cacheDir = tempFolder.root,
      )
    assertTrue(loaded is LoadedBookContent.TextChapters)
    assertEquals(2, (loaded as LoadedBookContent.TextChapters).chapters.size)
  }

  @Test
  fun epubFallbackReadsNonStandardArchiveEntriesWithoutContainerXml() {
    val baos = ByteArrayOutputStream()
    ZipOutputStream(baos).use { zos ->
      zos.putNextEntry(ZipEntry("OEBPS/Text/Chuong 1.xhtml"))
      zos.write("<html><body><h1>Chương 1: Âm Phủ</h1><p>Thần thám xuất hiện.</p></body></html>".toByteArray(Charsets.UTF_8))
      zos.closeEntry()
      zos.putNextEntry(ZipEntry("OEBPS/Text/Chuong 2.xhtml"))
      zos.write("<html><body><h1>Chương 2: Phá Án</h1><p>Manh mối đầu tiên.</p></body></html>".toByteArray(Charsets.UTF_8))
      zos.closeEntry()
    }

    val epub = EpubParser.parseBytes(baos.toByteArray(), "Âm Phủ Thần Thám")
    assertEquals(2, epub.chapters.size)
    assertEquals("Chương 1: Âm Phủ", epub.chapters[0].title)
    assertEquals("Chương 2: Phá Án", epub.chapters[1].title)
  }

  private fun palmDocCompressUncompressedLiterals(data: ByteArray): ByteArray {
    // Encode using PalmDOC literal chunks (0x01..0x08 followed by N raw bytes) to test LZ77 decoder path
    val out = ByteArrayOutputStream()
    var i = 0
    while (i < data.size) {
      val chunk = minOf(8, data.size - i)
      out.write(chunk)
      out.write(data, i, chunk)
      i += chunk
    }
    return out.toByteArray()
  }

  private fun buildSyntheticMobiBytes(
    title: String,
    author: String,
    textLength: Int,
    textRecord: ByteArray,
  ): ByteArray {
    val titleBytes = title.toByteArray(Charsets.UTF_8)
    val authorBytes = author.toByteArray(Charsets.UTF_8)

    // Record 0: 16-byte PalmDOC + 232-byte MOBI header + EXTH + title
    val mobiLen = 232
    val exthOut = ByteArrayOutputStream()
    exthOut.write("EXTH".toByteArray(Charsets.US_ASCII))
    val exthRec1 = ByteArrayOutputStream().apply {
      writeUInt32BE(this, 100)
      writeUInt32BE(this, 8 + authorBytes.size)
      write(authorBytes)
    }.toByteArray()
    val exthRec2 = ByteArrayOutputStream().apply {
      writeUInt32BE(this, 503)
      writeUInt32BE(this, 8 + titleBytes.size)
      write(titleBytes)
    }.toByteArray()
    val totalExthLen = 12 + exthRec1.size + exthRec2.size
    writeUInt32BE(exthOut, totalExthLen)
    writeUInt32BE(exthOut, 2)
    exthOut.write(exthRec1)
    exthOut.write(exthRec2)
    val exthBytes = exthOut.toByteArray()

    val fullNameOffset = 16 + mobiLen + exthBytes.size
    val r0 = ByteArray(fullNameOffset + titleBytes.size)
    writeUInt16BE(r0, 0, 2) // PalmDOC LZ77
    writeUInt32BE(r0, 4, textLength)
    writeUInt16BE(r0, 8, 1) // 1 text record
    writeUInt16BE(r0, 10, 4096)
    writeUInt16BE(r0, 12, 0) // no encryption
    "MOBI".toByteArray(Charsets.US_ASCII).copyInto(r0, 16)
    writeUInt32BE(r0, 20, mobiLen)
    writeUInt32BE(r0, 28, 65001) // UTF-8
    writeUInt32BE(r0, 84, fullNameOffset)
    writeUInt32BE(r0, 88, titleBytes.size)
    writeUInt32BE(r0, 128, 0x40) // has EXTH
    exthBytes.copyInto(r0, 16 + mobiLen)
    titleBytes.copyInto(r0, fullNameOffset)

    val numRecords = 2
    val headerSize = 78 + numRecords * 8
    val rec0Offset = headerSize
    val rec1Offset = rec0Offset + r0.size

    val fileOut = ByteArrayOutputStream()
    val pdbHeader = ByteArray(headerSize)
    titleBytes.take(31).toByteArray().copyInto(pdbHeader, 0)
    "BOOKMOBI".toByteArray(Charsets.US_ASCII).copyInto(pdbHeader, 60)
    writeUInt16BE(pdbHeader, 76, numRecords)
    writeUInt32BE(pdbHeader, 78, rec0Offset)
    writeUInt32BE(pdbHeader, 86, rec1Offset)
    fileOut.write(pdbHeader)
    fileOut.write(r0)
    fileOut.write(textRecord)
    return fileOut.toByteArray()
  }

  private fun writeUInt16BE(buf: ByteArray, offset: Int, value: Int) {
    buf[offset] = ((value ushr 8) and 0xFF).toByte()
    buf[offset + 1] = (value and 0xFF).toByte()
  }

  private fun writeUInt32BE(buf: ByteArray, offset: Int, value: Int) {
    buf[offset] = ((value ushr 24) and 0xFF).toByte()
    buf[offset + 1] = ((value ushr 16) and 0xFF).toByte()
    buf[offset + 2] = ((value ushr 8) and 0xFF).toByte()
    buf[offset + 3] = (value and 0xFF).toByte()
  }

  private fun writeUInt32BE(out: ByteArrayOutputStream, value: Int) {
    out.write((value ushr 24) and 0xFF)
    out.write((value ushr 16) and 0xFF)
    out.write((value ushr 8) and 0xFF)
    out.write(value and 0xFF)
  }
}
