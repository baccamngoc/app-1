package com.example.drive

import android.content.Context
import android.content.Intent
import android.content.IntentSender
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

object DriveTokenCache {
  @Volatile
  var accessToken: String? = null

  fun clear() {
    accessToken = null
  }
}

@Suppress("DEPRECATION")
object DriveAuthHelper {
  const val SCOPE_DRIVE_READONLY = "https://www.googleapis.com/auth/drive.readonly"

  suspend fun tryAcquireSilentToken(context: Context): String? {
    val identityToken =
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
    if (!identityToken.isNullOrBlank()) return identityToken

    return withContext(Dispatchers.IO) {
      runCatching {
        val account = GoogleSignIn.getLastSignedInAccount(context)
        val androidAccount = account?.account
        if (
          androidAccount != null &&
            GoogleSignIn.hasPermissions(account, Scope(SCOPE_DRIVE_READONLY))
        ) {
          GoogleAuthUtil.getToken(
            context.applicationContext,
            androidAccount,
            "oauth2:$SCOPE_DRIVE_READONLY",
          )
            ?.takeIf { it.isNotBlank() }
            ?.also { DriveTokenCache.accessToken = it }
        } else {
          null
        }
      }.getOrNull()
    }
  }

  fun requestDriveAuthorization(
    context: Context,
    onTokenReady: (String) -> Unit,
    onResolutionRequired: (IntentSender) -> Unit,
    onError: (String) -> Unit,
    onFallbackIntentRequired: ((Intent) -> Unit)? = null,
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
        if (onFallbackIntentRequired != null) {
          val gso =
            GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
              .requestEmail()
              .requestScopes(Scope(SCOPE_DRIVE_READONLY))
              .build()
          onFallbackIntentRequired(GoogleSignIn.getClient(context, gso).signInIntent)
        } else {
          onError(formatDriveAuthError(e))
        }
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
      onError(formatDriveAuthError(e))
    }
  }

  fun extractTokenFromLegacyDriveIntent(
    context: Context,
    data: Intent?,
    scope: CoroutineScope,
    onTokenReady: (String) -> Unit,
    onError: (String) -> Unit,
  ) {
    scope.launch {
      try {
        val account = GoogleSignIn.getSignedInAccountFromIntent(data).getResult(ApiException::class.java)
        val androidAccount = account?.account
        if (androidAccount == null) {
          onError("Không tìm thấy tài khoản Google để cấp quyền Drive.")
          return@launch
        }
        val token =
          withContext(Dispatchers.IO) {
            GoogleAuthUtil.getToken(
              context.applicationContext,
              androidAccount,
              "oauth2:$SCOPE_DRIVE_READONLY",
            )
          }
        if (!token.isNullOrBlank()) {
          DriveTokenCache.accessToken = token
          onTokenReady(token)
        } else {
          onError("Chưa nhận được mã truy cập Google Drive.")
        }
      } catch (e: Exception) {
        onError(formatDriveAuthError(e))
      }
    }
  }

  private fun formatDriveAuthError(e: Exception): String {
    val apiEx = e as? ApiException
    return when (apiEx?.statusCode) {
      10 ->
        "Lỗi xác thực chữ ký ứng dụng với Google Drive (Mã 10). Kiểm tra SHA-1 / OAuth Client trong Google Cloud."
      12501 -> "Đã hủy cấp quyền Google Drive."
      7 -> "Không có kết nối mạng tới Google Drive (Mã 7)."
      else ->
        e.localizedMessage
          ?: "Không thể kết nối quyền Google Drive. Vui lòng kiểm tra cấu hình Google Play Services."
    }
  }
}
