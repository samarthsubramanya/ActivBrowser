package com.thingsenz.activbrowser.core.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "history")
data class HistoryEntry(
    @PrimaryKey val url: String,
    val title: String,
    @ColumnInfo(index = true) val visitedAt: Long = System.currentTimeMillis()
)