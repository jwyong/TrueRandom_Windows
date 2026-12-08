package com.truerandom.util

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

class EventsUtil {
    // When a track playback has ended
    private val _trackEnded = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val trackEnded: SharedFlow<String> = _trackEnded.asSharedFlow()

    fun emitTrackEnded(trackUri: String) {
        _trackEnded.tryEmit(trackUri)
    }
}