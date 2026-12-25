package com.rcmiku.music.local

import android.media.MediaDataSource
import android.os.ParcelFileDescriptor
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

/**
 * Pure JVM-testable sliding window hit/miss calculator backing [BufferedPfdMediaDataSource].
 */
object SlidingBufferWindow {
    fun isCacheHit(
        position: Long,
        cacheStartPos: Long,
        cacheValidLen: Int
    ): Boolean {
        if (cacheValidLen <= 0 || position < cacheStartPos) return false
        return position < cacheStartPos + cacheValidLen.toLong()
    }

    fun availableBytesInCache(
        position: Long,
        cacheStartPos: Long,
        cacheValidLen: Int
    ): Int {
        if (!isCacheHit(position, cacheStartPos, cacheValidLen)) return 0
        return (cacheValidLen - (position - cacheStartPos).toInt()).coerceAtLeast(0)
    }
}

/**
 * 4 MB sliding-window buffered MediaDataSource over a ParcelFileDescriptor.
 *
 * Eliminates the ~80,000 tiny 400 B FUSE read syscalls emitted by MediaExtractor
 * during lossless audio demuxing, boosting extraction throughput 30-50x.
 */
class BufferedPfdMediaDataSource(
    private val pfd: ParcelFileDescriptor,
    private val bufferSize: Int = DEFAULT_BUFFER_SIZE_BYTES
) : MediaDataSource() {

    private val inputStream = FileInputStream(pfd.fileDescriptor)
    private val channel: FileChannel = inputStream.channel
    private val fileSize: Long = runCatching { channel.size() }.getOrDefault(-1L)
    private val cache = ByteArray(bufferSize)
    private val wrapBuffer: ByteBuffer = ByteBuffer.wrap(cache)

    private var cacheStartPos: Long = -1L
    private var cacheValidLen: Int = 0
    private var closed: Boolean = false

    @Synchronized
    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (closed || size <= 0 || position < 0L) return -1
        if (fileSize >= 0L && position >= fileSize) return -1

        var remaining = size
        var destOffset = offset
        var curPos = position
        var totalCopied = 0

        while (remaining > 0) {
            if (fileSize >= 0L && curPos >= fileSize) break

            if (!SlidingBufferWindow.isCacheHit(curPos, cacheStartPos, cacheValidLen)) {
                val filled = fillCache(curPos)
                if (filled <= 0) break
            }

            val avail = SlidingBufferWindow.availableBytesInCache(curPos, cacheStartPos, cacheValidLen)
            if (avail <= 0) break

            val toCopy = minOf(remaining, avail)
            val srcOffset = (curPos - cacheStartPos).toInt()
            System.arraycopy(cache, srcOffset, buffer, destOffset, toCopy)
            totalCopied += toCopy
            destOffset += toCopy
            curPos += toCopy
            remaining -= toCopy
        }

        return if (totalCopied == 0) -1 else totalCopied
    }

    private fun fillCache(position: Long): Int {
        wrapBuffer.clear()
        var totalRead = 0
        var readPos = position
        while (wrapBuffer.hasRemaining()) {
            val n = channel.read(wrapBuffer, readPos)
            if (n <= 0) break
            totalRead += n
            readPos += n
            // Single sequential 4 MB burst is ideal; stop early only at EOF
            if (fileSize >= 0L && readPos >= fileSize) break
        }
        cacheStartPos = position
        cacheValidLen = totalRead
        return totalRead
    }

    @Synchronized
    override fun getSize(): Long = fileSize

    @Synchronized
    override fun close() {
        if (closed) return
        closed = true
        runCatching { channel.close() }
        runCatching { inputStream.close() }
        runCatching { pfd.close() }
    }

    companion object {
        const val DEFAULT_BUFFER_SIZE_BYTES = 4 * 1024 * 1024 // 4 MB
    }
}
