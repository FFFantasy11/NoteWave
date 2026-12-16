package com.notewave.app.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

/**
 * 课程表。
 * id 使用 UUID 字符串，保证全局唯一且不依赖数据库自增。
 */
@Entity(tableName = "courses")
data class CourseEntity(
    @PrimaryKey
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val description: String = "",
    val color: Int = 0xFF2563EB.toInt(),
    val createdAt: Long = System.currentTimeMillis()
)
