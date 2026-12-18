package com.example.notepad.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "notes")
data class Note(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val title: String,
    val content: String,
    val isPinned: Boolean = false,
    val colorIndex: Int = 0,
    val updatedAt: Long = System.currentTimeMillis()
)
