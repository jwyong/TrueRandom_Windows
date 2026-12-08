package com.truerandom.service

import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.IBinder
import android.provider.Settings
import com.truerandom.model.TrackDetails
import com.truerandom.util.EventsUtil
import com.truerandom.util.NotificationUtil
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.android.ext.android.inject

class TrackService : Service() {
    // Dedicated scope for collecting event flows
    private val collectScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    // Dedicated Default scope for all other operations
    private val defaultScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val eventsUtil: EventsUtil by inject()

    /**
     * System media event callback related
     **/
    // TODO: JAY_LOG - tidy up code + improve pause / play logics, permissions, etc
    private var spotifyMediaController: MediaController? = null

    // Media callback - for detecting track playback end
    private val mediaCallback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) {
            state ?: return

            // Get the URI from the controller's current metadata
            val currentMetadata = spotifyMediaController?.metadata
            val trackUri = currentMetadata?.getString(MediaMetadata.METADATA_KEY_MEDIA_ID)
            trackUri ?: return

            // Ignore this callback if trackUri is different
            if (trackUri.isNotBlank() && currentTrackUri?.isNotBlank() == true) {
                if (trackUri != currentTrackUri) {
                    println("callback trackUri = $trackUri, currentTrackUri = $currentTrackUri, ignoring...")
                    return
                }
            }

            val isPaused = state.state == PlaybackState.STATE_PAUSED
            val playbackPosition = state.position

            if (isPaused) {
                println(
                    "TrackService, onPlaybackStateChanged: $currentTrackLabel isPaused = $isPaused, playbackPosition = $playbackPosition"
                )

                // Position == 0, this track is done - play next random track
                if (playbackPosition == 0L) {
                    println(
                        "TrackService: onPlaybackStateChanged - $currentTrackLabel is ending. Trigger next track logic."
                    )

                    // Notify that track has ended
                    eventsUtil.emitTrackEnded(trackUri)

                } else {
                    println(
                        "TrackService: onPlaybackStateChanged - $currentTrackLabel paused."
                    )

                    // Position NOT 0 - just update UI to PAUSED
                    // TODO: JAY_LOG - need to do anything?
                }

            } else {
                // Player changed to PLAY - don't do anything for now
            }
        }
    }

    override fun onCreate() {
        super.onCreate()

        initSpotifyMediaController()

        // OLD CODE
        collectNotificationUiFlowEvent()

        // Show foreground notification
        NotificationUtil.createNotificationChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Start foreground service as normal first
        startForeground(
            NotificationUtil.NOTIFICATION_ID, NotificationUtil.createNotification(
                this, isPlaying, currentTrackLabel
            )
        )

        return START_NOT_STICKY
    }

    override fun onBind(p0: Intent?): IBinder? {
        return null
    }

    /**
     * Spotify media controller
     * - bind this service with spotify package (to get media data for track end detection logics)
     **/

    private fun initSpotifyMediaController() {
        println("TrackService: connectToSpotifyController")

        // Check perms for notification listener service
        if (!isNotificationServiceEnabled()) {
            println("Notification service not enabled - launching settings screen...")

            val intent = Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
        }

        try {
            val mm = getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
            val componentName = ComponentName(this, MediaNotificationListener::class.java)

            // This is the line that throws the SecurityException if not permitted
            val sessions = mm.getActiveSessions(componentName)
            val spotify = sessions.find { it.packageName == "com.spotify.music" }

            if (spotify != null) {
                // If we already have a controller, unregister from it first
                spotifyMediaController?.unregisterCallback(mediaCallback)

                // Assign new controller
                spotifyMediaController = spotify

                // Ensure no duplicate registrations even on the NEW controller
                spotifyMediaController?.unregisterCallback(mediaCallback)
                spotifyMediaController?.registerCallback(mediaCallback)

                println("Successfully bound to Spotify System Events")
            } else {
                println("spotify session is NULL")
            }

        } catch (e: SecurityException) {
            println("SecurityException: Still missing permission! ${e.message}")
        }
    }

    private fun isNotificationServiceEnabled(): Boolean {
        val pkgName = packageName
        val flat = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
        return flat != null && flat.contains(pkgName)
    }

    private fun cleanupSpotifyMediaController() {
        try {
            spotifyMediaController?.let { controller ->
                println("Unregistering mediaCallback and clearing controller...")
                controller.unregisterCallback(mediaCallback)
            }
        } catch (e: Exception) {
            println("Error during media controller cleanup: ${e.message}")
        } finally {
            // Always null out the reference to avoid memory leaks
            spotifyMediaController = null
        }
    }

    // Notification UI - just create a new notification and set to foreground again
    private fun collectNotificationUiFlowEvent() {
        // TODO: JAY_LOG - update notification UI from here or MainVM?
//        collectScope.launch {
//            combine(isPlayingSF, currentTrackLabelSF) { _, _ ->
//                true
//            }.collect {
//                updateNotificationUI()
//            }
//        }
    }

//    private fun updateNotificationUI() {
//        // 1. Re-run the function to get the new Notification object
//        val updatedNotification = NotificationUtil.createNotification(this)
//
//        // 2. Re-issue the notification using the same ID
//        // This updates the existing foreground notification without affecting the service status
//        startForeground(NotificationUtil.NOTIFICATION_ID, updatedNotification)
//    }

    override fun onDestroy() {
        // Stop playing track onDestroy
        println("TrackService, onDestroy: pausing playback...")

        cleanupSpotifyMediaController()

        super.onDestroy()
    }

    companion object {
        // The current trackUri as obtained from common MainVM (SSoT)
        private var currentTrackDetails: TrackDetails? = null
        fun updateCurrentTrackDetails(trackDetails: TrackDetails?) {
            currentTrackDetails = trackDetails
        }

        private var isPlaying: Boolean = false
        fun updateIsPlaying(playing: Boolean?) {
            isPlaying = playing == true
        }

        private val currentTrackUri get() = currentTrackDetails?.trackUri
        private val currentTrackLabel: String get() {
            val artistName = currentTrackDetails?.artistName.orEmpty()
            val trackName = currentTrackDetails?.trackName.orEmpty()

            return "$artistName - $trackName"
        }

//        // Shared prefs
//        private lateinit var securePreferencesRepository: SecurePreferencesRepository
//        fun initSecurePrefs(repo: SecurePreferencesRepository) {
//            securePreferencesRepository = repo
//        }
//
//        // App remote related
//        var mSpotifyAppRemote: SpotifyAppRemote? = null
//
//        // UI
//        private val _isPlayingSF = MutableStateFlow(false)
//        val isPlayingSF: StateFlow<Boolean> = _isPlayingSF.asStateFlow()
//        var isPlaying: Boolean
//            get() = _isPlayingSF.value
//            set(value) {
//                _isPlayingSF.value = value
//            }
//
//        // Label: <trackName> - <trackArtists>
//        private val _currentTrackLabelSF = MutableStateFlow("")
//        val currentTrackLabelSF: StateFlow<String> = _currentTrackLabelSF.asStateFlow()
//        var currentTrackLabel: String
//            get() = _currentTrackLabelSF.value
//            set(value) {
//                _currentTrackLabelSF.value = value
//            }
//
//        var previousTrackUri: String? = null
//
//        private val _currentTrackUriSF = MutableStateFlow<String?>(null)
//        val currentTrackUriSF: StateFlow<String?> = _currentTrackUriSF.asStateFlow()
//        var currentTrackUri: String?
//            get() = _currentTrackUriSF.value
//            set(value) {
//                _currentTrackUriSF.value = value
//            }
//

    }
}