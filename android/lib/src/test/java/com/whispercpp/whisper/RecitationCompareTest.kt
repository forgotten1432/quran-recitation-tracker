package com.whispercpp.whisper

import org.junit.Assert.assertEquals
import org.junit.Test

class RecitationCompareTest {
    @Test
    fun identicalWordsAreCorrect() {
        val result = compareQuranWords(listOf("بِسْمِ", "اللَّهِ"), listOf("بِسْمِ", "اللَّهِ"))

        assertEquals(listOf(WordStatus.CORRECT, WordStatus.CORRECT), result.map { it.status })
    }

    @Test
    fun differentHarakaOnSameLettersIsReportedAtThatLetter() {
        val result = compareQuranWords(listOf("بِسْمِ"), listOf("بَسْمِ"))

        assertEquals(WordStatus.HARAKA_ERROR, result.single().status)
        assertEquals(setOf(0), result.single().harakaDifferences)
    }

    @Test
    fun uthmaniDaggerAlifMatchesOrdinaryAlifSpelling() {
        val result = compareQuranWords(listOf("ٱلرَّحْمَٰنِ"), listOf("الرَّحْمَانِ"))

        assertEquals(WordStatus.CORRECT, result.single().status)
    }

    @Test
    fun omittedDaggerAlifNotationDoesNotBecomeHarakaError() {
        val result = compareQuranWords(listOf("ٱلرَّحْمَٰنِ"), listOf("الرَّحْمَنِ"))

        assertEquals(WordStatus.CORRECT, result.single().status)
    }

    @Test
    fun skippedWordDoesNotShiftFollowingWord() {
        val result = compareQuranWords(
            listOf("أَلِفٌ", "بَاءٌ", "جِيمٌ"),
            listOf("أَلِفٌ", "جِيمٌ")
        )

        assertEquals(
            listOf(WordStatus.CORRECT, WordStatus.MISSING, WordStatus.CORRECT),
            result.map { it.status }
        )
    }

    @Test
    fun wrongWordCountsAsOneReplacementError() {
        val result = compareQuranWords(listOf("أَلِفٌ", "بَاءٌ"), listOf("أَلِفٌ", "تَاءٌ"))

        assertEquals(listOf(WordStatus.CORRECT, WordStatus.WRONG_WORD), result.map { it.status })
        assertEquals("بَاءٌ", result.last().reference)
        assertEquals("تَاءٌ", result.last().heard)
    }

    @Test
    fun unfinishedTrailingWordsStayPendingDuringLiveTracking() {
        val result = compareQuranWords(
            listOf("أَلِفٌ", "بَاءٌ", "جِيمٌ"),
            listOf("أَلِفٌ"),
            markUnheardTailMissing = false
        )

        assertEquals(
            listOf(WordStatus.CORRECT, WordStatus.PENDING, WordStatus.PENDING),
            result.map { it.status }
        )
    }
}
