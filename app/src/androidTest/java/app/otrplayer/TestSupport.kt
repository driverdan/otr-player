package app.otrplayer

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnitRunner
import app.otrplayer.data.UserData
import app.otrplayer.data.searchText
import app.otrplayer.downloads.Downloads
import kotlinx.coroutines.runBlocking
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

/** Moves the sleep timer's clock ahead, as when the device sleeps. */
@Volatile var clockAheadMs = 0L

/** Gives the app a small made-up catalog, its own files and a local audio server. */
class TestRunner : AndroidJUnitRunner() {
    override fun newApplication(loader: ClassLoader?, name: String?, context: Context?): Application {
        OtrApp.createContainer = {
            AppContainer(it, AppConfig(
                audioBaseUrl = "http://127.0.0.1:${AudioServer.port}/",
                userDatabase = "test-user.db",
                settingsFile = "datastore/test-settings.preferences_pb",
                downloadsName = "test-downloads",
                downloadIndex = "Test",
                clock = { SystemClock.elapsedRealtime() + clockAheadMs },
                catalogFile = { Fixture.catalog(it) },
            ))
        }
        return super.newApplication(loader, name, context)
    }
}

/**
 * Serves silent WAV files. A name ending in `-150s.wav` lasts 150 seconds; names containing
 * `missing` do not exist, and the catalog has no length for `unmeasured`. While [offline], every connection is dropped.
 */
object AudioServer {
    private val socket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    val port get() = socket.localPort
    @Volatile var offline = false
    val requested = CopyOnWriteArrayList<String>()
    private const val RATE = 8000

    init {
        thread(isDaemon = true) { while (true) { val s = socket.accept(); thread(isDaemon = true) { runCatching { s.use(::serve) } } } }
    }

    private fun serve(s: Socket) {
        if (offline) return
        val lines = s.getInputStream().bufferedReader().let { r -> generateSequence { r.readLine()?.ifEmpty { null } }.toList() }
        val name = URLDecoder.decode(lines.first().split(' ')[1].substringAfterLast('/'), "UTF-8")
        requested += name
        val out = s.getOutputStream().buffered()
        if ("missing" in name) {
            out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray()); out.flush(); return
        }
        val seconds = Regex("(\\d+)s\\.wav").find(name)!!.groupValues[1].toInt()
        val data = RATE * seconds
        val header = java.nio.ByteBuffer.allocate(44).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            .put("RIFF".toByteArray()).putInt(36 + data).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(1)
            .putInt(RATE).putInt(RATE).putShort(1).putShort(8).put("data".toByteArray()).putInt(data).array()
        val from = lines.firstNotNullOfOrNull { Regex("(?i)range: bytes=(\\d+)-").find(it) }?.groupValues?.get(1)?.toInt() ?: 0
        val total = 44 + data
        out.write(("HTTP/1.1 ${if (from > 0) "206 Partial Content" else "200 OK"}\r\nContent-Type: audio/wav\r\nAccept-Ranges: bytes\r\n" +
            "Content-Length: ${total - from}\r\nContent-Range: bytes $from-${total - 1}/$total\r\nConnection: close\r\n\r\n").toByteArray())
        var at = from
        if (at < 44) { out.write(header, at, 44 - at); at = 44 }
        val block = ByteArray(8000) { 0x80.toByte() }
        while (at < total) {
            if (offline) return
            val n = minOf(block.size, total - at)
            out.write(block, 0, n)
            at += n
        }
        out.flush()
    }
}

/** The made-up catalog. Episode keys are the show's letter and the episode's position, such as `a3`. */
object Fixture {
    class E(val title: String?, val date: String, val exists: Boolean, vararg val files: String, val number: Int? = null)

    val alpha = listOf(
        E("First Light", "1950-01-01", true, "one-150s.wav", number = 1),
        E("Lost Forever", "1950-01-08", false, number = 2),
        E(null, "1950-01-xx", true, number = 3),
        E("The Hitch-Hiker", "1950-01-22", true, "four a-150s.wav", "four #2-140s.wav", number = 4),
        E("Short One", "1950-xx-xx", false, "short-50s.wav"),
        E("Last Call", "195x-xx-xx", true, "last-150s.wav"),
    )
    val broken = listOf(
        E("Fine", "1951-01-01", true, "fine-150s.wav"),
        E("Withdrawn", "1951-01-08", true, "missing-150s.wav"),
        E("After", "1951-01-15", true, "after-150s.wav"),
    )
    private val shows = listOf(
        Triple("a", "The Alpha Hour", alpha),
        Triple("b", "Broken Show, The", broken),
        Triple("d", "Duffy's Tavern", listOf(E("Archie", "1945-01-01", true, "archie-150s.wav"), E("Long Night", "1945-01-08", true, "long-900s.wav"),
            E("Unmeasured", "1945-01-15", true, "unmeasured-150s.wav"), E("Closing Time", "1945-01-22", true, "closing-150s.wav"))),
        Triple("z", "A Zero Show", listOf(E("Silence", "1940-01-01", true))),
    )

    @Synchronized fun catalog(context: Context): File {
        val file = File(context.cacheDir, "fixture.db")
        SQLiteDatabase.deleteDatabase(file)
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            listOf(
                "CREATE TABLE shows (id INTEGER PRIMARY KEY, key TEXT, name TEXT, sort_name TEXT, episode_count INTEGER, playable_count INTEGER)",
                "CREATE TABLE episodes (id INTEGER PRIMARY KEY, key TEXT, show_id INTEGER, position INTEGER, episode_number INTEGER, title TEXT, date_text TEXT, known_to_exist INTEGER, playable INTEGER)",
                "CREATE TABLE recordings (id INTEGER PRIMARY KEY, episode_id INTEGER, rank INTEGER, item TEXT, file TEXT, duration_ms INTEGER, size INTEGER)",
                "CREATE VIRTUAL TABLE show_search USING fts4(content=\"\", name)",
                "CREATE VIRTUAL TABLE episode_search USING fts4(content=\"\", title)",
            ).forEach(db::execSQL)
            var id = 0
            shows.forEachIndexed { s, (key, name, episodes) ->
                val sort = name.lowercase().removePrefix("the ").removePrefix("a ").removeSuffix(", the")
                db.execSQL("INSERT INTO shows VALUES (?,?,?,?,?,?)", arrayOf<Any>(s, key, name, sort, episodes.size, episodes.count { it.files.isNotEmpty() }))
                db.execSQL("INSERT INTO show_search(docid, name) VALUES (?,?)", arrayOf<Any>(s, searchText(name)))
                episodes.forEachIndexed { i, e ->
                    id++
                    db.execSQL("INSERT INTO episodes VALUES (?,?,?,?,?,?,?,?,?)",
                        arrayOf<Any?>(id, "$key${i + 1}", s, i + 1, e.number, e.title, e.date, if (e.exists) 1 else 0, if (e.files.isEmpty()) 0 else 1))
                    db.execSQL("INSERT INTO episode_search(docid, title) VALUES (?,?)", arrayOf<Any>(id, searchText(e.title.orEmpty())))
                    e.files.forEachIndexed { rank, file ->
                        val seconds = Regex("(\\d+)s").find(file)!!.groupValues[1].toLong()
                        db.execSQL("INSERT INTO recordings(episode_id, rank, item, file, duration_ms, size) VALUES (?,?,?,?,?,?)",
                            arrayOf<Any?>(id, rank, "set-$key", file, if ("unmeasured" in file) null else seconds * 1000, seconds * 8000 + 44))
                    }
                }
            }
        }
        return file
    }
}

val instrumentation get() = InstrumentationRegistry.getInstrumentation()
val app: AppContainer get() = instrumentation.targetContext.container
val downloads: Downloads get() = onMain { app.downloads }

fun <T> onMain(block: () -> T): T {
    var result: Result<T>? = null
    instrumentation.runOnMainSync { result = runCatching(block) }
    return result!!.getOrThrow()
}

fun waitFor(what: String, seconds: Int = 20, condition: () -> Boolean) {
    val end = System.currentTimeMillis() + seconds * 1000
    while (!condition()) {
        check(System.currentTimeMillis() < end) { "Timed out waiting for $what" }
        Thread.sleep(50)
    }
}

fun <T> library(block: suspend app.otrplayer.data.Library.() -> T): T = runBlocking { app.library.block() }

/** Returns everything to how a new installation would be. */
fun resetApp() {
    AudioServer.offline = false
    clockAheadMs = 0
    app.progress.ignoring = true
    waitFor("the player to stop") {
        onMain { app.player.connect(); app.player.stop(); app.player.connected } && app.player.nowPlaying.value == null
    }
    onMain { app.sleepTimer.cancel(); app.playbackProblem.value = null }
    val d = downloads
    waitFor("downloads to clear") {
        onMain { d.items.value.keys.forEach(d::remove) }
        d.items.value.isEmpty()
    }
    runBlocking {
        app.progress.flush()
        app.library.restore(UserData(emptyList(), emptyList(), emptyList()))
        app.settings.setSpeed(1f); app.settings.setContinuousPlay(true)
        app.settings.setDownloadOnMetered(false); app.settings.setShowAllShows(false)
    }
    app.progress.ignoring = false
    AudioServer.requested.clear()
}
