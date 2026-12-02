package com.example.ui.auth

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.drive.DriveAuthHelper
import com.example.drive.DriveTokenCache
import com.example.network.SyncUserBody
import com.example.network.TruyenApiClient
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private fun resolveDefaultWebClientId(context: Context): String? {
  val resId =
    context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
  if (resId == 0) return null
  return runCatching { context.getString(resId) }.getOrNull()?.takeIf { it.isNotBlank() }
}

private fun safeFirebaseAuth(context: Context): FirebaseAuth? =
  runCatching {
    if (FirebaseApp.getApps(context).isNotEmpty()) Firebase.auth else null
  }.getOrNull()

fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
  val listener = FirebaseAuth.AuthStateListener { auth -> trySend(auth.currentUser) }
  addAuthStateListener(listener)
  awaitClose { removeAuthStateListener(listener) }
}

@Volatile
private var syncedUidInSession: String? = null

fun syncFirebaseUserToTruyenApi(user: FirebaseUser?, scope: CoroutineScope) {
  val current = user ?: return
  val uid = current.uid.trim()
  val email = current.email.orEmpty().trim()
  if (uid.isBlank() || email.isBlank()) return
  if (syncedUidInSession == uid) return
  syncedUidInSession = uid
  scope.launch(Dispatchers.IO) {
    runCatching {
      TruyenApiClient.service.syncGoogleUser(
        SyncUserBody(
          uid = uid,
          email = email,
          display_name = current.displayName,
          avatar_url = current.photoUrl?.toString(),
        )
      )
    }.onFailure { err ->
      syncedUidInSession = null
      Log.w("TruyenApi", "syncGoogleUser failed: ${err.message}")
    }
  }
}

fun attemptAutoSignIn(
  context: Context,
  credentialManager: CredentialManager,
  onAuthSuccess: () -> Unit,
  onUnauthenticated: () -> Unit,
  scope: CoroutineScope,
) {
  val firebaseAuth = safeFirebaseAuth(context)
  if (firebaseAuth == null) {
    onUnauthenticated()
    return
  }
  if (firebaseAuth.currentUser != null) {
    syncFirebaseUserToTruyenApi(firebaseAuth.currentUser, scope)
    onAuthSuccess()
    return
  }
  val clientId =
    resolveDefaultWebClientId(context)
      ?: run {
        onUnauthenticated()
        return
      }
  val googleIdOption =
    GetGoogleIdOption.Builder()
      .setFilterByAuthorizedAccounts(true)
      .setServerClientId(clientId)
      .setAutoSelectEnabled(true)
      .build()
  val request = GetCredentialRequest.Builder().addCredentialOption(googleIdOption).build()
  scope.launch {
    try {
      val cred = credentialManager.getCredential(context, request).credential
      if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
        val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
        firebaseAuth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
        syncFirebaseUserToTruyenApi(firebaseAuth.currentUser, scope)
        onAuthSuccess()
      } else {
        onUnauthenticated()
      }
    } catch (_: Exception) {
      onUnauthenticated()
    }
  }
}

fun onGoogleSignInClicked(
  context: Context,
  credentialManager: CredentialManager,
  onAuthSuccess: () -> Unit,
  onAuthError: (String) -> Unit,
  scope: CoroutineScope,
  onAuthCancelled: () -> Unit = {},
  onFallbackSignIn: (() -> Unit)? = null,
) {
  val firebaseAuth = safeFirebaseAuth(context)
  val clientId = resolveDefaultWebClientId(context)
  if (firebaseAuth == null || clientId == null) {
    onAuthError(
      "Bản APK này chưa kèm cấu hình Firebase/Google (google-services.json). Bạn hãy chọn \"Đọc ngay không cần đăng nhập\" để sử dụng bình thường."
    )
    return
  }
  val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
  val request = GetCredentialRequest.Builder().addCredentialOption(signInOption).build()
  scope.launch {
    try {
      val activityContext = (context as? Activity) ?: context
      val cred = credentialManager.getCredential(activityContext, request).credential
      if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
        val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
        firebaseAuth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
        syncFirebaseUserToTruyenApi(firebaseAuth.currentUser, scope)
        onAuthSuccess()
      } else if (onFallbackSignIn != null) {
        onFallbackSignIn()
      } else {
        onAuthError("Loại thông tin xác thực Google không hợp lệ.")
      }
    } catch (e: GetCredentialCancellationException) {
      Log.w("Auth", "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
      onAuthCancelled()
    } catch (e: Exception) {
      Log.w("Auth", "CredentialManager Google Sign-In failed, attempting legacy fallback", e)
      if (onFallbackSignIn != null) {
        onFallbackSignIn()
      } else {
        onAuthError(e.localizedMessage ?: "Đăng nhập Google thất bại.")
      }
    }
  }
}

@Suppress("DEPRECATION")
fun createLegacyGoogleSignInIntent(
  context: Context,
  requestDriveScope: Boolean = true,
): Intent? {
  val clientId = resolveDefaultWebClientId(context) ?: return null
  val builder =
    GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
      .requestIdToken(clientId)
      .requestEmail()
  if (requestDriveScope) {
    builder.requestScopes(Scope(DriveAuthHelper.SCOPE_DRIVE_READONLY))
  }
  return GoogleSignIn.getClient(context, builder.build()).signInIntent
}

@Suppress("DEPRECATION")
fun handleLegacyGoogleSignInResult(
  context: Context,
  data: Intent?,
  scope: CoroutineScope,
  onAuthSuccess: () -> Unit,
  onAuthError: (String) -> Unit,
  onAuthCancelled: () -> Unit = {},
) {
  val firebaseAuth = safeFirebaseAuth(context)
  if (firebaseAuth == null) {
    onAuthError("Chưa khởi tạo cấu hình Firebase trong bản APK này.")
    return
  }
  scope.launch {
    try {
      val task = GoogleSignIn.getSignedInAccountFromIntent(data)
      val account = task.getResult(ApiException::class.java)
      val idToken = account?.idToken
      if (idToken.isNullOrBlank()) {
        onAuthError("Không nhận được mã xác thực ID Token từ Google.")
        return@launch
      }
      firebaseAuth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()

      val androidAccount = account.account
      if (
        androidAccount != null &&
          GoogleSignIn.hasPermissions(account, Scope(DriveAuthHelper.SCOPE_DRIVE_READONLY))
      ) {
        val driveToken =
          withContext(Dispatchers.IO) {
            runCatching {
                GoogleAuthUtil.getToken(
                  context.applicationContext,
                  androidAccount,
                  "oauth2:${DriveAuthHelper.SCOPE_DRIVE_READONLY}",
                )
              }
              .getOrNull()
          }
        if (!driveToken.isNullOrBlank()) {
          DriveTokenCache.accessToken = driveToken
        }
      }
      syncFirebaseUserToTruyenApi(firebaseAuth.currentUser, scope)
      onAuthSuccess()
    } catch (e: ApiException) {
      when (e.statusCode) {
        12501, CommonStatusCodes.CANCELED -> {
          Log.w("Auth", "Legacy Google Sign-In cancelled (${e.statusCode})")
          onAuthCancelled()
        }
        10 -> {
          Log.e("Auth", "Google Sign-In DEVELOPER_ERROR (10)", e)
          onAuthError(
            "Lỗi cấu hình SHA-1 hoặc OAuth Client Google (Mã 10). Hãy kiểm tra lại google-services.json và khóa ký APK."
          )
        }
        7 -> onAuthError("Không thể kết nối mạng tới Google (Mã 7). Vui lòng kiểm tra Internet.")
        else -> {
          Log.e("Auth", "Legacy Google Sign-In ApiException ${e.statusCode}", e)
          onAuthError(
            e.localizedMessage ?: "Đăng nhập Google thất bại (Mã ${e.statusCode})."
          )
        }
      }
    } catch (e: Exception) {
      Log.e("Auth", "Legacy Google Sign-In failed", e)
      onAuthError(e.localizedMessage ?: "Đăng nhập Google thất bại.")
    }
  }
}

@Suppress("DEPRECATION")
fun signOutUser(
  credentialManager: CredentialManager,
  scope: CoroutineScope,
  context: Context? = null,
  onSignOutComplete: () -> Unit = {},
) {
  scope.launch {
    withContext(NonCancellable) {
      try {
        credentialManager.clearCredentialState(ClearCredentialStateRequest())
      } catch (e: Exception) {
        Log.w("Auth", "Failed to clear credential state: ${e.message}")
      } finally {
        if (context != null) {
          val clientId = resolveDefaultWebClientId(context)
          if (clientId != null) {
            runCatching {
              val gso =
                GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                  .requestIdToken(clientId)
                  .requestEmail()
                  .build()
              GoogleSignIn.getClient(context, gso).signOut().await()
            }
          }
        }
        syncedUidInSession = null
        DriveTokenCache.clear()
        runCatching { Firebase.auth.signOut() }
        onSignOutComplete()
      }
    }
  }
}
