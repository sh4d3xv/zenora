/*
 * ZENORA — GPL-3.0
 * Home-screen "now playing" widget.
 *
 * The widget is deliberately self-contained: it renders from a snapshot that
 * PlaybackService writes into private preferences, so a launcher update after
 * process death can still show the last track even before the service starts.
 * Transport buttons are media-button intents aimed at the existing Media3
 * session service, so there is no second playback engine and no controller
 * connection to keep alive inside a BroadcastReceiver.
 */
package com.zenora.music.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.view.KeyEvent
import android.view.View
import android.widget.RemoteViews
import androidx.core.graphics.drawable.toBitmap
import androidx.media3.common.Player
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.zenora.music.MainActivity
import com.zenora.music.R
import com.zenora.music.playback.PlaybackService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Everything the widget needs to draw one frame. */
internal data class MusicWidgetSnapshot(
    val title: String = "",
    val artist: String = "",
    val artwork: String? = null,
    val isPlaying: Boolean = false,
    val hasTrack: Boolean = false
)

class MusicWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val snapshot = load(context)
        appWidgetIds.forEach { widgetId ->
            render(context, appWidgetManager, widgetId, snapshot)
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: android.os.Bundle
    ) {
        render(context, appWidgetManager, appWidgetId, load(context))
    }

    companion object {
        private const val PREFS = "zenora_widget"
        private const val KEY_TITLE = "title"
        private const val KEY_ARTIST = "artist"
        private const val KEY_ARTWORK = "artwork"
        private const val KEY_PLAYING = "playing"
        private const val KEY_HAS_TRACK = "has_track"

        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        /**
         * Called by the playback service whenever the now-playing metadata or
         * transport state changes. Cheap enough to run for every event.
         */
        fun publish(context: Context, player: Player) {
            val metadata = player.currentMediaItem?.mediaMetadata
            val hasTrack = player.currentMediaItem != null
            val snapshot = MusicWidgetSnapshot(
                title = metadata?.title?.toString().orEmpty(),
                artist = metadata?.artist?.toString().orEmpty()
                    .ifBlank { metadata?.albumTitle?.toString().orEmpty() },
                artwork = metadata?.artworkUri?.toString(),
                isPlaying = player.isPlaying,
                hasTrack = hasTrack
            )
            save(context.applicationContext, snapshot)
            updateAll(context.applicationContext)
        }

        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(
                ComponentName(context, MusicWidgetProvider::class.java)
            )
            if (ids.isEmpty()) return
            val snapshot = load(context)
            ids.forEach { render(context, manager, it, snapshot) }
        }

        private fun render(
            context: Context,
            manager: AppWidgetManager,
            widgetId: Int,
            snapshot: MusicWidgetSnapshot
        ) {
            manager.updateAppWidget(widgetId, buildViews(context, snapshot, bitmap = null))

            val artwork = snapshot.artwork
            if (!artwork.isNullOrBlank()) {
                scope.launch {
                    val bitmap = loadArtwork(context, artwork) ?: return@launch
                    // Guard against a slow load landing after the track moved on.
                    val current = load(context)
                    if (current.artwork != artwork) return@launch
                    manager.updateAppWidget(widgetId, buildViews(context, current, bitmap))
                }
            }
        }

        private fun buildViews(
            context: Context,
            snapshot: MusicWidgetSnapshot,
            bitmap: Bitmap?
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_music)
            views.setTextViewText(
                R.id.widget_title,
                snapshot.title.ifBlank { context.getString(R.string.app_name) }
            )
            views.setTextViewText(
                R.id.widget_artist,
                snapshot.artist.ifBlank {
                    if (snapshot.hasTrack) {
                        context.getString(R.string.app_name)
                    } else {
                        context.getString(R.string.widget_nothing_playing)
                    }
                }
            )
            views.setImageViewResource(
                R.id.widget_play,
                if (snapshot.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
            )
            views.setViewVisibility(
                R.id.widget_controls,
                if (snapshot.hasTrack) View.VISIBLE else View.GONE
            )
            // No track: the whole card opens the library instead of pretending
            // there is a transport target.
            views.setOnClickPendingIntent(R.id.widget_root, openApp(context))
            views.setOnClickPendingIntent(
                R.id.widget_previous,
                mediaButton(context, KeyEvent.KEYCODE_MEDIA_PREVIOUS, 1)
            )
            views.setOnClickPendingIntent(
                R.id.widget_play,
                mediaButton(context, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, 2)
            )
            views.setOnClickPendingIntent(
                R.id.widget_next,
                mediaButton(context, KeyEvent.KEYCODE_MEDIA_NEXT, 3)
            )

            when {
                bitmap != null -> views.setImageViewBitmap(R.id.widget_art, bitmap)
                snapshot.artwork.isNullOrBlank() ->
                    views.setImageViewResource(R.id.widget_art, R.drawable.ic_widget_music)
            }
            return views
        }

        private suspend fun loadArtwork(context: Context, url: String): Bitmap? =
            withContext(Dispatchers.IO) {
                runCatching {
                    val request = ImageRequest.Builder(context)
                        .data(url)
                        .size(160, 160)
                        .allowHardware(false)
                        .build()
                    val result = context.imageLoader.execute(request)
                    (result as? SuccessResult)
                        ?.drawable
                        ?.toBitmap(width = 160, height = 160)
                }.getOrNull()
            }

        private fun openApp(context: Context): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            return PendingIntent.getActivity(
                context,
                0,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        }

        /**
         * Media3's MediaSessionService handles ACTION_MEDIA_BUTTON on its own
         * start command, so the widget can drive play/pause/next/previous even
         * when the UI process was not running.
         */
        private fun mediaButton(context: Context, keyCode: Int, requestCode: Int): PendingIntent {
            val intent = Intent(context, PlaybackService::class.java).apply {
                action = Intent.ACTION_MEDIA_BUTTON
                putExtra(
                    Intent.EXTRA_KEY_EVENT,
                    KeyEvent(KeyEvent.ACTION_DOWN, keyCode)
                )
            }
            return PendingIntent.getService(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        }

        private fun save(context: Context, snapshot: MusicWidgetSnapshot) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_TITLE, snapshot.title)
                .putString(KEY_ARTIST, snapshot.artist)
                .putString(KEY_ARTWORK, snapshot.artwork)
                .putBoolean(KEY_PLAYING, snapshot.isPlaying)
                .putBoolean(KEY_HAS_TRACK, snapshot.hasTrack)
                .apply()
        }

        private fun load(context: Context): MusicWidgetSnapshot {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            return MusicWidgetSnapshot(
                title = prefs.getString(KEY_TITLE, "").orEmpty(),
                artist = prefs.getString(KEY_ARTIST, "").orEmpty(),
                artwork = prefs.getString(KEY_ARTWORK, null),
                isPlaying = prefs.getBoolean(KEY_PLAYING, false),
                hasTrack = prefs.getBoolean(KEY_HAS_TRACK, false)
            )
        }
    }
}
