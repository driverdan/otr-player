package app.otrplayer

import android.Manifest
import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityOptionsCompat
import app.otrplayer.data.EpisodeDetails
import app.otrplayer.data.Progress
import app.otrplayer.data.Recording
import app.otrplayer.data.Show
import app.otrplayer.data.UserData
import app.otrplayer.downloads.DownloadStatus
import app.otrplayer.playback.NowPlaying
import app.otrplayer.playback.PlayRequest
import app.otrplayer.playback.PlaybackProblem
import app.otrplayer.ui.Actions
import app.otrplayer.ui.DownloadedTitle
import app.otrplayer.ui.LocalActions
import app.otrplayer.ui.MiniPlayer
import app.otrplayer.ui.OtrTheme
import app.otrplayer.ui.RestoreDialog
import app.otrplayer.ui.SectionTitle
import app.otrplayer.ui.SettingsScreen
import app.otrplayer.ui.Tab
import app.otrplayer.ui.TabBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import java.io.File

/** How each appearance of [text] on the screen is laid out and styled. */
private fun ComposeTestRule.layouts(text: String): List<TextLayoutResult> {
    val results = mutableListOf<TextLayoutResult>()
    val nodes = onAllNodesWithText(text, useUnmergedTree = true)
    repeat(nodes.fetchSemanticsNodes().size) { i -> nodes[i].performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) } }
    return results
}

private fun ComposeTestRule.layout(text: String) = layouts(text).single()

class UiTest {
    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule val rules: RuleChain = RuleChain.outerRule(object : ExternalResource() {
        override fun before() {
            instrumentation.uiAutomation.grantRuntimePermission(instrumentation.targetContext.packageName, Manifest.permission.POST_NOTIFICATIONS)
            onMain { app.player.connect() }
            resetApp()
        }
    }).around(compose)

    private val gone = EpisodeDetails("gone", "a", "The Alpha Hour", "Old Title", "1950-02-02", 9)
    private val emptyListening = "Episodes you play and your favorites appear here. Choose an episode under Shows to begin, " +
        "or tap the heart on a show or an episode to add it to your favorites."
    private val favoritesHint = "Tap the heart on a show or an episode to add it here."
    private fun details(key: String) = library { catalog { episode(key)!!.details } }
    private fun text(text: String) = compose.onNodeWithText(text)
    private fun icon(description: String) = compose.onNodeWithContentDescription(description)
    private fun tabNode(name: String) = compose.onAllNodes(hasText(name) and androidx.compose.ui.test.isSelectable()).onFirst()
    private fun tab(name: String) = tabNode(name).performClick()

    private fun await(text: String): SemanticsNodeInteraction {
        compose.waitUntil(10_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        return compose.onAllNodesWithText(text).onFirst()
    }
    private fun awaitGone(text: String) =
        compose.waitUntil(10_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty() }
    private fun awaitIcon(description: String) =
        compose.waitUntil(10_000) { compose.onAllNodesWithContentDescription(description).fetchSemanticsNodes().isNotEmpty() }
    private fun openShow(name: String) { tab("Shows"); await(name).performClick(); await("Only playable") }
    private fun scrollTo(text: String) { compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text)) }

    @Test fun showListStartsWithPlayableShows() {
        tab("Shows")
        await("The Alpha Hour")
        text("Broken Show, The").assertIsDisplayed()
        compose.onAllNodesWithText("4 playable").assertCountEquals(2) // The Alpha Hour and Duffy's Tavern
        text("A Zero Show").assertDoesNotExist()
        text("Only shows with audio").assertIsSelected().performClick()
        await("A Zero Show")
        text("No audio").assertIsDisplayed()
        fun top(name: String) = text(name).fetchSemanticsNode().positionInRoot.y
        assertTrue(top("The Alpha Hour") < top("Broken Show, The") && top("Broken Show, The") < top("Duffy's Tavern"))
    }

    @Test fun episodeListShowsWhatIsKnown() {
        library { setHeard(details("a1"), true) }
        openShow("The Alpha Hour")
        await("1 of 4 playable heard · 6 episodes in all").assertIsDisplayed()
        text("First Light").assertIsDisplayed()
        icon("Heard").assertIsDisplayed()
        text("Not known to survive").assertIsDisplayed()
        text("Untitled episode").assertIsDisplayed()
        text("Jan 1950 · No. 3").assertIsDisplayed()
        text("Survives, but not available here").assertIsDisplayed()
        scrollTo("1950s"); text("1950s").assertIsDisplayed()
        scrollTo("Only playable"); text("Only playable").performClick()
        awaitGone("Lost Forever")
        text("Untitled episode").assertDoesNotExist()
        text("The Hitch-Hiker").assertIsDisplayed()
        text("Short One").assertExists()
    }

    @Test fun tabsRememberTheirPageAndReturnToTheirStart() {
        openShow("The Alpha Hour")
        tab("Listening")
        await(emptyListening)
        tabNode("Listening").assertIsSelected()
        tabNode("Shows").assertIsNotSelected().performClick()
        await("0 of 4 playable heard · 6 episodes in all")
        tabNode("Shows").assertIsSelected()
        tabNode("Listening").assertIsNotSelected()
        tab("Shows")
        await("Broken Show, The").assertIsDisplayed()
    }

    @Test fun searchFindsShowsThenEpisodes() {
        tab("Search")
        val field = compose.onNode(androidx.compose.ui.test.hasSetTextAction())
        field.performTextInput("hitch")
        await("The Hitch-Hiker").assertIsDisplayed()
        field.performTextClearance(); field.performTextInput("duffys")
        await("Duffy's Tavern")
        field.performTextClearance(); field.performTextInput("lost")
        await("Nothing playable was found.")
        text("Only playable").performClick()
        await("Lost Forever").assertIsDisplayed()
        field.performTextClearance(); field.performTextInput("zzz")
        await("Nothing was found.").assertIsDisplayed()
    }

    @Test fun episodeDetailsListRecordings() {
        openShow("The Alpha Hour")
        scrollTo("The Hitch-Hiker"); text("The Hitch-Hiker").performClick()
        await("Recordings")
        text("Jan 22, 1950 · No. 4").assertIsDisplayed()
        text("Playable · Not heard").assertIsDisplayed()
        text("four a-150s.wav").assertExists()
        text("four #2-140s.wav").assertExists()
        text("2:30 · 1.2 MB · Default").assertExists()
        text("2:20 · 1.1 MB").assertExists()
        compose.onAllNodesWithText("From archive.org item set-a").assertCountEquals(2)
        text("four #2-140s.wav").performScrollTo().performClick()
        compose.waitUntil(10_000) { app.player.nowPlaying.value?.recordingId == "set-a/four #2-140s.wav" }
        assertEquals("four #2-140s.wav", library { currentState("a4") }!!.recordingFile)
    }

    @Test fun playerControls() {
        openShow("The Alpha Hour")
        text("Start series").performClick()
        compose.waitUntil(15_000) { app.player.nowPlaying.value?.let { it.playing && !it.loading && it.hasNext } == true }
        icon("Pause").performClick()
        awaitIcon("Play")
        compose.onNodeWithTag("mini player").assertIsDisplayed() // the full player did not open
        icon("Play").performClick()
        awaitIcon("Pause")
        compose.onNodeWithTag("mini player").performClick()
        await("First Light").assertIsDisplayed()
        icon("Previous episode").assertIsNotEnabled()
        icon("Position").performSemanticsAction(SemanticsActions.SetProgress) { it(0.4f) }
        compose.waitUntil(10_000) { onMain { app.player.positionMs } >= 60_000 }
        icon("Forward 30 seconds").performClick()
        compose.waitUntil(10_000) { onMain { app.player.positionMs } >= 90_000 }
        icon("Back 15 seconds").performClick()
        compose.waitUntil(10_000) { onMain { app.player.positionMs } in 75_000..89_000 }
        icon("Pause").performClick()
        awaitIcon("Play")
        icon("Play").performClick()
        awaitIcon("Pause")
        text("Speed 1x").performClick(); await("1.25x").performClick()
        await("Speed 1.25x")
        icon("Sleep timer").performClick(); await("30 minutes").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("29:5", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        icon("Sleep timer").performClick(); await("Cancel sleep timer").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("29:", substring = true)).fetchSemanticsNodes().isEmpty() }
        icon("Next episode").performClick()
        await("The Hitch-Hiker").assertIsDisplayed()
        compose.waitUntil(10_000) { app.player.nowPlaying.value?.hasPrevious == true }
        icon("Previous episode").performClick()
        await("First Light").assertIsDisplayed()
    }

    @Test fun failuresAreExplainedAndCanBeRetried() {
        openShow("Broken Show, The")
        text("Withdrawn").performClick()
        await("Play").performClick()
        await("This recording is no longer available on archive.org.")
        compose.onNodeWithTag("mini player").performClick()
        await("Try again").assertIsDisplayed()
    }

    @Test fun listeningShowsStartedAndPlayedEpisodes() {
        await(emptyListening).assertIsDisplayed()
        library {
            saveProgress(details("a1"), Progress.At(61_000)); Thread.sleep(5)
            saveProgress(gone, Progress.At(5_000)); Thread.sleep(5)
            saveProgress(details("a4"), Progress.At(30_000))
            setHeard(details("a2"), true)
            setHeard(gone.copy(episodeKey = "gone2", title = "Old Heard"), true)
        }
        await("Continue listening")
        fun top(text: String) = compose.onNodeWithText(text).fetchSemanticsNode().positionInRoot.y
        assertTrue(top("Stopped at 0:30") < top("Stopped at 0:05") && top("Stopped at 0:05") < top("Stopped at 1:01"))
        text("Lost Forever").assertDoesNotExist()
        library { setHeard(details("a4"), true) }
        awaitGone("Stopped at 0:30")
        scrollTo("Old Heard"); text("Old Heard").assertIsDisplayed()
        scrollTo("History"); scrollTo("The Hitch-Hiker"); text("The Hitch-Hiker").assertExists()
    }

    @Test fun continueSeriesPlaysTheFirstUnheardEpisode() {
        library { setHeard(details("a1"), true); setHeard(details("a2"), true) }
        openShow("The Alpha Hour")
        await("Continue series").performClick()
        compose.waitUntil(15_000) { app.player.nowPlaying.value?.episodeKey == "a4" }
    }

    @Test fun heardIsMarkedByHandEvenWithoutAudio() {
        openShow("The Alpha Hour")
        text("Lost Forever").performClick()
        await("Mark as heard").performClick()
        await("Not known to survive · Heard").assertIsDisplayed()
        text("Mark as not heard").performClick()
        await("Not known to survive · Not heard")
    }

    @Test fun favoritesPersistAndOpen() {
        await(emptyListening).assertIsDisplayed()
        openShow("The Alpha Hour")
        awaitIcon("Add to favorites"); icon("Add to favorites").performClick()
        awaitIcon("Remove from favorites")
        text("First Light").performClick()
        await("Recording")
        icon("Add to favorites").performClick() // the show being a favorite did not change this
        awaitIcon("Remove from favorites")
        compose.activityRule.scenario.recreate()
        awaitIcon("Remove from favorites")
        tab("Listening")
        await("Favorite episodes")
        text("First Light").assertIsDisplayed()
        text("4 playable").assertExists()
    }

    /** Which of [texts] are in the list, in order. It scrolls because they may not all fit on the screen. */
    private fun orderInList(texts: List<String>): List<String> {
        val seen = linkedSetOf<String>()
        var index = 0
        while (seen.size < texts.size) {
            try {
                compose.onNode(hasScrollToIndexAction()).performScrollToIndex(index++)
            } catch (e: IllegalArgumentException) {
                break // the end of the list
            }
            seen += texts.mapNotNull { text ->
                compose.onAllNodesWithText(text).fetchSemanticsNodes().firstOrNull()?.let { text to it.positionInRoot.y }
            }.sortedBy { it.second }.map { it.first }
        }
        return seen.toList()
    }

    /** Waits for [texts] to be in the list in this order. Its sections do not all load at once. */
    private fun assertOrder(vararg texts: String) {
        val expected = texts.toList()
        var order = emptyList<String>()
        try {
            compose.waitUntil(10_000) { orderInList(expected).also { order = it } == expected }
        } catch (e: ComposeTimeoutException) {
            assertEquals(expected, order)
        }
    }

    @Test fun favoritesAreListedBetweenEpisodesInProgressAndHistory() {
        library {
            saveProgress(details("a1"), Progress.At(61_000))
            saveProgress(details("a2"), Progress.Heard)
            setHeard(gone, true)
            setFavorite(details("a1"), true)
            setFavorite(catalog { show("a")!! }, true)
        }
        await("Continue listening")
        await("Favorite shows")
        assertOrder("Continue listening", "Favorite shows", "Favorite episodes", "History", "No longer in the catalog")
        text(favoritesHint).assertDoesNotExist()
        // The favorite in progress is in both lists. Its row in the history has the time it was played instead.
        scrollTo("Continue listening")
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Stopped at 1:01").fetchSemanticsNodes().size == 2 }
    }

    @Test fun favoritesComeFirstWhenNothingIsInProgress() {
        library { saveProgress(details("a2"), Progress.Heard); setFavorite(details("a1"), true) }
        await("Favorite episodes")
        text("Continue listening").assertDoesNotExist()
        text("Favorite shows").assertDoesNotExist()
        text("Favorites").assertDoesNotExist()
        assertOrder("Favorite episodes", "First Light", "History")
    }

    @Test fun favoritesAreExplainedUntilOneIsAdded() {
        library { setHeard(gone, true) } // only a record that is no longer in the catalog
        await(favoritesHint).assertIsDisplayed()
        text("Old Title").assertIsDisplayed()
        library { saveProgress(details("a1"), Progress.At(61_000)); saveProgress(details("a2"), Progress.Heard) }
        await("Continue listening"); await("History")
        assertOrder("Continue listening", "Favorites", "History", "No longer in the catalog")
        library { setFavorite(catalog { show("a")!! }, true) }
        await("Favorite shows")
        text(favoritesHint).assertDoesNotExist()
        text("Favorite episodes").assertDoesNotExist()
    }

    @Test fun whatIsInViewStaysThereWhenASectionIsAddedAbove() {
        val titles = library {
            catalog { shows(true).flatMap { episodes(it.key) } }.onEach { setFavorite(it.details, true) }.mapNotNull { it.title }
        }
        await("Favorite episodes")
        val list = compose.onNode(hasScrollToIndexAction())
        fun scrolled() = list.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()
        list.performScrollToIndex(5)
        val title = titles.first { compose.onAllNodesWithText(it).fetchSemanticsNodes().isNotEmpty() && text(it).isDisplayed() }
        val top = text(title).getUnclippedBoundsInRoot().top
        val before = scrolled()
        library { saveProgress(gone, Progress.At(61_000)) }
        compose.waitUntil(10_000) { scrolled() > before } // more entries above
        assertEquals(top, text(title).getUnclippedBoundsInRoot().top)
        list.performScrollToIndex(0)
        text("Continue listening").assertIsDisplayed()
    }

    @Test fun missingFavoritesCanBeRemoved() {
        library { setFavorite(Show(0, "old", "Old Show", 0, 0), true); setFavorite(gone, true); setFavorite(catalog { show("a")!! }, true) }
        await("Old Show").assertIsDisplayed()
        text("Old Title").assertIsDisplayed()
        compose.onAllNodesWithText("No longer in the catalog").assertCountEquals(2)
        compose.onAllNodesWithContentDescription("Remove from favorites")[1].performClick()
        awaitGone("Old Title")
        icon("Remove from favorites").performClick()
        awaitGone("Old Show")
        await("The Alpha Hour").performClick()
        await("0 of 4 playable heard · 6 episodes in all").assertIsDisplayed()
    }

    private fun assertWeight(weight: FontWeight, texts: Array<out String>) = texts.forEach { text ->
        assertEquals(text, setOf(weight), compose.layouts(text).map { it.layoutInput.style.fontWeight }.toSet())
    }
    private fun assertBold(vararg texts: String) = assertWeight(FontWeight.Bold, texts)
    private fun assertRegular(vararg texts: String) = assertWeight(FontWeight.Normal, texts)

    @Test fun listeningTitlesAreBold() {
        library {
            saveProgress(details("a1"), Progress.At(61_000))
            setFavorite(Show(0, "old", "Old Show", 0, 0), true)
            setFavorite(catalog { show("d")!! }, true)
        }
        await("Old Show"); await("First Light")
        assertBold("First Light", "Old Show", "Duffy's Tavern")
        assertRegular("The Alpha Hour", "Jan 1, 1950 · No. 1", "Stopped at 1:01", "No longer in the catalog", "4 playable")
        fun size(text: String) = compose.layout(text).layoutInput.style.fontSize.value
        assertTrue(size("Favorite shows") > size("Old Show"))
        assertTrue(size("Continue listening") > compose.layouts("First Light").maxOf { it.layoutInput.style.fontSize.value })
    }

    @Test fun titlesMissingFromTheCatalogAreBold() {
        library { setFavorite(gone, true) }
        await("Old Title")
        assertBold("Old Title")
        assertRegular("The Alpha Hour", "Feb 2, 1950 · No. 9", "No longer in the catalog")
    }

    @Test fun showAndSearchTitlesAreBold() {
        tab("Shows")
        await("Duffy's Tavern")
        assertBold("The Alpha Hour", "Duffy's Tavern")
        assertRegular("3 playable")
        text("The Alpha Hour").performClick()
        await("Lost Forever")
        assertBold("First Light", "Lost Forever")
        assertRegular("Jan 1, 1950 · No. 1", "Not known to survive")
        fun color(text: String) = compose.layout(text).layoutInput.style.color
        assertEquals(color("Not known to survive"), color("Lost Forever"))
        assertNotEquals(color("First Light"), color("Lost Forever"))
        tab("Search")
        val field = compose.onNode(androidx.compose.ui.test.hasSetTextAction())
        field.performTextInput("hitch")
        await("The Hitch-Hiker")
        assertBold("The Hitch-Hiker")
        assertRegular("The Alpha Hour", "Jan 22, 1950 · No. 4")
        field.performTextClearance(); field.performTextInput("duffys")
        await("Duffy's Tavern")
        assertBold("Duffy's Tavern")
        assertRegular("4 playable")
    }

    @Test fun downloadTitlesAreBold() {
        openShow("The Alpha Hour")
        text("First Light").performClick()
        await("Download").performScrollTo()
        compose.onNode(hasText("Download") and androidx.compose.ui.test.hasClickAction()).performClick()
        compose.waitUntil(20_000) { app.downloads.items.value.values.any { it.status.name == "COMPLETED" } }
        await("Downloaded · 1.2 MB")
        assertRegular("Downloaded · 1.2 MB") // it takes the title's place here
        tab("Downloads")
        await("1.2 MB used")
        assertBold("First Light")
        assertRegular("The Alpha Hour · Jan 1, 1950", "Downloaded · 1.2 MB")
    }

    private fun awaitLines(count: Int) = compose.waitUntil(10_000) {
        compose.onAllNodesWithTag("row line", useUnmergedTree = true).fetchSemanticsNodes().size == count
    }

    @Test fun linesSeparateFavoriteShows() {
        library { setFavorite(catalog { show("a")!! }, true); setFavorite(catalog { show("d")!! }, true) }
        await("The Alpha Hour"); await("Duffy's Tavern")
        awaitLines(1)
    }

    @Test fun linesSeparateEpisodesInProgressAndHistory() {
        library { saveProgress(details("a1"), Progress.At(61_000)) }
        await("Continue listening"); await("History")
        awaitLines(0) // one row in each
        library { saveProgress(details("a4"), Progress.At(30_000)) }
        awaitLines(2) // two rows in each
    }

    @Test fun linesSeparateTheRowsOfASection() {
        fun top(text: String) = compose.onNodeWithText(text, useUnmergedTree = true).getUnclippedBoundsInRoot().top
        val titles = mapOf("a1" to "First Light", "a4" to "The Hitch-Hiker", "a6" to "Last Call")
        library { titles.keys.forEach { setFavorite(details(it), true) } }
        titles.values.forEach { await(it) }
        awaitLines(2)
        val order = titles.keys.sortedBy { top(titles[it]!!) }
        val lines = compose.onAllNodesWithTag("row line", useUnmergedTree = true)
        repeat(2) {
            val line = lines[it].getUnclippedBoundsInRoot().top
            assertTrue(top(titles[order[it]]!!) < line && line < top(titles[order[it + 1]]!!))
        }
        library { setFavorite(details(order[2]), false) }
        awaitGone(titles[order[2]]!!)
        awaitLines(1)
        assertTrue(lines[0].getUnclippedBoundsInRoot().top < top(titles[order[1]]!!))
        library { setFavorite(details(order[1]), false) }
        awaitGone(titles[order[1]]!!)
        awaitLines(0)
    }

    @Test fun downloadingAShowAsksFirst() {
        openShow("The Alpha Hour")
        text("Download all").performClick()
        await("Download 4 episodes?")
        text("This needs about 4.0 MB of storage.").assertIsDisplayed()
        text("Cancel").performClick()
        awaitGone("Download 4 episodes?")
        assertTrue(app.downloads.items.value.isEmpty())
        text("Download all").performClick()
        await("Download 4 episodes?")
        text("Download").performClick()
        compose.waitUntil(20_000) { app.downloads.items.value.values.count { it.status.name == "COMPLETED" } == 4 }
        tab("Downloads")
        await("4.0 MB used").assertIsDisplayed()
        compose.onAllNodesWithText("Delete").onFirst().performClick()
        await("2.8 MB used")
    }

    private val nothingDownloaded = "Nothing is downloaded. Open an episode or a show to download it."
    private val kept = "Your listening history and favorites are kept."
    private fun inDialog(text: String) = compose.onNode(hasText(text) and hasAnyAncestor(isDialog()))
    private fun of(key: String) = library { catalog { episode(key)!!.details to recordings(key).first() } }
    private fun awaitDownload(id: String, status: DownloadStatus) =
        compose.waitUntil(20_000) { app.downloads.items.value[id]?.status == status }
    private fun download(vararg episodes: Pair<EpisodeDetails, Recording>) {
        onMain { app.downloads.add(episodes.toList()) }
        episodes.forEach { awaitDownload(it.second.id, DownloadStatus.COMPLETED) }
    }

    @Test fun deletingAllDownloadsAsksFirst() {
        download(of("a1"), of("a4"), of("a5"), of("a6"))
        tab("Downloads")
        await("4.0 MB used")
        text("Delete all").performClick()
        await("Delete 4 downloads?")
        inDialog("This frees 4.0 MB. $kept").assertIsDisplayed()
        inDialog("Cancel").performClick()
        awaitGone("Delete 4 downloads?")
        assertEquals(4, app.downloads.items.value.size)
        text("Delete all").performClick()
        await("Delete 4 downloads?")
        inDialog("Delete").performClick()
        await(nothingDownloaded)
        assertTrue(app.downloads.items.value.isEmpty())
    }

    @Test fun onlyFinishedDownloadsOfferToDeleteAll() {
        val failing = of("b2")
        onMain { app.downloads.add(listOf(failing)) }
        awaitDownload(failing.second.id, DownloadStatus.FAILED)
        tab("Downloads")
        await("Withdrawn")
        text("Delete all").assertDoesNotExist()
        download(of("a1"))
        await("Delete all").performClick()
        await("Delete 1 download?")
        inDialog("Delete").performClick()
        awaitGone("Delete all")
        text("Withdrawn").assertIsDisplayed()
    }

    @Test fun aDownloadFinishingWhileAskingIsKept() {
        val late = of("a4")
        download(of("a1"))
        AudioServer.offline = true
        onMain { app.downloads.add(listOf(late)) }
        awaitDownload(late.second.id, DownloadStatus.DOWNLOADING)
        tab("Downloads")
        await("Delete all").performClick()
        await("Delete 1 download?")
        AudioServer.offline = false
        awaitDownload(late.second.id, DownloadStatus.COMPLETED)
        text("Delete 1 download?").assertIsDisplayed()
        inDialog("Delete").performClick()
        awaitGone("First Light")
        text("The Hitch-Hiker").assertIsDisplayed()
        text("Delete all").assertIsDisplayed()
        assertEquals(setOf(late.second.id), app.downloads.items.value.keys)
    }

    @Test fun deletingAllWarnsAboutEpisodesNoLongerOffered() {
        fun recording(file: String) = Recording("old-set", file, 150_000, 1_200_044)
        tab("Downloads")
        download(details("a1") to recording("replaced-150s.wav")) // the catalog has another recording of it
        await("Delete all").performClick()
        await("Delete 1 download?")
        inDialog("This frees 1.2 MB. $kept").assertIsDisplayed()
        inDialog("Cancel").performClick()
        awaitGone("Delete 1 download?")

        download(details("a2") to recording("lost-150s.wav")) // listed without audio
        await("Lost Forever")
        text("Delete all").performClick()
        await("Delete 2 downloads?")
        inDialog("This frees 2.4 MB. $kept 1 of these downloads can't be downloaded again because the catalog no longer offers it.").assertIsDisplayed()
        inDialog("Cancel").performClick()
        awaitGone("Delete 2 downloads?")

        download(gone to recording("gone-150s.wav"))
        await("Old Title")
        text("Delete all").performClick()
        await("Delete 3 downloads?")
        inDialog("This frees 3.6 MB. $kept 2 of these downloads can't be downloaded again because the catalog no longer offers them.").assertIsDisplayed()
    }

    @Test fun deletingTheOnlyDownloadWarnsIfItIsNoLongerOffered() {
        download(gone to Recording("old-set", "gone-150s.wav", 150_000, 1_200_044))
        tab("Downloads")
        await("Delete all").performClick()
        await("Delete 1 download?")
        inDialog("This frees 1.2 MB. $kept This episode can't be downloaded again because the catalog no longer offers it.").assertIsDisplayed()
    }
}

/** Restores through the settings screen, with a stand-in for the file picker. */
class RestoreTest {
    @get:Rule val compose = androidx.compose.ui.test.junit4.createComposeRule()

    @Test fun restoringWhilePlayingReplacesEverything() {
        onMain { app.player.connect() }
        resetApp()
        val (alpha, wanted) = library { catalog { episode("a1")!!.details to episode("a4")!!.details } }
        library { saveProgress(wanted, Progress.At(42_000)); setFavorite(wanted, true) }
        val file = File(instrumentation.targetContext.cacheDir, "backup.json").apply { writeText(library { export() }) }
        resetApp()
        library { setFavorite(alpha, true) }
        onMain { app.player.play(PlayRequest("a1")) }
        waitFor("a1 to play") { app.player.nowPlaying.value?.episodeKey == "a1" && onMain { app.player.positionMs } > 0 }

        val picker = object : ActivityResultRegistryOwner {
            override val activityResultRegistry = object : ActivityResultRegistry() {
                override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                    dispatchResult(requestCode, Uri.fromFile(file))
                }
            }
        }
        val actions = Actions(app, {}, {}, {}, {}, {}, {}, { work -> app.scope.launch(Dispatchers.Main) { work() } })
        compose.setContent {
            CompositionLocalProvider(LocalActions provides actions, LocalActivityResultRegistryOwner provides picker) { OtrTheme { SettingsScreen() } }
        }
        fun await(text: String) = compose.waitUntil(10_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Restore from a file").performClick()
        await("Replace")
        compose.onNodeWithText("Replace").performClick()
        await("Your history and favorites were restored.")

        assertEquals(null, app.player.nowPlaying.value)
        library { app.progress.flush() }
        assertEquals(file.readText().substringAfter("episodes"), library { export() }.substringAfter("episodes"))
        assertEquals(null, library { currentState("a1") })
        assertEquals(42_000L, library { currentState("a4") }!!.positionMs)
    }
}

class RestoreDialogTest {
    @get:Rule val compose = androidx.compose.ui.test.junit4.createComposeRule()

    @Test fun restoringNeedsConfirmation() {
        var confirmed = 0
        var dismissed = 0
        compose.setContent {
            OtrTheme { RestoreDialog(UserData(emptyList(), emptyList(), emptyList()), { dismissed++ }, { confirmed++ }) }
        }
        compose.onNodeWithText("Cancel").performClick()
        assertEquals(0 to 1, confirmed to dismissed)
        compose.onNodeWithText("Replace").performClick()
        assertEquals(1, confirmed)
    }
}

/** The play bar on a narrow phone, 360dp wide. */
class MiniPlayerTest {
    @get:Rule val compose = androidx.compose.ui.test.junit4.createComposeRule()

    private var title by mutableStateOf("First Light")
    private var fontScale by mutableStateOf(1f)
    private var durationMs by mutableStateOf(60_000L)

    private fun show() {
        resetApp()
        val actions = Actions(app, {}, {}, {}, {}, {}, {}, {})
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalActions provides actions, LocalDensity provides Density(density, fontScale)) {
                OtrTheme {
                    Box(Modifier.width(360.dp)) {
                        MiniPlayer(NowPlaying("a1", "a", "The Alpha Hour", title, "1950-01-01", "r", true, false, durationMs, false, false))
                    }
                }
            }
        }
    }

    @After fun clearProblem() { app.playbackProblem.value = null }

    private fun height(): Dp = compose.onNodeWithTag("mini player").getUnclippedBoundsInRoot().height

    private fun layout(text: String) = compose.layout(text)

    @Test fun barAndTextAreLarge() {
        show()
        compose.onNodeWithTag("mini player").assertHeightIsEqualTo(76.dp) // 72dp and the progress line
        assertEquals(18.sp, layout("First Light").layoutInput.style.fontSize)
        assertEquals(14.sp, layout("The Alpha Hour").layoutInput.style.fontSize)
        compose.onNodeWithContentDescription("Pause").assertWidthIsEqualTo(56.dp).assertHeightIsEqualTo(56.dp)
    }

    @Test fun heightIsTheSameBeforeTheDurationIsKnown() {
        durationMs = 0
        show()
        compose.onNodeWithTag("mini player").assertHeightIsEqualTo(76.dp)
        durationMs = 60_000
        compose.waitForIdle()
        compose.onNodeWithTag("mini player").assertHeightIsEqualTo(76.dp)
    }

    @Test fun longTitleStaysOnOneLine() {
        show()
        val before = height()
        title = "The Extraordinarily Long Adventure of the Missing Radio Announcer, Part Two"
        compose.waitForIdle()
        val shown = layout(title)
        assertEquals(1, shown.lineCount)
        assertTrue(shown.isLineEllipsized(0))
        assertEquals(before, height())
    }

    @Test fun barGrowsWithTheSystemFont() {
        show()
        val before = height()
        fontScale = 2f
        compose.waitForIdle()
        assertTrue(height() > before)
        assertFalse(layout("First Light").didOverflowHeight)
        assertFalse(layout("The Alpha Hour").didOverflowHeight)
    }

    @Test fun problemMessagesAreShownInFull() = checkProblemMessages()

    @Test fun problemMessagesAreShownInFullInLargeText() {
        fontScale = 1.5f
        checkProblemMessages()
    }

    private fun checkProblemMessages() {
        show()
        PlaybackProblem.entries.forEach { problem ->
            app.playbackProblem.value = problem
            compose.waitUntil(5_000) { compose.onAllNodesWithText(problem.message).fetchSemanticsNodes().isNotEmpty() }
            val shown = layout(problem.message)
            // Not hasVisualOverflow: it is also true for a short line in a box shrunk to fit it.
            assertFalse(problem.name, shown.didOverflowHeight || shown.isLineEllipsized(shown.lineCount - 1))
            repeat(shown.lineCount) { assertTrue(problem.name, shown.getLineRight(it) <= shown.size.width) }
        }
        compose.onNodeWithText("The Alpha Hour").assertDoesNotExist()
    }
}

/** A section's heading on a narrow phone, 360dp wide. */
class SectionTitleTest {
    @get:Rule val compose = androidx.compose.ui.test.junit4.createComposeRule()

    private var accent = Color.Unspecified

    private fun show(text: String, fontScale: Float) = show(fontScale) { SectionTitle(text) }

    private fun show(fontScale: Float, width: Dp = 360.dp, content: @Composable () -> Unit) = compose.setContent {
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
            OtrTheme {
                accent = MaterialTheme.colorScheme.primary
                Box(Modifier.width(width)) { content() }
            }
        }
    }

    @Test fun headingStandsOut() {
        show("Continue listening", 1f)
        compose.onNodeWithText("Continue listening").assert(isHeading())
        val style = compose.layout("Continue listening").layoutInput.style
        assertEquals(18.sp, style.fontSize)
        assertEquals(FontWeight.Bold, style.fontWeight)
        assertEquals(accent, style.color)
    }

    @Test fun longHeadingWrapsInLargeText() {
        show("No longer in the catalog", 2f)
        val shown = compose.layout("No longer in the catalog")
        assertTrue(shown.lineCount > 1)
        assertFalse(shown.didOverflowHeight || shown.isLineEllipsized(shown.lineCount - 1))
        repeat(shown.lineCount) { assertTrue(shown.getLineRight(it) <= shown.size.width) }
    }

    private fun bounds(text: String) = compose.onNodeWithText(text, useUnmergedTree = true).getUnclippedBoundsInRoot()

    private fun assertShownInFullOnOneLine(text: String) {
        val shown = compose.layout(text)
        assertEquals(text, 1, shown.lineCount)
        assertFalse(text, shown.didOverflowHeight || shown.isLineEllipsized(0))
        assertTrue(text, shown.getLineRight(0) <= shown.size.width)
    }

    @Test fun deleteAllIsBesideItsHeading() {
        show(1f) { DownloadedTitle {} }
        compose.onNodeWithText("Downloaded").assert(isHeading())
        assertEquals(18.sp, compose.layout("Downloaded").layoutInput.style.fontSize)
        assertTrue(bounds("Delete all").top < bounds("Downloaded").bottom)
        assertTrue(bounds("Delete all").left > bounds("Downloaded").right)
    }

    @Test fun deleteAllAndItsHeadingAreShownInFullInLargeText() {
        show(2f) { DownloadedTitle {} }
        assertShownInFullOnOneLine("Downloaded")
        assertShownInFullOnOneLine("Delete all")
        assertTrue(bounds("Delete all").right <= 360.dp)
    }

    @Test fun deleteAllMovesBelowItsHeadingWithoutRoomBesideIt() {
        show(2f, width = 320.dp) { DownloadedTitle {} }
        assertShownInFullOnOneLine("Downloaded")
        assertShownInFullOnOneLine("Delete all")
        assertTrue(bounds("Delete all").top >= bounds("Downloaded").bottom)
    }
}

/** The bottom tabs on a narrow phone, 360dp wide. */
class TabBarTest {
    @get:Rule val compose = androidx.compose.ui.test.junit4.createComposeRule()

    @Test fun labelsAreShownInFull() {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1f)) {
                OtrTheme { Box(Modifier.width(360.dp)) { TabBar(Tab.LISTENING) {} } }
            }
        }
        assertEquals(listOf("Listening", "Shows", "Search", "Downloads"), Tab.entries.map { it.label })
        val tabs = compose.onAllNodes(androidx.compose.ui.test.isSelectable())
        tabs.assertCountEquals(4)
        Tab.entries.forEachIndexed { i, tab -> tabs[i].assertTextEquals(tab.label) }
        Tab.entries.forEach { tab ->
            val results = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText(tab.label, useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
            // A label that does not fit ends its only line early. Its text is still complete.
            assertEquals(tab.label, tab.label.take(results.single().getLineEnd(0, visibleEnd = true)))
        }
    }
}
