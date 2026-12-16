package com.notewave.app.data

import androidx.room.withTransaction
import com.notewave.app.data.entity.AudioFileEntity
import com.notewave.app.data.entity.CourseEntity
import com.notewave.app.data.entity.KeyPointEntity
import com.notewave.app.data.entity.KeyPointOrigins
import com.notewave.app.data.entity.LectureEntity
import com.notewave.app.data.entity.LectureStatus
import com.notewave.app.data.entity.PersonalNoteEntity
import com.notewave.app.data.entity.RecordingMarkerEntity
import com.notewave.app.data.entity.TranscriptSegmentEntity
import com.notewave.app.data.entity.TranscriptionStatus
import com.notewave.app.data.entity.TranscriptionTaskEntity
import com.notewave.app.core.formatDateTimeLabel
import com.notewave.app.core.formatDuration
import com.notewave.app.core.formatMinutesLabelFromMs
import com.notewave.app.data.model.AudioFileWithInfo
import com.notewave.app.data.model.CourseDeletionSummary
import com.notewave.app.data.model.CourseWithStats
import com.notewave.app.data.model.KeyPointDraft
import com.notewave.app.data.model.LectureDeletionSummary
import com.notewave.app.data.model.LectureWithCourse
import com.notewave.app.data.model.RecordingMarkerDraft
import com.notewave.app.data.model.SearchResults
import com.notewave.app.data.model.TodayStats
import com.notewave.app.data.model.TranscriptDraft
import com.notewave.app.extraction.KeyPointExtractor
import kotlinx.coroutines.flow.Flow
import java.util.Calendar
import java.util.UUID

/**
 * 唯一数据仓库：所有页面与 ViewModel 都通过它访问 Room，不直接接触 DAO。
 */
class NoteWaveRepository(
    private val database: NoteWaveDatabase
) {
    private val courseDao = database.courseDao()
    private val lectureDao = database.lectureDao()
    private val transcriptDao = database.transcriptSegmentDao()
    private val keyPointDao = database.keyPointDao()
    private val audioFileDao = database.audioFileDao()
    private val recordingMarkerDao = database.recordingMarkerDao()
    private val transcriptionTaskDao = database.transcriptionTaskDao()
    private val personalNoteDao = database.personalNoteDao()

    // ===== 课程 =====

    fun observeCoursesWithStats(): Flow<List<CourseWithStats>> = courseDao.observeAllWithStats()

    fun observeCourse(courseId: String): Flow<CourseEntity?> = courseDao.observeById(courseId)

    suspend fun findCourseByName(name: String): CourseEntity? = courseDao.getByName(name)

    suspend fun getFirstCourse(): CourseEntity? = courseDao.getFirst()

    suspend fun createCourse(
        name: String,
        description: String,
        color: Int,
        createdAt: Long = System.currentTimeMillis()
    ): String {
        val cleanName = name.trim()
        require(cleanName.isNotEmpty()) { "课程名称不能为空" }
        val id = UUID.randomUUID().toString()
        courseDao.insert(
            CourseEntity(
                id = id,
                name = cleanName,
                description = description.trim(),
                color = color,
                createdAt = createdAt
            )
        )
        return id
    }

    suspend fun updateCourse(
        courseId: String,
        name: String,
        description: String,
        color: Int
    ) {
        val cleanName = name.trim()
        require(cleanName.isNotEmpty()) { "课程名称不能为空" }
        val existing = courseDao.getById(courseId) ?: return
        courseDao.update(
            existing.copy(
                name = cleanName,
                description = description.trim(),
                color = color
            )
        )
    }

    /**
     * 删除课程，并在一个事务里显式清理所有关联数据库记录。
     *
     * 处理顺序：文字稿 / 重点 / 音频文件记录 → 课堂 → 课程。
     * 默认不会删除任何真实音频文件；只有调用方显式传入 deleteAudioFiles = true
     * （即用户在删除确认框里主动勾选了“同时删除音频文件”）时，才会在数据库删除成功后
     * 逐个删除 audio_files 表里记录的音频文件。
     */
    suspend fun deleteCourse(
        courseId: String,
        deleteAudioFiles: Boolean = false
    ): CourseDeletionSummary {
        val summary = database.withTransaction {
            val course = courseDao.getById(courseId)
                ?: return@withTransaction CourseDeletionSummary(
                    courseId = courseId,
                    courseName = "",
                    lectureCount = 0,
                    transcriptSegmentCount = 0,
                    keyPointCount = 0,
                    audioRecordCount = 0,
                    audioFilePaths = emptyList()
                )
            val lectures = lectureDao.getByCourseId(courseId)
            val lectureIds = lectures.map { it.id }

            var transcriptCount = 0
            var keyPointCount = 0
            lectures.forEach { lecture ->
                transcriptCount += transcriptDao.countByLecture(lecture.id)
                keyPointCount += keyPointDao.countByLecture(lecture.id)
            }
            val audioFiles: List<AudioFileEntity> =
                if (lectureIds.isEmpty()) emptyList() else audioFileDao.getByLectureIds(lectureIds)

            if (lectureIds.isNotEmpty()) {
                transcriptDao.deleteByLectureIds(lectureIds)
                keyPointDao.deleteByLectureIds(lectureIds)
                audioFileDao.deleteByLectureIds(lectureIds)
                recordingMarkerDao.deleteByLectureIds(lectureIds)
                transcriptionTaskDao.deleteByLectureIds(lectureIds)
                personalNoteDao.deleteByLectureIds(lectureIds)
                lectureDao.deleteByCourseId(courseId)
            }
            courseDao.deleteById(courseId)

            CourseDeletionSummary(
                courseId = courseId,
                courseName = course.name,
                lectureCount = lectures.size,
                transcriptSegmentCount = transcriptCount,
                keyPointCount = keyPointCount,
                audioRecordCount = audioFiles.size,
                audioFilePaths = audioFiles.map { it.filePath },
                physicalFilesDeleted = false
            )
        }
        return if (!deleteAudioFiles) {
            summary
        } else {
            val deletedCount = deleteAudioFilesOnDisk(summary.audioFilePaths)
            summary.copy(
                physicalFilesDeleted = deletedCount > 0,
                deletedAudioFileCount = deletedCount
            )
        }
    }

    // ===== 课堂 =====

    fun observeLecturesByCourse(courseId: String): Flow<List<LectureEntity>> =
        lectureDao.observeByCourse(courseId)

    fun observeRecentLectures(limit: Int = 3): Flow<List<LectureWithCourse>> =
        lectureDao.observeRecentWithCourse(limit)

    fun observeLectureWithCourse(lectureId: String): Flow<LectureWithCourse?> =
        lectureDao.observeWithCourse(lectureId)

    suspend fun findLectureByTitle(title: String): LectureEntity? = lectureDao.getByTitle(title)

    suspend fun findLectureById(lectureId: String): LectureEntity? = lectureDao.getById(lectureId)

    suspend fun saveLecture(
        courseId: String,
        title: String,
        startTime: Long = System.currentTimeMillis(),
        duration: Long,
        status: LectureStatus = LectureStatus.PENDING,
        notes: String = ""
    ): String {
        val cleanTitle = title.trim().ifEmpty { "未命名课堂" }
        val id = UUID.randomUUID().toString()
        lectureDao.insert(
            LectureEntity(
                id = id,
                courseId = courseId,
                title = cleanTitle,
                startTime = startTime,
                duration = duration,
                status = status,
                notes = notes
            )
        )
        return id
    }

    /**
     * 删除单条课堂记录，并在一个事务里显式清理它的文字稿、重点笔记和音频文件记录。
     * 默认不删除真实音频文件；只有 deleteAudioFiles = true（用户主动勾选）时，
     * 才会在数据库删除成功后删除该课堂记录的音频文件。
     */
    suspend fun deleteLecture(
        lectureId: String,
        deleteAudioFiles: Boolean = false
    ): LectureDeletionSummary {
        val summary = database.withTransaction {
            val lecture = lectureDao.getById(lectureId)
                ?: return@withTransaction LectureDeletionSummary(
                    lectureId = lectureId,
                    lectureTitle = "",
                    transcriptSegmentCount = 0,
                    keyPointCount = 0,
                    audioRecordCount = 0,
                    audioFilePaths = emptyList()
                )
            val transcriptCount = transcriptDao.countByLecture(lectureId)
            val keyPointCount = keyPointDao.countByLecture(lectureId)
            val audioFiles: List<AudioFileEntity> = audioFileDao.getByLectureIds(listOf(lectureId))

            transcriptDao.deleteByLecture(lectureId)
            keyPointDao.deleteByLecture(lectureId)
            audioFileDao.deleteByLecture(lectureId)
            recordingMarkerDao.deleteByLecture(lectureId)
            transcriptionTaskDao.deleteByLecture(lectureId)
            personalNoteDao.deleteByLecture(lectureId)
            lectureDao.deleteById(lectureId)

            LectureDeletionSummary(
                lectureId = lectureId,
                lectureTitle = lecture.title,
                transcriptSegmentCount = transcriptCount,
                keyPointCount = keyPointCount,
                audioRecordCount = audioFiles.size,
                audioFilePaths = audioFiles.map { it.filePath },
                physicalFilesDeleted = false
            )
        }
        return if (!deleteAudioFiles) {
            summary
        } else {
            val deletedCount = deleteAudioFilesOnDisk(summary.audioFilePaths)
            summary.copy(
                physicalFilesDeleted = deletedCount > 0,
                deletedAudioFileCount = deletedCount
            )
        }
    }

    /**
     * 物理删除音频文件（仅在用户明确同意后调用）。
     * 只处理确实存在的普通文件，失败会被吞掉，不影响已经完成的数据库删除。
     */
    private fun deleteAudioFilesOnDisk(paths: List<String>): Int {
        var deletedCount = 0
        paths.distinct().forEach { path ->
            runCatching {
                val file = java.io.File(path)
                if (file.exists() && file.isFile && file.delete()) {
                    deletedCount++
                }
            }
        }
        return deletedCount
    }

    suspend fun updateLectureStatus(lectureId: String, status: LectureStatus) {
        lectureDao.updateStatus(lectureId, status)
    }

    suspend fun updateLectureNotes(lectureId: String, notes: String) {
        lectureDao.updateNotes(lectureId, notes)
    }

    // ===== 文字稿 / 重点笔记（保存接口） =====

    fun observeTranscript(lectureId: String): Flow<List<TranscriptSegmentEntity>> =
        transcriptDao.observeByLecture(lectureId)

    fun observeKeyPoints(lectureId: String): Flow<List<KeyPointEntity>> =
        keyPointDao.observeByLecture(lectureId)

    /**
     * 保存整节课堂的文字稿：事务内先清空旧分段再写入新分段，避免重复。
     * 保存成功后可把课堂状态置为 TRANSCRIBED。
     */
    suspend fun saveTranscript(
        lectureId: String,
        segments: List<TranscriptDraft>
    ): Int = database.withTransaction {
        transcriptDao.deleteByLecture(lectureId)
        val entities = segments
            .filter { it.text.isNotBlank() }
            .map {
                TranscriptSegmentEntity(
                    lectureId = lectureId,
                    startMs = it.startMs,
                    endMs = it.endMs,
                    text = it.text.trim()
                )
            }
        if (entities.isNotEmpty()) {
            transcriptDao.insertAll(entities)
            lectureDao.updateStatus(lectureId, LectureStatus.TRANSCRIBED)
        }
        entities.size
    }

    /**
     * 保存整节课堂的重点笔记：同样采用“先清空后写入”的替换语义。
     */
    suspend fun saveKeyPoints(
        lectureId: String,
        points: List<KeyPointDraft>
    ): Int = database.withTransaction {
        keyPointDao.deleteByLecture(lectureId)
        val entities = points
            .filter { it.content.isNotBlank() }
            .map {
                KeyPointEntity(
                    lectureId = lectureId,
                    content = it.content.trim(),
                    sourceStartMs = it.sourceStartMs,
                    sourceEndMs = it.sourceEndMs,
                    type = it.type
                )
            }
        if (entities.isNotEmpty()) {
            keyPointDao.insertAll(entities)
        }
        entities.size
    }

    // ===== 重点提取 / 用户重点编辑 / 个人笔记（阶段 7） =====

    /**
     * 本地规则提取重点候选并写入 Room。
     *
     * 保护策略：只插入数据库中不存在的 autoKey / 内容+时间点，绝不更新或删除已有条目，
     * 因此用户修改过的重点、用户手动新增的重点、用户删除的自动重点（软删除墓碑）都不会被覆盖或复活。
     * 返回实际新增的候选数量。
     */
    suspend fun extractKeyPoints(lectureId: String, force: Boolean = false): Int {
        val lecture = lectureDao.getById(lectureId) ?: return 0
        if (!force && lecture.keyPointsExtracted) return 0
        val segments = transcriptDao.getByLecture(lectureId)
        val markers = recordingMarkerDao.getByLecture(lectureId)
        if (segments.isEmpty() && markers.isEmpty()) return 0
        val candidates = KeyPointExtractor.extract(segments, markers)
        return database.withTransaction {
            val existing = keyPointDao.getAllByLecture(lectureId)
            val existingKeys = existing.mapNotNull { it.autoKey }.toSet()
            val existingActive = existing
                .filter { !it.dismissed }
                .map { it.content.trim() to it.sourceStartMs }
                .toSet()
            val toInsert = candidates
                .filter { candidate ->
                    candidate.autoKey !in existingKeys &&
                        (candidate.content.trim() to candidate.sourceStartMs) !in existingActive
                }
                .map { candidate ->
                    KeyPointEntity(
                        lectureId = lectureId,
                        content = candidate.content,
                        sourceStartMs = candidate.sourceStartMs,
                        sourceEndMs = candidate.sourceEndMs,
                        type = candidate.type,
                        origin = KeyPointOrigins.AUTO,
                        userEdited = false,
                        autoKey = candidate.autoKey,
                        dismissed = false
                    )
                }
            if (toInsert.isNotEmpty()) {
                keyPointDao.insertAll(toInsert)
            }
            lectureDao.updateKeyPointsExtracted(lectureId, true)
            toInsert.size
        }
    }

    suspend fun updateKeyPoint(id: Long, content: String, type: String) {
        val clean = content.trim()
        require(clean.isNotEmpty()) { "重点内容不能为空" }
        keyPointDao.updateUserPoint(id, clean, type)
    }

    suspend fun addUserKeyPoint(
        lectureId: String,
        content: String,
        type: String,
        sourceStartMs: Long = 0L,
        sourceEndMs: Long = 0L
    ): Long {
        val clean = content.trim()
        require(clean.isNotEmpty()) { "重点内容不能为空" }
        return keyPointDao.insert(
            KeyPointEntity(
                lectureId = lectureId,
                content = clean,
                sourceStartMs = sourceStartMs.coerceAtLeast(0L),
                sourceEndMs = sourceEndMs.coerceAtLeast(sourceStartMs.coerceAtLeast(0L)),
                type = type,
                origin = KeyPointOrigins.USER,
                userEdited = true,
                autoKey = null,
                dismissed = false
            )
        )
    }

    /**
     * 删除重点：自动候选软删除（保留 autoKey 墓碑，重新提取不会复活），用户新增的物理删除。
     */
    suspend fun deleteKeyPoint(point: KeyPointEntity) {
        if (point.origin == KeyPointOrigins.AUTO) {
            keyPointDao.dismissById(point.id)
        } else {
            keyPointDao.deleteById(point.id)
        }
    }

    suspend fun getActiveKeyPoints(lectureId: String): List<KeyPointEntity> =
        keyPointDao.getAllByLecture(lectureId).filter { !it.dismissed }

    suspend fun findKeyPointById(lectureId: String, pointId: Long): KeyPointEntity? =
        keyPointDao.getAllByLecture(lectureId).firstOrNull { it.id == pointId }

    // ===== 音频文件（只管理数据库记录） =====

    fun observeAudioFiles(lectureId: String): Flow<List<AudioFileEntity>> =
        audioFileDao.observeByLecture(lectureId)

    suspend fun addAudioFile(
        lectureId: String,
        filePath: String,
        format: String,
        sizeBytes: Long,
        retained: Boolean = true
    ): Long = audioFileDao.insert(
        AudioFileEntity(
            lectureId = lectureId,
            filePath = filePath,
            format = format,
            sizeBytes = sizeBytes,
            retained = retained
        )
    )

    suspend fun setAudioRetained(audioId: Long, retained: Boolean) {
        audioFileDao.updateRetained(audioId, retained)
    }

    suspend fun getLatestAudioFile(): AudioFileEntity? = audioFileDao.getLatest()

    // ===== 真实录音：课堂 + 音频记录 + 录音标记 =====

    fun observeRecordingMarkers(lectureId: String): Flow<List<RecordingMarkerEntity>> =
        recordingMarkerDao.observeByLecture(lectureId)

    suspend fun saveRecordingMarkers(
        lectureId: String,
        markers: List<RecordingMarkerDraft>
    ): Int = database.withTransaction {
        recordingMarkerDao.deleteByLecture(lectureId)
        val entities = markers.mapIndexed { index, marker ->
            RecordingMarkerEntity(
                lectureId = lectureId,
                timeMs = marker.timeMs,
                label = marker.label.ifBlank { "重点标记 ${index + 1}" }
            )
        }
        if (entities.isNotEmpty()) {
            recordingMarkerDao.insertAll(entities)
        }
        entities.size
    }

    /**
     * 录音开始时创建课堂与音频元数据记录（同一事务），
     * 这样即使录音过程中进程被异常终止，也能保留课堂记录与已写入的音频文件。
     */
    suspend fun createRecordingLecture(
        courseId: String,
        title: String,
        startTime: Long,
        audioFilePath: String,
        format: String
    ): Pair<String, Long> = database.withTransaction {
        val cleanTitle = title.trim().ifEmpty { "未命名课堂" }
        val lectureId = UUID.randomUUID().toString()
        lectureDao.insert(
            LectureEntity(
                id = lectureId,
                courseId = courseId,
                title = cleanTitle,
                startTime = startTime,
                duration = 0L,
                status = LectureStatus.PENDING,
                notes = ""
            )
        )
        val audioId = audioFileDao.insert(
            AudioFileEntity(
                lectureId = lectureId,
                filePath = audioFilePath,
                format = format,
                sizeBytes = 0L,
                retained = true
            )
        )
        lectureId to audioId
    }

    /**
     * 录音过程中定期更新时长与文件大小，降低异常退出时的数据损失。
     */
    suspend fun updateRecordingProgress(
        lectureId: String,
        audioId: Long,
        durationMs: Long,
        sizeBytes: Long
    ) {
        database.withTransaction {
            lectureDao.updateDuration(lectureId, durationMs)
            audioFileDao.updateSize(audioId, sizeBytes)
        }
    }

    /**
     * 录音结束：写入最终时长、文件大小，并保存全部录音标记。
     */
    suspend fun finalizeRecording(
        lectureId: String,
        audioId: Long,
        durationMs: Long,
        sizeBytes: Long,
        markers: List<RecordingMarkerDraft>
    ): Int = database.withTransaction {
        lectureDao.updateDuration(lectureId, durationMs)
        audioFileDao.updateSize(audioId, sizeBytes)
        recordingMarkerDao.deleteByLecture(lectureId)
        val entities = markers.mapIndexed { index, marker ->
            RecordingMarkerEntity(
                lectureId = lectureId,
                timeMs = marker.timeMs,
                label = marker.label.ifBlank { "重点标记 ${index + 1}" }
            )
        }
        if (entities.isNotEmpty()) {
            recordingMarkerDao.insertAll(entities)
        }
        entities.size
    }

    // ===== 本地离线转写任务（阶段 6） =====

    fun observeTranscriptionTask(lectureId: String): Flow<TranscriptionTaskEntity?> =
        transcriptionTaskDao.observeByLecture(lectureId)

    suspend fun getTranscriptionTask(lectureId: String): TranscriptionTaskEntity? =
        transcriptionTaskDao.getByLecture(lectureId)

    suspend fun getAudioFilesForLecture(lectureId: String): List<AudioFileEntity> =
        audioFileDao.getByLectureIds(listOf(lectureId))

    /**
     * 开始一次全新的转写：清空该课堂旧文字稿（原始音频不动），创建 WAITING 任务。
     * 调用前应先校验音频与模型，避免误清空已有结果。
     */
    suspend fun startFreshTranscriptionTask(
        lectureId: String,
        modelId: String,
        totalMs: Long
    ): TranscriptionTaskEntity = database.withTransaction {
        transcriptDao.deleteByLecture(lectureId)
        val now = System.currentTimeMillis()
        val task = TranscriptionTaskEntity(
            lectureId = lectureId,
            modelId = modelId,
            status = TranscriptionStatus.WAITING,
            totalMs = totalMs,
            processedMs = 0L,
            progressPermille = 0,
            segmentCount = 0,
            errorMessage = null,
            createdAt = now,
            updatedAt = now
        )
        transcriptionTaskDao.upsert(task)
        lectureDao.updateStatus(lectureId, LectureStatus.PENDING)
        task
    }

    suspend fun upsertTranscriptionTask(task: TranscriptionTaskEntity) {
        transcriptionTaskDao.upsert(task)
    }

    suspend fun updateTranscriptionTotalMs(lectureId: String, totalMs: Long) {
        transcriptionTaskDao.updateTotalMs(lectureId, totalMs)
    }

    suspend fun updateTranscriptionState(
        lectureId: String,
        status: TranscriptionStatus,
        processedMs: Long,
        progressPermille: Int,
        segmentCount: Int,
        errorMessage: String? = null
    ) {
        transcriptionTaskDao.updateState(
            lectureId = lectureId,
            status = status,
            processedMs = processedMs,
            progressPermille = progressPermille.coerceIn(0, 1000),
            segmentCount = segmentCount,
            errorMessage = errorMessage,
            updatedAt = System.currentTimeMillis()
        )
    }

    suspend fun deleteTranscriptionTask(lectureId: String) {
        transcriptionTaskDao.deleteByLecture(lectureId)
    }

    /**
     * 追加写入一段已完成的分段结果（每完成一个音频块就立即落库），
     * 不修改课堂状态；全部完成后再由 [completeTranscription] 置为已转写。
     */
    suspend fun appendTranscriptSegments(
        lectureId: String,
        segments: List<TranscriptDraft>
    ): Int = database.withTransaction {
        val entities = segments
            .filter { it.text.isNotBlank() }
            .map {
                TranscriptSegmentEntity(
                    lectureId = lectureId,
                    startMs = it.startMs.coerceAtLeast(0L),
                    endMs = it.endMs.coerceAtLeast(it.startMs),
                    text = it.text.trim()
                )
            }
        if (entities.isNotEmpty()) {
            transcriptDao.insertAll(entities)
        }
        entities.size
    }

    /**
     * 原子保存一个已完成音频块的分段结果与任务真实进度：
     * 同一事务内写入分段 + 更新 processedMs/progress/segmentCount，
     * 即使进程在此之后异常中断，也不会出现“进度已推进但分段没写”或重复分段。
     */
    suspend fun saveTranscriptionChunk(
        lectureId: String,
        segments: List<TranscriptDraft>,
        processedMs: Long,
        progressPermille: Int,
        segmentCount: Int
    ): Int = database.withTransaction {
        val entities = segments
            .filter { it.text.isNotBlank() }
            .map {
                TranscriptSegmentEntity(
                    lectureId = lectureId,
                    startMs = it.startMs.coerceAtLeast(0L),
                    endMs = it.endMs.coerceAtLeast(it.startMs),
                    text = it.text.trim()
                )
            }
        if (entities.isNotEmpty()) {
            transcriptDao.insertAll(entities)
        }
        transcriptionTaskDao.updateState(
            lectureId = lectureId,
            status = TranscriptionStatus.TRANSCRIBING,
            processedMs = processedMs,
            progressPermille = progressPermille.coerceIn(0, 1000),
            segmentCount = segmentCount,
            errorMessage = null,
            updatedAt = System.currentTimeMillis()
        )
        entities.size
    }

    suspend fun completeTranscription(
        lectureId: String,
        processedMs: Long,
        segmentCount: Int
    ) {
        database.withTransaction {
            transcriptionTaskDao.updateState(
                lectureId = lectureId,
                status = TranscriptionStatus.COMPLETED,
                processedMs = processedMs,
                progressPermille = 1000,
                segmentCount = segmentCount,
                errorMessage = null,
                updatedAt = System.currentTimeMillis()
            )
            lectureDao.updateStatus(lectureId, LectureStatus.TRANSCRIBED)
        }
    }

    /**
     * App 启动时把上次进程被终止时遗留的 WAITING/TRANSCRIBING 任务标记为 FAILED，
     * 已保存的分段与 processedMs 保留，可由此继续重试。
     */
    suspend fun recoverInterruptedTranscriptions(): Int = database.withTransaction {
        val unfinished = transcriptionTaskDao.getUnfinished()
        val now = System.currentTimeMillis()
        unfinished.forEach { task ->
            transcriptionTaskDao.updateState(
                lectureId = task.lectureId,
                status = TranscriptionStatus.FAILED,
                processedMs = task.processedMs,
                progressPermille = task.progressPermille,
                segmentCount = task.segmentCount,
                errorMessage = "转写进程异常中断，已保留已完成的分段，可重试",
                updatedAt = now
            )
        }
        unfinished.size
    }

    // ===== 个人笔记 / 文字稿编辑 / 全局搜索 / TXT 导出 / 音频管理（阶段 8） =====

    fun observePersonalNotes(lectureId: String): Flow<List<PersonalNoteEntity>> =
        personalNoteDao.observeByLecture(lectureId)

    suspend fun getPersonalNotes(lectureId: String): List<PersonalNoteEntity> =
        personalNoteDao.getByLecture(lectureId)

    suspend fun addPersonalNote(lectureId: String, content: String): Long {
        val clean = content.trim()
        require(clean.isNotEmpty()) { "个人笔记内容不能为空" }
        val now = System.currentTimeMillis()
        return personalNoteDao.insert(
            PersonalNoteEntity(
                lectureId = lectureId,
                content = clean,
                createdAt = now,
                updatedAt = now
            )
        )
    }

    suspend fun updatePersonalNote(id: Long, content: String) {
        val clean = content.trim()
        require(clean.isNotEmpty()) { "个人笔记内容不能为空" }
        personalNoteDao.updateContent(id, clean, System.currentTimeMillis())
    }

    suspend fun deletePersonalNote(id: Long) {
        personalNoteDao.deleteById(id)
    }

    suspend fun updateTranscriptSegmentText(id: Long, text: String) {
        val clean = text.trim()
        require(clean.isNotEmpty()) { "文字稿内容不能为空" }
        transcriptDao.updateText(id, clean)
    }

    fun observeAllAudioWithInfo(): Flow<List<AudioFileWithInfo>> =
        audioFileDao.observeAllWithInfo()

    /**
     * 单独删除某节课堂的原始录音：只删除 audio_files 记录与物理音频文件，
     * 保留课堂、文字稿、重点与个人笔记。
     */
    suspend fun deleteAudioFilesForLecture(lectureId: String): Int {
        val audioFiles = database.withTransaction {
            val files = audioFileDao.getByLectureIds(listOf(lectureId))
            audioFileDao.deleteByLecture(lectureId)
            files
        }
        deleteAudioFilesOnDisk(audioFiles.map { it.filePath })
        return audioFiles.size
    }

    /**
     * 单独删除某一条音频文件，保留其课堂的文字稿、重点与个人笔记。
     */
    suspend fun deleteAudioFile(audio: AudioFileEntity): Int {
        database.withTransaction {
            audioFileDao.deleteById(audio.id)
        }
        return deleteAudioFilesOnDisk(listOf(audio.filePath))
    }

    suspend fun searchAll(rawQuery: String): SearchResults {
        val query = rawQuery.trim()
        if (query.isEmpty()) return SearchResults()
        return SearchResults(
            courses = runCatching { courseDao.searchByName(query) }.getOrDefault(emptyList()),
            lectures = runCatching { lectureDao.searchByTitle(query) }.getOrDefault(emptyList()),
            transcriptHits = runCatching { transcriptDao.searchText(query) }.getOrDefault(emptyList()),
            keyPointHits = runCatching { keyPointDao.searchActive(query) }.getOrDefault(emptyList()),
            noteHits = runCatching { personalNoteDao.search(query) }.getOrDefault(emptyList())
        )
    }

    /**
     * 生成导出的 TXT 内容：课程名称、课堂标题、录音时间、文字稿、自动重点、个人笔记。
     * 只读数据库，不修改任何数据。
     */
    suspend fun buildLectureExportText(lectureId: String): String {
        val lecture = lectureDao.getById(lectureId) ?: return ""
        val course = courseDao.getById(lecture.courseId)
        val transcript = transcriptDao.getByLecture(lectureId)
        val keyPoints = keyPointDao.getAllByLecture(lectureId)
            .filter { !it.dismissed }
            .sortedBy { it.sourceStartMs }
        val notes = personalNoteDao.getByLecture(lectureId)

        val sb = StringBuilder()
        sb.appendLine("课程名称：${course?.name ?: "未知课程"}")
        sb.appendLine("课堂标题：${lecture.title}")
        sb.appendLine("录音时间：${formatDateTimeLabel(lecture.startTime)}")
        sb.appendLine("录音时长：${formatMinutesLabelFromMs(lecture.duration)}")
        sb.appendLine("导出时间：${formatDateTimeLabel(System.currentTimeMillis())}")
        sb.appendLine()
        sb.appendLine("==================== 文字稿 ====================")
        if (transcript.isEmpty()) {
            sb.appendLine("（暂无文字稿）")
        } else {
            transcript.forEach { segment ->
                sb.appendLine(
                    "[${formatDuration((segment.startMs / 1000L).toInt())} - ${
                        formatDuration((segment.endMs / 1000L).toInt())
                    }] ${segment.text}"
                )
            }
        }
        sb.appendLine()
        sb.appendLine("==================== 自动重点 ====================")
        if (keyPoints.isEmpty()) {
            sb.appendLine("（暂无重点）")
        } else {
            keyPoints.forEach { point ->
                sb.appendLine(
                    "- [${exportKeyPointTypeLabel(point.type)}] [${formatDuration((point.sourceStartMs / 1000L).toInt())}] ${point.content}"
                )
            }
        }
        sb.appendLine()
        sb.appendLine("==================== 个人笔记 ====================")
        if (notes.isEmpty()) {
            sb.appendLine("（暂无个人笔记）")
        } else {
            notes.forEach { note ->
                sb.appendLine("- [${formatDateTimeLabel(note.updatedAt)}] ${note.content}")
            }
        }
        return sb.toString()
    }

    private fun exportKeyPointTypeLabel(type: String): String = when (type) {
        "emphasis" -> "强调"
        "definition" -> "定义/概念"
        "exam" -> "考试提示"
        "formula" -> "公式/知识点"
        "term" -> "高频术语"
        "summary" -> "总结/结论"
        "manual" -> "手动标记"
        "homework" -> "作业"
        else -> "重点"
    }

    // ===== 统计 =====

    fun observeTodayStats(): Flow<TodayStats> = lectureDao.observeTodayStats(startOfToday())

    private fun startOfToday(): Long {
        val calendar = Calendar.getInstance()
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        return calendar.timeInMillis
    }
}
