package com.zenora.music.data.scrobble

import org.junit.Assert.assertEquals
import org.junit.Test

class LastFmSignatureTest {

    @Test
    fun signatureSortsParametersAndAppendsSecret() {
        val signature = LastFmClient.signature(
            params = mapOf(
                "method" to "auth.getToken",
                "api_key" to "abc"
            ),
            secret = "xyz"
        )
        assertEquals("2a379a844d6cae900cab08529c2a183c", signature)
    }

    @Test
    fun signatureIsIndependentOfInsertionOrder() {
        val first = LastFmClient.signature(
            mapOf("b" to "2", "a" to "1"),
            "secret"
        )
        val second = LastFmClient.signature(
            mapOf("a" to "1", "b" to "2"),
            "secret"
        )
        assertEquals(first, second)
    }
}
