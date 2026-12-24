package com.nightstand.launcher

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class NowPlaying(val title: String, val artist: String, val art: Bitmap?, val playing: Boolean, val packageName: String = "")

/**
 * Android only lets a notification listener see what is playing, so this is one.
 * It never looks at a notification.
 */
class MediaListener : NotificationListenerService() {
    private var controller: MediaController? = null
    private val sessions by lazy { getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager }
    private val sessionsChanged = MediaSessionManager.OnActiveSessionsChangedListener { follow(it.orEmpty()) }

    private val callback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
        override fun onPlaybackStateChanged(state: PlaybackState?) = publish()
        override fun onSessionDestroyed() = follow(activeSessions())
    }

    override fun onListenerConnected() {
        runCatching { sessions.addOnActiveSessionsChangedListener(sessionsChanged, component(this)) }
            .onFailure { Log.w("Media", "No access to media sessions: ${it.message}") }
        follow(activeSessions())
    }

    override fun onListenerDisconnected() {
        sessions.removeOnActiveSessionsChangedListener(sessionsChanged)
        follow(emptyList())
    }

    private fun activeSessions() =
        runCatching { sessions.getActiveSessions(component(this)) }.getOrDefault(emptyList())

    private fun follow(active: List<MediaController>) {
        val next = active.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: active.firstOrNull()
        controller?.unregisterCallback(callback)
        controller = next
        next?.registerCallback(callback)
        publish()
    }

    private fun publish() {
        val c = controller
        controls = c?.transportControls
        val data = c?.metadata
        val title = data?.getString(MediaMetadata.METADATA_KEY_TITLE)
        state.value = if (data == null || title.isNullOrBlank()) null else NowPlaying(
            title = title,
            artist = data.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty(),
            art = data.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: data.getBitmap(MediaMetadata.METADATA_KEY_ART),
            playing = c.playbackState?.state == PlaybackState.STATE_PLAYING,
            packageName = c.packageName,
        )
    }

    companion object {
        private val state = MutableStateFlow<NowPlaying?>(null)
        val nowPlaying: StateFlow<NowPlaying?> = state.asStateFlow()

        @Volatile private var controls: MediaController.TransportControls? = null

        fun playPause() {
            if (state.value?.playing == true) controls?.pause() else controls?.play()
        }

        fun next() { controls?.skipToNext() }
        fun previous() { controls?.skipToPrevious() }

        fun component(context: Context) = ComponentName(context, MediaListener::class.java)
    }
}
