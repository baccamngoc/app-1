package com.example.drive

import com.example.model.BookFormat

enum class DriveBrowseScope(val label: String) {
  MY_DRIVE("Drive của tôi"),
  SHARED_WITH_ME("Được chia sẻ với tôi"),
}

data class DriveFileItem(
  val id: String,
  val name: String,
  val mimeType: String,
  val sizeBytes: Long,
  val isFolder: Boolean,
  val format: BookFormat?,
  val targetId: String? = null,
) {
  val effectiveId: String
    get() = targetId?.takeIf { it.isNotBlank() } ?: id

  val isGoogleDoc: Boolean
    get() = mimeType == "application/vnd.google-apps.document"
}

data class DriveBreadcrumb(
  val folderId: String,
  val title: String,
)
