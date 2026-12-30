package com.foliopulse.reader.data.ebook

import com.foliopulse.reader.data.db.BookEntity

data class SeriesInfo(
    val seriesName: String?,
    val seriesIndex: Double?
)

object SeriesDetector {

    private val genericFolderNames = setOf(
        "download", "downloads", "documents", "books", "ebooks", "e-books",
        "library", "kindle", "files", "storage", "primary", "root"
    )

    // Patterns like "Book 01", "Vol. 2.5", "Volume 3", "Part IV", "Bk 2", "No. 4", "Tome 2", "Episode 1"
    private val explicitKeywordNumberRegex = Regex(
        """(?i)\b(?:book|vol\.?|volume|part|pt\.?|bk\.?|no\.?|tome|episode|ep\.?)\s*#?\s*(\d+(?:\.\d+)?|[ivxlcdm]+)\b"""
    )

    // Patterns like "#1", "#02", "#2.5"
    private val hashNumberRegex = Regex("""#\s*(\d+(?:\.\d+)?)\b""")

    // Patterns like "(Series Name, Book 3)" or "(The Expanse #2)" or "[Mistborn 01]"
    private val bracketedSeriesRegex = Regex(
        """[\(\[]\s*([A-Za-z][A-Za-z0-9'’:\-\s]{1,50}?)\s*(?:,\s*)?(?:(?:book|vol\.?|volume|part|bk\.?|#)\s*)(\d+(?:\.\d+)?)\s*[\)\]]""",
        RegexOption.IGNORE_CASE
    )

    // Leading sequence number in filename: "01 - Title", "02_Title", "1. Title", "[03] Title", "(4) Title", "02.5 - Novella"
    private val leadingNumberRegex = Regex(
        """^\s*[\(\[]?\s*(\d{1,3}(?:\.\d+)?)\s*[\)\]]?\s*(?:[-–—._:]|\s)+"""
    )

    // Trailing standalone small book number: "Dune 2", "Foundation 03" (rejects 4-digit years like 1984 / 2024)
    private val trailingNumberRegex = Regex("""(?<!\d)(\d{1,3}(?:\.\d+)?)\s*$""")

    // Tokenizes strings into alternating non-digit and digit chunks for natural alphanumeric sorting
    private val naturalTokenRegex = Regex("""(\d+|\D+)""")

    fun detectSeriesInfo(
        metadataSeries: String?,
        metadataIndex: Double?,
        title: String,
        fileName: String,
        folderName: String? = null,
        folderHasMultipleBooks: Boolean = false
    ): SeriesInfo {
        val baseFileName = fileName.substringBeforeLast('.').replace('_', ' ').trim()

        // 1. Resolve series name (metadata > bracketed series tag > non-generic folder name with multiple books)
        val bracketedInTitle = bracketedSeriesRegex.find(title)
        val bracketedInFile = bracketedSeriesRegex.find(baseFileName)

        val cleanedFolderName = folderName?.trim()?.takeIf {
            it.isNotBlank() && it.lowercase() !in genericFolderNames
        }

        val resolvedName = metadataSeries?.trim()?.takeIf { it.isNotBlank() }
            ?: bracketedInTitle?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
            ?: bracketedInFile?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
            ?: if (folderHasMultipleBooks) cleanedFolderName else null

        // 2. Resolve series sequence index
        val resolvedIndex = metadataIndex
            ?: extractSequenceNumber(baseFileName, allowLeadingAndTrailing = true)
            ?: extractSequenceNumber(title, allowLeadingAndTrailing = folderHasMultipleBooks || resolvedName != null)
            ?: bracketedInTitle?.groupValues?.getOrNull(2)?.toDoubleOrNull()
            ?: bracketedInFile?.groupValues?.getOrNull(2)?.toDoubleOrNull()

        return SeriesInfo(
            seriesName = resolvedName,
            seriesIndex = resolvedIndex
        )
    }

    fun extractSequenceNumber(text: String, allowLeadingAndTrailing: Boolean = true): Double? {
        val cleaned = text.replace('_', ' ').trim()
        if (cleaned.isBlank()) return null

        // Priority A: Explicit keywords ("Book 2", "Vol. 3", "Part IV")
        explicitKeywordNumberRegex.find(cleaned)?.let { match ->
            val raw = match.groupValues[1]
            raw.toDoubleOrNull()?.let { if (isPlausibleBookNumber(it)) return it }
            parseRomanNumeral(raw)?.let { return it.toDouble() }
        }

        // Priority B: Hash number ("#1", "#2.5")
        hashNumberRegex.find(cleaned)?.let { match ->
            match.groupValues[1].toDoubleOrNull()?.let { if (isPlausibleBookNumber(it)) return it }
        }

        // Priority C: Bracketed series tag ("(The Expanse 3)")
        bracketedSeriesRegex.find(cleaned)?.let { match ->
            match.groupValues[2].toDoubleOrNull()?.let { if (isPlausibleBookNumber(it)) return it }
        }

        if (allowLeadingAndTrailing) {
            // Priority D: Leading index ("01 - Leviathan Wakes", "2. Dune Messiah")
            leadingNumberRegex.find(cleaned)?.let { match ->
                match.groupValues[1].toDoubleOrNull()?.let { if (isPlausibleBookNumber(it)) return it }
            }

            // Priority E: Trailing number ("Dune 2", "Mistborn 3")
            trailingNumberRegex.find(cleaned)?.let { match ->
                match.groupValues[1].toDoubleOrNull()?.let { if (isPlausibleBookNumber(it)) return it }
            }
        }

        return null
    }

    fun sortBooksInSeries(books: List<BookEntity>): List<BookEntity> {
        return books.sortedWith(
            Comparator { a, b ->
                val idxA = a.seriesIndex
                val idxB = b.seriesIndex
                when {
                    idxA != null && idxB != null -> {
                        val cmp = idxA.compareTo(idxB)
                        if (cmp != 0) return@Comparator cmp
                    }
                    idxA != null -> return@Comparator -1
                    idxB != null -> return@Comparator 1
                }

                val fileKeyA = a.originalFileName.ifBlank { a.title }
                val fileKeyB = b.originalFileName.ifBlank { b.title }
                val fileCmp = compareNatural(fileKeyA, fileKeyB)
                if (fileCmp != 0) return@Comparator fileCmp

                compareNatural(a.title, b.title)
            }
        )
    }

    fun compareNatural(a: String, b: String): Int {
        val tokensA = naturalTokenRegex.findAll(a.lowercase()).map { it.value }.toList()
        val tokensB = naturalTokenRegex.findAll(b.lowercase()).map { it.value }.toList()
        val len = minOf(tokensA.size, tokensB.size)

        for (i in 0 until len) {
            val ta = tokensA[i]
            val tb = tokensB[i]
            val numA = ta.toBigIntegerOrNull()
            val numB = tb.toBigIntegerOrNull()
            val cmp = if (numA != null && numB != null) {
                numA.compareTo(numB)
            } else {
                ta.compareTo(tb)
            }
            if (cmp != 0) return cmp
        }
        return tokensA.size.compareTo(tokensB.size)
    }

    fun formatSeriesIndex(index: Double): String {
        return if (index % 1.0 == 0.0) {
            index.toInt().toString()
        } else {
            index.toBigDecimal().stripTrailingZeros().toPlainString()
        }
    }

    private fun isPlausibleBookNumber(value: Double): Boolean {
        return value in 0.0..999.0
    }

    private fun parseRomanNumeral(raw: String): Int? {
        val s = raw.uppercase()
        if (s.isEmpty() || !s.all { it in "IVXLCDM" }) return null
        val values = mapOf('I' to 1, 'V' to 5, 'X' to 10, 'L' to 50, 'C' to 100, 'D' to 500, 'M' to 1000)
        var total = 0
        var prev = 0
        for (ch in s.reversed()) {
            val v = values[ch] ?: return null
            if (v < prev) total -= v else total += v
            prev = v
        }
        return total.takeIf { it in 1..100 }
    }
}
