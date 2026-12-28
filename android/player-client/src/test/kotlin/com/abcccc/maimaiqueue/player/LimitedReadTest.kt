package com.abcccc.maimaiqueue.player

import java.io.ByteArrayInputStream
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
    fun handlesShortNetworkReadsWithoutAndroid13Methods() {
        val bytes = "排队状态".repeat(1000).toByteArray()
        val stream = object : ByteArrayInputStream(bytes) {
            override fun readNBytes(len: Int): ByteArray = error("Requires API 33")
            override fun read(buffer: ByteArray, offset: Int, length: Int) =
                super.read(buffer, offset, minOf(3, length))
        }
        assertArrayEquals(bytes, stream.readLimitedBytes(bytes.size))
    }

    @Test
    fun rejectsOversizedResponseAfterOneExtraByte() {
        val input = ByteArray(100).inputStream()
        assertThrows(IOException::class.java) { input.readLimitedBytes(10) }
        assertEquals(89, input.available())
    }
}
