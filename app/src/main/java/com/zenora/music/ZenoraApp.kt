package com.zenora.music

import android.app.Application
import com.zenora.music.data.scrobble.ScrobbleManager
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class ZenoraApp : Application() {

    @Inject
    lateinit var scrobbleManager: ScrobbleManager

    override fun onCreate() {
        super.onCreate()
        scrobbleManager.start()
    }
}
