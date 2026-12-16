package com.notewave.app.data

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * 数据库迁移策略：
 *
 * 1. 数据库版本只在表结构变更时 +1，每次变更都必须提供一个显式的 Migration。
 * 2. 所有 Migration 统一登记在 [ALL] 中，由 [NoteWaveDatabase] 通过
 *    addMigrations(*DatabaseMigrations.ALL) 注册。
 * 3. 不启用 fallbackToDestructiveMigration，避免升级时把用户数据清空。
 * 4. Schema 通过 KSP 的 room.schemaLocation 导出到 app/schemas/，
 *    每次发布版本前保留历史 JSON，可用来编写并验证迁移测试。
 *
 * 当前数据库版本：5（v2 新增 recording_markers；v3 新增 transcription_tasks；
 * v4 重点保护字段 + 提取状态；v5 新增 personal_notes 并迁移原课堂备注）。
 */
object DatabaseMigrations {

    /**
     * v1 → v2：新增 recording_markers 表，用于保存录音过程中标记的重点时间点。
     */
    val MIGRATION_1_2: Migration = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `recording_markers` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `lectureId` TEXT NOT NULL,
                    `timeMs` INTEGER NOT NULL,
                    `label` TEXT NOT NULL,
                    FOREIGN KEY(`lectureId`) REFERENCES `lectures`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_recording_markers_lectureId` ON `recording_markers` (`lectureId`)"
            )
        }
    }

    /**
     * v2 → v3：新增 transcription_tasks 表，保存每节课堂的本地转写任务状态与真实进度。
     */
    val MIGRATION_2_3: Migration = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `transcription_tasks` (
                    `lectureId` TEXT NOT NULL,
                    `modelId` TEXT NOT NULL,
                    `status` TEXT NOT NULL,
                    `totalMs` INTEGER NOT NULL,
                    `processedMs` INTEGER NOT NULL,
                    `progressPermille` INTEGER NOT NULL,
                    `segmentCount` INTEGER NOT NULL,
                    `errorMessage` TEXT,
                    `createdAt` INTEGER NOT NULL,
                    `updatedAt` INTEGER NOT NULL,
                    PRIMARY KEY(`lectureId`),
                    FOREIGN KEY(`lectureId`) REFERENCES `lectures`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )
        }
    }

    /**
     * v3 → v4：key_points 增加来源/用户编辑/自动键/软删除字段；lectures 增加自动重点提取状态。
     * 已有重点默认视为自动来源（origin='auto'），不会被覆盖或丢失。
     */
    val MIGRATION_3_4: Migration = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `key_points` ADD COLUMN `origin` TEXT NOT NULL DEFAULT 'auto'")
            db.execSQL("ALTER TABLE `key_points` ADD COLUMN `userEdited` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE `key_points` ADD COLUMN `autoKey` TEXT")
            db.execSQL("ALTER TABLE `key_points` ADD COLUMN `dismissed` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE `lectures` ADD COLUMN `keyPointsExtracted` INTEGER NOT NULL DEFAULT 0")
        }
    }

    /**
     * v4 → v5：新增 personal_notes 表（支持一节课堂多条个人笔记），
     * 并把原先保存在 lectures.notes 的个人笔记迁移为第一条个人笔记。
     */
    val MIGRATION_4_5: Migration = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `personal_notes` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `lectureId` TEXT NOT NULL,
                    `content` TEXT NOT NULL,
                    `createdAt` INTEGER NOT NULL,
                    `updatedAt` INTEGER NOT NULL,
                    FOREIGN KEY(`lectureId`) REFERENCES `lectures`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_personal_notes_lectureId` ON `personal_notes` (`lectureId`)"
            )
            db.execSQL(
                """
                INSERT INTO `personal_notes` (`lectureId`, `content`, `createdAt`, `updatedAt`)
                SELECT `id`, `notes`, `startTime`, `startTime`
                FROM `lectures`
                WHERE `notes` IS NOT NULL AND TRIM(`notes`) != ''
                """.trimIndent()
            )
        }
    }

    val ALL: Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
}
