package com.example

import android.app.Activity
import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.CloudLibraryRepository
import com.example.data.GUEST_USER_ID
import com.example.data.LibraryRepository
import com.example.data.LocalLibraryRepository
import com.example.model.ReaderThemeMode
import com.example.reader.engine.BookStorageManager
import com.example.ui.auth.authStateFlow
import com.example.ui.auth.syncFirebaseUserToTruyenApi
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.VerticalReaderScreen
import com.example.ui.theme.MucGiayTheme
import com.example.update.AppUpdateManager
import com.example.viewmodel.LibraryViewModel
import com.example.viewmodel.ReaderViewModel
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.flowOf

const val ROUTE_LIBRARY = "library"
const val ROUTE_READER = "reader"

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent { AppContent() }
  }
}

private const val PREFS_NAME = "mucgiay_prefs"
private const val KEY_GUEST_MODE = "guest_mode_enabled"

@Composable
fun AppContent(authOverride: FirebaseAuth? = null) {
  val context = LocalContext.current
  val auth =
    remember(context, authOverride) {
      authOverride
        ?: runCatching {
          if (FirebaseApp.getApps(context).isNotEmpty()) Firebase.auth else null
        }.getOrNull()
    }
  val prefs = remember(context) { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }
  val emptyUserFlow = remember { flowOf<FirebaseUser?>(null) }
  val currentUser by
    (auth?.authStateFlow() ?: emptyUserFlow).collectAsStateWithLifecycle(
      initialValue = auth?.currentUser
    )
  val user = currentUser

  var isGuestMode by remember { mutableStateOf(prefs.getBoolean(KEY_GUEST_MODE, false)) }
  var pendingOpenDriveAfterSignIn by remember { mutableStateOf(false) }

  LaunchedEffect(user?.uid) {
    if (user != null) {
      syncFirebaseUserToTruyenApi(user, this)
      if (isGuestMode) {
        prefs.edit().putBoolean(KEY_GUEST_MODE, false).apply()
        isGuestMode = false
      }
    }
  }

  if (user == null && !isGuestMode) {
    MucGiayTheme(themeMode = ReaderThemeMode.WARM_PAPER) {
      SystemBarsAppearance(isDark = false)
      AuthScreen(
        onAuthSuccess = {
          prefs.edit().putBoolean(KEY_GUEST_MODE, false).apply()
          isGuestMode = false
        },
        onContinueAsGuest = {
          prefs.edit().putBoolean(KEY_GUEST_MODE, true).apply()
          isGuestMode = true
        },
      )
    }
  } else {
    val effectiveUid = user?.uid ?: GUEST_USER_ID
    key(effectiveUid) {
      ReaderAppShell(
        user = user,
        effectiveUid = effectiveUid,
        openDriveOnStart = pendingOpenDriveAfterSignIn && user != null,
        onConsumeOpenDriveOnStart = { pendingOpenDriveAfterSignIn = false },
        onPrepareDriveAfterSignIn = { pendingOpenDriveAfterSignIn = true },
        onSignedOut = {
          pendingOpenDriveAfterSignIn = false
          prefs.edit().putBoolean(KEY_GUEST_MODE, false).apply()
          isGuestMode = false
        },
      )
    }
  }
}

@Composable
private fun ReaderAppShell(
  user: FirebaseUser?,
  effectiveUid: String,
  openDriveOnStart: Boolean,
  onConsumeOpenDriveOnStart: () -> Unit,
  onPrepareDriveAfterSignIn: () -> Unit,
  onSignedOut: () -> Unit,
) {
  val context = LocalContext.current
  val storageManager = remember(context) { BookStorageManager(context.applicationContext) }
  val updateManager = remember(context) { AppUpdateManager(context.applicationContext) }
  val repositoryProvider: (android.app.Application) -> LibraryRepository =
    remember(user?.uid) {
      if (user != null) {
        { app ->
          val databaseId = app.getString(R.string.firestore_database_id)
          CloudLibraryRepository(FirebaseFirestore.getInstance(databaseId))
        }
      } else {
        { app -> LocalLibraryRepository(app) }
      }
    }

  val libraryViewModel: LibraryViewModel =
    viewModel(
      key = "library_$effectiveUid",
      factory =
        viewModelFactory {
          initializer {
            val app = checkNotNull(this[APPLICATION_KEY])
            LibraryViewModel(
              repository = repositoryProvider(app),
              storageManager = storageManager,
              currentUserId = effectiveUid,
              updateManager = updateManager,
            )
          }
        },
    )

  val prefs by libraryViewModel.readerPreferences.collectAsStateWithLifecycle()
  val activeTheme = prefs.parsedThemeMode
  val navController = rememberNavController()

  MucGiayTheme(themeMode = activeTheme) {
    SystemBarsAppearance(isDark = activeTheme.isNight)

    NavHost(navController = navController, startDestination = ROUTE_LIBRARY) {
      composable(ROUTE_LIBRARY) {
        LibraryScreen(
          viewModel = libraryViewModel,
          currentUser = user,
          openDriveOnStart = openDriveOnStart,
          onConsumeOpenDriveOnStart = onConsumeOpenDriveOnStart,
          onPrepareDriveAfterSignIn = onPrepareDriveAfterSignIn,
          onSignedOut = onSignedOut,
          onOpenBook = { bookId -> navController.navigate("$ROUTE_READER/$bookId") },
        )
      }

      composable(
        route = "$ROUTE_READER/{bookId}",
        arguments = listOf(navArgument("bookId") { type = NavType.StringType }),
      ) { backStackEntry ->
        val bookId = backStackEntry.arguments?.getString("bookId").orEmpty()
        val readerViewModel: ReaderViewModel =
          viewModel(
            key = "reader_${effectiveUid}_$bookId",
            factory =
              viewModelFactory {
                initializer {
                  val app = checkNotNull(this[APPLICATION_KEY])
                  ReaderViewModel(
                    appContext = app,
                    repository = repositoryProvider(app),
                    storageManager = storageManager,
                    currentUserId = effectiveUid,
                    bookId = bookId,
                  )
                }
              },
          )

        VerticalReaderScreen(
          viewModel = readerViewModel,
          onNavigateBack = {
            libraryViewModel.refreshStorageAndIndices()
            libraryViewModel.refreshUserRankIfLoaded()
            navController.popBackStack()
          },
        )
      }
    }
  }
}

@Composable
private fun SystemBarsAppearance(isDark: Boolean) {
  val view = LocalView.current
  LaunchedEffect(view, isDark) {
    val window = (view.context as? Activity)?.window ?: return@LaunchedEffect
    val controller = WindowCompat.getInsetsController(window, view)
    controller.isAppearanceLightStatusBars = !isDark
    controller.isAppearanceLightNavigationBars = !isDark
  }
}
