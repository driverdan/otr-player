package app.otrplayer.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.File

data class Settings(
    val speed: Float = 1f,
    val continuousPlay: Boolean = true,
    val downloadOnMetered: Boolean = false,
    val showAllShows: Boolean = false,
)

class SettingsStore(file: File, scope: CoroutineScope) {
    private val store: DataStore<Preferences> = PreferenceDataStoreFactory.create(scope = scope) { file }

    val settings: Flow<Settings> = store.data.map {
        val defaults = Settings()
        Settings(
            speed = it[SPEED] ?: defaults.speed,
            continuousPlay = it[CONTINUOUS] ?: defaults.continuousPlay,
            downloadOnMetered = it[METERED] ?: defaults.downloadOnMetered,
            showAllShows = it[ALL_SHOWS] ?: defaults.showAllShows,
        )
    }

    suspend fun setSpeed(value: Float) = set(SPEED, value)
    suspend fun setContinuousPlay(value: Boolean) = set(CONTINUOUS, value)
    suspend fun setDownloadOnMetered(value: Boolean) = set(METERED, value)
    suspend fun setShowAllShows(value: Boolean) = set(ALL_SHOWS, value)

    private suspend fun <T> set(key: Preferences.Key<T>, value: T) {
        store.edit { it[key] = value }
    }

    companion object {
        const val FILE = "datastore/settings.preferences_pb" // also named in the backup rules
        private val SPEED = floatPreferencesKey("speed")
        private val CONTINUOUS = booleanPreferencesKey("continuous_play")
        private val METERED = booleanPreferencesKey("download_on_metered")
        private val ALL_SHOWS = booleanPreferencesKey("show_all_shows")
    }
}
