package com.flow115.app

import com.flow115.app.data.network.M115Crypto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class M115CryptoTest {

    @Test
    fun encodeProducesNonEmptyBase64PayloadAndKey() {
        val result = M115Crypto.encode("abc123pickcode", 1700000000L)
        assertTrue(result.data.isNotBlank())
        assertEquals(32, result.key.size)
    }

    @Test
    fun encodeIsDeterministicForSamePickCodeAndTimestamp() {
        val first = M115Crypto.encode("xyz987", 1730000000L)
        val second = M115Crypto.encode("xyz987", 1730000000L)
        assertEquals(first.data, second.data)
        assertTrue(first.key.contentEquals(second.key))
    }
}
