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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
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
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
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

private sealed interface AppDestination {
    data object Splash : AppDestination
    data object Login : AppDestination
    data object Library : AppDestination
    data class VideoFeed(val sessionId: Int) : AppDestination
}

private class ScopedViewModelStoreOwner : ViewModelStoreOwner {
    override val viewModelStore: ViewModelStore = ViewModelStore()
    fun clear() {
        viewModelStore.clear()
    }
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
    var destination by remember { mutableStateOf<AppDestination>(AppDestination.Splash) }
    var feedSessionId by remember { mutableIntStateOf(0) }
    val context = LocalContext.current

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = {}
    )

    LaunchedEffect(Unit) {
        container.sessionStore.hydrate()
        destination = if (container.sessionStore.currentCookie.isNotBlank()) {
            AppDestination.Library
        } else {
            AppDestination.Login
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
                AppDestination.Splash -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(FlowColors.BgDeep),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = FlowColors.Cyan)
                    }
                }

                AppDestination.Login -> {
                    val loginVm: LoginViewModel = viewModel(
                        factory = simpleFactory { LoginViewModel(container.authManager, container.repository) }
                    )
                    LoginScreen(
                        viewModel = loginVm,
                        onLoginSuccess = { destination = AppDestination.Library }
                    )
                }

                AppDestination.Library -> {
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
                            destination = AppDestination.VideoFeed(feedSessionId)
                        },
                        onLoggedOut = { destination = AppDestination.Login }
                    )
                }

                is AppDestination.VideoFeed -> {
                    // 每个视频流会话拥有独立 ViewModelStore，退出时立刻停止并释放全部 ExoPlayer 实例
                    val feedStoreOwner = remember(screen.sessionId) { ScopedViewModelStoreOwner() }
                    DisposableEffect(feedStoreOwner) {
                        onDispose { feedStoreOwner.clear() }
                    }
                    CompositionLocalProvider(LocalViewModelStoreOwner provides feedStoreOwner) {
                        val feedVm: VideoFeedViewModel = viewModel(
                            key = "feed_${screen.sessionId}",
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
                            onBack = {
                                feedVm.exitAndStop()
                                destination = AppDestination.Library
                            }
                        )
                    }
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
