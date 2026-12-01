package com.example.drive

import android.content.Context
import android.content.Intent
import android.content.IntentSender
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.tasks.await

object DriveTokenCache {
  @Volatile
  var accessToken: String? = null

  fun clear() {
    accessToken = null
  }
}

object DriveAuthHelper {
  private const val SCOPE_DRIVE_READONLY = "https://www.googleapis.com/auth/drive.readonly"

  suspend fun tryAcquireSilentToken(context: Context): String? =
    runCatching {
      val authRequest =
        AuthorizationRequest.builder()
          .setRequestedScopes(listOf(Scope(SCOPE_DRIVE_READONLY)))
          .build()
      val result = Identity.getAuthorizationClient(context).authorize(authRequest).await()
      if (!result.hasResolution()) {
        result.accessToken?.takeIf { it.isNotBlank() }?.also { DriveTokenCache.accessToken = it }
      } else {
        null
      }
    }.getOrNull()

  fun requestDriveAuthorization(
    context: Context,
    onTokenReady: (String) -> Unit,
    onResolutionRequired: (IntentSender) -> Unit,
    onError: (String) -> Unit,
  ) {
    val authRequest =
      AuthorizationRequest.builder()
        .setRequestedScopes(listOf(Scope(SCOPE_DRIVE_READONLY)))
        .build()

    Identity.getAuthorizationClient(context)
      .authorize(authRequest)
      .addOnSuccessListener { result ->
        if (result.hasResolution()) {
          val pendingIntent = result.pendingIntent
          if (pendingIntent != null) {
            onResolutionRequired(pendingIntent.intentSender)
          } else {
            onError("Không thể mở hộp thoại cấp quyền Google Drive.")
          }
        } else {
          val token = result.accessToken
          if (!token.isNullOrBlank()) {
            DriveTokenCache.accessToken = token
            onTokenReady(token)
          } else {
            onError("Không nhận được mã truy cập Google Drive.")
          }
        }
      }
      .addOnFailureListener { e ->
        onError(
          e.localizedMessage
            ?: "Không thể kết nối quyền Google Drive. Vui lòng kiểm tra cấu hình Google Play Services.",
        )
      }
  }

  fun extractTokenFromResolutionIntent(
    context: Context,
    data: Intent?,
    onTokenReady: (String) -> Unit,
    onError: (String) -> Unit,
  ) {
    if (data == null) {
      onError("Đã hủy cấp quyền Google Drive.")
      return
    }
    try {
      val result = Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(data)
      val token = result.accessToken
      if (!token.isNullOrBlank()) {
        DriveTokenCache.accessToken = token
        onTokenReady(token)
      } else {
        onError("Chưa nhận được quyền truy cập Google Drive.")
      }
    } catch (e: Exception) {
      onError(e.localizedMessage ?: "Không thể hoàn tất cấp quyền Google Drive.")
    }
  }
}
