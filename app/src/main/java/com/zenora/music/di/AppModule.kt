package com.zenora.music.di

import android.content.Context
import androidx.room.Room
import com.google.gson.Gson
import com.zenora.music.BuildConfig
import com.zenora.music.data.local.ZenoraDatabase
import com.zenora.music.data.local.dao.FavoriteDao
import com.zenora.music.data.local.dao.HistoryDao
import com.zenora.music.data.local.dao.CatalogCacheDao
import com.zenora.music.data.local.dao.DownloadDao
import com.zenora.music.data.local.dao.LyricsDao
import com.zenora.music.data.local.dao.PlaybackStateDao
import com.zenora.music.data.local.dao.PlaylistDao
import com.zenora.music.data.local.dao.TrackDao
import com.zenora.music.data.remote.spotify.SpotifyApi
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import java.time.Clock
import java.util.concurrent.TimeUnit
import javax.inject.Named
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): ZenoraDatabase =
        Room.databaseBuilder(context, ZenoraDatabase::class.java, "zenora.db")
            .addMigrations(
                ZenoraDatabase.MIGRATION_1_2,
                ZenoraDatabase.MIGRATION_2_3,
                ZenoraDatabase.MIGRATION_3_4
            )
            .build()

    @Provides
    fun provideTrackDao(db: ZenoraDatabase): TrackDao = db.trackDao()

    @Provides
    fun provideFavoriteDao(db: ZenoraDatabase): FavoriteDao = db.favoriteDao()

    @Provides
    fun provideHistoryDao(db: ZenoraDatabase): HistoryDao = db.historyDao()

    @Provides
    fun providePlaylistDao(db: ZenoraDatabase): PlaylistDao = db.playlistDao()

    @Provides
    fun provideLyricsDao(db: ZenoraDatabase): LyricsDao = db.lyricsDao()

    @Provides
    fun provideCatalogCacheDao(db: ZenoraDatabase): CatalogCacheDao = db.catalogCacheDao()

    @Provides
    fun providePlaybackStateDao(db: ZenoraDatabase): PlaybackStateDao = db.playbackStateDao()

    @Provides
    fun provideDownloadDao(db: ZenoraDatabase): DownloadDao = db.downloadDao()

    @Provides
    @Singleton
    fun provideGson(): Gson = Gson()

    /** Root of the offline cache; uninstall removes it with the app. */
    @Provides
    @Singleton
    @Named("downloadsRoot")
    fun provideDownloadsRoot(@ApplicationContext context: Context): File =
        File(context.filesDir, "media")

    @Provides
    @Singleton
    @ApplicationScope
    fun provideApplicationScope(): CoroutineScope =
        CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Provides
    @Singleton
    fun provideClock(): Clock = Clock.systemUTC()

    @Provides
    @Singleton
    fun provideOkHttp(): OkHttpClient {
        val logging = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BASIC
            else HttpLoggingInterceptor.Level.NONE
        }
        return OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .addInterceptor(logging)
            .build()
    }

    @Provides
    @Singleton
    @Named("spotify")
    fun provideSpotifyRetrofit(okHttp: OkHttpClient, gson: Gson): Retrofit =
        Retrofit.Builder()
            .baseUrl("https://api.spotify.com/v1/")
            .client(okHttp)
            .addConverterFactory(GsonConverterFactory.create(gson))
            .build()

    @Provides
    @Singleton
    fun provideSpotifyApi(@Named("spotify") retrofit: Retrofit): SpotifyApi =
        retrofit.create(SpotifyApi::class.java)

}
