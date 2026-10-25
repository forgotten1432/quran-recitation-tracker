package com.whispercpp.whisper

private val vowels = setOf(0x064B, 0x064C, 0x064D, 0x064E, 0x064F, 0x0650, 0x0651, 0x0652, 0x0670)

enum class WordStatus { CORRECT, HARAKA_ERROR, WRONG_WORD, MISSING, EXTRA, PENDING }

data class HarakaDifference(val letterIndex: Int)

data class WordFeedback(
    val status: WordStatus,
    val reference: String?,
    val heard: String?,
    val harakaDifferences: Set<Int> = emptySet(),
)

private data class LetterMarks(val base: String, val marks: String)

private fun isArabicMark(codePoint: Int): Boolean =
    Character.getType(codePoint) == Character.NON_SPACING_MARK.toInt() ||
        Character.getType(codePoint) == Character.COMBINING_SPACING_MARK.toInt() ||
        codePoint == 0x0640

private fun baseLetter(codePoint: Int): String = when (codePoint) {
    0x0622, 0x0623, 0x0625, 0x0671 -> "ا"
    else -> String(Character.toChars(codePoint))
}

private fun normalizeWord(text: String, expandDaggerAlif: Boolean = false): String = buildString {
    text.codePoints().toArray().forEach { codePoint ->
        when {
            codePoint == 0x0670 && expandDaggerAlif -> append("ا")
            !isArabicMark(codePoint) -> append(baseLetter(codePoint))
        }
    }
}

private fun sameWord(first: String, second: String): Boolean =
    normalizeWord(first) == normalizeWord(second) ||
        normalizeWord(first, expandDaggerAlif = true) == normalizeWord(second, expandDaggerAlif = true)

private fun lettersWithMarks(text: String, expandDaggerAlif: Boolean): List<LetterMarks> {
    val result = mutableListOf<LetterMarks>()
    text.codePoints().toArray().forEach { codePoint ->
        if (codePoint == 0x0670) {
            if (expandDaggerAlif) result += LetterMarks("ا", "")
        } else if (isArabicMark(codePoint)) {
            if (result.isNotEmpty() && codePoint in vowels) {
                val previous = result.removeAt(result.lastIndex)
                result += previous.copy(marks = previous.marks + String(Character.toChars(codePoint)))
            }
        } else {
            result += LetterMarks(baseLetter(codePoint), "")
        }
    }
    return result
}

private fun harakaDifferences(reference: String, heard: String): Set<Int> {
    val candidates = (listOf(false, true)).map { expandDaggerAlif ->
        val expected = lettersWithMarks(reference, expandDaggerAlif)
        val actual = lettersWithMarks(heard, expandDaggerAlif)
        val differences = (0 until maxOf(expected.size, actual.size)).filterTo(mutableSetOf()) { index ->
            index >= expected.size || index >= actual.size || expected[index].marks != actual[index].marks
        }
        Triple(expected.map { it.base }, actual.map { it.base }, differences)
    }
    val aligned = candidates.filter { (expected, actual, _) -> expected == actual }
    return (aligned.ifEmpty { candidates }).minByOrNull { it.third.size }?.third.orEmpty()
}

/** Levenshtein alignment that separates omitted words from haraka-only differences. */
fun compareQuranWords(
    reference: List<String>,
    heard: List<String>,
    markUnheardTailMissing: Boolean = true,
): List<WordFeedback> {
    val n = reference.size
    val m = heard.size
    val costs = Array(n + 1) { IntArray(m + 1) }
    for (i in 0..n) costs[i][0] = i
    for (j in 0..m) costs[0][j] = j
    for (i in 1..n) for (j in 1..m) {
        val substitution = if (sameWord(reference[i - 1], heard[j - 1])) 0 else 1
        costs[i][j] = minOf(costs[i - 1][j] + 1, costs[i][j - 1] + 1, costs[i - 1][j - 1] + substitution)
    }

    val operations = mutableListOf<WordFeedback>()
    var i = n
    var j = m
    var hasMatchedWordFromTail = false
    while (i > 0 || j > 0) {
        val same = i > 0 && j > 0 && sameWord(reference[i - 1], heard[j - 1])
        val substitution = if (i > 0 && j > 0 && !same) 1 else 0
        if (i > 0 && j > 0 && costs[i][j] == costs[i - 1][j - 1] + substitution) {
            if (same) {
                val differences = harakaDifferences(reference[i - 1], heard[j - 1])
                operations += WordFeedback(
                    if (differences.isEmpty()) WordStatus.CORRECT else WordStatus.HARAKA_ERROR,
                    reference[i - 1], heard[j - 1], differences
                )
            } else {
                // A substitution is one wrong recitation at this reference position,
                // not both a skipped reference word and an unrelated extra word.
                operations += WordFeedback(WordStatus.WRONG_WORD, reference[i - 1], heard[j - 1])
            }
            hasMatchedWordFromTail = true
            i--; j--
        } else if (i > 0 && costs[i][j] == costs[i - 1][j] + 1) {
            operations += WordFeedback(
                if (!hasMatchedWordFromTail && !markUnheardTailMissing) WordStatus.PENDING else WordStatus.MISSING,
                reference[i - 1], null
            )
            i--
        } else {
            operations += WordFeedback(WordStatus.EXTRA, null, heard[j - 1])
            j--
        }
    }
    return operations.asReversed()
}
