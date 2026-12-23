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
)

private val uthmaniLetters: Set<Char> =
    "ءابتثجحخدذرزسشصضطظعغفقكلمنهوي".toSet()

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

fun wordsEquivalent(reference: String, heard: String): Boolean {
    val refVariants = normalizedVariants(reference)
    val heardVariants = normalizedVariants(heard)
    if (refVariants.isEmpty() || heardVariants.isEmpty()) return false
    if (refVariants.any { it in heardVariants }) return true

    // Allow tight 1-char acoustic tolerance only on longer words (>= 4 letters)
    // so short particles (من/عن/في/قل/لا/ما) are always matched strictly.
    var bestDist = Int.MAX_VALUE
    var minLen = 0
    for (r in refVariants) {
        for (h in heardVariants) {
            val l = minOf(r.length, h.length)
            if (l < 4 || kotlin.math.abs(r.length - h.length) > 2) continue
            val d = charEditDistance(r, h)
            if (d < bestDist) {
                bestDist = d
                minLen = l
            }
        }
    }
    return (minLen >= 4 && bestDist <= 1) || (minLen >= 7 && bestDist <= 2)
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

    // Strip Isti'adha (full or partial prefix while the user is still saying it).
    remaining = stripOpeningPhrase(remaining, istiadhaWords)

    // Strip Basmala if reference doesn't start with Basmala.
    if (!refStartsWithBasmala) {
        remaining = stripOpeningPhrase(remaining, basmalaWords)
    }

    return remaining
}

private fun stripOpeningPhrase(words: List<String>, phrase: List<String>): List<String> {
    if (words.isEmpty()) return words
    // Check full phrase match first (exact or near-exact).
    if (words.size >= phrase.size) {
        val head = words.take(phrase.size)
        val matches = head.indices.count { idx -> wordsEquivalent(phrase[idx], head[idx]) }
        if (matches >= phrase.size - 1 && wordsEquivalent(phrase[0], head[0])) {
            return words.drop(phrase.size)
        }
    }
    // If the user is currently partway through saying the opening phrase, consume matching prefix.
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

private fun isPartialWordPrefix(reference: String, heard: String): Boolean {
    val h = normalizeUthmaniLetters(heard)
    if (h.length < 2) return false
    return normalizedVariants(reference).any { r -> r.length > h.length && r.startsWith(h) }
}

/**
 * Monotonic, prefix-aware alignment designed for Tarteel-style live recitation tracking
 * across one or multiple ayahs.
 *
 * - Supports 1:1 exact/fuzzy matches, 2:1 Uthmani compound splits (e.g. يَٰٓأَيُّهَا <-> يا ايها),
 *   and 1:2 merges.
 * - Unrecited trailing words remain PENDING (hidden in memorization mode) instead of being
 *   flagged as errors.
 * - Optional leading Isti'adha / Basmala is ignored gracefully.
 */
fun alignRecitation(
    reference: List<String>,
    heardRaw: List<String>,
    final: Boolean = false,
): RecitationAlignmentResult {
    val n = reference.size
    if (n == 0) {
        return RecitationAlignmentResult(emptyList(), 0, 0, 0, 0, true)
    }

    val cleanedHeard = stripOptionalRecitationOpening(heardRaw, reference)
    if (cleanedHeard.isEmpty()) {
        return RecitationAlignmentResult(
            words = reference.map { WordFeedback(WordStatus.PENDING, it, null) },
            cursorIndex = 0,
            matchedCount = 0,
            wrongCount = 0,
            missingCount = 0,
            isComplete = false,
        )
    }

    // During live tracking, if the very last heard token is an incomplete prefix of the next
    // word, we avoid prematurely flagging it as wrong by testing alignment with and without it.
    val m = cleanedHeard.size
    val inf = 1_000_000
    val costSub = 12
    val costSkipRef = 10
    val costExtraHeard = 10

    // Operations encoded as: 1=diag(match/sub), 2=up(missing ref), 3=left(extra heard),
    // 4=merge(2 ref -> 1 heard), 5=split(1 ref -> 2 heard)
    val dp = Array(n + 1) { IntArray(m + 1) { inf } }
    val back = Array(n + 1) { IntArray(m + 1) }

    for (i in 0..n) {
        dp[i][0] = i * costSkipRef
        back[i][0] = 2
    }
    for (j in 0..m) {
        dp[0][j] = j * costExtraHeard
        back[0][j] = 3
    }
    back[0][0] = 0

    val refNorm = reference.map { normalizeUthmaniLetters(it) }
    val heardNorm = cleanedHeard.map { normalizeUthmaniLetters(it) }

    for (i in 1..n) {
        for (j in 1..m) {
            val isMatch = wordsEquivalent(reference[i - 1], cleanedHeard[j - 1])
            val diagCost = dp[i - 1][j - 1] + if (isMatch) 0 else costSub
            val upCost = dp[i - 1][j] + costSkipRef
            val leftCost = dp[i][j - 1] + costExtraHeard

            var best = diagCost
            var op = 1
            if (upCost < best) {
                best = upCost
                op = 2
            }
            if (leftCost < best) {
                best = leftCost
                op = 3
            }

            // 1 reference word matching 2 split heard words (e.g. يَٰٓأَيُّهَا <-> يا ايها).
            if (j >= 2) {
                val combinedHeard = heardNorm[j - 2] + heardNorm[j - 1]
                if (wordsEquivalent(reference[i - 1], combinedHeard)) {
                    val splitCost = dp[i - 1][j - 2]
                    if (splitCost < best) {
                        best = splitCost
                        op = 5
                    }
                }
            }

            // 2 reference words matching 1 merged heard word (e.g. أَن لَّا <-> الا).
            if (i >= 2) {
                val combinedRef = refNorm[i - 2] + refNorm[i - 1]
                if (wordsEquivalent(combinedRef, cleanedHeard[j - 1])) {
                    val mergeCost = dp[i - 2][j - 1]
                    if (mergeCost < best) {
                        best = mergeCost
                        op = 4
                    }
                }
            }

            dp[i][j] = best
            back[i][j] = op
        }
    }

    // Semi-global end selection: find the best reference prefix index `bestI` reached by all
    // `m` heard words. Prefer the earliest prefix on ties so repeated words (e.g. الرحمن الرحيم)
    // stay anchored to the earlier ayah instead of jumping ahead.
    var bestI = 0
    var bestScore = dp[0][m]
    for (i in 1..n) {
        if (dp[i][m] < bestScore) {
            bestScore = dp[i][m]
            bestI = i
        }
    }

    // If live (not final) and the last heard token is a partial prefix of reference[bestI]
    // and was aligned as an extra/wrong word at the very tail, drop that incomplete tail token.
    if (!final && bestI < n && m >= 1 && isPartialWordPrefix(reference[bestI], cleanedHeard[m - 1])) {
        if (back[bestI][m] == 3 || (bestI > 0 && back[bestI][m] == 1 && !wordsEquivalent(reference[bestI - 1], cleanedHeard[m - 1]))) {
            return alignRecitation(reference, cleanedHeard.dropLast(1), final = false)
        }
    }

    val statuses = Array(n) { idx -> WordFeedback(WordStatus.PENDING, reference[idx], null) }
    var i = bestI
    var j = m
    while (i > 0 || j > 0) {
        when (back[i][j]) {
            1 -> {
                val same = wordsEquivalent(reference[i - 1], cleanedHeard[j - 1])
                statuses[i - 1] = WordFeedback(
                    status = if (same) WordStatus.CORRECT else WordStatus.WRONG_WORD,
                    reference = reference[i - 1],
                    heard = cleanedHeard[j - 1],
                )
                i--; j--
            }
            2 -> {
                statuses[i - 1] = WordFeedback(WordStatus.MISSING, reference[i - 1], null)
                i--
            }
            3 -> {
                // Extra/repeated heard word — does not consume a reference slot.
                j--
            }
            4 -> {
                statuses[i - 1] = WordFeedback(WordStatus.CORRECT, reference[i - 1], cleanedHeard[j - 1])
                statuses[i - 2] = WordFeedback(WordStatus.CORRECT, reference[i - 2], cleanedHeard[j - 1])
                i -= 2; j--
            }
            5 -> {
                val joined = "${cleanedHeard[j - 2]} ${cleanedHeard[j - 1]}"
                statuses[i - 1] = WordFeedback(WordStatus.CORRECT, reference[i - 1], joined)
                i--; j -= 2
            }
            else -> break
        }
    }

    // Trim trailing MISSING words inside [0..bestI) back to PENDING during live tracking.
    var cursor = bestI
    while (cursor > 0 && statuses[cursor - 1].status == WordStatus.MISSING) {
        statuses[cursor - 1] = WordFeedback(WordStatus.PENDING, reference[cursor - 1], null)
        cursor--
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
    )
}
