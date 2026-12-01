package com.example.reader.engine

import com.example.model.BookFormat
import com.example.model.ReaderUnit
import com.example.model.StyledParagraph
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.Charset

data class MobiMetadataResult(
  val title: String,
  val author: String,
  val chapters: List<ReaderUnit.TextChapter>,
  val coverImageBytes: ByteArray?,
)

object MobiParser {

  fun parse(file: File, fallbackTitle: String, coverOutputFile: File? = null): MobiMetadataResult =
    parseBytes(file.readBytes(), fallbackTitle, coverOutputFile)

  fun parseBytes(
    bytes: ByteArray,
    fallbackTitle: String,
    coverOutputFile: File? = null,
  ): MobiMetadataResult {
    if (bytes.size < 86) {
      error("Tệp MOBI/AZW3 không hợp lệ hoặc bị cắt ngắn.")
    }

    val palmDbName =
      String(bytes, 0, 32, Charsets.ISO_8859_1)
        .substringBefore('\u0000')
        .replace('_', ' ')
        .trim()
    val numRecords = readUInt16BE(bytes, 76)
    if (numRecords <= 1 || 78 + numRecords * 8 > bytes.size) {
      error("Cấu trúc bản ghi PalmDB của tệp MOBI/AZW3 không hợp lệ.")
    }

    val recordOffsets = IntArray(numRecords)
    for (i in 0 until numRecords) {
      recordOffsets[i] = readUInt32BE(bytes, 78 + i * 8).toInt().coerceIn(0, bytes.size)
    }

    fun getRecord(index: Int): ByteArray {
      if (index !in 0 until numRecords) return ByteArray(0)
      val start = recordOffsets[index]
      val end = if (index + 1 < numRecords) recordOffsets[index + 1] else bytes.size
      if (end <= start) return ByteArray(0)
      return bytes.copyOfRange(start, end)
    }

    var headerRecIndex = 0
    var r0 = getRecord(0)
    if (r0.size < 16) error("Thiếu phần đầu PalmDOC trong tệp MOBI.")

    // Inspect initial header for EXTH KF8 boundary in dual-format AZW3/MOBI files
    val initialMeta = parseHeaderRecord(r0, fallbackTitle.ifBlank { palmDbName })
    if (initialMeta.encryptionType != 0) {
      error("Tệp MOBI/AZW3 có khóa DRM bản quyền nên chưa thể mở đọc.")
    }

    // If this is a dual-format AZW3 stub with very few records and KF8 boundary is present, jump to KF8 header
    val activeMeta =
      if (initialMeta.kf8BoundaryRecord in 1 until numRecords && initialMeta.textRecordCount <= 2) {
        val kf8Rec = getRecord(initialMeta.kf8BoundaryRecord)
        val kf8Meta = runCatching { parseHeaderRecord(kf8Rec, initialMeta.title) }.getOrNull()
        if (kf8Meta != null && kf8Meta.textRecordCount > 0 && kf8Meta.encryptionType == 0) {
          headerRecIndex = initialMeta.kf8BoundaryRecord
          r0 = kf8Rec
          kf8Meta.copy(
            title = kf8Meta.title.ifBlank { initialMeta.title },
            author = kf8Meta.author.ifBlank { initialMeta.author },
          )
        } else {
          initialMeta
        }
      } else {
        initialMeta
      }

    if (activeMeta.encryptionType != 0) {
      error("Tệp MOBI/AZW3 có khóa DRM bản quyền nên chưa thể mở đọc.")
    }

    val firstTextIdx = headerRecIndex + 1
    val lastTextIdx = (headerRecIndex + activeMeta.textRecordCount).coerceAtMost(numRecords - 1)
    if (lastTextIdx < firstTextIdx) {
      error("Không tìm thấy dữ liệu văn bản bên trong tệp MOBI/AZW3.")
    }

    val huffDecoder =
      if (activeMeta.compression == 17480) {
        val huffStart = headerRecIndex + activeMeta.huffOffset
        val huffEnd = (huffStart + activeMeta.huffCount).coerceAtMost(numRecords)
        if (activeMeta.huffCount >= 2 && huffStart in 1 until numRecords && huffEnd > huffStart) {
          val huffRec = getRecord(huffStart)
          val cdicRecs = (huffStart + 1 until huffEnd).map { getRecord(it) }
          HuffCdicDecoder.createOrNull(huffRec, cdicRecs)
        } else {
          null
        }
      } else {
        null
      }

    val outStream = ByteArrayOutputStream()
    for (idx in firstTextIdx..lastTextIdx) {
      val rawRec = getRecord(idx)
      if (rawRec.isEmpty()) continue
      val cleanRec = stripExtraTrailingBytes(rawRec, activeMeta.extraDataFlags)
      val decompressed =
        when (activeMeta.compression) {
          1 -> cleanRec
          2 -> decompressPalmDocLz77(cleanRec)
          17480 ->
            huffDecoder?.decompress(cleanRec)
              ?: error("Tệp MOBI dùng nén HuffCDIC không tương thích hoặc bị thiếu bảng từ điển.")
          else -> error("Kiểu nén MOBI (${activeMeta.compression}) chưa được hỗ trợ.")
        }
      outStream.write(decompressed)
    }

    var rawTextBytes = outStream.toByteArray()
    if (activeMeta.textLength in 1 until rawTextBytes.size) {
      rawTextBytes = rawTextBytes.copyOfRange(0, activeMeta.textLength)
    }

    val decodedText = decodeMobiBytes(rawTextBytes, activeMeta.textEncodingCode)
    val chapters = parseMobiTextToChapters(decodedText, activeMeta.title.ifBlank { fallbackTitle })

    // Extract cover image if EXTH 201 cover offset points to a valid image record
    var coverBytes: ByteArray? = null
    if (activeMeta.coverOffset >= 0 && activeMeta.firstImageIndex in 1 until numRecords) {
      val coverRecordIdx = activeMeta.firstImageIndex + activeMeta.coverOffset
      if (coverRecordIdx in 1 until numRecords) {
        val candidate = getRecord(coverRecordIdx)
        if (looksLikeImage(candidate)) {
          coverBytes = candidate
          if (coverOutputFile != null) {
            coverOutputFile.parentFile?.mkdirs()
            FileOutputStream(coverOutputFile).use { it.write(candidate) }
          }
        }
      }
    }

    return MobiMetadataResult(
      title = activeMeta.title.ifBlank { fallbackTitle }.take(180),
      author = activeMeta.author.ifBlank { "Không rõ tác giả" }.take(140),
      chapters = chapters,
      coverImageBytes = coverBytes,
    )
  }

  private data class MobiHeaderInfo(
    val compression: Int,
    val textLength: Int,
    val textRecordCount: Int,
    val encryptionType: Int,
    val textEncodingCode: Int,
    val title: String,
    val author: String,
    val firstImageIndex: Int,
    val coverOffset: Int,
    val huffOffset: Int,
    val huffCount: Int,
    val extraDataFlags: Int,
    val kf8BoundaryRecord: Int,
  )

  private fun parseHeaderRecord(r0: ByteArray, fallbackTitle: String): MobiHeaderInfo {
    val compression = readUInt16BE(r0, 0)
    val textLength = readUInt32BE(r0, 4).toInt().coerceAtLeast(0)
    val textRecordCount = readUInt16BE(r0, 8)
    val encryptionType = readUInt16BE(r0, 12)

    val hasMobiMagic =
      r0.size >= 24 &&
        r0[16] == 'M'.code.toByte() &&
        r0[17] == 'O'.code.toByte() &&
        r0[18] == 'B'.code.toByte() &&
        r0[19] == 'I'.code.toByte()

    if (!hasMobiMagic) {
      return MobiHeaderInfo(
        compression = compression,
        textLength = textLength,
        textRecordCount = textRecordCount,
        encryptionType = encryptionType,
        textEncodingCode = 65001,
        title = fallbackTitle,
        author = "",
        firstImageIndex = -1,
        coverOffset = -1,
        huffOffset = 0,
        huffCount = 0,
        extraDataFlags = 0,
        kf8BoundaryRecord = -1,
      )
    }

    val mobiHeaderLength = readUInt32BE(r0, 20).toInt().coerceAtLeast(16)
    val textEncodingCode = if (r0.size >= 32) readUInt32BE(r0, 28).toInt() else 65001
    val fullNameOffset = if (r0.size >= 92) readUInt32BE(r0, 84).toInt() else 0
    val fullNameLength = if (r0.size >= 92) readUInt32BE(r0, 88).toInt() else 0
    val firstImageIndex = if (r0.size >= 112 && mobiHeaderLength >= 96) readUInt32BE(r0, 108).toInt() else -1
    val huffOffset = if (r0.size >= 116 && mobiHeaderLength >= 100) readUInt32BE(r0, 112).toInt() else 0
    val huffCount = if (r0.size >= 120 && mobiHeaderLength >= 104) readUInt32BE(r0, 116).toInt() else 0
    val exthFlags = if (r0.size >= 132 && mobiHeaderLength >= 116) readUInt32BE(r0, 128).toInt() else 0
    val extraDataFlags =
      if (mobiHeaderLength >= 228 && r0.size >= 244) readUInt32BE(r0, 240).toInt() else 0

    var title =
      if (fullNameOffset > 0 && fullNameLength > 0 && fullNameOffset + fullNameLength <= r0.size) {
        decodeMobiBytes(r0.copyOfRange(fullNameOffset, fullNameOffset + fullNameLength), textEncodingCode).trim()
      } else {
        fallbackTitle
      }
    var author = ""
    var coverOffset = -1
    var kf8Boundary = -1

    val exthStart = 16 + mobiHeaderLength
    if ((exthFlags and 0x40) != 0 && exthStart + 12 <= r0.size &&
      r0[exthStart] == 'E'.code.toByte() && r0[exthStart + 1] == 'X'.code.toByte() &&
      r0[exthStart + 2] == 'T'.code.toByte() && r0[exthStart + 3] == 'H'.code.toByte()
    ) {
      val exthCount = readUInt32BE(r0, exthStart + 8).toInt().coerceAtMost(256)
      var pos = exthStart + 12
      for (i in 0 until exthCount) {
        if (pos + 8 > r0.size) break
        val recType = readUInt32BE(r0, pos).toInt()
        val recLen = readUInt32BE(r0, pos + 4).toInt()
        if (recLen < 8 || pos + recLen > r0.size) break
        val payload = r0.copyOfRange(pos + 8, pos + recLen)
        when (recType) {
          100 -> {
            val a = decodeMobiBytes(payload, textEncodingCode).trim()
            if (a.isNotBlank()) author = if (author.isBlank()) a else "$author, $a"
          }
          503 -> {
            val t = decodeMobiBytes(payload, textEncodingCode).trim()
            if (t.isNotBlank()) title = t
          }
          201 -> if (payload.size >= 4) coverOffset = readUInt32BE(payload, 0).toInt()
          121 -> if (payload.size >= 4) kf8Boundary = readUInt32BE(payload, 0).toInt()
        }
        pos += recLen
      }
    }

    return MobiHeaderInfo(
      compression = compression,
      textLength = textLength,
      textRecordCount = textRecordCount,
      encryptionType = encryptionType,
      textEncodingCode = textEncodingCode,
      title = title.ifBlank { fallbackTitle },
      author = author,
      firstImageIndex = firstImageIndex,
      coverOffset = coverOffset,
      huffOffset = huffOffset,
      huffCount = huffCount,
      extraDataFlags = extraDataFlags,
      kf8BoundaryRecord = kf8Boundary,
    )
  }

  private fun stripExtraTrailingBytes(record: ByteArray, extraFlags: Int): ByteArray {
    if (extraFlags == 0 || record.isEmpty()) return record
    var end = record.size
    var flagBits = extraFlags ushr 1
    while (flagBits != 0 && end > 0) {
      if ((flagBits and 1) != 0) {
        val entrySize = readBackwardVarInt(record, end)
        end = (end - entrySize).coerceAtLeast(0)
      }
      flagBits = flagBits ushr 1
    }
    if ((extraFlags and 1) != 0 && end > 0) {
      val multibyteCount = (record[end - 1].toInt() and 0x03) + 1
      end = (end - multibyteCount).coerceAtLeast(0)
    }
    return if (end == record.size) record else record.copyOfRange(0, end)
  }

  private fun readBackwardVarInt(data: ByteArray, endExclusive: Int): Int {
    var pos = endExclusive - 1
    var value = 0
    var shift = 0
    var steps = 0
    while (pos >= 0 && steps < 4) {
      val b = data[pos].toInt() and 0xFF
      value = value or ((b and 0x7F) shl shift)
      pos--
      steps++
      if ((b and 0x80) != 0) break
      shift += 7
    }
    return value.coerceIn(1, endExclusive)
  }

  internal fun decompressPalmDocLz77(input: ByteArray): ByteArray {
    val out = ByteArrayOutputStream(input.size * 2)
    var i = 0
    while (i < input.size) {
      val b = input[i++].toInt() and 0xFF
      when {
        b == 0 -> out.write(0)
        b in 1..8 -> {
          val count = minOf(b, input.size - i)
          out.write(input, i, count)
          i += count
        }
        b <= 0x7F -> out.write(b)
        b >= 0xC0 -> {
          out.write(0x20)
          out.write(b xor 0x80)
        }
        else -> {
          if (i >= input.size) break
          val next = input[i++].toInt() and 0xFF
          val pair = ((b shl 8) or next) and 0x3FFF
          val distance = pair ushr 3
          val length = (pair and 0x07) + 3
          if (distance <= 0) continue
          val currentBytes = out.toByteArray()
          val startPos = currentBytes.size - distance
          if (startPos < 0) continue
          for (k in 0 until length) {
            val copyIdx = startPos + k
            val byteVal =
              if (copyIdx < currentBytes.size) {
                currentBytes[copyIdx].toInt() and 0xFF
              } else {
                // Overlapping RLE copy
                val all = out.toByteArray()
                if (all.size - distance >= 0) all[all.size - distance].toInt() and 0xFF else 0x20
              }
            out.write(byteVal)
          }
        }
      }
    }
    return out.toByteArray()
  }

  private fun decodeMobiBytes(bytes: ByteArray, encodingCode: Int): String =
    when (encodingCode) {
      65001 -> String(bytes, Charsets.UTF_8)
      1252 -> {
        val utf8 = String(bytes, Charsets.UTF_8)
        if (!utf8.contains('\uFFFD')) utf8
        else String(bytes, runCatching { Charset.forName("windows-1252") }.getOrDefault(Charsets.ISO_8859_1))
      }
      else -> TextEncodingDetector.decodeBytes(bytes)
    }

  private fun parseMobiTextToChapters(rawContent: String, fallbackTitle: String): List<ReaderUnit.TextChapter> {
    val looksHtml =
      rawContent.contains("<p", ignoreCase = true) ||
        rawContent.contains("<div", ignoreCase = true) ||
        rawContent.contains("<br", ignoreCase = true) ||
        rawContent.contains("<html", ignoreCase = true) ||
        rawContent.contains("<h1", ignoreCase = true) ||
        rawContent.contains("<mbp:pagebreak", ignoreCase = true)

    val cleanedInput =
      if (looksHtml) {
        rawContent
          .replace(Regex("(?is)<(script|style|head)[^>]*>.*?</\\1>"), " ")
          .replace(Regex("(?i)<mbp:pagebreak[^>]*>"), "\n")
          .replace(Regex("(?is)<h([1-3])[^>]*>(.*?)</h\\1>")) { match ->
            val heading = TextEncodingDetector.decodeHtmlEntities(match.groupValues[2].replace(Regex("<[^>]+>"), " "))
              .replace(Regex("\\s+"), " ")
              .trim()
            if (heading.isBlank()) "\n" else "\n# $heading\n"
          }
          .let { stripped ->
            TextEncodingDetector.stripHtmlToParagraphs(stripped).joinToString("\n")
          }
      } else {
        rawContent
      }

    val chapters = TextAndHtmlParser.parseBytes(cleanedInput.toByteArray(Charsets.UTF_8), BookFormat.TXT, fallbackTitle)
    return if (chapters.isNotEmpty()) {
      chapters
    } else {
      listOf(
        ReaderUnit.TextChapter(
          index = 0,
          title = fallbackTitle,
          paragraphs = listOf(StyledParagraph("(Không có nội dung văn bản hiển thị trong tệp MOBI/AZW3)")),
        )
      )
    }
  }

  private fun looksLikeImage(bytes: ByteArray): Boolean {
    if (bytes.size < 8) return false
    val isJpeg = bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte()
    val isPng = bytes[0] == 0x89.toByte() && bytes[1] == 'P'.code.toByte() && bytes[2] == 'N'.code.toByte()
    val isGif = bytes[0] == 'G'.code.toByte() && bytes[1] == 'I'.code.toByte() && bytes[2] == 'F'.code.toByte()
    return isJpeg || isPng || isGif
  }

  private fun readUInt16BE(data: ByteArray, offset: Int): Int =
    ((data[offset].toInt() and 0xFF) shl 8) or (data[offset + 1].toInt() and 0xFF)

  private fun readUInt32BE(data: ByteArray, offset: Int): Long =
    ((data[offset].toLong() and 0xFF) shl 24) or
      ((data[offset + 1].toLong() and 0xFF) shl 16) or
      ((data[offset + 2].toLong() and 0xFF) shl 8) or
      (data[offset + 3].toLong() and 0xFF)

  private class HuffCdicDecoder(
    private val dict1: IntArray,
    private val minCode: LongArray,
    private val maxCode: LongArray,
    private val dictEntries: List<ByteArray>,
  ) {
    fun decompress(data: ByteArray): ByteArray {
      val out = ByteArrayOutputStream()
      unpack(data, out, depth = 0)
      return out.toByteArray()
    }

    private fun unpack(src: ByteArray, out: ByteArrayOutputStream, depth: Int) {
      if (depth > 32 || src.isEmpty()) return
      var bitsLeft = src.size * 8
      var bytePos = 0

      fun peek32(bitOffsetFromStart: Int): Long {
        val startByte = bitOffsetFromStart ushr 3
        val bitShift = bitOffsetFromStart and 7
        var v = 0L
        for (i in 0..4) {
          val b = if (startByte + i < src.size) src[startByte + i].toLong() and 0xFFL else 0L
          v = (v shl 8) or b
        }
        return (v ushr (8 - bitShift)) and 0xFFFFFFFFL
      }

      var bitPos = 0
      val totalBits = src.size * 8
      while (bitsLeft > 0) {
        val x = peek32(bitPos)
        val top8 = (x ushr 24).toInt() and 0xFF
        val entry = dict1[top8]
        var codeLen = entry and 0x1F
        val isTerm = (entry and 0x80) != 0
        var codeVal = (entry ushr 8).toLong() and 0xFFFFFFL

        if (!isTerm) {
          while (codeLen < 32 && (x ushr (32 - codeLen)) < minCode[codeLen]) {
            codeLen++
          }
          if (codeLen !in 1..32) break
          codeVal = (maxCode[codeLen] - (x ushr (32 - codeLen)))
        }

        if (codeLen <= 0 || codeLen > bitsLeft) break
        bitPos += codeLen
        bitsLeft -= codeLen

        val idx = codeVal.toInt()
        if (idx !in dictEntries.indices) continue
        val slice = dictEntries[idx]
        if (slice.size < 2) continue
        val flagAndLen = ((slice[0].toInt() and 0xFF) shl 8) or (slice[1].toInt() and 0xFF)
        val isLeaf = (flagAndLen and 0x8000) != 0
        val payloadLen = (flagAndLen and 0x7FFF).coerceAtMost(slice.size - 2)
        if (payloadLen <= 0) continue
        val payload = slice.copyOfRange(2, 2 + payloadLen)
        if (isLeaf) {
          out.write(payload)
        } else {
          unpack(payload, out, depth + 1)
        }
      }
      bytePos += 0
    }

    companion object {
      fun createOrNull(huffRec: ByteArray, cdicRecs: List<ByteArray>): HuffCdicDecoder? {
        if (huffRec.size < 24 ||
          huffRec[0] != 'H'.code.toByte() || huffRec[1] != 'U'.code.toByte() ||
          huffRec[2] != 'F'.code.toByte() || huffRec[3] != 'F'.code.toByte()
        ) {
          return null
        }
        val off1 = readUInt32BE(huffRec, 8).toInt()
        val off2 = readUInt32BE(huffRec, 12).toInt()
        if (off1 + 256 * 4 > huffRec.size || off2 + 64 * 4 > huffRec.size) return null

        val dict1 = IntArray(256) { i ->
          readUInt32BE(huffRec, off1 + i * 4).toInt()
        }
        val minCode = LongArray(33)
        val maxCode = LongArray(33)
        for (i in 1..32) {
          val minVal = readUInt32BE(huffRec, off2 + (i - 1) * 8)
          val maxVal = readUInt32BE(huffRec, off2 + (i - 1) * 8 + 4)
          minCode[i] = minVal shl (32 - i)
          maxCode[i] = ((maxVal + 1L) shl (32 - i)) - 1L
        }

        val entries = mutableListOf<ByteArray>()
        for (cdic in cdicRecs) {
          if (cdic.size < 16 ||
            cdic[0] != 'C'.code.toByte() || cdic[1] != 'D'.code.toByte() ||
            cdic[2] != 'I'.code.toByte() || cdic[3] != 'C'.code.toByte()
          ) {
            continue
          }
          val headerLen = readUInt32BE(cdic, 4).toInt().coerceAtLeast(16)
          val codeLen = readUInt32BE(cdic, 12).toInt().coerceIn(1, 16)
          val count = 1 shl codeLen
          for (i in 0 until count) {
            val ptrPos = headerLen + i * 2
            if (ptrPos + 2 > cdic.size) break
            val entryOffset = headerLen + readUInt16BE(cdic, ptrPos)
            if (entryOffset + 2 > cdic.size) break
            val blen = readUInt16BE(cdic, entryOffset)
            val sliceLen = 2 + (blen and 0x7FFF)
            if (entryOffset + sliceLen <= cdic.size) {
              entries.add(cdic.copyOfRange(entryOffset, entryOffset + sliceLen))
            }
          }
        }
        if (entries.isEmpty()) return null
        return HuffCdicDecoder(dict1, minCode, maxCode, entries)
      }
    }
  }
}
