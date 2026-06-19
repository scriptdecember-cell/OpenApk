package com.example.data.entities

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "custom_keystores")
data class CustomKeystore(
    @PrimaryKey val id: String,
    val alias: String,
    val filePath: String,
    val createdAt: Long = System.currentTimeMillis()
)
