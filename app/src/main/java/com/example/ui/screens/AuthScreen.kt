package com.example.ui.screens

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.ui.auth.attemptAutoSignIn
import com.example.ui.auth.createLegacyGoogleSignInIntent
import com.example.ui.auth.handleLegacyGoogleSignInResult
import com.example.ui.auth.onGoogleSignInClicked
import com.example.ui.theme.LocalReaderPalette

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AuthScreen(
  onAuthSuccess: () -> Unit,
  onContinueAsGuest: () -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember(context) { CredentialManager.create(context) }
  val palette = LocalReaderPalette.current

  var isSigningIn by remember { mutableStateOf(false) }
  var errorMessage by remember { mutableStateOf<String?>(null) }

  val legacySignInLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.StartActivityForResult(),
      onResult = { activityResult ->
        if (activityResult.data == null && activityResult.resultCode != Activity.RESULT_OK) {
          isSigningIn = false
          errorMessage = "Đã hủy chọn tài khoản Google."
        } else {
          handleLegacyGoogleSignInResult(
            context = context,
            data = activityResult.data,
            scope = scope,
            onAuthSuccess = {
              isSigningIn = false
              onAuthSuccess()
            },
            onAuthError = { msg ->
              isSigningIn = false
              errorMessage = msg
            },
            onAuthCancelled = {
              isSigningIn = false
              errorMessage = "Đã hủy chọn tài khoản Google."
            },
          )
        }
      },
    )

  fun launchLegacyGoogleSignIn() {
    val intent = createLegacyGoogleSignInIntent(context, requestDriveScope = true)
    if (intent == null) {
      isSigningIn = false
      errorMessage =
        "Bản APK này chưa kèm cấu hình Firebase/Google (google-services.json). Bạn hãy chọn \"Đọc ngay không cần đăng nhập\" để sử dụng bình thường."
    } else {
      legacySignInLauncher.launch(intent)
    }
  }

  LaunchedEffect(Unit) {
    attemptAutoSignIn(
      context = context,
      credentialManager = credentialManager,
      onAuthSuccess = onAuthSuccess,
      onUnauthenticated = {},
      scope = scope,
    )
  }

  Box(
    modifier =
      Modifier.fillMaxSize()
        .background(
          Brush.verticalGradient(
            colors = listOf(palette.background, palette.surface, palette.background)
          )
        )
        .background(
          Brush.radialGradient(
            colors = listOf(palette.warmGlow, palette.background.copy(alpha = 0f)),
            center = Offset(480f, 220f),
            radius = 780f,
          )
        )
        .safeDrawingPadding()
  ) {
    Column(
      modifier =
        Modifier.fillMaxSize()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 24.dp, vertical = 24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
    ) {
      Column(
        modifier = Modifier.widthIn(max = 500.dp).fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Surface(
          shape = RoundedCornerShape(26.dp),
          color = palette.surface,
          tonalElevation = 3.dp,
          shadowElevation = 4.dp,
          modifier =
            Modifier.fillMaxWidth()
              .border(1.dp, palette.border, RoundedCornerShape(26.dp)),
        ) {
          Box(modifier = Modifier.fillMaxWidth().height(216.dp)) {
            Image(
              painter = painterResource(id = R.drawable.img_empty_bookshelf),
              contentDescription = stringResource(id = R.string.app_name),
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(26.dp)),
            )
            Box(
              modifier =
                Modifier.fillMaxSize()
                  .background(
                    Brush.verticalGradient(
                      colors =
                        listOf(
                          palette.background.copy(alpha = 0.08f),
                          palette.background.copy(alpha = 0.45f),
                          palette.background.copy(alpha = 0.90f),
                        )
                    )
                  )
            )
            Column(
              modifier = Modifier.align(Alignment.BottomStart).padding(20.dp),
            ) {
              Surface(
                color = palette.surface.copy(alpha = 0.92f),
                shape = RoundedCornerShape(50),
                modifier = Modifier.border(1.dp, palette.border, RoundedCornerShape(50)),
              ) {
                Text(
                  text = stringResource(id = R.string.auth_formats_badge),
                  style = MaterialTheme.typography.labelSmall,
                  color = palette.accent,
                  fontWeight = FontWeight.Bold,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
              }
              Spacer(modifier = Modifier.height(8.dp))
              Text(
                text = stringResource(id = R.string.app_name),
                style = MaterialTheme.typography.displayLarge,
                color = palette.textPrimary,
              )
            }
          }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Text(
          text = stringResource(id = R.string.auth_welcome_title),
          style = MaterialTheme.typography.headlineMedium,
          color = palette.textPrimary,
          textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
          text = stringResource(id = R.string.auth_welcome_subtitle),
          style = MaterialTheme.typography.bodyLarge,
          color = palette.textSecondary,
          textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(18.dp))

        FlowRow(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          FeatureBadge(Icons.Rounded.FolderZip, "MOBI • EPUB • ZIP • 7Z")
          FeatureBadge(Icons.AutoMirrored.Rounded.MenuBook, "Máy & Google Drive")
          FeatureBadge(Icons.Rounded.DarkMode, "Giấy ấm & Đêm")
          FeatureBadge(Icons.Rounded.CloudDone, "Đồng bộ dấu trang")
        }

        Spacer(modifier = Modifier.height(24.dp))

        AnimatedVisibility(
          visible = !errorMessage.isNullOrBlank(),
          enter = fadeIn(),
          exit = fadeOut(),
        ) {
          Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
          ) {
            Text(
              text = errorMessage.orEmpty(),
              color = MaterialTheme.colorScheme.onErrorContainer,
              style = MaterialTheme.typography.bodyMedium,
              modifier = Modifier.padding(14.dp),
            )
          }
        }

        Button(
          onClick = {
            errorMessage = null
            isSigningIn = true
            onGoogleSignInClicked(
              context = context,
              credentialManager = credentialManager,
              onAuthSuccess = {
                isSigningIn = false
                onAuthSuccess()
              },
              onAuthError = { msg ->
                isSigningIn = false
                errorMessage = msg
              },
              scope = scope,
              onAuthCancelled = {
                isSigningIn = false
                errorMessage =
                  "Không mở được hộp thoại Google nhanh. Hãy nhấn \"Đăng nhập Google (Chế độ tương thích)\" ngay bên dưới."
              },
              onFallbackSignIn = { launchLegacyGoogleSignIn() },
            )
          },
          enabled = !isSigningIn,
          shape = RoundedCornerShape(16.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = palette.accent,
              contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
          modifier =
            Modifier.fillMaxWidth()
              .height(54.dp)
              .testTag("google_sign_in_button"),
        ) {
          if (isSigningIn) {
            CircularProgressIndicator(
              modifier = Modifier.size(22.dp),
              color = MaterialTheme.colorScheme.onPrimary,
              strokeWidth = 2.5.dp,
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text("Đang kết nối Google…", style = MaterialTheme.typography.labelLarge)
          } else {
            Icon(Icons.AutoMirrored.Rounded.Login, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(10.dp))
            Text(
              text = stringResource(id = R.string.auth_sign_in_google),
              style = MaterialTheme.typography.titleMedium,
            )
          }
        }

        Spacer(modifier = Modifier.height(8.dp))

        TextButton(
          onClick = {
            errorMessage = null
            isSigningIn = true
            launchLegacyGoogleSignIn()
          },
          enabled = !isSigningIn,
          modifier =
            Modifier.fillMaxWidth()
              .heightIn(min = 48.dp)
              .testTag("legacy_google_sign_in_button"),
        ) {
          Text(
            text = "Đăng nhập Google (Chế độ tương thích)",
            style = MaterialTheme.typography.labelLarge,
            color = palette.accent,
          )
        }

        Spacer(modifier = Modifier.height(8.dp))

        OutlinedButton(
          onClick = onContinueAsGuest,
          enabled = !isSigningIn,
          shape = RoundedCornerShape(16.dp),
          modifier =
            Modifier.fillMaxWidth()
              .height(52.dp)
              .testTag("continue_guest_button"),
        ) {
          Text(
            text = "Đọc ngay không cần đăng nhập",
            style = MaterialTheme.typography.titleMedium,
            color = palette.textPrimary,
          )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Text(
          text = "Đọc truyện trên máy & dán link chia sẻ không cần tài khoản. Đăng nhập Google khi muốn duyệt kho Drive cá nhân hoặc đồng bộ tiến độ đọc.",
          style = MaterialTheme.typography.bodySmall,
          color = palette.textSecondary,
          textAlign = TextAlign.Center,
        )
      }
    }
  }
}

@Composable
private fun FeatureBadge(icon: ImageVector, label: String) {
  val palette = LocalReaderPalette.current
  Surface(
    color = palette.surface,
    shape = RoundedCornerShape(50),
    modifier = Modifier.border(1.dp, palette.border, RoundedCornerShape(50)),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = palette.accent,
        modifier = Modifier.size(16.dp),
      )
      Spacer(modifier = Modifier.width(6.dp))
      Text(
        text = label,
        style = MaterialTheme.typography.bodySmall,
        color = palette.textPrimary,
        fontWeight = FontWeight.Medium,
      )
    }
  }
}
