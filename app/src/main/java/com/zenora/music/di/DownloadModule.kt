package com.zenora.music.di

import com.zenora.music.data.download.AndroidDownloadNotifier
import com.zenora.music.data.download.DownloadNotifier
import com.zenora.music.data.download.DownloadSourceResolver
import com.zenora.music.data.download.DownloadStore
import com.zenora.music.data.download.DownloadTransport
import com.zenora.music.data.download.OkHttpDownloadTransport
import com.zenora.music.data.download.RoomDownloadStore
import com.zenora.music.data.download.YouTubeDownloadSourceResolver
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Interfaces the download queue talks to, bound to their production adapters. */
@Module
@InstallIn(SingletonComponent::class)
abstract class DownloadModule {

    @Binds
    @Singleton
    abstract fun bindDownloadSourceResolver(
        impl: YouTubeDownloadSourceResolver
    ): DownloadSourceResolver

    @Binds
    @Singleton
    abstract fun bindDownloadStore(impl: RoomDownloadStore): DownloadStore

    @Binds
    @Singleton
    abstract fun bindDownloadTransport(impl: OkHttpDownloadTransport): DownloadTransport

    @Binds
    @Singleton
    abstract fun bindDownloadNotifier(impl: AndroidDownloadNotifier): DownloadNotifier
}
