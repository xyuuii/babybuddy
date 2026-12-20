package com.yueming.baby.data

import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MediaCopyTest {
    @get:Rule val folder = TemporaryFolder()
    private val target get() = File(folder.root, "video.mp4")

    @Test
    fun unavailableOrEmptySourceDoesNotReturnAPath() {
        assertNull(copyPickedMedia(target) { null })
        assertNull(copyPickedMedia(target) { ByteArrayInputStream(byteArrayOf()) })
        assertThrows(SecurityException::class.java) {
            copyPickedMedia(target) { throw SecurityException("synthetic expired access") }
        }
        assertTrue(folder.root.listFiles()!!.isEmpty())
    }

    @Test
    fun interruptedReadClosesInputAndRemovesPartialCopy() {
        var closed = false
        val source = object : ByteArrayInputStream(byteArrayOf(1, 2, 3)) {
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (available() == 0) throw IOException("synthetic read failure")
                return super.read(b, off, len)
            }

            override fun close() { closed = true }
        }
        assertThrows(IOException::class.java) { copyPickedMedia(target) { source } }
        assertTrue(closed)
        assertTrue(folder.root.listFiles()!!.isEmpty())
    }

    @Test
    fun closeFailureDoesNotPublishEvenAfterAllBytesWereRead() {
        val source = object : ByteArrayInputStream(byteArrayOf(1, 2, 3)) {
            override fun close() {
                assertFalse(target.exists())
                throw IOException("synthetic close failure")
            }
        }
        assertThrows(IOException::class.java) { copyPickedMedia(target) { source } }
        assertTrue(folder.root.listFiles()!!.isEmpty())
    }

    @Test
    fun failedPublishNeverOverwritesAnExistingFile() {
        target.writeText("keep")
        assertThrows(IOException::class.java) {
            copyPickedMedia(target) { ByteArrayInputStream(byteArrayOf(1, 2, 3)) }
        }
        assertEquals("keep", target.readText())
        assertEquals(listOf(target), folder.root.listFiles()!!.toList())
    }

    @Test
    fun successfulCopyReturnsOnlyTheFinishedPrivateFile() {
        val photo = File(folder.root, "图片.jpg")
        val pixels = byteArrayOf(0, 1, -1, 3)
        val path = copyPickedMedia(photo) { ByteArrayInputStream(pixels) }
        assertEquals(photo.absolutePath, path)
        assertArrayEquals(pixels, photo.readBytes())
        assertEquals(listOf(photo), folder.root.listFiles()!!.toList())
    }

    @Test
    fun largeVideoStreamsInBoundedChunksWithoutAnEarlyFinalFile() {
        val total = 16 * 1024 * 1024 + 17
        var remaining = total
        val source = object : InputStream() {
            override fun read(): Int = error("Expected buffered copy")
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                assertFalse(target.exists())
                assertTrue(len <= 64 * 1024)
                if (remaining == 0) return -1
                val count = minOf(len, remaining)
                b.fill(42, off, off + count)
                remaining -= count
                return count
            }
        }
        assertEquals(target.absolutePath, copyPickedMedia(target) { source })
        assertEquals(0, remaining)
        assertEquals(total.toLong(), target.length())
        assertEquals(listOf(target), folder.root.listFiles()!!.toList())
    }
}
