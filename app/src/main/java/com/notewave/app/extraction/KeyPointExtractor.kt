package com.notewave.app.extraction

import com.notewave.app.data.entity.KeyPointTypes
import com.notewave.app.data.entity.RecordingMarkerEntity
import com.notewave.app.data.entity.TranscriptSegmentEntity

data class KeyPointCandidate(
    val content: String,
    val sourceStartMs: Long,
    val sourceEndMs: Long,
    val type: String,
    val autoKey: String
)

/**
 * 阶段 7 本地规则重点提取器（纯 Kotlin，不依赖网络/云端 API）。
 *
 * 原则：
 * - 只做“抽取式”提取：每条候选的正文都直接来自原始文字稿（或用户录音标记），
 *   不改写、不扩写、不补充老师没讲过的知识；
 * - 保留原文所在分段的起止时间戳；用户手动标记优先采用标记时间点；
 * - 覆盖：强调词、定义/概念、考试提示、公式/知识点、高频术语、总结/结论、用户手动标记；
 * - 规则之外的普通句子也会按信息量给出少量兜底候选，保证真实文字稿总有可用的重点候选。
 */
object KeyPointExtractor {

    private const val MAX_SENTENCE_CANDIDATES = 10
    private const val MAX_TERM_CANDIDATES = 5
    private const val MAX_CONTENT_CHARS = 160

    private val EMPHASIS_WORDS = listOf(
        "重点", "重要", "注意", "记住", "关键", "必须", "一定要", "务必", "强调", "划重点",
        "特别", "核心", "主要是", "最重要的是", "搞清楚", "掌握", "别忘", "不要忘", "易错",
        "注意区分", "容易混淆", "常考", "一定要记住"
    )
    private val EXAM_WORDS = listOf(
        "考试", "期末", "期中", "必考", "会考", "考点", "题型", "选择题", "填空题", "判断题",
        "大题", "计算题", "复习", "往年", "作业", "交作业", "可能会考", "重点掌握", "考试会考",
        "要考", "考察", "得分点"
    )
    private val DEFINITION_PATTERNS = listOf(
        "叫做", "叫作", "称为", "是指", "指的是", "定义为", "定义", "概念", "意思是", "即为",
        "是一种", "所谓", "简称", "也就是说", "表示的是", "含义是"
    )
    private val FORMULA_PATTERNS = listOf(
        "公式", "方程", "定理", "定律", "性质", "推导", "积分", "微分", "导数", "函数",
        "矩阵", "概率", "原理", "算法", "步骤", "变换", "定理", "等式", "不等式"
    )
    private val SUMMARY_PATTERNS = listOf(
        "总结", "总之", "总的来说", "综上", "结论", "小结", "归纳", "回顾一下", "一句话",
        "核心就是", "最后我们", "最后总结", "总而言之"
    )
    private val KNOWLEDGE_PATTERNS = listOf(
        "知识点", "方法", "思路", "原因", "区别", "联系", "作用", "特点", "优点", "缺点",
        "条件", "结果", "规律", "过程", "分类", "类型", "组成部分", "影响因素"
    )

    /** 常见口语/停用词，避免被当成术语 */
    private val STOP_TERMS = setOf(
        "我们", "你们", "他们", "大家", "这个", "那个", "这些", "那些", "这样", "那样", "这里", "那里",
        "然后", "就是", "可以", "什么", "怎么", "为什么", "因为", "所以", "但是", "而且", "如果",
        "那么", "时候", "一个", "一下", "一点", "一些", "没有", "不是", "还是", "或者", "以及",
        "现在", "今天", "开始", "第一", "第二", "第三", "首先", "其次", "最后", "其实", "应该",
        "可能", "觉得", "知道", "看到", "感觉", "东西", "问题", "老师", "同学", "部分", "方面",
        "这种", "那种", "一种", "一样", "这样", "那样", "的话", "是吧", "对不对", "好吧", "好的",
        "普通话", "课堂录音", "简体", "中文", "标点", "转写", "录音", "课堂", "内容", "而且",
        "他们", "这种", "起来", "出来", "过去", "下来", "知道", "看到"
    )

    private data class Sentence(
        val text: String,
        val segmentId: Long,
        val index: Int,
        val startMs: Long,
        val endMs: Long
    )

    private data class Scored(
        val sentence: Sentence,
        val score: Int,
        val type: String,
        val matchedTerm: String?
    )

    fun extract(
        segments: List<TranscriptSegmentEntity>,
        markers: List<RecordingMarkerEntity>
    ): List<KeyPointCandidate> {
        if (segments.isEmpty() && markers.isEmpty()) return emptyList()

        val sentences = buildSentences(segments)
        val termFreq = computeTermFrequency(sentences)
        val topTerms = termFreq.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }
                .thenByDescending { it.key.length }
                .thenBy { it.key })
            .take(8)
            .map { it.key }

        // 1) 逐句打分与分类
        val scored = sentences.map { sentence ->
            scoreSentence(sentence, topTerms)
        }.filter { it.score > 0 }

        val selected = LinkedHashMap<String, Scored>()
        // 先按分数选句子候选
        scored.sortedWith(
            compareByDescending<Scored> { it.score }
                .thenBy { it.sentence.sentenceStartForSort() }
        ).forEach { item ->
            if (selected.size >= MAX_SENTENCE_CANDIDATES) return@forEach
            val key = "seg:${item.sentence.segmentId}:s${item.sentence.index}"
            if (!selected.containsKey(key)) selected[key] = item
        }

        // 2) 高频术语补充：每个高频术语选能量/分数最高的一句（若尚未入选则加入）
        var termAdded = 0
        for (term in topTerms) {
            if (termAdded >= MAX_TERM_CANDIDATES) break
            if ((termFreq[term] ?: 0) < 2) continue
            val best = sentences
                .filter { it.text.contains(term) }
                .map { scoreSentence(it, topTerms) }
                .maxByOrNull { it.score }
                ?: continue
            val key = "seg:${best.sentence.segmentId}:s${best.sentence.index}"
            if (!selected.containsKey(key)) {
                selected[key] = best.copy(type = if (best.type == KeyPointTypes.KEY_POINT) KeyPointTypes.TERM else best.type, matchedTerm = term)
                termAdded++
            } else {
                val existing = selected[key]!!
                if (existing.type == KeyPointTypes.KEY_POINT) {
                    selected[key] = existing.copy(type = KeyPointTypes.TERM, matchedTerm = term)
                    termAdded++
                }
            }
        }

        var candidates = selected.map { (key, item) ->
            val text = clipContent(item.sentence.text)
            KeyPointCandidate(
                content = text,
                sourceStartMs = item.sentence.startMs,
                sourceEndMs = item.sentence.endMs,
                type = item.type,
                autoKey = key
            )
        }.toMutableList()

        // 3) 兜底：如果真实文字稿没有命中任何规则，选取信息量最高的几句作为普通“重点”，保证有候选 （内容仍为原文）
        if (candidates.isEmpty() && sentences.isNotEmpty()) {
            sentences
                .filter { it.text.trim().length >= 5 }
                .sortedByDescending { it.text.length }
                .take(3)
                .forEach { sentence ->
                    candidates.add(
                        KeyPointCandidate(
                            content = clipContent(sentence.text),
                            sourceStartMs = sentence.startMs,
                            sourceEndMs = sentence.endMs,
                            type = KeyPointTypes.KEY_POINT,
                            autoKey = "seg:${sentence.segmentId}:s${sentence.index}"
                        )
                    )
                }
        }

        // 4) 结合用户录音时手动标记的时间点（优先采用标记时间；内容取标记时刻对应的文字稿原文）
        val markerCandidates = markers.mapNotNull { marker -> buildMarkerCandidate(marker, segments, sentences) }
        if (markerCandidates.isNotEmpty()) {
            val markerSegmentKeys = markerCandidates.mapNotNull { it.autoKey.removePrefix("marker:").toLongOrNull() }
            // 标记所在句子若已作为普通句子候选，避免重复：移除被标记覆盖的句子候选（按内容+时间段重叠判断）
            val markerContents = markerCandidates.map { it.content.trim() }.toSet()
            candidates = candidates.filterNot { candidate ->
                markerContents.contains(candidate.content.trim()) && candidate.type != KeyPointTypes.MANUAL
            }.toMutableList()
            candidates.addAll(markerCandidates)
            // suppress unused warning for markerSegmentKeys
            @Suppress("UNUSED_VARIABLE")
            val ignored = markerSegmentKeys
        }

        // 去重（按 autoKey，其次按内容+时间）
        val seenKeys = HashSet<String>()
        val seenContentTimes = HashSet<String>()
        val result = ArrayList<KeyPointCandidate>()
        candidates.sortedWith(compareBy<KeyPointCandidate> { it.sourceStartMs }.thenBy { it.type }).forEach { c ->
            val contentTimeKey = "${c.content.trim()}|${c.sourceStartMs}"
            if (seenKeys.add(c.autoKey) && seenContentTimes.add(contentTimeKey)) {
                result.add(c)
            }
        }
        // 控制总数量，但保留全部手动标记候选
        val manual = result.filter { it.type == KeyPointTypes.MANUAL }
        val others = result.filter { it.type != KeyPointTypes.MANUAL }
            .sortedByDescending { c -> scoreByType(c.type) }
            .take(MAX_SENTENCE_CANDIDATES + MAX_TERM_CANDIDATES)
        return (others + manual).sortedBy { it.sourceStartMs }.distinctBy { it.autoKey }
    }

    private fun buildSentences(segments: List<TranscriptSegmentEntity>): List<Sentence> {
        val out = ArrayList<Sentence>()
        segments.forEach { segment ->
            val raw = segment.text.trim()
            if (raw.isEmpty()) return@forEach
            val pieces = splitSentences(raw)
            pieces.forEachIndexed { index, piece ->
                val text = piece.trim()
                if (text.length >= 2) {
                    out.add(
                        Sentence(
                            text = text,
                            segmentId = segment.id,
                            index = index,
                            startMs = segment.startMs,
                            endMs = segment.endMs
                        )
                    )
                }
            }
        }
        return out
    }

    private fun splitSentences(text: String): List<String> {
        val result = ArrayList<String>()
        val current = StringBuilder()
        for (ch in text) {
            current.append(ch)
            val isEnd = ch in "。！？!?；;\n"
            if (isEnd) {
                val piece = current.toString().trim()
                if (piece.isNotEmpty()) result.add(piece)
                current.clear()
            }
        }
        if (current.isNotBlank()) result.add(current.toString().trim())
        // 对过长且没有标点的句子按逗号/长度拆分
        return result.flatMap { piece ->
            if (piece.length <= 70) listOf(piece)
            else splitLongSentence(piece)
        }
    }

    private fun splitLongSentence(text: String): List<String> {
        val out = ArrayList<String>()
        var start = 0
        for (i in text.indices) {
            val ch = text[i]
            if ((ch == '，' || ch == ',' || ch == '、') && i - start + 1 >= 18) {
                out.add(text.substring(start, i + 1).trim())
                start = i + 1
            } else if (i - start + 1 >= 70) {
                out.add(text.substring(start, i + 1).trim())
                start = i + 1
            }
        }
        if (start < text.length) out.add(text.substring(start).trim())
        return out.filter { it.isNotEmpty() }
    }

    private fun scoreSentence(sentence: Sentence, topTerms: List<String>): Scored {
        val text = sentence.text
        var score = 0
        var type = KeyPointTypes.KEY_POINT

        val hasExam = EXAM_WORDS.any { text.contains(it) }
        val hasDefinition = DEFINITION_PATTERNS.any { text.contains(it) }
        val hasSummary = SUMMARY_PATTERNS.any { text.contains(it) }
        val hasEmphasis = EMPHASIS_WORDS.any { text.contains(it) }
        val hasFormulaWord = FORMULA_PATTERNS.any { text.contains(it) }
        val hasFormulaSymbol = text.any { it in "=＝≈≤≥∑∫√×÷^" } ||
            Regex("""[A-Za-z]\s*[+\-*/=]\s*[A-Za-z0-9]""").containsMatchIn(text)
        val hasKnowledge = KNOWLEDGE_PATTERNS.any { text.contains(it) }
        val matchedTerms = topTerms.filter { text.contains(it) }
        val hasRepeatedTerm = matchedTerms.isNotEmpty()

        if (hasExam) {
            score += 5
            type = KeyPointTypes.EXAM
        }
        if (hasDefinition) {
            score += 4
            if (type == KeyPointTypes.KEY_POINT) type = KeyPointTypes.DEFINITION
        }
        if (hasSummary) {
            score += 4
            if (type == KeyPointTypes.KEY_POINT || type == KeyPointTypes.DEFINITION) type = KeyPointTypes.SUMMARY
        }
        if (hasEmphasis) {
            score += 3
            if (type == KeyPointTypes.KEY_POINT) type = KeyPointTypes.EMPHASIS
        }
        if (hasFormulaSymbol) {
            score += 3
            if (type == KeyPointTypes.KEY_POINT) type = KeyPointTypes.FORMULA
        }
        if (hasFormulaWord) {
            score += 2
            if (type == KeyPointTypes.KEY_POINT) type = KeyPointTypes.FORMULA
        }
        if (hasKnowledge) {
            score += 2
        }
        if (hasRepeatedTerm) {
            score += 2
            if (type == KeyPointTypes.KEY_POINT) type = KeyPointTypes.TERM
        }
        // 句子结构：有“首先/其次/然后/最后/第一步/综上”等结构词加分
        if (STRUCTURE_WORDS.any { text.contains(it) }) score += 1
        // 信息量：长度适中加分，过短减分
        val len = text.length
        if (len in 6..80) score += 1
        if (len < 4) score -= 1
        // 纯语气词/括号内容降权
        if (text.trim('（', '）', '(', ')', ' ', '。') in LOW_VALUE_SNIPPETS) score -= 2

        return Scored(
            sentence = sentence,
            score = score,
            type = if (score >= 3) type else KeyPointTypes.KEY_POINT,
            matchedTerm = matchedTerms.firstOrNull()
        ).let { result ->
            // 分数不足 3 的普通句子不参与规则候选（若全无候选由兜底逻辑处理）
            if (result.score < 3) result.copy(score = 0) else result
        }
    }

    private fun buildMarkerCandidate(
        marker: RecordingMarkerEntity,
        segments: List<TranscriptSegmentEntity>,
        sentences: List<Sentence>
    ): KeyPointCandidate? {
        // 优先找包含该时间点的文字稿分段（或 15 秒内最近的一段）
        val containing = segments.firstOrNull { marker.timeMs in it.startMs..it.endMs }
        val target = containing ?: segments.minByOrNull { segment ->
            when {
                marker.timeMs < segment.startMs -> segment.startMs - marker.timeMs
                marker.timeMs > segment.endMs -> marker.timeMs - segment.endMs
                else -> 0L
            }
        }?.takeIf { segment ->
            val distance = when {
                marker.timeMs < segment.startMs -> segment.startMs - marker.timeMs
                marker.timeMs > segment.endMs -> marker.timeMs - segment.endMs
                else -> 0L
            }
            distance <= 15_000L
        }
        val content = when {
            target != null -> {
                val segSentences = sentences.filter { it.segmentId == target.id }
                segSentences.minByOrNull { sentence ->
                    when {
                        marker.timeMs < sentence.startMs -> sentence.startMs - marker.timeMs
                        marker.timeMs > sentence.endMs -> marker.timeMs - sentence.endMs
                        else -> 0L
                    }
                }?.text ?: target.text.trim()
            }
            else -> marker.label.ifBlank { "手动录音标记" }
        }
        if (content.isBlank()) return null
        return KeyPointCandidate(
            content = clipContent(content),
            sourceStartMs = marker.timeMs,
            sourceEndMs = target?.endMs?.coerceAtLeast(marker.timeMs) ?: marker.timeMs,
            type = KeyPointTypes.MANUAL,
            autoKey = "marker:${marker.id}"
        )
    }

    private fun computeTermFrequency(sentences: List<Sentence>): Map<String, Int> {
        val counts = HashMap<String, Int>()
        val chineseRun = Regex("""[\u4e00-\u9fff]{2,}""")
        sentences.forEach { sentence ->
            val runs = chineseRun.findAll(sentence.text).map { it.value }.toList()
            val termsInSentence = HashSet<String>()
            runs.forEach { run ->
                if (run.length < 2) return@forEach
                val maxLen = minOf(4, run.length)
                for (len in 2..maxLen) {
                    for (start in 0..(run.length - len)) {
                        val term = run.substring(start, start + len)
                        if (term in STOP_TERMS) continue
                        if (term.any { it in "的了呢吧啊吗呀哦嗯" }) continue
                        if (term.first() == '的' || term.last() == '的') continue
                        termsInSentence.add(term)
                    }
                }
            }
            termsInSentence.forEach { term ->
                counts[term] = (counts[term] ?: 0) + 1
            }
        }
        return counts.filterValues { it >= 2 }
    }

    private fun clipContent(text: String): String {
        val trimmed = text.trim()
        if (trimmed.length <= MAX_CONTENT_CHARS) return trimmed
        return trimmed.substring(0, MAX_CONTENT_CHARS).trimEnd() + "…"
    }

    private fun scoreByType(type: String): Int = when (type) {
        KeyPointTypes.EXAM -> 7
        KeyPointTypes.DEFINITION -> 6
        KeyPointTypes.SUMMARY -> 6
        KeyPointTypes.EMPHASIS -> 5
        KeyPointTypes.FORMULA -> 5
        KeyPointTypes.TERM -> 4
        else -> 1
    }

    private fun Sentence.sentenceStartForSort(): Long = startMs

    private val STRUCTURE_WORDS = listOf(
        "首先", "其次", "再次", "然后", "最后", "第一步", "第二步", "总之一句话", "综上",
        "总结一下", "归纳一下", "分为", "包括", "一共", "三个方面", "两个步骤", "步骤如下"
    )

    private val LOW_VALUE_SNIPPETS = setOf("准备", "拍照", "嗯", "啊", "哦", "好的", "谢谢", "喂", "你好")
}
