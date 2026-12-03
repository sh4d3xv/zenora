package com.zenora.music.data.remote.spotify

import com.google.gson.annotations.SerializedName
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Path
import retrofit2.http.Query

data class SpotifyImage(
    val url: String?,
    val width: Int?,
    val height: Int?
)

data class SpotifyArtistRef(
    val id: String?,
    val name: String?
)

data class SpotifyAlbumRef(
    val id: String?,
    val name: String?,
    val images: List<SpotifyImage>?
)

data class SpotifyTrack(
    val id: String?,
    val name: String?,
    @SerializedName("duration_ms") val durationMs: Long?,
    val artists: List<SpotifyArtistRef>?,
    val album: SpotifyAlbumRef?,
    @SerializedName("external_urls") val externalUrls: Map<String, String>?
)

data class SpotifyPlaylist(
    val id: String?,
    val name: String?,
    val description: String?,
    val images: List<SpotifyImage>?,
    val tracks: SpotifyPlaylistTracksRef?,
    val owner: SpotifyOwner?
)

data class SpotifyPlaylistTracksRef(
    val total: Int?
)

data class SpotifyOwner(
    @SerializedName("display_name") val displayName: String?
)

data class SpotifyPlaylistTrack(
    @SerializedName("added_at") val addedAt: String?,
    val track: SpotifyTrack?
)

data class SpotifySavedTrack(
    @SerializedName("added_at") val addedAt: String?,
    val track: SpotifyTrack?
)

data class SpotifyPaging<T>(
    val items: List<T>?,
    val next: String?,
    val total: Int?
)

data class SpotifyUser(
    val id: String?,
    @SerializedName("display_name") val displayName: String?,
    val email: String?,
    val country: String?,
    val product: String?
)

interface SpotifyApi {

    @GET("me")
    suspend fun me(@Header("Authorization") authorization: String): SpotifyUser

    @GET("me/playlists")
    suspend fun playlists(
        @Header("Authorization") authorization: String,
        @Query("limit") limit: Int = 50,
        @Query("offset") offset: Int = 0
    ): SpotifyPaging<SpotifyPlaylist>

    @GET("playlists/{id}/tracks")
    suspend fun playlistTracks(
        @Header("Authorization") authorization: String,
        @Path("id") playlistId: String,
        @Query("limit") limit: Int = 100,
        @Query("offset") offset: Int = 0
    ): SpotifyPaging<SpotifyPlaylistTrack>

    @GET("me/tracks")
    suspend fun savedTracks(
        @Header("Authorization") authorization: String,
        @Query("limit") limit: Int = 50,
        @Query("offset") offset: Int = 0
    ): SpotifyPaging<SpotifySavedTrack>
}
