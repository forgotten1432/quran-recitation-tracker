package com.whispercpp.whisper

import java.text.Normalizer

enum class WordStatus { CORRECT, WRONG_WORD, MISSING, PENDING }

enum class MatchingStrictness(val label: String, val subtitle: String) {
    FLEXIBLE("Esnek", "Hızlı akış ve gürültülü ortamlar için toleranslı"),
    BALANCED("Dengeli", "1 harf / fonetik yakınlık toleranslı (Önerilen)"),
    STRICT("Sıkı", "Hafızlık sınavı için katı kelime doğrulaması"),
}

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
 * Coarse phonetic folding for local cursor-only matching (handles common phone-mic /
 * non-native emphatic-plain confusions like ص/س، ض/د/ظ، ذ/ز، ث/س، ط/ت، ق/ك، ح/ه، ع/ا).
 * Never used for lookahead/skip jumps so distinct words never cause premature advancing.
 */
private fun phoneticFold(word: String): String = buildString(word.length) {
    for (ch in word) {
        append(
            when (ch) {
                'ص', 'ث' -> 'س'
                'ض', 'ظ', 'ذ' -> 'د'
                'ط' -> 'ت'
                'ق' -> 'ك'
                'ح' -> 'ه'
                'ع', 'ء' -> 'ا'
                else -> ch
            }
        )
    }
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

private fun charEditDistance(a: String, b: String): Int {
    val n = a.length
    val m = b.length
    if (n == 0) return m
    if (m == 0) return n
    var prev = IntArray(m + 1) { it }
    var curr = IntArray(m + 1)
    for (i in 1..n) {
        curr[0] = i
        val ca = a[i - 1]
        for (j in 1..m) {
            val cost = if (ca == b[j - 1]) 0 else 1
            curr[j] = minOf(prev[j] + 1, curr[j - 1] + 1, prev[j - 1] + cost)
        }
        val tmp = prev
        prev = curr
        curr = tmp
    }
    return prev[m]
}

private fun differsBySingleWeakLetter(a: String, b: String): Boolean {
    val la = a.length
    val lb = b.length
    if (minOf(la, lb) < 4) return false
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
    return skippedIdx > 0 && longer[skippedIdx] in weakLetters
}

/**
 * Strict word equivalence used for skip-ahead / re-anchor lookahead so distinct Quran words
 * (e.g. الدين vs الذين, الناس vs الخناس, إياك vs وإياك) NEVER trigger false jumps.
 */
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
 * Local word match used ONLY at the exact expected cursor position (`reference[cursor]`).
 * Tolerates minor 1-letter phone-mic/CTC glitches (e.g. عظيم <-> لعظيم, لله <-> الله,
 * قلوبهم <-> كلوبهم, صراط <-> سراط, الضالين <-> الظالين) while still rejecting genuinely
 * different words.
 */
fun wordsMatchAtCursor(
    reference: String,
    heard: String,
    strictness: MatchingStrictness = MatchingStrictness.BALANCED,
): Boolean {
    if (wordsEquivalent(reference, heard)) return true

    val refVariants = normalizedVariants(reference)
    val heardVariants = normalizedVariants(heard)
    if (refVariants.isEmpty() || heardVariants.isEmpty()) return false

    for (r in refVariants) {
        for (h in heardVariants) {
            val minLen = minOf(r.length, h.length)
            val maxLen = maxOf(r.length, h.length)

            // Special high-frequency Quranic boundary pair: لله <-> الله
            if ((r == "لله" && h == "الله") || (r == "الله" && h == "لله")) return true

            if (strictness == MatchingStrictness.STRICT) {
                // Strict mode: only allow phonetic-identical matches on >= 5-letter words.
                if (minLen >= 5 && phoneticFold(r) == phoneticFold(h)) return true
                continue
            }

            // Balanced & Flexible: phonetic-identical match on >= 3-letter words.
            if (minLen >= 3 && phoneticFold(r) == phoneticFold(h)) return true

            // 1-char edit tolerance on >= 4-letter words (e.g. عظيم <-> لعظيم, عليهم <-> علهم).
            if (minLen >= 4 && maxLen - minLen <= 1 && charEditDistance(r, h) <= 1) return true

            // Phonetic-folded 1-char edit tolerance on >= 5-letter words.
            if (minLen >= 5 && maxLen - minLen <= 1 && charEditDistance(phoneticFold(r), phoneticFold(h)) <= 1) {
                return true
            }

            // 2-char edit tolerance on long words.
            val longLen = if (strictness == MatchingStrictness.FLEXIBLE) 5 else 7
            if (minLen >= longLen && maxLen - minLen <= 2 && charEditDistance(r, h) <= 2) return true

            if (strictness == MatchingStrictness.FLEXIBLE &&
                minLen >= 6 && maxLen - minLen <= 2 &&
                charEditDistance(phoneticFold(r), phoneticFold(h)) <= 2
            ) {
                return true
            }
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
        val matches = head.indices.count { idx -> wordsMatchAtCursor(phrase[idx], head[idx]) }
        if (matches >= phrase.size - 1 && wordsMatchAtCursor(phrase[0], head[0])) {
            return words.drop(phrase.size)
        }
    }
    if (words.size < phrase.size && wordsMatchAtCursor(phrase[0], words[0])) {
        var matched = 0
        for (i in words.indices) {
            if (wordsMatchAtCursor(phrase[i], words[i])) matched++ else break
        }
        if (matched == words.size) {
            return emptyList()
        }
    }
    return words
}

/**
 * Asymmetric sequential cursor-locked alignment for live Tarteel-style Quran memorization:
 *
 * - At the exact expected word (`cursor`), uses forgiving local matching (`wordsMatchAtCursor`)
 *   so 1-letter phone-mic glitches or emphatic-plain slips (`عظيم` <-> `لعظيم`, `لله` <-> `الله`,
 *   `قلوبهم` <-> `كلوبهم`) flow smoothly without stalling.
 * - For skipping ahead or re-anchoring after a garbled stretch, requires strict consecutive
 *   anchor matches (`wordsEquivalent` / `wordsMatchAtCursor`) within a bounded local window
 *   (`MAX_RESYNC_LOOKAHEAD = 6`), preventing both premature ayah jumps AND permanent deadlocks.
 */
fun alignRecitation(
    reference: List<String>,
    heardRaw: List<String>,
    final: Boolean = false,
    strictness: MatchingStrictness = MatchingStrictness.BALANCED,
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

    fun matchesLocal(rIdx: Int, hIdx: Int): Boolean {
        if (rIdx !in 0 until n || hIdx !in heard.indices) return false
        return wordsMatchAtCursor(reference[rIdx], heard[hIdx], strictness)
    }

    fun matchesStrict(rIdx: Int, hIdx: Int): Boolean {
        if (rIdx !in 0 until n || hIdx !in heard.indices) return false
        return wordsEquivalent(reference[rIdx], heard[hIdx])
    }

    fun matchesSplit(rIdx: Int, hIdx: Int): Boolean {
        if (rIdx !in 0 until n || hIdx + 1 >= heard.size) return false
        val combined = heardNorm[hIdx] + heardNorm[hIdx + 1]
        return wordsMatchAtCursor(reference[rIdx], combined, strictness)
    }

    fun matchesMerge(rIdx: Int, hIdx: Int): Boolean {
        if (rIdx + 1 >= n || hIdx !in heard.indices) return false
        val combined = refNorm[rIdx] + refNorm[rIdx + 1]
        return wordsMatchAtCursor(combined, heard[hIdx], strictness)
    }

    fun consecutiveAnchor(startR: Int, startH: Int, needed: Int, strictFirst: Boolean): Boolean {
        var r = startR
        var h = startH
        var count = 0
        while (count < needed && r < n && h < heard.size) {
            val ok = if (strictFirst && count == 0) matchesStrict(r, h) else matchesLocal(r, h)
            when {
                ok -> {
                    r++; h++; count++
                }
                matchesSplit(r, h) -> {
                    r++; h += 2; count++
                }
                matchesMerge(r, h) -> {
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
    // Buffer unmatched heard tokens at the current cursor so if we resync ahead we can distinguish
    // substituted/garbled words from genuinely skipped words.
    val unmatchedAtCursor = ArrayList<String>(6)

    while (cursor < n && j < heard.size) {
        // 1. Direct match at current cursor (local phonetic/1-char tolerance).
        if (matchesLocal(cursor, j)) {
            statuses[cursor] = WordFeedback(WordStatus.CORRECT, reference[cursor], heard[j])
            cursor++
            j++
            pendingAttempt = null
            unmatchedAtCursor.clear()
            continue
        }

        // 2. 1-ref <-> 2-heard split (e.g. يَٰٓأَيُّهَا <-> يا ايها).
        if (matchesSplit(cursor, j)) {
            statuses[cursor] = WordFeedback(WordStatus.CORRECT, reference[cursor], "${heard[j]} ${heard[j + 1]}")
            cursor++
            j += 2
            pendingAttempt = null
            unmatchedAtCursor.clear()
            continue
        }

        // 3. 2-ref <-> 1-heard merge (e.g. خَتَمَ ٱللَّهُ <-> ختمالله, أَن لَّا <-> الا).
        if (matchesMerge(cursor, j)) {
            statuses[cursor] = WordFeedback(WordStatus.CORRECT, reference[cursor], heard[j])
            statuses[cursor + 1] = WordFeedback(WordStatus.CORRECT, reference[cursor + 1], heard[j])
            cursor += 2
            j++
            pendingAttempt = null
            unmatchedAtCursor.clear()
            continue
        }

        // 4. Ignore harmless repetition of the last 1-2 already-matched words (pause seam / self-repeat).
        val isRecentRepeat = (cursor >= 1 && matchesStrict(cursor - 1, j)) ||
            (cursor >= 2 && matchesStrict(cursor - 2, j) && j + 1 < heard.size && matchesStrict(cursor - 1, j + 1))
        if (isRecentRepeat) {
            j++
            continue
        }

        // 5. Confirmed 1-word skip (MISSING): 2 consecutive anchor words match starting at cursor+1,
        //    or on `final = true` the very last reference word matches.
        val canConfirmSingleSkip = (cursor + 2 < n && consecutiveAnchor(cursor + 1, j, needed = 2, strictFirst = true)) ||
            (final && cursor + 1 == n - 1 && matchesLocal(cursor + 1, j))
        if (canConfirmSingleSkip) {
            statuses[cursor] = if (unmatchedAtCursor.isNotEmpty()) {
                WordFeedback(WordStatus.WRONG_WORD, reference[cursor], unmatchedAtCursor.removeAt(0))
            } else {
                WordFeedback(WordStatus.MISSING, reference[cursor], null)
            }
            cursor++
            pendingAttempt = null
            unmatchedAtCursor.clear()
            continue
        }

        // 6. Confirmed 1-word substitution (WRONG_WORD): user said a wrong/garbled word at `cursor`
        //    AND the very next heard token matches `cursor + 1` cleanly.
        val canConfirmWrongWord = cursor + 1 < n && j + 1 < heard.size &&
            (matchesStrict(cursor + 1, j + 1) || matchesSplit(cursor + 1, j + 1) || matchesMerge(cursor + 1, j + 1))
        if (canConfirmWrongWord) {
            statuses[cursor] = WordFeedback(WordStatus.WRONG_WORD, reference[cursor], heard[j])
            cursor++
            j++
            pendingAttempt = null
            unmatchedAtCursor.clear()
            continue
        }

        // 7. Bounded local resync (deadlock breaker): if 2..6 words ahead has a strong anchor of
        //    at least 2 consecutive matching words (with strict first match), advance past the
        //    garbled/skipped span instead of staying permanently stuck on one bad mic word.
        val maxLookahead = minOf(6, n - cursor - 2)
        var resyncDelta = -1
        for (delta in 2..maxLookahead) {
            val needed = if (delta <= 3) 2 else 3
            if (cursor + delta + needed <= n && consecutiveAnchor(cursor + delta, j, needed = needed, strictFirst = true)) {
                resyncDelta = delta
                break
            }
        }
        if (resyncDelta > 0) {
            for (k in 0 until resyncDelta) {
                val idx = cursor + k
                statuses[idx] = if (unmatchedAtCursor.isNotEmpty()) {
                    WordFeedback(WordStatus.WRONG_WORD, reference[idx], unmatchedAtCursor.removeAt(0))
                } else {
                    WordFeedback(WordStatus.MISSING, reference[idx], null)
                }
            }
            cursor += resyncDelta
            pendingAttempt = null
            unmatchedAtCursor.clear()
            continue
        }

        // 8. Do NOT guess ahead on an unconfirmed single token; record and wait.
        if (heardNorm[j].length >= 2) {
            pendingAttempt = heard[j]
            if (unmatchedAtCursor.size < 6) unmatchedAtCursor.add(heard[j])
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
