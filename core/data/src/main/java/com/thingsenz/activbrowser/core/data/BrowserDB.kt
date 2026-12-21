package com.thingsenz.activbrowser.core.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [Bookmark::class, HistoryEntry::class, SavedTab::class, SiteRule::class, LockerRow::class],
    version = 1,
    exportSchema = false
)
internal abstract class BrowserDB: RoomDatabase() {
    abstract fun dao(): BrowserDao
}

fun openDatabase(context: Context): BrowserDao =
    Room.databaseBuilder(context, BrowserDB::class.java, "browser.db").build().dao()