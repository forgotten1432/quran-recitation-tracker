package com.whispercpp.whisper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecitationCompareTest {
    @Test
    fun uthmaniMarksAndSpecialLettersNormalizeCleanly() {
        assertTrue(wordsEquivalent("فَسِيحُوا۟", "فسيحوا"))
        assertTrue(wordsEquivalent("وَرَسُولِهِۦٓ", "ورسوله"))
        assertTrue(wordsEquivalent("ٱلصَّلَوٰةَ", "الصلاه"))
        assertTrue(wordsEquivalent("ٱلصَّلَوٰةَ", "الصلوه"))
        assertTrue(wordsEquivalent("ٱلرَّحْمَٰنِ", "الرحمن"))
        assertTrue(wordsEquivalent("ٱلرَّحْمَٰنِ", "الرحمان"))
        assertTrue(wordsEquivalent("ءَامَنُوا۟", "امنوا"))
        assertTrue(wordsEquivalent("ٱلضَّآلِّينَ", "الضالين"))
    }

    @Test
    fun shortParticlesAreMatchedStrictly() {
        assertFalse(wordsEquivalent("مِن", "عن"))
        assertFalse(wordsEquivalent("فِى", "من"))
        assertFalse(wordsEquivalent("قُلْ", "كل"))
        assertFalse(wordsEquivalent("هُوَ", "هي"))
    }

    @Test
    fun stripsPrependedBasmalaForSurahsOtherThanFatiha() {
        val ikhlas1 = "بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ قُلْ هُوَ ٱللَّهُ أَحَدٌ"
        assertEquals("قُلْ هُوَ ٱللَّهُ أَحَدٌ", stripPrependedBasmala(112, 1, ikhlas1))

        val fatiha1 = "بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ"
        assertEquals(fatiha1, stripPrependedBasmala(1, 1, fatiha1))
    }

    @Test
    fun ignoresOptionalIstiadhaAndBasmalaBeforeIkhlas() {
        val ref = listOf("قُلْ", "هُوَ", "ٱللَّهُ", "أَحَدٌ")
        val heard = listOf(
            "اعوذ", "بالله", "من", "الشيطن", "الرجيم",
            "بسم", "الله", "الرحمن", "الرحيم",
            "قل", "هو", "الله", "احد"
        )
        val result = alignRecitation(ref, heard, final = true)
        assertTrue(result.isComplete)
        assertEquals(4, result.matchedCount)
        assertEquals(0, result.wrongCount)
        assertEquals(0, result.missingCount)
    }

    @Test
    fun liveTrackingStaysAnchoredToEarlierRepeatedPhrase() {
        // Fatiha has الرحمن الرحيم in both Ayah 1 and Ayah 3.
        val fatiha1To3 = listOf(
            "بِسْمِ", "ٱللَّهِ", "ٱلرَّحْمَٰنِ", "ٱلرَّحِيمِ",
            "ٱلْحَمْدُ", "لِلَّهِ", "رَبِّ", "ٱلْعَٰلَمِينَ",
            "ٱلرَّحْمَٰنِ", "ٱلرَّحِيمِ"
        )
        val heard = listOf("بسم", "الله", "الرحمن", "الرحيم")
        val result = alignRecitation(fatiha1To3, heard, final = false)

        assertEquals(4, result.cursorIndex)
        assertEquals(4, result.matchedCount)
        assertEquals(WordStatus.CORRECT, result.words[3].status)
        assertEquals(WordStatus.PENDING, result.words[4].status)
        assertEquals(WordStatus.PENDING, result.words[9].status)
    }

    @Test
    fun skippedWordIsFlaggedWhileSubsequentWordsAdvance() {
        val ref = listOf("ٱلْحَمْدُ", "لِلَّهِ", "رَبِّ", "ٱلْعَٰلَمِينَ")
        val heard = listOf("الحمد", "رب", "العلمين")
        val result = alignRecitation(ref, heard, final = false)

        assertEquals(
            listOf(WordStatus.CORRECT, WordStatus.MISSING, WordStatus.CORRECT, WordStatus.CORRECT),
            result.words.map { it.status }
        )
        assertEquals(1, result.missingCount)
    }

    @Test
    fun wrongWordIsFlaggedAtExactPosition() {
        val ref = listOf("إِيَّاكَ", "نَعْبُدُ", "وَإِيَّاكَ", "نَسْتَعِينُ")
        val heard = listOf("اياك", "نسمع", "واياك", "نستعين")
        val result = alignRecitation(ref, heard, final = false)

        assertEquals(
            listOf(WordStatus.CORRECT, WordStatus.WRONG_WORD, WordStatus.CORRECT, WordStatus.CORRECT),
            result.words.map { it.status }
        )
        assertEquals("نسمع", result.words[1].heard)
    }

    @Test
    fun uthmaniCompoundSplitMatchesCorrectly() {
        val ref = listOf("يَٰٓأَيُّهَا", "ٱلنَّاسُ")
        val heard = listOf("يا", "ايها", "الناس")
        val result = alignRecitation(ref, heard, final = true)

        assertTrue(result.isComplete)
        assertEquals(listOf(WordStatus.CORRECT, WordStatus.CORRECT), result.words.map { it.status })
    }
}
