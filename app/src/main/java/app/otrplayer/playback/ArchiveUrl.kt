package app.otrplayer.playback

import app.otrplayer.data.Recording

/** The download URL of a recording. A `/` in the file name separates folders and is kept. */
fun archiveUrl(base: String, recording: Recording): String =
    base + encodePath(recording.item) + "/" + encodePath(recording.file)

private fun encodePath(path: String) = buildString {
    for (byte in path.toByteArray()) {
        val c = (byte.toInt() and 0xFF).toChar()
        if (c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c in "-._~/") append(c)
        else append('%').append("%02X".format(c.code))
    }
}
