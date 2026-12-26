package com.abcccc.maimaiqueue.player.app.ui

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

/** Read a bounded response without InputStream.readNBytes, which requires Android 13. */
internal fun InputStream.readLimitedBytes(limit: Int): ByteArray {
    require(limit >= 0)
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    while (output.size() < limit) {
        val count = read(buffer, 0, minOf(buffer.size, limit - output.size()))
        if (count < 0) return output.toByteArray()
        output.write(buffer, 0, count)
    }
    if (read() != -1) throw IOException("response too large")
    return output.toByteArray()
}
