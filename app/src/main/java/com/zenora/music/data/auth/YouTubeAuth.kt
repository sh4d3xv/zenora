package com.zenora.music.data.auth

import java.security.MessageDigest

/**
 * One signed-in YouTube Music account.
 *
 * The session is the cookie jar the official web player itself uses. No OAuth
 * client, API key or secret is involved: the user signs in on Google's own page
 * inside the app and the resulting cookies stay encrypted on the device.
 */
data class YouTubeSession(
    val cookie: String,
    val accountName: String,
    val authUser: String = "0",
    val visitorData: String? = null,
    val channelHandle: String? = null
)

/**
 * Builds the request headers an authenticated InnerTube call needs.
 *
 * YouTube's web client authenticates its own JSON calls with `SAPISIDHASH`:
 * `SHA1("<seconds> <SAPISID> <origin>")` prefixed by the timestamp. Everything
 * here is pure so the format can be pinned by unit tests.
 */
object YouTubeAuthHeaders {

    const val ORIGIN = "https://music.youtube.com"

    /** Cookie fields that carry the signed-in identity, newest name first. */
    private val IDENTITY_COOKIES = listOf("SAPISID", "__Secure-3PAPISID", "__Secure-1PAPISID")

    fun sha1Hex(value: String): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    /** Parses a `Cookie:` header into name → value without any decoding. */
    fun parseCookie(cookie: String): Map<String, String> =
        cookie.split(';')
            .mapNotNull { part ->
                val trimmed = part.trim()
                if (trimmed.isEmpty()) return@mapNotNull null
                val separator = trimmed.indexOf('=')
                if (separator <= 0) return@mapNotNull null
                trimmed.substring(0, separator) to trimmed.substring(separator + 1)
            }
            .toMap()

    fun sapisid(cookie: String): String? {
        val parsed = parseCookie(cookie)
        return IDENTITY_COOKIES.firstNotNullOfOrNull { name ->
            parsed[name]?.takeIf { it.isNotBlank() }
        }
    }

    /** True when the cookie jar actually contains a Google identity. */
    fun looksSignedIn(cookie: String): Boolean =
        sapisid(cookie) != null && parseCookie(cookie).containsKey("SID")

    /**
     * `Authorization` value for a request, or null when the cookie has no
     * signing secret. The timestamp is part of the digest, so callers must
     * build this per request rather than caching it.
     */
    fun authorization(cookie: String, timestampSeconds: Long = System.currentTimeMillis() / 1000): String? {
        val secret = sapisid(cookie) ?: return null
        val digest = sha1Hex("$timestampSeconds $secret $ORIGIN")
        return "SAPISIDHASH ${timestampSeconds}_$digest"
    }
}
