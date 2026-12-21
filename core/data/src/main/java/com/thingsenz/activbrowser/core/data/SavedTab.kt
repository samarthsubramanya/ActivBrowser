package com.thingsenz.activbrowser.core.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "tabs")
data class SavedTab(
    @PrimaryKey val id: String,
    val position: Int,
    val url: String,
    val title: String,
    val engine: EngineKind,
    val groupName: String?
)

