package app.otrplayer

import androidx.test.ext.junit.runners.AndroidJUnit4
import app.otrplayer.data.Availability
import app.otrplayer.data.Catalog
import app.otrplayer.data.CatalogInstaller
import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream

/** Checks the real bundled catalog and how it is installed. */
@RunWith(AndroidJUnit4::class)
class CatalogTest {
    private fun folder(name: String) = File(instrumentation.targetContext.cacheDir, name).apply { deleteRecursively(); mkdirs() }

    @Test fun firstInstallCopiesTheCatalogOnce() {
        val dir = folder("install1")
        var copies = 0
        val installer = CatalogInstaller(dir, "aaaaaaaaaaaaaaaaaaaa") { copies++; ByteArrayInputStream("one".toByteArray()) }
        assertEquals("one", installer.install().readText())
        assertEquals("one", installer.install().readText())
        assertEquals(1, copies)
    }

    @Test fun aNewVersionReplacesTheOld() {
        val dir = folder("install2")
        val old = CatalogInstaller(dir, "aaaaaaaaaaaaaaaaaaaa") { ByteArrayInputStream("one".toByteArray()) }.install()
        val new = CatalogInstaller(dir, "bbbbbbbbbbbbbbbbbbbb") { ByteArrayInputStream("two".toByteArray()) }.install()
        assertEquals("two", new.readText())
        assertFalse(old.exists())
        assertEquals(listOf(new), dir.listFiles()!!.toList())
    }

    @Test fun anInterruptedCopyIsNotUsed() {
        val dir = folder("install3")
        val failing = object : InputStream() {
            var n = 0
            override fun read(): Int = if (n++ < 100) 65 else throw IOException("interrupted")
        }
        assertTrue(runCatching { CatalogInstaller(dir, "aaaaaaaaaaaaaaaaaaaa") { failing }.install() }.isFailure)
        val installed = CatalogInstaller(dir, "aaaaaaaaaaaaaaaaaaaa") { ByteArrayInputStream("whole".toByteArray()) }.install()
        assertEquals("whole", installed.readText())
        assertEquals(1, dir.listFiles()!!.size)
    }

    @Test fun showsAreSortedWithoutArticles() {
        val all = catalog.shows(includeWithoutAudio = true)
        assertEquals(2296, all.size)
        fun at(name: String) = all.indexOfFirst { it.name == name }.also { assertTrue(name, it >= 0) }
        assertTrue(at("The Lone Ranger") > at("Lights Out!") && at("The Lone Ranger") < at("Lux Radio Theater"))
        assertTrue(at("Bob Burns Show, The") > at("Bob and Ray") && at("Bob Burns Show, The") < at("Bob Crosby's Music Shop"))
        val playable = catalog.shows(includeWithoutAudio = false)
        assertTrue(playable.isNotEmpty() && playable.all { it.playableCount > 0 })
        assertEquals(all.filter { it.playableCount > 0 }, playable)
    }

    @Test fun searchFindsWordBeginnings() {
        val hitch = catalog.search("hitch", playableOnly = true)
        assertTrue(hitch.episodes.any { it.showName == "Suspense" && it.title == "The Hitch-Hiker" })
        assertTrue(hitch.episodes.all { it.playable })
        for (text in listOf("duffys", "duffy's", "DUFFY’S tav")) {
            assertTrue(text, catalog.search(text, false).shows.any { it.name == "Duffy's Tavern" })
        }
        val none = catalog.search("zzqxv", false)
        assertTrue(none.shows.isEmpty() && none.episodes.isEmpty())
        val odd = catalog.search("\"* OR -", false)
        assertTrue(odd.episodes.size <= 200)
        assertTrue(catalog.search("the", true).let { it.episodes.size == 200 && it.moreEpisodes })
    }

    @Test fun episodesAndRecordings() {
        val show = catalog.shows(false).single { it.name == "Gunsmoke" }
        val episodes = catalog.episodes(show.key)
        assertEquals(show.episodeCount, episodes.size)
        assertEquals(show.playableCount, episodes.count { it.playable })
        assertEquals(episodes.map { it.position }.sorted(), episodes.map { it.position })
        val byEpisode = catalog.showRecordings(show.key)
        assertEquals(episodes.filter { it.playable }.map { it.key }.toSet(), byEpisode.keys)
        val several = byEpisode.entries.first { it.value.size > 1 }
        assertEquals(several.value, catalog.recordings(several.key))

        val playable = episodes.filter { it.playable }
        val gap = playable.zipWithNext().first { (a, b) -> b.position > a.position + 1 }
        assertEquals(gap.second, catalog.nextPlayable(gap.first))
        assertEquals(gap.first, catalog.previousPlayable(gap.second))
        assertNull(catalog.nextPlayable(playable.last()))
        assertNull(catalog.previousPlayable(playable.first()))
        assertEquals(mapOf(show.key to playable.size), catalog.countPlayable(episodes.map { it.key }))
        assertEquals(episodes.size, catalog.episodesByKey(episodes.map { it.key } + "nothing").size)
    }

    @Test fun availabilityAndPartialDates() {
        val all = catalog.shows(true).filter { it.playableCount in 1..60 }.take(40).flatMap { catalog.episodes(it.key) }
        assertEquals(Availability.entries.toSet(), all.map { it.availability }.toSet())
        assertTrue(all.any { it.dateText.endsWith("-xx") })
        assertTrue(all.filter { it.playable }.all { catalog.recordings(it.key).isNotEmpty() })
        assertNull(catalog.episode("nothing"))
        assertNull(catalog.show("nothing"))
    }

    companion object {
        private val catalog by lazy {
            val context = instrumentation.targetContext
            val dir = File(context.cacheDir, "real-catalog").apply { deleteRecursively() }
            Catalog(CatalogInstaller(dir, BuildConfig.CATALOG_HASH) { context.assets.open("catalog.db") }.install())
        }
        @JvmStatic @AfterClass fun close() = catalog.close()
    }
}
