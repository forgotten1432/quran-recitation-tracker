package com.whispercpp.whisper

import java.text.Normalizer

enum class WordStatus { CORRECT, WRONG_WORD, MISSING, PENDING }

data class WordFeedback(
    val status: WordStatus,
    val reference: String,
    val heard: String? = null,
)

data class RecitationAlignmentResult(
    val words: List<WordFeedback>,
    val cursorIndex: Int,
    val matchedCount: Int,
    val wrongCount: Int,
    val missingCount: Int,
    val isComplete: Boolean,
    /** Non-null when the user paused on an unrecognized attempt at cursorIndex without advancing. */
    val pendingAttemptHeard: String? = null,
)

private val uthmaniLetters: Set<Char> =
    "ءابتثجحخدذرزسشصضطظعغفقكلمنهوي".toSet()

// Only weak/vowel-like Arabic letters may be tolerated in 1-char fuzzy matches on long words,
// preventing distinct consonants (e.g. الدين vs الذين, الناس vs الخناس, يؤمنون vs يوقنون) from colliding.
private val weakLetters: Set<Char> = setOf('ا', 'و', 'ي', 'ء', 'ه')

private val basmalaWords = listOf("بسم", "الله", "الرحمن", "الرحيم")
private val istiadhaWords = listOf("اعوذ", "بالله", "من", "الشيطن", "الرجيم")

private fun foldChar(ch: Char): Char = when (ch) {
    'أ', 'إ', 'آ', 'ٱ', 'ٲ', 'ٳ' -> 'ا'
    'ى', 'ئ', 'ے', 'ی' -> 'ي'
    'ؤ' -> 'و'
    'ة' -> 'ه'
    'ک' -> 'ك'
    else -> ch
}

/**
 * Strips all Arabic harakat, Quranic pause/tajweed marks, and folds letter variants
 * into the exact 29-letter Uthmani alphabet produced by quran-asr-small.
 */
fun normalizeUthmaniLetters(text: String, expandDaggerAlif: Boolean = false): String {
    val nfc = Normalizer.normalize(text, Normalizer.Form.NFC)
    val sb = StringBuilder(nfc.length)
    var i = 0
    while (i < nfc.length) {
        val ch = nfc[i]
        if (ch == '\u0670') {
            if (expandDaggerAlif) sb.append('ا')
        } else {
            val folded = foldChar(ch)
            if (folded in uthmaniLetters) {
                sb.append(folded)
            }
        }
        i++
    }
    return sb.toString()
}

/**
 * Produces normalized spelling variants for a Quranic word so Uthmani rasm
 * (e.g. الرحمن, الصلوة, ءامنوا) and Imla'i equivalents match reliably.
 */
fun normalizedVariants(word: String): Set<String> {
    val nfc = Normalizer.normalize(word, Normalizer.Form.NFC)
    val base = normalizeUthmaniLetters(nfc, expandDaggerAlif = false)
    val expanded = normalizeUthmaniLetters(nfc, expandDaggerAlif = true)
    val variants = LinkedHashSet<String>(6)
    if (base.isNotEmpty()) variants += base
    if (expanded.isNotEmpty()) variants += expanded

    // Handle Uthmani waw + dagger alif (e.g. ٱلصَّلَوٰةَ -> الصلاه alongside الصلوه).
    if (nfc.contains("\u0648\u0670")) {
        val replaced = nfc.replace("\u0648\u0670", "ا")
        val v = normalizeUthmaniLetters(replaced, expandDaggerAlif = false)
        if (v.isNotEmpty()) variants += v
    }

    // Handle standalone hamza variants (e.g. ءامنوا <-> امنوا).
    for (v in variants.toList()) {
        if ('ء' in v) {
            val dropped = v.replace("ء", "")
            val asAlif = v.replace('ء', 'ا')
            if (dropped.isNotEmpty()) variants += dropped
            if (asAlif.isNotEmpty()) variants += asAlif
        }
    }
    return variants
}

/**
 * Returns true iff `a` and `b` differ by exactly one insertion/deletion/substitution
 * and that single edit only touches a weak/long-vowel letter (ا، و، ي، ء، ه) in the interior
 * or end (never an initial prefix like و in وإياك vs إياك).
 */
private fun differsBySingleWeakLetter(a: String, b: String): Boolean {
    val la = a.length
    val lb = b.length
    if (minOf(la, lb) < 5) return false
    if (kotlin.math.abs(la - lb) > 1) return false

    if (la == lb) {
        var diffIdx = -1
        for (i in 0 until la) {
            if (a[i] != b[i]) {
                if (diffIdx != -1) return false
                diffIdx = i
            }
        }
        return diffIdx > 0 && a[diffIdx] in weakLetters && b[diffIdx] in weakLetters
    }

    val longer = if (la > lb) a else b
    val shorter = if (la > lb) b else a
    var i = 0
    var j = 0
    var skippedIdx = -1
    while (i < longer.length && j < shorter.length) {
        if (longer[i] == shorter[j]) {
            i++; j++
        } else {
            if (skippedIdx != -1) return false
            skippedIdx = i
            i++
        }
    }
    if (skippedIdx == -1) skippedIdx = longer.lastIndex
    // Reject missing/extra initial prefix (e.g. وإياك vs إياك, والذين vs الذين).
    return skippedIdx > 0 && longer[skippedIdx] in weakLetters
}

fun wordsEquivalent(reference: String, heard: String): Boolean {
    val refVariants = normalizedVariants(reference)
    val heardVariants = normalizedVariants(heard)
    if (refVariants.isEmpty() || heardVariants.isEmpty()) return false
    if (refVariants.any { it in heardVariants }) return true

    for (r in refVariants) {
        for (h in heardVariants) {
            if (differsBySingleWeakLetter(r, h)) return true
        }
    }
    return false
}

/**
 * Tanzil Uthmani prepends Basmala to Ayah 1 of surahs 2..114 (except Surah 9).
 * Strips it so Ayah 1 contains only the ayah's own words.
 */
fun stripPrependedBasmala(surah: Int, ayah: Int, text: String): String {
    if (surah == 1 || ayah != 1) return text.trim()
    val tokens = text.trim().split(Regex("\\s+")).filter(String::isNotBlank)
    if (tokens.size <= 4) return text.trim()
    val head = tokens.take(4).map { normalizeUthmaniLetters(it) }
    return if (head == basmalaWords) {
        tokens.drop(4).joinToString(" ")
    } else {
        text.trim()
    }
}

/**
 * Removes optional leading Isti'adha ("أعوذ بالله من الشيطان الرجيم") and,
 * when the selected range does not itself begin with Basmala, optional leading Basmala
 * so starting a recitation with Euzu-Besmele never produces false errors.
 */
fun stripOptionalRecitationOpening(
    heardWords: List<String>,
    referenceWords: List<String>,
): List<String> {
    var remaining = heardWords.filter { normalizeUthmaniLetters(it).isNotEmpty() }
    if (remaining.isEmpty()) return remaining

    val refNorm = referenceWords.take(4).map { normalizeUthmaniLetters(it) }
    val refStartsWithBasmala = refNorm == basmalaWords

    remaining = stripOpeningPhrase(remaining, istiadhaWords)
    if (!refStartsWithBasmala) {
        remaining = stripOpeningPhrase(remaining, basmalaWords)
    }
    return remaining
}

private fun stripOpeningPhrase(words: List<String>, phrase: List<String>): List<String> {
    if (words.isEmpty()) return words
    if (words.size >= phrase.size) {
        val head = words.take(phrase.size)
        val matches = head.indices.count { idx -> wordsEquivalent(phrase[idx], head[idx]) }
        if (matches >= phrase.size - 1 && wordsEquivalent(phrase[0], head[0])) {
            return words.drop(phrase.size)
        }
    }
    if (words.size < phrase.size && wordsEquivalent(phrase[0], words[0])) {
        var matched = 0
        for (i in words.indices) {
            if (wordsEquivalent(phrase[i], words[i])) matched++ else break
        }
        if (matched == words.size) {
            return emptyList()
        }
    }
    return words
}

/**
 * Strict sequential cursor-locked alignment for live Tarteel-style Quran memorization.
 *
 * Key guarantees so the tracker NEVER guesses ahead or jumps to the next ayah early:
 * 1. Advances `cursor` one word at a time on genuine matches (1:1, 1:2 Uthmani split, or 2:1 merge).
 * 2. Harmless repetitions of the immediately preceding word (self-correction / pause overlap)
 *    are ignored without moving the cursor.
 * 3. A single wrong word at `cursor` does NOT advance the cursor until the user genuinely recites
 *    the following expected word (`cursor + 1`). Until then, the cursor waits patiently and surfaces
 *    `pendingAttemptHeard` on pause/final so the user can retry without spoiling later words.
 * 4. Skipping 1 reference word (`MISSING`) requires at least 2 consecutive matching words right
 *    after it (or matching the very last word of the range on `final = true`).
 * 5. Skipping 2 reference words requires at least 3 consecutive matching words right after them.
 *    Skipping >= 3 words in a single leap is disallowed so an unfinished ayah never teleports
 *    into the next ayah.
 */
fun alignRecitation(
    reference: List<String>,
    heardRaw: List<String>,
    final: Boolean = false,
): RecitationAlignmentResult {
    val n = reference.size
    if (n == 0) {
        return RecitationAlignmentResult(emptyList(), 0, 0, 0, 0, true, null)
    }

    val heard = stripOptionalRecitationOpening(heardRaw, reference)
    val statuses = Array(n) { idx -> WordFeedback(WordStatus.PENDING, reference[idx], null) }
    if (heard.isEmpty()) {
        return RecitationAlignmentResult(statuses.toList(), 0, 0, 0, 0, false, null)
    }

    val refNorm = reference.map { normalizeUthmaniLetters(it) }
    val heardNorm = heard.map { normalizeUthmaniLetters(it) }

    fun matchesAt(rIdx: Int, hIdx: Int): Boolean {
        if (rIdx !in 0 until n || hIdx !in heard.indices) return false
        return wordsEquivalent(reference[rIdx], heard[hIdx])
    }

    fun matchesSplitAt(rIdx: Int, hIdx: Int): Boolean {
        if (rIdx !in 0 until n || hIdx + 1 >= heard.size) return false
        val combined = heardNorm[hIdx] + heardNorm[hIdx + 1]
        return wordsEquivalent(reference[rIdx], combined)
    }

    fun matchesMergeAt(rIdx: Int, hIdx: Int): Boolean {
        if (rIdx + 1 >= n || hIdx !in heard.indices) return false
        val combined = refNorm[rIdx] + refNorm[rIdx + 1]
        return wordsEquivalent(combined, heard[hIdx])
    }

    /** Counts how many consecutive reference words starting at `startR` match heard words from `startH`. */
    fun consecutiveMatches(startR: Int, startH: Int, needed: Int): Boolean {
        var r = startR
        var h = startH
        var count = 0
        while (count < needed && r < n && h < heard.size) {
            when {
                matchesAt(r, h) -> {
                    r++; h++; count++
                }
                matchesSplitAt(r, h) -> {
                    r++; h += 2; count++
                }
                matchesMergeAt(r, h) -> {
                    r += 2; h++; count += 2
                }
                else -> return false
            }
        }
        return count >= needed
    }

    var cursor = 0
    var j = 0
    var pendingAttempt: String? = null

    while (cursor < n && j < heard.size) {
        // 1. Direct match at current cursor.
        if (matchesAt(cursor, j)) {
            statuses[cursor] = WordFeedback(WordStatus.CORRECT, reference[cursor], heard[j])
            cursor++
            j++
            pendingAttempt = null
            continue
        }

        // 2. Uthmani 1-ref <-> 2-heard split (e.g. يَٰٓأَيُّهَا <-> يا ايها).
        if (matchesSplitAt(cursor, j)) {
            statuses[cursor] = WordFeedback(WordStatus.CORRECT, reference[cursor], "${heard[j]} ${heard[j + 1]}")
            cursor++
            j += 2
            pendingAttempt = null
            continue
        }

        // 3. Uthmani 2-ref <-> 1-heard merge (e.g. أَن لَّا <-> الا).
        if (matchesMergeAt(cursor, j)) {
            statuses[cursor] = WordFeedback(WordStatus.CORRECT, reference[cursor], heard[j])
            statuses[cursor + 1] = WordFeedback(WordStatus.CORRECT, reference[cursor + 1], heard[j])
            cursor += 2
            j++
            pendingAttempt = null
            continue
        }

        // 4. Ignore harmless repetition of the last 1-2 already-matched words (self-correction / seam overlap).
        val isRecentRepeat = (cursor >= 1 && matchesAt(cursor - 1, j)) ||
            (cursor >= 2 && matchesAt(cursor - 2, j) && j + 1 < heard.size && matchesAt(cursor - 1, j + 1))
        if (isRecentRepeat) {
            j++
            continue
        }

        // 5. Confirmed 1-word skip (MISSING): require 2 consecutive matching words right after `cursor`,
        //    or on `final = true` allow matching the very last reference word in the range.
        val canConfirmSingleSkip = (cursor + 2 < n && consecutiveMatches(cursor + 1, j, needed = 2)) ||
            (final && cursor + 1 == n - 1 && matchesAt(cursor + 1, j))
        if (canConfirmSingleSkip) {
            statuses[cursor] = WordFeedback(WordStatus.MISSING, reference[cursor], null)
            cursor++
            pendingAttempt = null
            continue
        }

        // 6. Confirmed 1-word substitution (WRONG_WORD): user said a wrong word at `cursor` AND
        //    then clearly recited `cursor + 1` (confirmed by next token matching `cursor + 1`).
        val canConfirmWrongWord = (cursor + 1 < n && j + 1 < heard.size &&
            (matchesAt(cursor + 1, j + 1) || matchesSplitAt(cursor + 1, j + 1) || matchesMergeAt(cursor + 1, j + 1)))
        if (canConfirmWrongWord) {
            statuses[cursor] = WordFeedback(WordStatus.WRONG_WORD, reference[cursor], heard[j])
            cursor++
            j++
            pendingAttempt = null
            continue
        }

        // 7. Confirmed 2-word skip: require 3 consecutive matching words right after the 2 skipped words.
        val canConfirmDoubleSkip = cursor + 4 < n && consecutiveMatches(cursor + 2, j, needed = 3)
        if (canConfirmDoubleSkip) {
            statuses[cursor] = WordFeedback(WordStatus.MISSING, reference[cursor], null)
            statuses[cursor + 1] = WordFeedback(WordStatus.MISSING, reference[cursor + 1], null)
            cursor += 2
            pendingAttempt = null
            continue
        }

        // 8. Otherwise do NOT advance the cursor or guess ahead!
        //    Record the non-trivial attempt so the UI can gently prompt "tekrar dene" on pause,
        //    and move to the next heard token in case the user corrected themselves right after.
        if (heardNorm[j].length >= 2) {
            pendingAttempt = heard[j]
        }
        j++
    }

    val list = statuses.toList()
    val matched = list.count { it.status == WordStatus.CORRECT }
    val wrong = list.count { it.status == WordStatus.WRONG_WORD }
    val missing = list.count { it.status == WordStatus.MISSING }
    val complete = cursor >= n && wrong == 0 && missing == 0

    return RecitationAlignmentResult(
        words = list,
        cursorIndex = cursor,
        matchedCount = matched,
        wrongCount = wrong,
        missingCount = missing,
        isComplete = complete,
        pendingAttemptHeard = if (cursor < n) pendingAttempt else null,
    )
}
