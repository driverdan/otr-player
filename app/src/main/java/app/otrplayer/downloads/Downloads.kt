package app.otrplayer.downloads

import android.content.Context
import android.database.sqlite.SQLiteFullException
import android.system.ErrnoException
import android.system.OsConstants
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.media3.common.MimeTypes
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSink
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.offline.DefaultDownloadIndex
import androidx.media3.exoplayer.offline.DefaultDownloaderFactory
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.offline.Downloader
import androidx.media3.exoplayer.scheduler.Requirements
import app.otrplayer.AppConfig
import app.otrplayer.data.EpisodeDetails
import app.otrplayer.data.Recording
import app.otrplayer.data.SettingsStore
import app.otrplayer.playback.archiveUrl
import app.otrplayer.playback.isGone
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors

enum class DownloadStatus { QUEUED, DOWNLOADING, COMPLETED, FAILED }

enum class DownloadFailure(val message: String) {
    STORAGE("Not enough storage"),
    GONE("No longer available on archive.org"),
    CONNECTION("Connection problem"),
}

data class DownloadItem(
    val details: EpisodeDetails,
    val recording: Recording,
    val status: DownloadStatus,
    val percent: Int = 0,
    val bytes: Long = 0,
    val failure: DownloadFailure? = null,
) {
    val id get() = recording.id
}

/** Keeps episodes on the device. Create and use it on the main thread. */
class Downloads(private val context: Context, private val config: AppConfig, settings: SettingsStore, private val scope: CoroutineScope) {
    private val database = StandaloneDatabaseProvider(context)
    private val cache = SimpleCache(File(context.noBackupFilesDir, config.downloadsName), NoOpCacheEvictor(), database)
    private val http = DefaultHttpDataSource.Factory()
    private val failures = context.getSharedPreferences("${config.downloadsName}-failures", Context.MODE_PRIVATE)
    private val loaded = CompletableDeferred<Unit>()
    private val current = HashMap<String, DownloadItem>()
    private var publishing = false
    private var watching: Job? = null

    /** Reads downloaded audio first and streams the rest, without keeping what is streamed. */
    val playbackSource: DataSource.Factory = CacheDataSource.Factory()
        .setCache(cache).setUpstreamDataSourceFactory(http).setCacheWriteDataSinkFactory(null)

    private val downloaders = DefaultDownloaderFactory(
        CacheDataSource.Factory().setCache(cache).setUpstreamDataSourceFactory(http), Executors.newFixedThreadPool(PARALLEL)
    )

    val manager = DownloadManager(
        context, DefaultDownloadIndex(database, config.downloadIndex), { request -> PromptFailure(downloaders.createDownloader(request)) }
    ).apply {
        maxParallelDownloads = PARALLEL
        minRetryCount = 20
        requirements = Requirements(Requirements.NETWORK_UNMETERED)
    }

    private val _items = MutableStateFlow<Map<String, DownloadItem>>(emptyMap())
    /** Every download by recording id. */
    val items = _items.asStateFlow()

    private val _waiting = MutableStateFlow(false)
    /** Whether downloads are held back until a suitable network is available. */
    val waitingForNetwork = _waiting.asStateFlow()

    init {
        manager.addListener(object : DownloadManager.Listener {
            override fun onDownloadChanged(manager: DownloadManager, download: Download, finalException: Exception?) {
                if (download.state == Download.STATE_FAILED) {
                    failures.edit { putString(download.request.id, downloadFailure(finalException).name) }
                }
                update(download)
                publish()
                if (download.state == Download.STATE_DOWNLOADING) watchProgress()
            }

            override fun onDownloadRemoved(manager: DownloadManager, download: Download) {
                failures.edit { remove(download.request.id) }
                current.remove(download.request.id)
                publish()
            }

            override fun onRequirementsStateChanged(manager: DownloadManager, requirements: Requirements, notMet: Int) {
                _waiting.value = notMet != 0
            }
        })
        _waiting.value = manager.notMetRequirements != 0
        scope.launch(Dispatchers.Main) {
            val saved = withContext(Dispatchers.IO) {
                manager.downloadIndex.getDownloads().use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.download) } }
            }
            saved.filter { it.request.id !in current }.forEach(::update)
            _items.value = HashMap(current)
            loaded.complete(Unit)
        }
        scope.launch(Dispatchers.Main) {
            settings.settings.map { it.downloadOnMetered }.distinctUntilChanged().collect { metered ->
                manager.requirements = Requirements(if (metered) Requirements.NETWORK else Requirements.NETWORK_UNMETERED)
            }
        }
    }

    /** Follows progress, which [DownloadManager] does not report, while anything is downloading. */
    private fun watchProgress() {
        if (watching?.isActive == true) return
        watching = scope.launch(Dispatchers.Main) {
            while (true) {
                delay(1000)
                val active = manager.currentDownloads.filter { it.state == Download.STATE_DOWNLOADING }
                if (active.isEmpty()) break
                active.forEach(::update)
                publish()
            }
        }
    }

    suspend fun completed(): List<DownloadItem> {
        loaded.await()
        return items.value.values.filter { it.status == DownloadStatus.COMPLETED }
    }

    fun add(episodes: List<Pair<EpisodeDetails, Recording>>) {
        for ((details, recording) in episodes) manager.addDownload(request(details, recording))
        startService()
    }

    fun retry(item: DownloadItem) = add(listOf(item.details to item.recording))

    /** Cancels a pending download or deletes a finished one. */
    fun remove(id: String) = remove(listOf(id))

    fun remove(ids: Collection<String>) {
        ids.forEach(manager::removeDownload)
        startService()
    }

    /**
     * Continues anything unfinished, in case Android stopped it in the background. Call it while the
     * app is on screen, because the service cannot always be started at other times.
     */
    suspend fun resumeUnfinished() {
        loaded.await()
        withContext(Dispatchers.Main) {
            val unfinished = items.value.values.filter { it.status != DownloadStatus.COMPLETED }
            unfinished.filter { it.failure == DownloadFailure.CONNECTION }
                .forEach { manager.addDownload(request(it.details, it.recording)) }
            if (unfinished.isNotEmpty()) startService()
        }
    }

    private fun startService() {
        // Fails only if the app has just left the screen; opening it again starts the service.
        runCatching { DownloadService.start(context, EpisodeDownloadService::class.java) }
    }

    private fun request(details: EpisodeDetails, recording: Recording) =
        DownloadRequest.Builder(recording.id, archiveUrl(config.audioBaseUrl, recording).toUri())
            .setMimeType(MimeTypes.AUDIO_MPEG)
            .setData(DownloadData.write(details, recording))
            .build()

    private fun update(download: Download) {
        if (download.state == Download.STATE_REMOVING) {
            current.remove(download.request.id)
            return
        }
        val (details, recording) = DownloadData.read(download.request.data)
        current[download.request.id] = DownloadItem(
            details = details,
            recording = recording,
            status = when (download.state) {
                Download.STATE_COMPLETED -> DownloadStatus.COMPLETED
                Download.STATE_FAILED -> DownloadStatus.FAILED
                Download.STATE_DOWNLOADING, Download.STATE_RESTARTING -> DownloadStatus.DOWNLOADING
                else -> DownloadStatus.QUEUED
            },
            percent = download.percentDownloaded.toInt().coerceIn(0, 100),
            bytes = download.bytesDownloaded,
            failure = if (download.state != Download.STATE_FAILED) null else
                failures.getString(download.request.id, null)?.let(DownloadFailure::valueOf) ?: DownloadFailure.CONNECTION,
        )
    }

    /** Groups changes, because queuing a whole show reports hundreds at once. */
    private fun publish() {
        if (publishing) return
        publishing = true
        scope.launch(Dispatchers.Main) {
            delay(100)
            publishing = false
            _items.value = HashMap(current)
        }
    }

    private companion object {
        const val PARALLEL = 2 // enough to be quick without burdening archive.org
    }
}

/**
 * Reports a withdrawn file or full storage at once. [DownloadManager] retries every [IOException],
 * which helps only with connection problems.
 */
private class PromptFailure(private val downloader: Downloader) : Downloader by downloader {
    override fun download(listener: Downloader.ProgressListener?) = try {
        downloader.download(listener)
    } catch (e: IOException) {
        if (downloadFailure(e) == DownloadFailure.CONNECTION) throw e
        throw IllegalStateException(e)
    }
}

fun downloadFailure(error: Throwable?): DownloadFailure {
    val causes = generateSequence(error) { it.cause }.take(20).toList()
    return when {
        // Failing to write means the device is full. Android does not always give ENOSPC as the cause.
        causes.any {
            it is CacheDataSink.CacheDataSinkException || it is Cache.CacheException || it is SQLiteFullException ||
                it is ErrnoException && it.errno == OsConstants.ENOSPC
        } -> DownloadFailure.STORAGE
        causes.any { it is HttpDataSource.InvalidResponseCodeException && isGone(it.responseCode) } -> DownloadFailure.GONE
        else -> DownloadFailure.CONNECTION
    }
}

/** What is stored with each download, so it can be listed and played without the catalog. */
object DownloadData {
    fun write(details: EpisodeDetails, recording: Recording): ByteArray = JSONObject()
        .put("episodeKey", details.episodeKey)
        .put("showKey", details.showKey)
        .put("showName", details.showName)
        .putOpt("title", details.title)
        .put("date", details.dateText)
        .putOpt("number", details.number)
        .put("item", recording.item)
        .put("file", recording.file)
        .putOpt("durationMs", recording.durationMs)
        .put("size", recording.size)
        .toString().toByteArray()

    fun read(data: ByteArray): Pair<EpisodeDetails, Recording> {
        val o = JSONObject(String(data))
        return EpisodeDetails(
            o.getString("episodeKey"), o.getString("showKey"), o.getString("showName"),
            if (o.has("title")) o.getString("title") else null, o.getString("date"),
            if (o.has("number")) o.getInt("number") else null,
        ) to Recording(
            o.getString("item"), o.getString("file"), if (o.has("durationMs")) o.getLong("durationMs") else null, o.getLong("size"),
        )
    }
}
