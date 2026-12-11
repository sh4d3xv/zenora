/*
 * ZENORA — GPL-3.0
 * Keeps the process alive while a download runs. The manager owns the work;
 * this only starts and stops the foreground service, so tests can use a no-op.
 */
package com.zenora.music.data.download

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

interface DownloadNotifier {
    fun started()
    fun finished()
}

@Singleton
class AndroidDownloadNotifier @Inject constructor(
    @ApplicationContext private val context: Context
) : DownloadNotifier {

    override fun started() {
        // A background start is refused on Android 12+; the download still runs
        // in-process, it just loses the foreground guarantee.
        runCatching {
            ContextCompat.startForegroundService(
                context,
                Intent(context, DownloadService::class.java)
            )
        }
    }

    override fun finished() {
        runCatching { context.stopService(Intent(context, DownloadService::class.java)) }
    }
}
