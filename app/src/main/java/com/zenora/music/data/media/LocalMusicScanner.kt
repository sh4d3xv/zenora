package com.zenora.music.data.media

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import com.zenora.music.data.local.entity.TrackEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Singleton
class LocalMusicScanner @Inject constructor(
    @ApplicationContext private val context: Context
) {

    suspend fun scan(): List<TrackEntity> = withContext(Dispatchers.IO) {
        val collection = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.TRACK,
            MediaStore.Audio.Media.GENRE,
            MediaStore.Audio.Media.DISPLAY_NAME
        )

        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND " +
            "${MediaStore.Audio.Media.DURATION} > 1000"

        val result = mutableListOf<TrackEntity>()

        runCatching {
            context.contentResolver.query(
                collection,
                projection,
                selection,
                null,
                "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                val trackCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK)
                val genreCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.GENRE)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)

                while (cursor.moveToNext()) {
                    val mediaId = cursor.getLong(idCol)
                    val albumId = cursor.getLong(albumIdCol)
                    val title = cursor.getString(titleCol)
                        ?.takeIf { it.isNotBlank() }
                        ?: cursor.getString(nameCol)?.substringBeforeLast('.')
                        ?: "Untitled"
                    val artist = cursor.getString(artistCol)
                        ?.replace("<unknown>", "")
                        ?.trim()
                        .orEmpty()
                    val album = cursor.getString(albumCol).orEmpty()
                    val genre = cursor.getString(genreCol)?.trim().orEmpty()
                    val duration = cursor.getLong(durationCol)
                    val dateAdded = cursor.getLong(dateCol) * 1000L
                    val trackNumber = cursor.getInt(trackCol)

                    val contentUri = ContentUris.withAppendedId(collection, mediaId)
                    val artworkUri = if (albumId > 0) {
                        ContentUris.withAppendedId(
                            Uri.parse("content://media/external/audio/albumart"),
                            albumId
                        ).toString()
                    } else {
                        null
                    }

                    result += TrackEntity(
                        id = "local:$mediaId",
                        title = title,
                        artist = artist,
                        album = album,
                        durationMs = duration,
                        uri = contentUri.toString(),
                        artworkUri = artworkUri,
                        source = "LOCAL",
                        externalUrl = null,
                        playable = true,
                        dateAdded = dateAdded,
                        trackNumber = trackNumber,
                        genre = genre.ifBlank { null }
                    )
                }
            }
        }

        result
    }
}
