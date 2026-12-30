package com.foliopulse.reader.data.model

enum class NewsCategory(val displayName: String, val accentHex: Long) {
    TECH("Tech", 0xFF2563EB),
    AUTO("Auto", 0xFFDC2626),
    GAMING("Gaming", 0xFF7C3AED),
    SPACE("Space", 0xFF0891B2),
    CUSTOM("Custom", 0xFF059669);

    companion object {
        fun fromString(value: String): NewsCategory {
            return entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: CUSTOM
        }
    }
}

enum class BookFormat(val label: String, val extensions: List<String>) {
    EPUB("EPUB", listOf("epub")),
    PDF("PDF", listOf("pdf")),
    TXT("TXT", listOf("txt")),
    MD("MD", listOf("md", "markdown")),
    HTML("HTML", listOf("html", "htm"));

    companion object {
        fun isSupportedFilename(filename: String): Boolean {
            val ext = filename.substringAfterLast('.', "").lowercase()
            if (ext.isBlank() || ext == filename.lowercase()) return false
            return entries.any { ext in it.extensions }
        }

        fun fromFilename(filename: String): BookFormat {
            val ext = filename.substringAfterLast('.', "").lowercase()
            return entries.firstOrNull { ext in it.extensions } ?: TXT
        }

        fun fromString(value: String): BookFormat {
            return entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: TXT
        }
    }
}

enum class ReaderTheme(
    val displayName: String,
    val backgroundHex: Long,
    val surfaceHex: Long,
    val textHex: Long,
    val secondaryTextHex: Long
) {
    LIGHT("Paper", 0xFFFAF8F5, 0xFFF0ECE4, 0xFF1C1917, 0xFF57534E),
    SEPIA("Sepia", 0xFFF4ECD8, 0xFFE8DCBF, 0xFF3E2F1C, 0xFF6B563C),
    DARK("Slate", 0xFF16191F, 0xFF20252E, 0xFFE2E8F0, 0xFF94A3B8),
    AMOLED("AMOLED", 0xFF000000, 0xFF121212, 0xFFD4D4D8, 0xFF8E8E93);

    companion object {
        fun fromString(value: String): ReaderTheme {
            return entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: SEPIA
        }
    }
}

enum class ReaderFont(val displayName: String) {
    SERIF("Serif"),
    SANS("Sans"),
    MONO("Mono");

    companion object {
        fun fromString(value: String): ReaderFont {
            return entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: SERIF
        }
    }
}

enum class AmazonRegion(val label: String, val cloudReaderUrl: String) {
    US("Amazon.com (US)", "https://read.amazon.com"),
    CA("Amazon.ca (Canada)", "https://read.amazon.ca"),
    UK("Amazon.co.uk (UK)", "https://read.amazon.co.uk"),
    DE("Amazon.de (DE)", "https://read.amazon.de"),
    AU("Amazon.com.au (AU)", "https://read.amazon.com.au"),
    JP("Amazon.co.jp (JP)", "https://read.amazon.co.jp");

    companion object {
        fun fromString(value: String): AmazonRegion {
            return entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: US
        }
    }
}

enum class ReadingMode(val displayName: String) {
    PAGED("Swipe Pages"),
    SCROLL("Scroll");

    companion object {
        fun fromString(value: String): ReadingMode {
            return entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: PAGED
        }
    }
}

data class ReaderSettings(
    val theme: ReaderTheme = ReaderTheme.SEPIA,
    val font: ReaderFont = ReaderFont.SERIF,
    val fontSizeSp: Float = 18f,
    val lineHeightMultiplier: Float = 1.6f,
    val horizontalMarginDp: Int = 20,
    val readingMode: ReadingMode = ReadingMode.PAGED,
    val amazonRegion: AmazonRegion = AmazonRegion.US,
    val kindleDesktopMode: Boolean = false,
    val kindleTintMode: String = "NONE" // NONE, SEPIA, DIM
)

data class BookChapter(
    val index: Int,
    val title: String,
    val paragraphs: List<String>
)

data class ParsedBook(
    val title: String,
    val author: String,
    val description: String,
    val chapters: List<BookChapter>,
    val seriesName: String? = null,
    val seriesIndex: Double? = null
)
