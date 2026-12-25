package com.thingsenz.activbrowser.core.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface BrowserDao {

    @Query("SElECT * FROM bookmarks ORDER BY createdAt DESC")
    fun bookmarks(): Flow<List<Bookmark>>


    @Upsert
    suspend fun saveBookmark(bookmark: Bookmark)

    @Query("DELETE FROM bookmarks WHERE url = :url")
    suspend fun deleteBookmark(url: String)

    @Query("DELETE FROM bookmarks")
    suspend fun clearBookmarks()

    @Query("SELECT * FROM history ORDER BY visitedAt DESC LIMIT 500")
    fun history(): Flow<List<HistoryEntry>>

    @Upsert
    suspend fun saveVisit(entry: HistoryEntry)

    @Query("DELETE FROM history WHERE url = :url")
    suspend fun deleteVisit(url: String)

    @Query("DELETE FROM history")
    suspend fun clearHistory()

    /** Address bar suggestions: bookmarks first, then the most recent pages. */
    @Query(
        """
        SELECT url, title FROM (
            SELECT url, title, 1 AS saved, createdAt AS time FROM bookmarks
            UNION ALL
            SELECT url, title, 0 AS saved, visitedAt AS time FROM history
        )
        WHERE url LIKE '%' || :text || '%' OR title LIKE '%' || :text || '%'
        GROUP BY url ORDER BY MAX(saved) DESC, MAX(time) DESC LIMIT 8
        """
    )
    suspend fun suggest(text: String): List<Suggestion>

    @Query("SELECT * FROM tabs ORDER BY position")
    suspend fun tabs(): List<SavedTab>

    @Query("DELETE FROM tabs")
    suspend fun clearTabs()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTabs(tabs: List<SavedTab>)

    @Transaction
    suspend fun replaceTabs(tabs: List<SavedTab>) {
        clearTabs()
        insertTabs(tabs)
    }

    @Query("SELECT * FROM site_rules ORDER BY host")
    fun siteRules(): Flow<List<SiteRule>>

    @Upsert
    suspend fun saveSiteRule(rule: SiteRule)

    @Query("DELETE FROM site_rules WHERE host = :host")
    suspend fun deleteSiteRule(host: String)

    @Query("DELETE FROM site_rules")
    suspend fun clearSiteRules()

    @Query("SELECT * FROM locker")
    suspend fun lockerRows(): List<LockerRow>

    @Upsert
    suspend fun saveLockerRow(row: LockerRow)

    @Query("DELETE FROM locker WHERE id = :id")
    suspend fun deleteLockerRow(id: String)

    @Query("DELETE FROM locker")
    suspend fun clearLocker()


}