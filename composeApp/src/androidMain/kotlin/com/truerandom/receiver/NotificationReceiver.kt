package com.truerandom.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

const val ACTION_PREV_TRACK = "ACTION_PREV_TRACK"
const val ACTION_PLAY_TRACK = "ACTION_PLAY_TRACK"
const val ACTION_PAUSE_TRACK = "ACTION_PAUSE_TRACK"
const val ACTION_NEXT_TRACK = "ACTION_NEXT_TRACK"

class NotificationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            // TODO: JAY_LOG - notification actions
//            ACTION_PLAY_TRACK, ACTION_PAUSE_TRACK -> EventsUtil.sendPlayPauseButtonEvent()
//            ACTION_PREV_TRACK -> EventsUtil.sendPrevNextButtonEvent(false)
//            ACTION_NEXT_TRACK -> EventsUtil.sendPrevNextButtonEvent(true)
        }
    }
}
