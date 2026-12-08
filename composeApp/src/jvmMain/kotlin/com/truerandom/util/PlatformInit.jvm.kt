// jvmMain/.../PlatformInit.jvm.kt
package com.truerandom.util

actual fun initPlatformActions() {
    launchSpotifyApp()
}

// Launch desktop Spotify app for user to tap play
private fun launchSpotifyApp() {
    try {
        // Uses Windows shell to open the spotify: URI scheme for the desktop client
        ProcessBuilder("cmd", "/c", "start", "spotify:").start()
    } catch (e: Exception) {
        e.printStackTrace()
    }
}