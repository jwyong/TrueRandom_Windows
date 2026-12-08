package com.truerandom

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.truerandom.di.appModule
import com.truerandom.di.platformModule
import com.truerandom.service.TrackService
import com.truerandom.ui.main.MainViewModel
import com.truerandom.util.StandardPermissionsUtil
import kotlinx.coroutines.launch
import org.koin.android.ext.koin.androidContext
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin

class MainActivity : ComponentActivity(), StandardPermissionsUtil.StandardPermissionCallback {
    override fun onCreate(savedInstanceState: Bundle?) {
        // Set transparent top / btm bars (show fonts correctly)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                Color.TRANSPARENT,
                Color.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.light(
                Color.TRANSPARENT,
                Color.TRANSPARENT
            )
        )

        super.onCreate(savedInstanceState)

        if (GlobalContext.getOrNull() == null) {
            startKoin {
                androidContext(this@MainActivity.applicationContext)
                modules(appModule, platformModule)
            }
        }

        setContent {
            val mainViewModel: MainViewModel = koinViewModel()

            // Keeps TrackService updated with the active URI from MainViewModel
            // even when the Activity moves to STOPPED (e.g., phone locked)
            LaunchedEffect(mainViewModel) {
                repeatOnLifecycle(Lifecycle.State.CREATED) {
                    launch {
                        mainViewModel.currentTrackDetails.collect { details ->
                            TrackService.updateCurrentTrackDetails(details)
                        }
                    }
                    launch {
                        mainViewModel.isPlaying.collect { playing ->
                            TrackService.updateIsPlaying(playing)
                        }
                    }
                }
            }

            App(
                mainViewModel = mainViewModel,
                appVersionName = BuildConfig.VERSION_NAME,
                appVersionCode = BuildConfig.VERSION_CODE
            )
        }

        // Get required perms (notifications, etc)
        StandardPermissionsUtil.requestStandardPermissions(this)
    }

    /**
     * Permissions:
     * - notifications for starting foreground service
     **/
    override fun onStandardPermissionsGranted(requestCode: Int) {
        startTrackService()
    }

    override fun onStandardPermissionsDenied(requestCode: Int) {
    }

    private fun startTrackService() {
        val serviceIntent = Intent(this, TrackService::class.java)
        ContextCompat.startForegroundService(this, serviceIntent)
    }
}
