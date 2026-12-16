package com.notewave.app.extraction

import com.notewave.app.data.entity.KeyPointTypes
import com.notewave.app.data.entity.RecordingMarkerEntity
import com.notewave.app.data.entity.TranscriptSegmentEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyPointExtractorTest {

    private fun seg(id: Long, start: Long, end: Long, text: String) =
        TranscriptSegmentEntity(id = id, lectureId = "L1", startMs = start, endMs = end, text = text)

    @Test
    fun extractsAllRuleCategoriesWithOriginalTimestampAndNoFabrication() {
        val segments = listOf(
            seg(1, 0, 10_000, "同学们好，今天我们重点讲卷积积分的定义。"),
            seg(2, 10_000, 20_000, "卷积积分是指两个函数经过积分运算得到一个新函数。"),
            seg(3, 20_000, 30_000, "这个公式非常重要，考试一定会考，请大家务必记住。"),
            seg(4, 30_000, 40_000, "卷积积分满足交换律，计算卷积积分时先写积分表达式。"),
            seg(5, 40_000, 50_000, "卷积积分的计算方法分为三步，首先写表达式，然后确定积分上下限。"),
            seg(6, 50_000, 60_000, "总结一下，卷积积分的关键是积分上下限和函数形式。")
        )
        val markers = listOf(
            RecordingMarkerEntity(id = 7, lectureId = "L1", timeMs = 45_000, label = "重点标记 1")
        )

        val result = KeyPointExtractor.extract(segments, markers)
        val types = result.map { it.type }.toSet()

        assertTrue("应识别考试提示", KeyPointTypes.EXAM in types)
        assertTrue("应识别定义", KeyPointTypes.DEFINITION in types)
        assertTrue("应识别强调", KeyPointTypes.EMPHASIS in types || KeyPointTypes.EXAM in types)
        assertTrue("应识别总结", KeyPointTypes.SUMMARY in types)
        assertTrue("应识别高频术语或公式知识点", KeyPointTypes.TERM in types || KeyPointTypes.FORMULA in types)
        assertTrue("应保留用户手动标记时间点", KeyPointTypes.MANUAL in types)

        val markerCandidate = result.first { it.type == KeyPointTypes.MANUAL }
        assertEquals(45_000L, markerCandidate.sourceStartMs)
        assertEquals("marker:7", markerCandidate.autoKey)

        // 所有候选项正文必须能在原文文字稿或标记文案中找到（不允许编造）
        val allText = segments.joinToString("\n") { it.text }
        result.forEach { candidate ->
            val snippet = candidate.content.removeSuffix("…")
            assertTrue("候选内容应来自原文: ${candidate.content}", allText.contains(snippet) || candidate.content == "重点标记 1")
        }

        // 时间戳均在原文时间范围内
        result.forEach { candidate ->
            assertTrue(candidate.sourceStartMs in 0..60_000)
            assertTrue(candidate.sourceEndMs >= candidate.sourceStartMs)
        }
    }

    @Test
    fun blankOrTinyTranscriptProducesNoFabricatedContent() {
        val segments = listOf(seg(1, 0, 2_000, "（准备）"))
        val result = KeyPointExtractor.extract(segments, emptyList())
        result.forEach { candidate ->
            assertTrue(candidate.content.isNotBlank())
            assertFalse(candidate.content.contains("定义"))
        }
    }

    @Test
    fun fallbackStillProvidesCandidatesForPlainRealTranscript() {
        val segments = listOf(
            seg(1, 0, 10_000, "这里大家介绍一下，跟着我们这个物。"),
            seg(2, 10_000, 20_000, "这次我说的那种课堂录音，并不太好。"),
            seg(3, 20_000, 30_000, "首先当作左侧是大部分是控制到左侧。")
        )
        val result = KeyPointExtractor.extract(segments, emptyList())
        assertTrue("普通真实文字稿也应有兜底候选", result.isNotEmpty())
        val allText = segments.joinToString("\n") { it.text }
        result.forEach { candidate ->
            assertTrue(allText.contains(candidate.content.removeSuffix("…")))
        }
    }
}
