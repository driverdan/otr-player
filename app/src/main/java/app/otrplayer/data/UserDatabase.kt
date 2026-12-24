package app.otrplayer.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** What identifies an episode to a person, kept with each record in case the catalog changes. */
data class EpisodeDetails(
    val episodeKey: String,
    val showKey: String,
    val showName: String,
    val title: String?,
    val dateText: String,
    val number: Int?,
)

@Entity(tableName = "episode_state", primaryKeys = ["episodeKey"])
data class EpisodeState(
    @Embedded val details: EpisodeDetails,
    val heard: Boolean = false,
    /** Where to resume, or 0 to start from the beginning. */
    val positionMs: Long = 0,
    /** When the episode was last played in the app, or null if it never was. */
    val lastPlayedAt: Long? = null,
    /** The recording the user chose, or null for the default. */
    val recordingItem: String? = null,
    val recordingFile: String? = null,
) {
    val started get() = positionMs > 0 && !heard
}

@Entity(tableName = "favorite_show")
data class FavoriteShow(@PrimaryKey val showKey: String, val name: String, val addedAt: Long)

@Entity(tableName = "favorite_episode", primaryKeys = ["episodeKey"])
data class FavoriteEpisode(@Embedded val details: EpisodeDetails, val addedAt: Long)

@Dao
abstract class UserDao {
    @Query("SELECT * FROM episode_state WHERE episodeKey = :key")
    abstract suspend fun state(key: String): EpisodeState?

    @Query("SELECT * FROM episode_state WHERE episodeKey = :key")
    abstract fun stateFlow(key: String): Flow<EpisodeState?>

    @Query("SELECT * FROM episode_state WHERE showKey = :showKey")
    abstract fun showStates(showKey: String): Flow<List<EpisodeState>>

    @Query("SELECT episodeKey FROM episode_state WHERE heard")
    abstract fun heardKeys(): Flow<List<String>>

    @Query("SELECT * FROM episode_state WHERE heard = 0 AND positionMs > 0 ORDER BY lastPlayedAt DESC")
    abstract fun started(): Flow<List<EpisodeState>>

    @Query("SELECT * FROM episode_state WHERE lastPlayedAt IS NOT NULL ORDER BY lastPlayedAt DESC")
    abstract fun history(): Flow<List<EpisodeState>>

    @Query("SELECT * FROM episode_state WHERE lastPlayedAt IS NULL AND heard")
    abstract fun heardElsewhere(): Flow<List<EpisodeState>>

    @Query("SELECT * FROM episode_state ORDER BY episodeKey")
    abstract suspend fun allStates(): List<EpisodeState>

    @Upsert
    abstract suspend fun put(state: EpisodeState)

    /** Changes an episode's record in one step, creating it first if there is none. */
    @Transaction
    open suspend fun update(details: EpisodeDetails, change: (EpisodeState) -> EpisodeState) {
        put(change(state(details.episodeKey) ?: EpisodeState(details)).copy(details = details))
    }

    @Query("SELECT * FROM favorite_show ORDER BY name COLLATE NOCASE")
    abstract fun favoriteShows(): Flow<List<FavoriteShow>>

    @Query("SELECT * FROM favorite_episode ORDER BY showName COLLATE NOCASE, dateText, number")
    abstract fun favoriteEpisodes(): Flow<List<FavoriteEpisode>>

    @Query("SELECT EXISTS (SELECT 1 FROM favorite_show WHERE showKey = :key)")
    abstract fun isFavoriteShow(key: String): Flow<Boolean>

    @Query("SELECT EXISTS (SELECT 1 FROM favorite_episode WHERE episodeKey = :key)")
    abstract fun isFavoriteEpisode(key: String): Flow<Boolean>

    @Upsert
    abstract suspend fun addFavorite(show: FavoriteShow)

    @Upsert
    abstract suspend fun addFavorite(episode: FavoriteEpisode)

    @Query("DELETE FROM favorite_show WHERE showKey = :key")
    abstract suspend fun removeFavoriteShow(key: String)

    @Query("DELETE FROM favorite_episode WHERE episodeKey = :key")
    abstract suspend fun removeFavoriteEpisode(key: String)

    @Query("SELECT * FROM favorite_show ORDER BY showKey")
    abstract suspend fun allFavoriteShows(): List<FavoriteShow>

    @Query("SELECT * FROM favorite_episode ORDER BY episodeKey")
    abstract suspend fun allFavoriteEpisodes(): List<FavoriteEpisode>

    @Transaction
    open suspend fun snapshot() = UserData(allStates(), allFavoriteShows(), allFavoriteEpisodes())

    /** Replaces everything. If any part fails, nothing changes. */
    @Transaction
    open suspend fun replaceAll(data: UserData) {
        clearStates(); clearFavoriteShows(); clearFavoriteEpisodes()
        insertStates(data.states); insertFavoriteShows(data.favoriteShows); insertFavoriteEpisodes(data.favoriteEpisodes)
    }

    @Query("DELETE FROM episode_state") protected abstract suspend fun clearStates()
    @Query("DELETE FROM favorite_show") protected abstract suspend fun clearFavoriteShows()
    @Query("DELETE FROM favorite_episode") protected abstract suspend fun clearFavoriteEpisodes()
    @Insert(onConflict = OnConflictStrategy.ABORT) protected abstract suspend fun insertStates(all: List<EpisodeState>)
    @Insert(onConflict = OnConflictStrategy.ABORT) protected abstract suspend fun insertFavoriteShows(all: List<FavoriteShow>)
    @Insert(onConflict = OnConflictStrategy.ABORT) protected abstract suspend fun insertFavoriteEpisodes(all: List<FavoriteEpisode>)
}

data class UserData(
    val states: List<EpisodeState>,
    val favoriteShows: List<FavoriteShow>,
    val favoriteEpisodes: List<FavoriteEpisode>,
)

@Database(entities = [EpisodeState::class, FavoriteShow::class, FavoriteEpisode::class], version = 1)
abstract class UserDatabase : RoomDatabase() {
    abstract fun dao(): UserDao

    companion object {
        const val NAME = "user.db" // also named in res/xml/backup_rules.xml and data_extraction_rules.xml
        fun open(context: Context, name: String = NAME): UserDatabase =
            Room.databaseBuilder(context, UserDatabase::class.java, name).build()
    }
}
