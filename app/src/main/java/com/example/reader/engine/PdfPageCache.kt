package com.example.reader.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.Build
import android.os.ParcelFileDescriptor
import android.system.Os
import android.system.OsConstants
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File
import java.io.FileOutputStream

class PdfPageRenderer private constructor(
  private val fileDescriptor: ParcelFileDescriptor,
) : Closeable {
  private val renderer: PdfRenderer = PdfRenderer(fileDescriptor)
  private val renderMutex = Mutex()

  private val maxCacheKb = (Runtime.getRuntime().maxMemory() / 1024L / 8L).toInt().coerceIn(8192, 32768)
  private val cache =
    object : LruCache<String, Bitmap>(maxCacheKb) {
      override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

  val pageCount: Int
    get() = renderer.pageCount

  suspend fun renderPage(pageIndex: Int, targetWidthPx: Int): Bitmap? {
    if (pageIndex < 0 || pageIndex >= renderer.pageCount) return null
    val clampedWidth = targetWidthPx.coerceIn(360, 1440)
    val key = "${pageIndex}_$clampedWidth"
    cache.get(key)?.let { cached ->
      if (!cached.isRecycled) return cached
    }

    return withContext(Dispatchers.IO) {
      renderMutex.withLock {
        cache.get(key)?.let { cached ->
          if (!cached.isRecycled) return@withLock cached
        }
        renderer.openPage(pageIndex).use { page ->
          val aspect = page.height.toFloat() / page.width.toFloat().coerceAtLeast(1f)
          val targetHeight = (clampedWidth * aspect).toInt().coerceIn(200, 3200)
          val bitmap = Bitmap.createBitmap(clampedWidth, targetHeight, Bitmap.Config.ARGB_8888)
          val canvas = Canvas(bitmap)
          canvas.drawColor(Color.WHITE)
          page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
          cache.put(key, bitmap)
          bitmap
        }
      }
    }
  }

  override fun close() {
    cache.evictAll()
    runCatching { renderer.close() }
    runCatching { fileDescriptor.close() }
  }

  companion object {
    fun fromFile(file: File): PdfPageRenderer {
      val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
      return PdfPageRenderer(pfd)
    }

    fun fromBytes(bytes: ByteArray, fallbackCacheDir: File? = null): PdfPageRenderer {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
        val rawFd = Os.memfd_create("mucgiay_inmem.pdf", 0)
        try {
          FileOutputStream(rawFd).write(bytes)
          Os.lseek(rawFd, 0L, OsConstants.SEEK_SET)
          val pfd = ParcelFileDescriptor.dup(rawFd)
          return PdfPageRenderer(pfd)
        } finally {
          runCatching { Os.close(rawFd) }
        }
      }
      // API 24-26 fallback: open PFD then unlink file immediately so zero extracted file remains on disk
      val temp = File.createTempFile("inmem_pdf_", ".pdf", fallbackCacheDir)
      temp.writeBytes(bytes)
      val pfd = ParcelFileDescriptor.open(temp, ParcelFileDescriptor.MODE_READ_ONLY)
      temp.delete()
      return PdfPageRenderer(pfd)
    }
  }
}
