package com.notewave.app.ui.demo

/**
 * 仅用于“模型管理”页的界面演示数据。
 * 课程、课堂、文字稿、重点笔记已全部改为 Room 数据库真实数据，不再使用模拟数据。
 */
data class DemoModel(
    val name: String,
    val sizeLabel: String,
    val description: String,
    val installed: Boolean,
    val recommended: Boolean = false
)

object DemoData {
    val models: List<DemoModel> = listOf(
        DemoModel(
            name = "ggml-base.bin",
            sizeLabel = "142 MB",
            description = "中文精度与速度平衡，多语言版本，推荐作为默认模型。",
            installed = true,
            recommended = true
        ),
        DemoModel(
            name = "ggml-tiny.bin",
            sizeLabel = "75 MB",
            description = "速度最快，适合边录边出草稿；精度一般。",
            installed = true
        ),
        DemoModel(
            name = "ggml-small.bin",
            sizeLabel = "466 MB",
            description = "识别精度更高，长音频处理更慢，尚未下载。",
            installed = false
        )
    )
}
