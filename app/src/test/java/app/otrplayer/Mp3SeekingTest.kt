package app.otrplayer

import app.otrplayer.playback.id3Size
import app.otrplayer.playback.isVariableWithoutIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Mp3SeekingTest {
    /** An MPEG-1 layer 3 frame at 44.1 kHz. */
    private fun frame(kbps: Int, text: String = ""): ByteArray {
        val index = listOf(0, 32, 40, 48, 56, 64, 80, 96, 112, 128).indexOf(kbps)
        return ByteArray(144 * kbps * 1000 / 44100).also {
            it[0] = 0xFF.toByte(); it[1] = 0xFB.toByte(); it[2] = (index shl 4).toByte()
            text.toByteArray().copyInto(it, 36)
        }
    }
    private fun frames(vararg kbps: Int) = kbps.map { frame(it) }.reduce(ByteArray::plus)

    @Test fun `a changing bitrate without an index is found`() {
        assertTrue(isVariableWithoutIndex(frames(32, 64, 64, 80)))
        assertTrue(isVariableWithoutIndex(ByteArray(50) + frames(64, 64, 64, 80, 64)))
    }

    @Test fun `constant and indexed files are left alone`() {
        assertFalse(isVariableWithoutIndex(frames(64, 64, 64, 64)))
        for (tag in listOf("Xing", "Info", "VBRI")) assertFalse(isVariableWithoutIndex(frame(64, tag) + frames(32, 80, 64)))
        assertFalse(isVariableWithoutIndex(ByteArray(0)))
        assertFalse(isVariableWithoutIndex(ByteArray(5000)))
    }

    @Test fun `tag size`() {
        assertEquals(10 + 257, id3Size("ID3".toByteArray() + byteArrayOf(3, 0, 0, 0, 0, 2, 1)))
        assertEquals(0, id3Size(ByteArray(10)))
    }
}
