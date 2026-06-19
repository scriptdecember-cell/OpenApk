package com.example.data.entities

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "projects")
data class Project(
    @PrimaryKey val id: String, // UUID or name-based
    val name: String,
    val sourceApkPath: String,
    val workingDirPath: String,
    val packageName: String,
    val versionName: String,
    val versionCode: Int,
    val sizeBytes: Long,
    val createdAt: Long = System.currentTimeMillis(),
    val status: String = "ACTIVE" // ACTIVE, DECOMPILED, REBUILT, SIGNED
)
