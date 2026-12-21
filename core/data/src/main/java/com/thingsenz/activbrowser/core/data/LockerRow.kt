package com.thingsenz.activbrowser.core.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "locker")
class LockerRow(
    @PrimaryKey val id: String,
    val payload: ByteArray
)