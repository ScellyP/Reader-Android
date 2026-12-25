package com.scell.novelreader.redesign

import android.webkit.WebResourceResponse

/**
 * The music player has been removed. These empty members are what MainActivity's page bridge still calls;
 * the page itself never does (audio-player.js, spotify-ui.js and song-download.js are empty stand-ins).
 * This file goes away with the WebView screen.
 */
@Suppress("UNUSED_PARAMETER", "unused")
internal class AudioBackend(private val a: MainActivity) {
    fun warmUp() {}
    fun isBusy(): Boolean = false
    fun stageSong(jobId: String, url: String): Boolean = false
    fun placeSong(jobId: String, path: String, name: String, folder: String): Boolean = false
    fun cancelSongDownload() {}
    fun discardStagedSongs() {}

    fun isNativeActive(): Boolean = false
    fun nativeStateDebug(): String = "none"
    fun pauseNative() {}
    fun onPageFinished() {}
    fun onResume() {}
    fun onMuteChanged(muted: Boolean) {}
    fun connect() {}
    fun release() {}

    fun nativeAudioLoad(path: String, title: String, artist: String, album: String) {}
    fun nativeAudioCrossfade(
        path: String, title: String, artist: String, album: String,
        seconds: Double, outGain: Double, inGain: Double
    ) {}
    fun nativeAudioSyncState() {}
    fun nativeAudioPlay() {}
    fun nativeAudioPause() {}
    fun nativeAudioSeek(seconds: Double) {}
    fun nativeAudioSetVolume(volume: Double) {}
    fun nativeAudioSetBoostDb(db: Double) {}

    fun setSystemVolume(volume: Double) {}
    fun getSystemVolume(): Double = 0.8
    fun isBluetoothAudioConnected(): Boolean = false

    fun runScan() {}
    fun scanNow() {}
    fun scanAtStartup() {}
    fun artworkDataUri(path: String): String = ""
    fun serveAudio(relativePath: String, headers: Map<String, String>): WebResourceResponse? = null
}
