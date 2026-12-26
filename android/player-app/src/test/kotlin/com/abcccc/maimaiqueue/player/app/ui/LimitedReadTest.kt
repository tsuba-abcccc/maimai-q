package com.abcccc.maimaiqueue.player.app.ui

import java.io.IOException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class LimitedReadTest {
    @Test
    fun acceptsShortAndExactResponsesAcrossBufferBoundaries() {
        val bytes = ByteArray(DEFAULT_BUFFER_SIZE + 13) { it.toByte() }
        assertArrayEquals(bytes, bytes.inputStream().readLimitedBytes(bytes.size))
        assertArrayEquals(bytes, bytes.inputStream().readLimitedBytes(bytes.size + 1))
        assertArrayEquals(byteArrayOf(), byteArrayOf().inputStream().readLimitedBytes(0))
    }

    @Test
    fun rejectsOversizedResponseAfterOneExtraByte() {
        val input = ByteArray(100).inputStream()
        assertThrows(IOException::class.java) { input.readLimitedBytes(10) }
        assertEquals(89, input.available())
    }
}
