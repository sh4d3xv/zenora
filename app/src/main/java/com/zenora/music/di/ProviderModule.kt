package com.zenora.music.di

import com.zenora.music.data.lyrics.romanization.IcuRomanizer
import com.zenora.music.data.lyrics.romanization.Romanizer
import com.zenora.music.domain.provider.LocalMusicProvider
import com.zenora.music.domain.provider.MusicProvider
import com.zenora.music.domain.provider.SpotifyProvider
import com.zenora.music.domain.provider.YouTubeMusicProvider
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/**
 * Registers the three provider adapters. Adding a provider later only needs a
 * new binding here; the registry and UI consume the set.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class ProviderModule {

    @Binds
    @IntoSet
    abstract fun bindLocalProvider(provider: LocalMusicProvider): MusicProvider

    @Binds
    @IntoSet
    abstract fun bindSpotifyProvider(provider: SpotifyProvider): MusicProvider

    @Binds
    @IntoSet
    abstract fun bindYouTubeMusicProvider(provider: YouTubeMusicProvider): MusicProvider

    @Binds
    abstract fun bindRomanizer(romanizer: IcuRomanizer): Romanizer
}
