package com.whispercpp.whisper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
        assertTrue(wordsEquivalent("ٱلْمُسْتَقِيمَ", "المستقم"))
    }

    @Test
    fun strictLookaheadBlocksDistinctQuranWordsFromColliding() {
        assertFalse(wordsEquivalent("مِن", "عن"))
        assertFalse(wordsEquivalent("فِى", "من"))
        assertFalse(wordsEquivalent("قُلْ", "كل"))
        assertFalse(wordsEquivalent("هُوَ", "هي"))
        assertFalse(wordsEquivalent("ٱلدِّينِ", "الذين"))
        assertFalse(wordsEquivalent("إِيَّاكَ", "واياك"))
        assertFalse(wordsEquivalent("ٱلنَّاسِ", "الخناس"))
        assertFalse(wordsEquivalent("يُؤْمِنُونَ", "يوقنون"))
        assertFalse(wordsEquivalent("عَلَيْهِمْ", "عليكم"))
    }

    @Test
    fun localCursorMatchingToleratesMinorPhoneMicAndPhoneticSlips() {
        assertTrue(wordsMatchAtCursor("عَظِيمٌ", "لعظيم"))
        assertTrue(wordsMatchAtCursor("لِلَّهِ", "الله"))
        assertTrue(wordsMatchAtCursor("قُلُوبِهِمْ", "كلوبهم"))
        assertTrue(wordsMatchAtCursor("صِرَٰطَ", "سراط"))
        assertTrue(wordsMatchAtCursor("ٱلضَّآلِّينَ", "الظالين"))
        assertTrue(wordsMatchAtCursor("ٱلْمَغْضُوبِ", "المغدوب"))
        assertFalse(wordsMatchAtCursor("نَعْبُدُ", "نسمع"))
        assertFalse(wordsMatchAtCursor("مِن", "عن"))
    }

    @Test
    fun bakaraAyahSevenDoesNotDeadlockOnGarbledWordAndCompletes() {
        val bakara7 = listOf(
            "خَتَمَ", "ٱللَّهُ", "عَلَىٰ", "قُلُوبِهِمْ", "وَعَلَىٰ", "سَمْعِهِمْ",
            "وَعَلَىٰٓ", "أَبْصَٰرِهِمْ", "غِشَٰوَةٌ", "وَلَهُمْ", "عَذَابٌ", "عَظِيمٌ"
        )
        // Real Samsung scenario: slight 1-char slips on قلوبهم/عظيم + garbled Allah/ala still resyncs cleanly.
        val heardCleanish = listOf(
            "ختم", "لله", "علي", "كلوبهم", "وعلي", "سمعهم",
            "وعلي", "ابصرهم", "غشوه", "ولهم", "عذاب", "لعظيم"
        )
        val res1 = alignRecitation(bakara7, heardCleanish, final = true)
        assertTrue(res1.isComplete)
        assertEquals(12, res1.matchedCount)

        // Even if two words (الله على) are completely garbled, tracker resyncs at قلوبهم وعلى instead of deadlocking.
        val heardGarbled = listOf(
            "ختم", "xx", "yy", "قلوبهم", "وعلي", "سمعهم",
            "وعلي", "ابصرهم", "غشوه", "ولهم", "عذاب", "لعظيم"
        )
        val res2 = alignRecitation(bakara7, heardGarbled, final = true)
        assertEquals(12, res2.cursorIndex)
        assertEquals(10, res2.matchedCount)
        assertEquals(WordStatus.CORRECT, res2.words.last().status)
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
    }

    @Test
    fun liveTrackingNeverJumpsAheadMidAyahOnPartialOrNoisyTokens() {
        val fatiha1To3 = listOf(
            "بِسْمِ", "ٱللَّهِ", "ٱلرَّحْمَٰنِ", "ٱلرَّحِيمِ",
            "ٱلْحَمْدُ", "لِلَّهِ", "رَبِّ", "ٱلْعَٰلَمِينَ",
            "ٱلرَّحْمَٰنِ", "ٱلرَّحِيمِ"
        )
        val heard = listOf("بسم", "الله", "الرحيم")
        val result = alignRecitation(fatiha1To3, heard, final = false)

        assertEquals(2, result.cursorIndex)
        assertEquals(WordStatus.CORRECT, result.words[0].status)
        assertEquals(WordStatus.CORRECT, result.words[1].status)
        assertEquals(WordStatus.PENDING, result.words[2].status)
        assertEquals(WordStatus.PENDING, result.words[4].status)
        assertEquals("الرحيم", result.pendingAttemptHeard)
    }

    @Test
    fun repeatedWordAtPauseBoundaryDoesNotDoubleAdvance() {
        val nas = listOf(
            "قُلْ", "أَعُوذُ", "بِرَبِّ", "ٱلنَّاسِ",
            "مَلِكِ", "ٱلنَّاسِ",
            "إِلَٰهِ", "ٱلنَّاسِ"
        )
        val heard = listOf("قل", "اعوذ", "برب", "الناس", "الناس")
        val result = alignRecitation(nas, heard, final = false)

        assertEquals(4, result.cursorIndex)
        assertEquals(WordStatus.PENDING, result.words[4].status)
        assertNull(result.pendingAttemptHeard)
    }

    @Test
    fun selfCorrectionAfterMistakeRevealsWordInGreen() {
        val ref = listOf("إِيَّاكَ", "نَعْبُدُ", "وَإِيَّاكَ", "نَسْتَعِينُ")
        val heard = listOf("اياك", "نسمع", "نعبد")
        val result = alignRecitation(ref, heard, final = false)

        assertEquals(2, result.cursorIndex)
        assertEquals(WordStatus.CORRECT, result.words[0].status)
        assertEquals(WordStatus.CORRECT, result.words[1].status)
        assertNull(result.pendingAttemptHeard)
    }

    @Test
    fun skippedWordRequiresTwoConfirmedFollowingWords() {
        val ref = listOf("ٱلْحَمْدُ", "لِلَّهِ", "رَبِّ", "ٱلْعَٰلَمِينَ")
        val heard = listOf("الحمد", "رب", "العلمين")
        val result = alignRecitation(ref, heard, final = false)

        assertEquals(
            listOf(WordStatus.CORRECT, WordStatus.MISSING, WordStatus.CORRECT, WordStatus.CORRECT),
            result.words.map { it.status }
        )
        assertEquals(1, result.missingCount)
        assertEquals(4, result.cursorIndex)
    }

    @Test
    fun wrongWordIsFlaggedOnceUserMovesToNextExpectedWord() {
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
    fun unmatchedWordAtEndWaitsPatientlyWithoutAdvancingCursor() {
        val ref = listOf("إِيَّاكَ", "نَعْبُدُ", "وَإِيَّاكَ", "نَسْتَعِينُ")
        val heard = listOf("اياك", "نسمع")
        val result = alignRecitation(ref, heard, final = false)

        assertEquals(1, result.cursorIndex)
        assertEquals(WordStatus.CORRECT, result.words[0].status)
        assertEquals(WordStatus.PENDING, result.words[1].status)
        assertNotNull(result.pendingAttemptHeard)
        assertEquals("نسمع", result.pendingAttemptHeard)
    }

    @Test
    fun uthmaniCompoundSplitMatchesCorrectly() {
        val ref = listOf("يَٰٓأَيُّهَا", "ٱلنَّاسُ")
        val heard = listOf("يا", "ايها", "الناس")
        val result = alignRecitation(ref, heard, final = true)

        assertTrue(result.isComplete)
        assertEquals(listOf(WordStatus.CORRECT, WordStatus.CORRECT), result.words.map { it.status })
    }

    @Test
    fun strictnessModesAdjustLocalTolerance() {
        // 1-char slip on a 4-letter word (عظيم <-> لعظيم): rejected in STRICT, accepted in BALANCED & FLEXIBLE.
        assertFalse(wordsMatchAtCursor("عَظِيمٌ", "لعظيم", MatchingStrictness.STRICT))
        assertTrue(wordsMatchAtCursor("عَظِيمٌ", "لعظيم", MatchingStrictness.BALANCED))
        assertTrue(wordsMatchAtCursor("عَظِيمٌ", "لعظيم", MatchingStrictness.FLEXIBLE))

        // 2-char slip on a 5-letter word: accepted only in FLEXIBLE.
        assertFalse(wordsMatchAtCursor("ٱلْمَغْضُوبِ", "المغطب", MatchingStrictness.STRICT))
        assertTrue(wordsMatchAtCursor("ٱلْمَغْضُوبِ", "المغدب", MatchingStrictness.BALANCED))
    }
}
