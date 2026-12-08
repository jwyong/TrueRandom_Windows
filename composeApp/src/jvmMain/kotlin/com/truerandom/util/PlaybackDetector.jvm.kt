package com.truerandom.util

import com.truerandom.api.TrackApiRepository
import com.truerandom.model.PlayerStateResponse
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

class DesktopPlaybackWatcher(
    private val trackApiRepository: TrackApiRepository,
    private val eventsUtil: EventsUtil,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobLock = Any()
    private var checkJob: Job? = null

    /**
     * UI states obtained from mainVM (common layer)
     **/
    @Volatile
    private var currentTrackUri: String? = null

    @Volatile
    private var isPlaying: Boolean = false

    fun updateCurrentTrackUri(uri: String?) {
        currentTrackUri = uri
    }

    fun updateIsPlaying(playing: Boolean) {
        isPlaying = playing
    }

    fun start(accessToken: String, trackUri: String) {
        synchronized(jobLock) {
            checkJob?.cancel()
            checkJob = scope.launch {
                recursivePlaybackEndCheck(accessToken, trackUri)
            }
        }
    }

    fun stop() {
        synchronized(jobLock) {
            checkJob?.cancel()
            checkJob = null
        }
    }

    private suspend fun recursivePlaybackEndCheck(accessToken: String, trackUri: String) {
        // 1. Get the current state once to find out the duration
        println("recursivePlaybackEndCheck: starting to check player state...")
        val state = trackApiRepository.getPlayerState(accessToken)
        println("Player state: $state")

        val duration = state?.item?.durationMs ?: return
        val progress = state.progressMs

        // 2. Calculate "Safe Sleep"
        var timeToWait = (duration - progress) - 5000
        println("Time to wait: $timeToWait ms")

        if (timeToWait > 0) {
            // Delay max 1 min before next check
            if (timeToWait > 60000) {
                timeToWait = 60000
                println("Time to wait capped at 1 min: $timeToWait ms")
            }

            delay(timeToWait.milliseconds)
        }

        // Get fresh accessToken and state again after delay
        println("Waited $timeToWait, verifying playerState for $trackUri...")
        checkPlayerState(accessToken, trackUri, false)
    }

    // Check playerState of trackUri and do trackEnd actions accordingly
    private suspend fun checkPlayerState(
        accessToken: String,
        trackUri: String,
        isFirstCheck: Boolean
    ): PlayerStateResponse? {
        val state = trackApiRepository.getPlayerState(accessToken)
        println("Player state: $state")

        if (state != null) {
            // For first check, just return the response to process
            if (isFirstCheck) return state

            // For recursive check, check if track has ended
            if (!state.isPlaying && state.progressMs == 0L) {
                // Paused at progress 0 - check if track did play and has now ended
                if (currentTrackUri == trackUri) {
                    // This track has been played before - means track has ended
                    println("Track ended - playing next random...")

                    eventsUtil.emitTrackEnded(trackUri)
                } else {
                    // This track has NOT been played before - do nothing
                    println("Track has not been played before - do nothing...")
                }

            } else {
                // Still playing - update currentTrackUri to indicate already played once
                currentTrackUri = trackUri

                // Check remaining time to determine playbackEnd
                val remaining = (state.item?.durationMs ?: 0) - state.progressMs
                println("Remaining time: $remaining ms")

                if (remaining <= 5000) {
                    // Near end - just delay then play next random
                    val delayWithBuffer = remaining + 1000
                    println("Near end - playing next track after $delayWithBuffer ms")

                    delay(delayWithBuffer.milliseconds)

                    eventsUtil.emitTrackEnded(trackUri)

                } else {
                    // Still far from end - reschedule check
                    println("Still far from end - reschedule check...")
                    recursivePlaybackEndCheck(accessToken, trackUri)
                }
            }
        } else {
            println("PlayerState is null.")
        }

        return state
    }
}

internal object DesktopPlaybackController {
    @Volatile
    var watcher: DesktopPlaybackWatcher? = null
}

actual fun startPlaybackDetection(accessToken: String, trackUri: String) {
    println("Scheduling playback end check for $trackUri...")
    DesktopPlaybackController.watcher?.start(accessToken, trackUri)
}

actual fun stopPlaybackDetection() {
    println("Stopping playback end check...")
    DesktopPlaybackController.watcher?.stop()
}