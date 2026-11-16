package com.example.data.history

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.model.HistoryItem

@Entity(
    tableName = "browsing_history",
    indices = [
        Index(value = ["url"]),
        Index(value = ["timestamp"])
    ]
)
data class HistoryEntity(
    @PrimaryKey val id: String,
    val url: String,
    val title: String,
    val timestamp: Long = System.currentTimeMillis()
)

fun HistoryEntity.toModel(): HistoryItem = HistoryItem(
    id = id,
    title = title,
    url = url,
    timestamp = timestamp
)

fun HistoryItem.toEntity(): HistoryEntity = HistoryEntity(
    id = id,
    url = url,
    title = title,
    timestamp = timestamp
)
