package com.example.reader.engine

import com.example.model.ArchiveEntryItem
import com.example.model.BookFormat
import java.io.File

object ZipArchiveParser {
  fun inspectArchive(zipFile: File): List<ArchiveEntryItem> =
    UnifiedArchiveSource.inspectArchive(zipFile, BookFormat.ZIP)
}
