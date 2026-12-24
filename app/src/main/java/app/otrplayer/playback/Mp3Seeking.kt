package app.otrplayer.playback

import androidx.media3.common.C
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.ForwardingExtractorInput
import androidx.media3.extractor.MpegAudioUtil
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.mp3.Mp3Extractor

/**
 * Reads the few MP3s whose bitrate varies but which have no index. The usual extractor assumes that
 * the first frame's bitrate holds throughout, so it would show the wrong length and resume in the
 * wrong place. This one builds an exact index while reading. A seek ahead then has to load
 * everything before it, which is why other files do not use it.
 */
private class UnindexedVariableMp3Extractor(
    private val mp3: Mp3Extractor = Mp3Extractor(Mp3Extractor.FLAG_ENABLE_INDEX_SEEKING),
) : Extractor by mp3 {
    override fun sniff(input: ExtractorInput): Boolean {
        val head = ByteArray(ID3_HEADER)
        if (!input.peekFully(head, 0, ID3_HEADER, true)) return false
        val tag = id3Size(head)
        input.resetPeekPosition()
        if (tag > 0 && !input.advancePeekPosition(tag, true)) return false
        val start = ByteArray(SNIFF_BYTES)
        var size = 0
        while (size < start.size) {
            val n = input.peek(start, size, start.size - size)
            if (n == C.RESULT_END_OF_INPUT) break
            size += n
        }
        input.resetPeekPosition()
        return isVariableWithoutIndex(start.copyOf(size)) && mp3.sniff(input).also { input.resetPeekPosition() }
    }

    // Media3 builds an index only when it does not know the file's length. Otherwise it assumes a constant bitrate.
    override fun read(input: ExtractorInput, seekPosition: PositionHolder): Int =
        mp3.read(object : ForwardingExtractorInput(input) {
            override fun getLength() = C.LENGTH_UNSET.toLong()
        }, seekPosition)

    private companion object {
        const val SNIFF_BYTES = 32 * 1024 // about four seconds
    }
}

private const val ID3_HEADER = 10

/** The size of the ID3 tag that starts with [head], or 0 if there is none. */
internal fun id3Size(head: ByteArray): Int =
    if (head.size < ID3_HEADER || !head.startsWith("ID3")) 0
    else ID3_HEADER + (6..9).fold(0) { size, i -> (size shl 7) or (head[i].toInt() and 0x7F) }

/** Whether MP3 data, from after any ID3 tag, changes bitrate and has no Xing, Info or VBRI index. */
internal fun isVariableWithoutIndex(data: ByteArray): Boolean {
    val header = MpegAudioUtil.Header()
    var position = 0
    var bitrate = 0
    while (position + 4 <= data.size) {
        val next = position + if (header.setForHeaderData(data.int(position))) header.frameSize else 0
        // Four bytes can look like a header by chance, so the next frame must follow it.
        val real = next > position && (next + 4 > data.size || MpegAudioUtil.getFrameSize(data.int(next)) != C.LENGTH_UNSET)
        if (!real) {
            position++
            continue
        }
        if (bitrate == 0) {
            bitrate = header.bitrate
            val frame = String(data, position, minOf(200, data.size - position), Charsets.ISO_8859_1)
            if (listOf("Xing", "Info", "VBRI").any { it in frame }) return false
        } else if (header.bitrate != bitrate) return true
        position = next
    }
    return false
}

private fun ByteArray.int(at: Int) = (0..3).fold(0) { value, i -> (value shl 8) or (this[at + i].toInt() and 0xFF) }
private fun ByteArray.startsWith(text: String) = text.indices.all { this[it] == text[it].code.toByte() }

val archiveExtractors = ExtractorsFactory {
    arrayOf<Extractor>(UnindexedVariableMp3Extractor()) + DefaultExtractorsFactory().createExtractors()
}
