package com.okamejiiya.mdnote.md

/** How one heading level looks in 閲覧モード and in exports. Color 0 = theme default. */
data class HeadingStyle(
    val size: Float,
    val font: String = "default",
    val bold: Boolean = true,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val color: Long = 0,
    val spaceAbove: Float = 12f,
    val spaceBelow: Float = 4f,
)

/** Appearance of the document (閲覧モード, 構文モード, exports). */
data class DocStyle(
    val bodyFont: String = "default",
    val bodySize: Float = 16f,
    val lineHeight: Float = 1.6f,
    val paragraphSpacing: Float = 8f,
    val sideMargin: Float = 16f,
    val codeFont: String = "mono",
    val codeSize: Float = 14f,
    val syntaxFont: String = "mono",
    val syntaxSize: Float = 15f,
    val syntaxLineHeight: Float = 1.5f,
    val syntaxScaleHeadings: Boolean = true,
    val headings: List<HeadingStyle> = DEFAULT_HEADINGS,
) {
    fun heading(level: Int): HeadingStyle = headings.getOrElse((level - 1).coerceIn(0, 5)) { DEFAULT_HEADINGS[0] }

    /** The "文字の大きさ" slider of the simple settings scales everything together. */
    fun scaled(factor: Float): DocStyle = copy(
        bodySize = bodySize * factor,
        codeSize = codeSize * factor,
        syntaxSize = syntaxSize * factor,
        headings = headings.map { it.copy(size = it.size * factor) },
    )

    companion object {
        val DEFAULT_HEADINGS = listOf(
            HeadingStyle(28f, spaceAbove = 20f, spaceBelow = 8f, underline = false),
            HeadingStyle(24f, spaceAbove = 18f, spaceBelow = 6f),
            HeadingStyle(20f, spaceAbove = 16f, spaceBelow = 4f),
            HeadingStyle(18f, spaceAbove = 14f, spaceBelow = 4f),
            HeadingStyle(16f, spaceAbove = 12f, spaceBelow = 2f),
            HeadingStyle(15f, spaceAbove = 12f, spaceBelow = 2f, color = 0xFF757575),
        )

        /** 9 color choices for headings (0 = default). */
        val COLORS: List<Long> = listOf(
            0, 0xFF1565C0, 0xFF2E7D32, 0xFFC62828, 0xFF6A1B9A, 0xFFEF6C00, 0xFF00838F, 0xFF4E342E, 0xFF757575,
        )

        val FONTS = listOf("default", "sans", "serif", "mono", "cursive")

        fun fontLabel(f: String): String = when {
            f == "default" -> "標準"
            f == "sans" -> "ゴシック"
            f == "serif" -> "明朝"
            f == "mono" -> "等幅"
            f == "cursive" -> "手書き風"
            f.startsWith("custom:") -> f.removePrefix("custom:").substringBeforeLast('.')
            else -> f
        }
    }
}

/** おまかせ設定. They change only the look (theme, autosave and start mode stay). */
enum class Preset(val label: String, val note: String) {
    STANDARD("標準", "迷ったらこれ"),
    MINCHO("明朝・読み物", "本のような落ち着いた見た目"),
    COLORFUL("カラフル", "見出しに色がつきます"),
    COMPACT("コンパクト", "たくさん表示します"),
    LARGE("大きな文字", "文字を大きく、ゆったり");

    fun style(): DocStyle = when (this) {
        STANDARD -> DocStyle()
        MINCHO -> DocStyle(
            bodyFont = "serif", lineHeight = 1.8f, paragraphSpacing = 10f, sideMargin = 20f,
            headings = DocStyle.DEFAULT_HEADINGS.map { it.copy(font = "serif") },
        )
        COLORFUL -> DocStyle(
            headings = DocStyle.DEFAULT_HEADINGS.mapIndexed { i, h ->
                h.copy(color = listOf(0xFF1565C0, 0xFF2E7D32, 0xFFEF6C00, 0xFF6A1B9A, 0xFF00838F, 0xFF757575)[i], underline = i == 0)
            },
        )
        COMPACT -> DocStyle(
            bodySize = 14f, lineHeight = 1.35f, paragraphSpacing = 4f, sideMargin = 10f, codeSize = 12f, syntaxSize = 13f,
            headings = DocStyle.DEFAULT_HEADINGS.map { it.copy(size = it.size * 0.85f, spaceAbove = it.spaceAbove * 0.6f, spaceBelow = it.spaceBelow * 0.5f) },
        )
        LARGE -> DocStyle().scaled(1.3f).copy(lineHeight = 1.75f, paragraphSpacing = 12f)
    }
}
