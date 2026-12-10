package com.zenora.music.data.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YouTubeAuthTest {

    private val cookie =
        "SID=abc; HSID=def; SSID=ghi; APISID=jkl; " +
            "SAPISID=SAPISIDVALUE; __Secure-3PSID=xyz; PREF=hl=en"

    @Test
    fun `sha1 matches the published vectors`() {
        assertEquals("da39a3ee5e6b4b0d3255bfef95601890afd80709", YouTubeAuthHeaders.sha1Hex(""))
        assertEquals(
            "a9993e364706816aba3e25717850c26c9cd0d89d",
            YouTubeAuthHeaders.sha1Hex("abc")
        )
    }

    @Test
    fun `authorization pins the SAPISIDHASH format`() {
        assertEquals(
            "SAPISIDHASH 1600000000_c6ea9c632fe30eea157b8a4eacc0c81be55a9ebb",
            YouTubeAuthHeaders.authorization(cookie, timestampSeconds = 1_600_000_000L)
        )
    }

    @Test
    fun `authorization prefers SAPISID then the secure variants`() {
        assertEquals(
            "SAPISIDHASH 1_9e8037a330e1527aff916cc2a1f994fbefd27711",
            YouTubeAuthHeaders.authorization("SAPISID=SAPISIDVALUE", timestampSeconds = 1L)
        )
        val secureOnly = "__Secure-3PAPISID=SAPISIDVALUE; SID=abc"
        assertEquals(
            "SAPISIDHASH 1_9e8037a330e1527aff916cc2a1f994fbefd27711",
            YouTubeAuthHeaders.authorization(secureOnly, timestampSeconds = 1L)
        )
    }

    @Test
    fun `a cookie without an identity cannot be signed`() {
        assertNull(YouTubeAuthHeaders.sapisid("PREF=hl=en; SID=abc"))
        assertNull(YouTubeAuthHeaders.authorization("PREF=hl=en"))
        assertFalse(YouTubeAuthHeaders.looksSignedIn("PREF=hl=en"))
    }

    @Test
    fun `a signed-in cookie needs both SAPISID and SID`() {
        assertTrue(YouTubeAuthHeaders.looksSignedIn(cookie))
        assertFalse(YouTubeAuthHeaders.looksSignedIn("SAPISID=SAPISIDVALUE"))
    }

    @Test
    fun `cookie parsing keeps values with equals signs`() {
        val parsed = YouTubeAuthHeaders.parseCookie("a=1; token=ab==; empty=; novalue")
        assertEquals("ab==", parsed["token"])
        assertEquals("", parsed["empty"])
        assertFalse(parsed.containsKey("novalue"))
    }

    @Test
    fun `account menu yields name, handle and photo`() {
        val raw = """
            {
              "actions": [{
                "openPopupAction": {"popup": {"multiPageMenuRenderer": {
                  "header": {"activeAccountHeaderRenderer": {
                    "accountName": {"runs": [{"text": "Music "}, {"text": "account"}]},
                    "email": {"runs": [{"text": "user@example.invalid"}]},
                    "channelHandle": {"runs": [{"text": "@music"}]},
                    "accountPhoto": {"thumbnails": [{"url": "small"}, {"url": "large"}]}
                  }}
                }}}
              }]
            }
        """.trimIndent()

        val info = YouTubeAccountParser.parse(raw)
        assertEquals("Music account", info?.name)
        assertEquals("user@example.invalid", info?.email)
        assertEquals("@music", info?.channelHandle)
        assertEquals("large", info?.thumbnailUrl)
    }

    @Test
    fun `guest account menu is rejected`() {
        assertNull(YouTubeAccountParser.parse("""{"actions":[]}"""))
        assertNull(YouTubeAccountParser.parse("not json"))
        assertNull(
            YouTubeAccountParser.parse(
                """{"activeAccountHeaderRenderer":{"accountName":{"runs":[{"text":"  "}]}}}"""
            )
        )
    }
}
