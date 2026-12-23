package com.whispercppdemo.data

import android.content.Context
import com.whispercpp.whisper.MatchingStrictness
import com.whispercppdemo.ui.theme.AppThemeMode
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.util.UUID

enum class StudyMode(val label: String, val subtitle: String) {
    SMART_MEMORIZATION("Akıllı Ezber", "Tüm kelimeler gizli, okudukça açılır"),
    FIRST_WORD_HINT("İlk Kelime Açık", "Her ayetin ilk kelimesi ipucu olarak görünür"),
    OPEN_MUSHAF("Açık Mushaf", "Metin tamamen görünür, canlı takip edilir"),
}

enum class PausePreset(val label: String, val frames: Int, val secondsLabel: String) {
    SHORT("Hızlı (Hadr)", 8, "0,8 sn"),
    NORMAL("Dengeli", 12, "1,2 sn"),
    LONG("Yavaş (Tertîl)", 18, "1,8 sn"),
}

enum class MicSourceMode(val label: String, val subtitle: String) {
    PRIMARY_MIC("Standart Mikrofon", "Samsung/çoğu cihaz için en net ses (Önerilen)"),
    VOICE_RECOGNITION("Ses Tanıma Modu", "Gürültü bastırmalı konuşma kanalı"),
}

data class UserSettings(
    val themeMode: AppThemeMode = AppThemeMode.PARCHMENT,
    val studyMode: StudyMode = StudyMode.SMART_MEMORIZATION,
    val arabicFontSizeSp: Float = 27f,
    val strictness: MatchingStrictness = MatchingStrictness.BALANCED,
    val pausePreset: PausePreset = PausePreset.NORMAL,
    val micSource: MicSourceMode = MicSourceMode.PRIMARY_MIC,
    val hapticFeedback: Boolean = true,
    val keepScreenOn: Boolean = true,
    val autoStopOnComplete: Boolean = true,
    val showLiveTranscript: Boolean = false,
    val dailyAyahGoal: Int = 15,
    val lastSurah: Int = 1,
    val lastStartAyah: Int = 1,
    val lastEndAyah: Int = 7,
    val hasCompletedOnboarding: Boolean = false,
)

data class RecitationBookmark(
    val id: String,
    val surah: Int,
    val startAyah: Int,
    val endAyah: Int,
    val label: String,
    val createdAtMs: Long,
)

data class SessionRecord(
    val id: String,
    val surah: Int,
    val startAyah: Int,
    val endAyah: Int,
    val matchedWords: Int,
    val totalWords: Int,
    val errorWords: Int,
    val completedAyahs: Int,
    val durationSeconds: Int,
    val timestampMs: Long,
    val dayKey: String,
) {
    val accuracyPercent: Int
        get() {
            val attempted = matchedWords + errorWords
            if (attempted <= 0) return 0
            return ((matchedWords * 100f) / attempted).toInt().coerceIn(0, 100)
        }
}

class UserPrefsRepository(context: Context) {
    private val prefs = context.getSharedPreferences("quran_hifz_studio_v1", Context.MODE_PRIVATE)

    fun loadSettings(): UserSettings {
        return UserSettings(
            themeMode = parseEnum(prefs.getString(KEY_THEME, null), AppThemeMode.PARCHMENT),
            studyMode = parseEnum(prefs.getString(KEY_STUDY_MODE, null), StudyMode.SMART_MEMORIZATION),
            arabicFontSizeSp = prefs.getFloat(KEY_FONT_SIZE, 27f).coerceIn(22f, 38f),
            strictness = parseEnum(prefs.getString(KEY_STRICTNESS, null), MatchingStrictness.BALANCED),
            pausePreset = parseEnum(prefs.getString(KEY_PAUSE, null), PausePreset.NORMAL),
            micSource = parseEnum(prefs.getString(KEY_MIC_SOURCE, null), MicSourceMode.PRIMARY_MIC),
            hapticFeedback = prefs.getBoolean(KEY_HAPTIC, true),
            keepScreenOn = prefs.getBoolean(KEY_KEEP_SCREEN_ON, true),
            autoStopOnComplete = prefs.getBoolean(KEY_AUTO_STOP, true),
            showLiveTranscript = prefs.getBoolean(KEY_SHOW_LIVE_TRANSCRIPT, false),
            dailyAyahGoal = prefs.getInt(KEY_DAILY_GOAL, 15).coerceIn(5, 100),
            lastSurah = prefs.getInt(KEY_LAST_SURAH, 1).coerceIn(1, 114),
            lastStartAyah = prefs.getInt(KEY_LAST_START, 1).coerceAtLeast(1),
            lastEndAyah = prefs.getInt(KEY_LAST_END, 7).coerceAtLeast(1),
            hasCompletedOnboarding = prefs.getBoolean(KEY_ONBOARDING_DONE, false),
        )
    }

    fun saveSettings(s: UserSettings) {
        prefs.edit()
            .putString(KEY_THEME, s.themeMode.name)
            .putString(KEY_STUDY_MODE, s.studyMode.name)
            .putFloat(KEY_FONT_SIZE, s.arabicFontSizeSp)
            .putString(KEY_STRICTNESS, s.strictness.name)
            .putString(KEY_PAUSE, s.pausePreset.name)
            .putString(KEY_MIC_SOURCE, s.micSource.name)
            .putBoolean(KEY_HAPTIC, s.hapticFeedback)
            .putBoolean(KEY_KEEP_SCREEN_ON, s.keepScreenOn)
            .putBoolean(KEY_AUTO_STOP, s.autoStopOnComplete)
            .putBoolean(KEY_SHOW_LIVE_TRANSCRIPT, s.showLiveTranscript)
            .putInt(KEY_DAILY_GOAL, s.dailyAyahGoal)
            .putInt(KEY_LAST_SURAH, s.lastSurah)
            .putInt(KEY_LAST_START, s.lastStartAyah)
            .putInt(KEY_LAST_END, s.lastEndAyah)
            .putBoolean(KEY_ONBOARDING_DONE, s.hasCompletedOnboarding)
            .apply()
    }

    fun loadBookmarks(): List<RecitationBookmark> {
        val raw = prefs.getString(KEY_BOOKMARKS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                RecitationBookmark(
                    id = o.optString("id", UUID.randomUUID().toString()),
                    surah = o.getInt("surah"),
                    startAyah = o.getInt("startAyah"),
                    endAyah = o.getInt("endAyah"),
                    label = o.optString("label", ""),
                    createdAtMs = o.optLong("createdAtMs", 0L),
                )
            }
        }.getOrDefault(emptyList())
    }

    fun saveBookmarks(items: List<RecitationBookmark>) {
        val arr = JSONArray()
        for (item in items) {
            arr.put(
                JSONObject()
                    .put("id", item.id)
                    .put("surah", item.surah)
                    .put("startAyah", item.startAyah)
                    .put("endAyah", item.endAyah)
                    .put("label", item.label)
                    .put("createdAtMs", item.createdAtMs)
            )
        }
        prefs.edit().putString(KEY_BOOKMARKS, arr.toString()).apply()
    }

    fun loadSessions(): List<SessionRecord> {
        val raw = prefs.getString(KEY_SESSIONS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                SessionRecord(
                    id = o.optString("id", UUID.randomUUID().toString()),
                    surah = o.getInt("surah"),
                    startAyah = o.getInt("startAyah"),
                    endAyah = o.getInt("endAyah"),
                    matchedWords = o.optInt("matchedWords", 0),
                    totalWords = o.optInt("totalWords", 0),
                    errorWords = o.optInt("errorWords", 0),
                    completedAyahs = o.optInt("completedAyahs", 0),
                    durationSeconds = o.optInt("durationSeconds", 0),
                    timestampMs = o.optLong("timestampMs", 0L),
                    dayKey = o.optString("dayKey", LocalDate.now().toString()),
                )
            }
        }.getOrDefault(emptyList())
    }

    fun saveSessions(items: List<SessionRecord>) {
        val arr = JSONArray()
        for (item in items.take(80)) {
            arr.put(
                JSONObject()
                    .put("id", item.id)
                    .put("surah", item.surah)
                    .put("startAyah", item.startAyah)
                    .put("endAyah", item.endAyah)
                    .put("matchedWords", item.matchedWords)
                    .put("totalWords", item.totalWords)
                    .put("errorWords", item.errorWords)
                    .put("completedAyahs", item.completedAyahs)
                    .put("durationSeconds", item.durationSeconds)
                    .put("timestampMs", item.timestampMs)
                    .put("dayKey", item.dayKey)
            )
        }
        prefs.edit().putString(KEY_SESSIONS, arr.toString()).apply()
    }

    fun loadMasteredAyahs(): Set<String> =
        prefs.getStringSet(KEY_MASTERED_AYAHS, emptySet())?.toSet().orEmpty()

    fun saveMasteredAyahs(keys: Set<String>) {
        prefs.edit().putStringSet(KEY_MASTERED_AYAHS, keys).apply()
    }

    fun loadWeakAyahCounts(): Map<String, Int> {
        val raw = prefs.getString(KEY_WEAK_AYAHS, null) ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            val result = LinkedHashMap<String, Int>()
            val it = obj.keys()
            while (it.hasNext()) {
                val k = it.next()
                result[k] = obj.optInt(k, 0)
            }
            result
        }.getOrDefault(emptyMap())
    }

    fun saveWeakAyahCounts(counts: Map<String, Int>) {
        val obj = JSONObject()
        counts.entries
            .filter { it.value > 0 }
            .sortedByDescending { it.value }
            .take(60)
            .forEach { (k, v) -> obj.put(k, v) }
        prefs.edit().putString(KEY_WEAK_AYAHS, obj.toString()).apply()
    }

    fun clearStats() {
        prefs.edit()
            .remove(KEY_SESSIONS)
            .remove(KEY_MASTERED_AYAHS)
            .remove(KEY_WEAK_AYAHS)
            .apply()
    }

    private inline fun <reified T : Enum<T>> parseEnum(raw: String?, fallback: T): T {
        if (raw.isNullOrBlank()) return fallback
        return runCatching { enumValueOf<T>(raw) }.getOrDefault(fallback)
    }

    companion object {
        private const val KEY_THEME = "theme_mode"
        private const val KEY_STUDY_MODE = "study_mode"
        private const val KEY_FONT_SIZE = "arabic_font_size"
        private const val KEY_STRICTNESS = "matching_strictness"
        private const val KEY_PAUSE = "pause_preset"
        private const val KEY_MIC_SOURCE = "mic_source"
        private const val KEY_HAPTIC = "haptic_feedback"
        private const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
        private const val KEY_AUTO_STOP = "auto_stop"
        private const val KEY_SHOW_LIVE_TRANSCRIPT = "show_live_transcript"
        private const val KEY_DAILY_GOAL = "daily_ayah_goal"
        private const val KEY_LAST_SURAH = "last_surah"
        private const val KEY_LAST_START = "last_start_ayah"
        private const val KEY_LAST_END = "last_end_ayah"
        private const val KEY_BOOKMARKS = "bookmarks_json"
        private const val KEY_SESSIONS = "sessions_json"
        private const val KEY_MASTERED_AYAHS = "mastered_ayahs"
        private const val KEY_WEAK_AYAHS = "weak_ayah_counts_json"
        private const val KEY_ONBOARDING_DONE = "onboarding_done"
    }
}
