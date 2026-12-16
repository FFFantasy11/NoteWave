package com.notewave.app.data.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 重点笔记表。
 * type 用于区分重点分类（emphasis / definition / exam / formula / term / summary / manual / key_point 等）。
 * origin 区分自动提取与用户新增；userEdited 标记用户修改过，自动提取永不覆盖用户内容；
 * dismissed 用于软删除自动重点（保留 autoKey 墓碑，重新提取时不会复活用户删除的条目）。
 */
@Entity(
    tableName = "key_points",
    foreignKeys = [
        ForeignKey(
            entity = LectureEntity::class,
            parentColumns = ["id"],
            childColumns = ["lectureId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["lectureId"])]
)
data class KeyPointEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val lectureId: String,
    val content: String,
    val sourceStartMs: Long,
    val sourceEndMs: Long,
    val type: String = KeyPointTypes.KEY_POINT,
    @ColumnInfo(defaultValue = "'auto'")
    val origin: String = KeyPointOrigins.AUTO,
    @ColumnInfo(defaultValue = "0")
    val userEdited: Boolean = false,
    val autoKey: String? = null,
    @ColumnInfo(defaultValue = "0")
    val dismissed: Boolean = false
)

object KeyPointTypes {
    const val KEY_POINT = "key_point"
    const val EMPHASIS = "emphasis"
    const val DEFINITION = "definition"
    const val EXAM = "exam"
    const val FORMULA = "formula"
    const val TERM = "term"
    const val SUMMARY = "summary"
    const val HOMEWORK = "homework"
    const val MANUAL = "manual"

    /** 用户可选择的分类（顺序即 UI 展示顺序） */
    val ALL = listOf(KEY_POINT, EMPHASIS, DEFINITION, EXAM, FORMULA, TERM, SUMMARY, MANUAL)
}

object KeyPointOrigins {
    const val AUTO = "auto"
    const val USER = "user"
}
