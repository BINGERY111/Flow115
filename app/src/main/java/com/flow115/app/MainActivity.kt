package com.flow115.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.flow115.app.data.update.UpdateNotifier
import com.flow115.app.ui.components.UpdateDialogHost
import com.flow115.app.ui.feed.VideoFeedScreen
import com.flow115.app.ui.feed.VideoFeedViewModel
import com.flow115.app.ui.library.LibraryScreen
import com.flow115.app.ui.library.LibraryViewModel
import com.flow115.app.ui.login.LoginScreen
import com.flow115.app.ui.login.LoginViewModel
import com.flow115.app.ui.theme.Flow115Theme
import com.flow115.app.ui.theme.FlowColors

private enum class AppDestination {
    SPLASH,
    LOGIN,
    LIBRARY,
    VIDEO_FEED
}

class MainActivity : ComponentActivity() {

    private var openUpdateTrigger by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        if (intent?.getBooleanExtra(UpdateNotifier.EXTRA_OPEN_UPDATE, false) == true) {
            openUpdateTrigger += 1
        }

        val container = (application as Flow115App).container

        setContent {
            Flow115Theme {
                Flow115Root(
                    container = container,
                    appContext = applicationContext,
                    openUpdateTrigger = openUpdateTrigger
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(UpdateNotifier.EXTRA_OPEN_UPDATE, false)) {
            openUpdateTrigger += 1
        }
    }
}

@Composable
private fun Flow115Root(
    container: AppContainer,
    appContext: android.content.Context,
    openUpdateTrigger: Int
) {
    var destination by remember { mutableStateOf(AppDestination.SPLASH) }
    var feedSessionId by remember { mutableStateOf(0) }
    val context = LocalContext.current

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = {}
    )

    LaunchedEffect(Unit) {
        container.sessionStore.hydrate()
        destination = if (container.sessionStore.currentCookie.isNotBlank()) {
            AppDestination.LIBRARY
        } else {
            AppDestination.LOGIN
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        container.updateManager.checkForUpdates(
            manual = false,
            forceOpenIfAvailable = openUpdateTrigger > 0
        )
    }

    LaunchedEffect(openUpdateTrigger) {
        if (openUpdateTrigger > 0) {
            container.updateManager.checkForUpdates(manual = true, forceOpenIfAvailable = true)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Crossfade(
            targetState = destination,
            animationSpec = tween(220),
            label = "rootNav"
        ) { screen ->
            when (screen) {
                AppDestination.SPLASH -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(FlowColors.BgDeep),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = FlowColors.Cyan)
                    }
                }

                AppDestination.LOGIN -> {
                    val loginVm: LoginViewModel = viewModel(
                        factory = simpleFactory { LoginViewModel(container.authManager, container.repository) }
                    )
                    LoginScreen(
                        viewModel = loginVm,
                        onLoginSuccess = { destination = AppDestination.LIBRARY }
                    )
                }

                AppDestination.LIBRARY -> {
                    val libraryVm: LibraryViewModel = viewModel(
                        factory = simpleFactory {
                            LibraryViewModel(
                                repository = container.repository,
                                sessionStore = container.sessionStore,
                                playQueueHolder = container.playQueueHolder,
                                videoCacheHolder = container.videoCacheHolder,
                                videoDownloadManager = container.videoDownloadManager
                            )
                        }
                    )
                    LibraryScreen(
                        viewModel = libraryVm,
                        updateManager = container.updateManager,
                        onOpenVideoFeed = {
                            feedSessionId += 1
                            destination = AppDestination.VIDEO_FEED
                        },
                        onLoggedOut = { destination = AppDestination.LOGIN }
                    )
                }

                AppDestination.VIDEO_FEED -> {
                    val feedVm: VideoFeedViewModel = viewModel(
                        key = "feed_$feedSessionId",
                        factory = simpleFactory {
                            VideoFeedViewModel(
                                appContext = appContext,
                                repository = container.repository,
                                sessionStore = container.sessionStore,
                                playQueueHolder = container.playQueueHolder,
                                videoCacheHolder = container.videoCacheHolder,
                                videoDownloadManager = container.videoDownloadManager
                            )
                        }
                    )
                    VideoFeedScreen(
                        viewModel = feedVm,
                        onBack = { destination = AppDestination.LIBRARY }
                    )
                }
            }
        }

        UpdateDialogHost(updateManager = container.updateManager)
    }
}

private inline fun <reified T : ViewModel> simpleFactory(crossinline creator: () -> T): ViewModelProvider.Factory {
    return object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <VM : ViewModel> create(modelClass: Class<VM>): VM = creator() as VM
    }
}
