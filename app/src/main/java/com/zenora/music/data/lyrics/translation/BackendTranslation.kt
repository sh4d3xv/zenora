/*
 * ZENORA — GPL-3.0
 * Server-side lyric translation.
 *
 * When the optional ZENORA backend holds the AI/DeepL key, the app sends only
 * the lyric lines and gets translated lines back. Without a backend (or
 * without server keys) the existing per-user key path is used instead.
 */
package com.zenora.music.data.lyrics.translation

import com.zenora.music.data.remote.IntegrationConfig
import com.zenora.music.data.remote.zenora.ZenoraBackendClient
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BackendTranslationService @Inject constructor(
    private val backend: ZenoraBackendClient,
    private val config: IntegrationConfig
) {

    suspend fun isAvailable(): Boolean =
        config.isBackendConfigured && config.capabilities().translation

    suspend fun translate(
        lines: List<String>,
        targetLanguage: String,
        engine: String,
        model: String?
    ): List<String> = backend.translate(lines, targetLanguage, engine, model)
        .getOrElse { error ->
            throw TranslationException(
                error.message ?: "The translation server rejected the request.",
                error
            )
        }
}

/**
 * [LyricsTranslator] backed by the ZENORA server. The engine name is the
 * user's chosen provider (`deepl` / `openai`); the server falls back to the
 * other one if the requested key is not configured.
 */
class ServerLyricsTranslator(
    private val service: BackendTranslationService,
    private val engine: String
) : LyricsTranslator {

    override val id: String = "zenora-server-$engine"

    override val label: String = "ZENORA server"

    override suspend fun translateLines(
        lines: List<String>,
        targetLanguage: String,
        model: String?
    ): List<String> = service.translate(lines, targetLanguage, engine, model)
}
