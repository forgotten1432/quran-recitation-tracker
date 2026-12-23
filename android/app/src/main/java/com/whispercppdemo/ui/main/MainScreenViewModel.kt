package com.whispercppdemo.ui.main

import android.app.Application
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.whispercpp.whisper.MatchingStrictness
import com.whispercpp.whisper.RecitationAlignmentResult
import com.whispercpp.whisper.WordFeedback
import com.whispercpp.whisper.WordStatus
import com.whispercpp.whisper.alignRecitation
import com.whispercpp.whisper.stripPrependedBasmala
import com.whispercppdemo.BuildConfig
import com.whispercppdemo.asr.QuranRecognizer
import com.whispercppdemo.data.AppUpdateInfo
import com.whispercppdemo.data.MicSourceMode
import com.whispercppdemo.data.PausePreset
import com.whispercppdemo.data.RecitationBookmark
import com.whispercppdemo.data.SessionRecord
import com.whispercppdemo.data.StudyMode
import com.whispercppdemo.data.UpdateCheckResult
import com.whispercppdemo.data.UpdateChecker
import com.whispercppdemo.data.UserPrefsRepository
import com.whispercppdemo.data.UserSettings
import com.whispercppdemo.recorder.AudioSegmentEvent
import com.whispercppdemo.recorder.Recorder
import com.whispercppdemo.recorder.RecorderConfig
import com.whispercppdemo.ui.theme.AppThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.time.LocalDate
import java.util.UUID

data class QuranVerse(
    val surah: Int,
    val ayah: Int,
    val text: String,
) {
    val words: List<String> = text.trim().split(Regex("\\s+")).filter(String::isNotBlank)
}

data class SurahInfo(
    val number: Int,
    val name: String,
    val ayahCount: Int,
    val isMedinan: Boolean,
)

data class RangeWordSlot(
    val globalIndex: Int,
    val surah: Int,
    val ayah: Int,
    val wordIndexInAyah: Int,
    val text: String,
)

data class MistakeDetail(
    val ayah: Int,
    val expected: String,
    val heard: String?,
    val status: WordStatus,
)

data class SessionSummary(
    val surah: Int,
    val surahName: String,
    val startAyah: Int,
    val endAyah: Int,
    val matchedWords: Int,
    val totalWords: Int,
    val wrongWords: Int,
    val missingWords: Int,
    val completedAyahs: Int,
    val durationSeconds: Int,
    val accuracyPercent: Int,
    val isFullComplete: Boolean,
    val mistakes: List<MistakeDetail>,
    val weakAyahNumbers: List<Int>,
)

data class WeakAyahEntry(
    val surah: Int,
    val surahName: String,
    val ayah: Int,
    val mistakeCount: Int,
)

enum class HapticCue { NONE, AYAH_DONE, ERROR_WORD, SESSION_COMPLETE }

private val surahNames = listOf(
    "Fâtiha", "Bakara", "Âl-i İmrân", "Nisâ", "Mâide", "En'âm", "A'râf", "Enfâl", "Tevbe", "Yûnus",
    "Hûd", "Yûsuf", "Ra'd", "İbrâhîm", "Hicr", "Nahl", "İsrâ", "Kehf", "Meryem", "Tâhâ",
    "Enbiyâ", "Hac", "Mü'minûn", "Nûr", "Furkân", "Şuarâ", "Neml", "Kasas", "Ankebût", "Rûm",
    "Lokmân", "Secde", "Ahzâb", "Sebe", "Fâtır", "Yâsîn", "Sâffât", "Sâd", "Zümer", "Mü'min",
    "Fussilet", "Şûrâ", "Zuhruf", "Duhân", "Câsiye", "Ahkâf", "Muhammed", "Fetih", "Hucurât", "Kâf",
    "Zâriyât", "Tûr", "Necm", "Kamer", "Rahmân", "Vâkıa", "Hadîd", "Mücâdele", "Haşr", "Mümtehine",
    "Saff", "Cum'a", "Münâfikûn", "Tegâbün", "Talâk", "Tahrîm", "Mülk", "Kalem", "Hâkka", "Meâric",
    "Nûh", "Cin", "Müzzemmil", "Müddessir", "Kıyâme", "İnsân", "Mürselât", "Nebe", "Nâziât", "Abese",
    "Tekvîr", "İnfitâr", "Mutaffifîn", "İnşikâk", "Burûc", "Târık", "A'lâ", "Gâşiye", "Fecr", "Beled",
    "Şems", "Leyl", "Duhâ", "İnşirâh", "Tîn", "Alak", "Kadr", "Beyyine", "Zilzâl", "Âdiyât",
    "Kâria", "Tekâsür", "Asr", "Hümeze", "Fîl", "Kureyş", "Mâûn", "Kevser", "Kâfirûn", "Nasr",
    "Tebbet", "İhlâs", "Felak", "Nâs"
)

private val medinanSurahs = setOf(
    2, 3, 4, 5, 8, 9, 13, 22, 24, 33, 47, 48, 49, 55, 57, 58, 59, 60, 61, 62, 63, 64, 65, 66, 76, 98, 99, 110
)

class MainScreenViewModel(application: Application) : AndroidViewModel(application) {
    private val repo = UserPrefsRepository(application)

    var settings by mutableStateOf(repo.loadSettings())
        private set
    var bookmarks by mutableStateOf(repo.loadBookmarks())
        private set
    var sessions by mutableStateOf(repo.loadSessions())
        private set
    var masteredAyahs by mutableStateOf(repo.loadMasteredAyahs())
        private set
    var weakAyahCounts by mutableStateOf(repo.loadWeakAyahCounts())
        private set

    var modelReady by mutableStateOf(false)
        private set
    var isRecording by mutableStateOf(false)
        private set
    var isStopping by mutableStateOf(false)
        private set
    var status by mutableStateOf("Çevrimdışı Kur’an modeli hazırlanıyor…")
        private set
    var audioLevel by mutableFloatStateOf(0f)
        private set
    var waveformBars by mutableStateOf(List(18) { 0.08f })
        private set
    var elapsedSeconds by mutableIntStateOf(0)
        private set
    var lastHeardSnippet by mutableStateOf("")
        private set

    var selectedSurah by mutableIntStateOf(settings.lastSurah)
        private set
    var startAyah by mutableIntStateOf(settings.lastStartAyah)
        private set
    var endAyah by mutableIntStateOf(settings.lastEndAyah)
        private set

    var surahs by mutableStateOf<List<SurahInfo>>(emptyList())
        private set
    var selectedVerses by mutableStateOf<List<QuranVerse>>(emptyList())
        private set
    var rangeSlots by mutableStateOf<List<RangeWordSlot>>(emptyList())
        private set
    var alignment by mutableStateOf(
        RecitationAlignmentResult(emptyList(), 0, 0, 0, 0, false)
    )
        private set
    var revealedHints by mutableStateOf<Set<Int>>(emptySet())
        private set
    var sessionSummary by mutableStateOf<SessionSummary?>(null)
        private set

    var hapticEventTick by mutableIntStateOf(0)
        private set
    var lastHapticCue by mutableStateOf(HapticCue.NONE)
        private set

    var availableUpdate by mutableStateOf<AppUpdateInfo?>(null)
        private set
    var isCheckingUpdate by mutableStateOf(false)
        private set
    var updateStatusMessage by mutableStateOf<String?>(null)
        private set

    private val allVerses = mutableListOf<QuranVerse>()
    private val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val recorder = Recorder()
    private var recognizer: QuranRecognizer? = null
    private var segmentChannel: Channel<AudioSegmentEvent>? = null
    private var recognitionJob: Job? = null
    private var timerJob: Job? = null
    private var recordingStartMs: Long = 0L

    private val committedWords = mutableListOf<String>()
    private var lastCompletedAyahCount = 0
    private var lastErrorCount = 0

    val currentSurahInfo: SurahInfo?
        get() = surahs.firstOrNull { it.number == selectedSurah }

    val activeAyah: Int
        get() {
            if (rangeSlots.isEmpty()) return startAyah
            val idx = alignment.cursorIndex.coerceIn(0, rangeSlots.lastIndex)
            return rangeSlots[idx].ayah
        }

    val activeAyahListIndex: Int
        get() {
            val ayah = activeAyah
            return selectedVerses.indexOfFirst { it.ayah == ayah }.coerceAtLeast(0)
        }

    val isCurrentRangeBookmarked: Boolean
        get() = bookmarks.any { it.surah == selectedSurah && it.startAyah == startAyah && it.endAyah == endAyah }

    val todayCompletedAyahs: Int
        get() {
            val today = LocalDate.now().toString()
            return sessions.filter { it.dayKey == today }.sumOf { it.completedAyahs }
        }

    val currentStreakDays: Int
        get() {
            val activeDays = sessions.map { it.dayKey }.toSet()
            if (activeDays.isEmpty()) return 0
            var cursor = LocalDate.now()
            if (cursor.toString() !in activeDays) {
                cursor = cursor.minusDays(1)
                if (cursor.toString() !in activeDays) return 0
            }
            var streak = 0
            while (cursor.toString() in activeDays) {
                streak++
                cursor = cursor.minusDays(1)
            }
            return streak
        }

    val averageAccuracyPercent: Int
        get() {
            val valid = sessions.filter { it.matchedWords + it.errorWords > 0 }
            if (valid.isEmpty()) return 0
            return valid.map { it.accuracyPercent }.average().toInt()
        }

    val totalRecitedWords: Int
        get() = sessions.sumOf { it.matchedWords }

    val totalStudyMinutes: Int
        get() = (sessions.sumOf { it.durationSeconds } + 30) / 60

    val topWeakAyahs: List<WeakAyahEntry>
        get() = weakAyahCounts.entries
            .sortedByDescending { it.value }
            .take(12)
            .mapNotNull { (key, count) ->
                val parts = key.split(":")
                if (parts.size != 2) return@mapNotNull null
                val s = parts[0].toIntOrNull() ?: return@mapNotNull null
                val a = parts[1].toIntOrNull() ?: return@mapNotNull null
                if (s !in 1..114) return@mapNotNull null
                WeakAyahEntry(s, surahNames[s - 1], a, count)
            }

    fun surahName(number: Int): String = surahNames.getOrElse(number - 1) { "$number. Sure" }

    fun masteredCountForSurah(surahNumber: Int): Int {
        val prefix = "$surahNumber:"
        return masteredAyahs.count { it.startsWith(prefix) }
    }

    init {
        viewModelScope.launch {
            try {
                status = "Mushaf ve çevrimdışı ASR motoru hazırlanıyor…"
                val loadedSurahs = withContext(Dispatchers.IO) {
                    loadQuran()
                    recognizer = QuranRecognizer.createFromAssets(getApplication<Application>().assets)
                    (1..114).mapNotNull { number ->
                        val count = allVerses.asSequence().filter { it.surah == number }.maxOfOrNull { it.ayah }
                            ?: return@mapNotNull null
                        SurahInfo(number, surahNames[number - 1], count, number in medinanSurahs)
                    }
                }
                surahs = loadedSurahs
                val maxAyah = loadedSurahs.firstOrNull { it.number == selectedSurah }?.ayahCount ?: 7
                startAyah = startAyah.coerceIn(1, maxAyah)
                endAyah = endAyah.coerceIn(startAyah, maxAyah)
                refreshSelectedRange()
                modelReady = true
                status = "Hazır · ${surahName(selectedSurah)} $startAyah–$endAyah"
                checkForUpdates(manual = false)
            } catch (error: Exception) {
                Log.e(TAG, "Uygulama başlatılamadı", error)
                status = "Hazırlık başarısız: ${error.localizedMessage ?: "Model açılamadı."}"
            }
        }
    }

    private fun loadQuran() {
        val json = getApplication<Application>().assets.open("quran.json").bufferedReader().use { it.readText() }
        val array = JSONArray(json)
        allVerses.clear()
        for (index in 0 until array.length()) {
            val item = array.getJSONObject(index)
            val surah = item.getInt("surah")
            val ayah = item.getInt("ayah")
            val cleanText = stripPrependedBasmala(surah, ayah, item.getString("text"))
            allVerses += QuranVerse(surah, ayah, cleanText)
        }
        check(allVerses.size == 6236) { "Kur’an verisi eksik: ${allVerses.size} ayet yüklendi." }
    }

    private fun refreshSelectedRange() {
        val verses = allVerses.filter { it.surah == selectedSurah && it.ayah in startAyah..endAyah }
        selectedVerses = verses
        val slots = ArrayList<RangeWordSlot>()
        var globalIdx = 0
        for (v in verses) {
            v.words.forEachIndexed { wordIdx, word ->
                slots += RangeWordSlot(globalIdx++, v.surah, v.ayah, wordIdx, word)
            }
        }
        rangeSlots = slots
        resetProgressOnly()
        persistLastPosition()
    }

    private fun persistLastPosition() {
        val updated = settings.copy(
            lastSurah = selectedSurah,
            lastStartAyah = startAyah,
            lastEndAyah = endAyah,
        )
        if (updated != settings) {
            settings = updated
            repo.saveSettings(updated)
        }
    }

    private fun resetProgressOnly() {
        committedWords.clear()
        revealedHints = emptySet()
        lastHeardSnippet = ""
        elapsedSeconds = 0
        lastCompletedAyahCount = 0
        lastErrorCount = 0
        alignment = RecitationAlignmentResult(
            words = rangeSlots.map { WordFeedback(WordStatus.PENDING, it.text, null) },
            cursorIndex = 0,
            matchedCount = 0,
            wrongCount = 0,
            missingCount = 0,
            isComplete = false,
        )
    }

    private fun triggerHaptic(cue: HapticCue) {
        if (!settings.hapticFeedback) return
        lastHapticCue = cue
        hapticEventTick++
    }

    // --- Settings mutators ---

    fun updateTheme(mode: AppThemeMode) = updateSettings { it.copy(themeMode = mode) }
    fun updateStudyMode(mode: StudyMode) = updateSettings { it.copy(studyMode = mode) }
    fun updateFontSize(sp: Float) = updateSettings { it.copy(arabicFontSizeSp = sp.coerceIn(22f, 38f)) }
    fun updateStrictness(strictness: MatchingStrictness) = updateSettings { it.copy(strictness = strictness) }
    fun updatePausePreset(preset: PausePreset) = updateSettings { it.copy(pausePreset = preset) }
    fun updateMicSource(mode: MicSourceMode) = updateSettings { it.copy(micSource = mode) }
    fun updateHapticFeedback(enabled: Boolean) = updateSettings { it.copy(hapticFeedback = enabled) }
    fun updateKeepScreenOn(enabled: Boolean) = updateSettings { it.copy(keepScreenOn = enabled) }
    fun updateAutoStopOnComplete(enabled: Boolean) = updateSettings { it.copy(autoStopOnComplete = enabled) }
    fun updateShowLiveTranscript(enabled: Boolean) = updateSettings { it.copy(showLiveTranscript = enabled) }
    fun updateDailyGoal(goal: Int) = updateSettings { it.copy(dailyAyahGoal = goal.coerceIn(5, 100)) }
    fun completeOnboarding() = updateSettings { it.copy(hasCompletedOnboarding = true) }

    fun dismissUpdateDialog() {
        availableUpdate = null
    }

    fun checkForUpdates(manual: Boolean) {
        if (isCheckingUpdate) return
        viewModelScope.launch {
            isCheckingUpdate = true
            if (manual) updateStatusMessage = "Güncellemeler denetleniyor…"
            when (val res = UpdateChecker.check()) {
                is UpdateCheckResult.Available -> {
                    availableUpdate = res.info
                    updateStatusMessage = "Yeni sürüm hazır: v${res.info.versionName}"
                }
                UpdateCheckResult.UpToDate -> {
                    if (manual) updateStatusMessage = "Uygulama güncel (v${BuildConfig.VERSION_NAME})."
                }
                is UpdateCheckResult.Unavailable -> {
                    if (manual) updateStatusMessage = res.message
                }
            }
            isCheckingUpdate = false
        }
    }

    private fun updateSettings(transform: (UserSettings) -> UserSettings) {
        val next = transform(settings)
        settings = next
        repo.saveSettings(next)
    }

    fun clearAllStats() {
        repo.clearStats()
        sessions = emptyList()
        masteredAyahs = emptySet()
        weakAyahCounts = emptyMap()
    }

    // --- Navigation & Range selection ---

    fun selectSurah(number: Int, start: Int = 1, end: Int? = null) {
        if (isRecording) return
        val info = surahs.firstOrNull { it.number == number } ?: return
        selectedSurah = number
        val clampedStart = start.coerceIn(1, info.ayahCount)
        val defaultEnd = end ?: minOf(clampedStart + 6, info.ayahCount)
        startAyah = clampedStart
        endAyah = defaultEnd.coerceIn(clampedStart, info.ayahCount)
        sessionSummary = null
        refreshSelectedRange()
        status = "${info.name} ($startAyah–$endAyah) · ${rangeSlots.size} kelime"
    }

    fun updateRange(newStart: Int, newEnd: Int) {
        if (isRecording) return
        val maxAyah = currentSurahInfo?.ayahCount ?: 1
        val clampedStart = newStart.coerceIn(1, maxAyah)
        val clampedEnd = newEnd.coerceIn(clampedStart, maxAyah)
        if (clampedStart == startAyah && clampedEnd == endAyah) return
        startAyah = clampedStart
        endAyah = clampedEnd
        sessionSummary = null
        refreshSelectedRange()
        status = "${surahName(selectedSurah)} ($startAyah–$endAyah) · ${rangeSlots.size} kelime"
    }

    fun applyQuickSpan(count: Int) {
        if (isRecording) return
        val maxAyah = currentSurahInfo?.ayahCount ?: 1
        if (count <= 0) {
            updateRange(1, maxAyah)
        } else {
            updateRange(startAyah, minOf(startAyah + count - 1, maxAyah))
        }
    }

    fun advanceToNextRange() {
        if (isRecording) return
        val info = currentSurahInfo ?: return
        val span = (endAyah - startAyah + 1).coerceAtLeast(1)
        if (endAyah < info.ayahCount) {
            val nextStart = endAyah + 1
            val nextEnd = minOf(nextStart + span - 1, info.ayahCount)
            updateRange(nextStart, nextEnd)
        } else if (selectedSurah < 114) {
            selectSurah(selectedSurah + 1)
        }
        sessionSummary = null
    }

    fun goToPreviousRange() {
        if (isRecording) return
        val span = (endAyah - startAyah + 1).coerceAtLeast(1)
        if (startAyah > 1) {
            val prevEnd = startAyah - 1
            val prevStart = (prevEnd - span + 1).coerceAtLeast(1)
            updateRange(prevStart, prevEnd)
        } else if (selectedSurah > 1) {
            selectSurah(selectedSurah - 1)
        }
        sessionSummary = null
    }

    fun drillWeakAyahs(surah: Int, ayahNumbers: List<Int>) {
        if (isRecording || ayahNumbers.isEmpty()) return
        selectSurah(surah, ayahNumbers.min(), ayahNumbers.max())
    }

    fun toggleBookmarkForCurrentRange() {
        val existing = bookmarks.firstOrNull {
            it.surah == selectedSurah && it.startAyah == startAyah && it.endAyah == endAyah
        }
        bookmarks = if (existing != null) {
            bookmarks.filterNot { it.id == existing.id }
        } else {
            val newItem = RecitationBookmark(
                id = UUID.randomUUID().toString(),
                surah = selectedSurah,
                startAyah = startAyah,
                endAyah = endAyah,
                label = "${surahName(selectedSurah)} $startAyah–$endAyah",
                createdAtMs = System.currentTimeMillis(),
            )
            listOf(newItem) + bookmarks
        }
        repo.saveBookmarks(bookmarks)
    }

    fun removeBookmark(id: String) {
        bookmarks = bookmarks.filterNot { it.id == id }
        repo.saveBookmarks(bookmarks)
    }

    // --- Hint & Reset ---

    fun revealNextHint() {
        if (rangeSlots.isEmpty()) return
        val cursor = alignment.cursorIndex.coerceAtMost(rangeSlots.lastIndex)
        revealedHints = revealedHints + cursor
    }

    fun revealActiveAyahHints() {
        val targetAyah = activeAyah
        val indices = rangeSlots.filter { it.ayah == targetAyah }.map { it.globalIndex }
        revealedHints = revealedHints + indices
    }

    fun toggleHintAt(globalIndex: Int) {
        if (globalIndex !in rangeSlots.indices) return
        val currentStatus = alignment.words.getOrNull(globalIndex)?.status
        if (currentStatus != WordStatus.PENDING) return
        revealedHints = if (globalIndex in revealedHints) {
            revealedHints - globalIndex
        } else {
            revealedHints + globalIndex
        }
    }

    fun dismissSummary() {
        sessionSummary = null
    }

    fun resetRecitation() {
        if (isRecording) return
        sessionSummary = null
        resetProgressOnly()
        status = "Sıfırlandı · okumaya başlayabilirsin"
    }

    // --- Recording & Live ASR ---

    fun toggleRecording() {
        if (!modelReady || isStopping) return
        if (isRecording) {
            viewModelScope.launch { finishRecording() }
        } else {
            startRecording()
        }
    }

    private fun startRecording() {
        if (rangeSlots.isEmpty()) {
            status = "Geçerli bir ayet aralığı seç."
            return
        }
        sessionSummary = null
        viewModelScope.launch {
            try {
                resetProgressOnly()
                recordingStartMs = System.currentTimeMillis()
                val referenceWords = rangeSlots.map { it.text }
                val channel = Channel<AudioSegmentEvent>(Channel.UNLIMITED)
                segmentChannel = channel

                recognitionJob = viewModelScope.launch {
                    processSegmentStream(channel, referenceWords)
                }

                timerJob?.cancel()
                timerJob = viewModelScope.launch {
                    while (true) {
                        delay(1000)
                        if (isRecording) {
                            elapsedSeconds = ((System.currentTimeMillis() - recordingStartMs) / 1000L).toInt()
                        }
                    }
                }

                val recorderConfig = RecorderConfig(
                    pauseFrames = settings.pausePreset.frames,
                    preferVoiceRecognition = settings.micSource == MicSourceMode.VOICE_RECOGNITION,
                )

                recorder.startRecording(
                    config = recorderConfig,
                    onSegment = { event -> channel.trySend(event) },
                    onLevel = { level ->
                        audioLevel = level
                        val nextBars = waveformBars.drop(1) + level.coerceIn(0.08f, 1f)
                        waveformBars = nextBars
                    },
                    onError = { error ->
                        Log.e(TAG, "Mikrofon kaydı başarısız", error)
                        viewModelScope.launch {
                            isRecording = false
                            timerJob?.cancel()
                            audioLevel = 0f
                            waveformBars = List(18) { 0.08f }
                            segmentChannel?.close()
                            segmentChannel = null
                            recognitionJob?.cancel()
                            recognitionJob = null
                            status = error.localizedMessage ?: "Mikrofon başlatılamadı."
                        }
                    },
                )
                isRecording = true
                status = "Dinliyor · ${surahName(selectedSurah)} $startAyah. ayetten başla"
            } catch (error: Exception) {
                Log.e(TAG, "Kayıt başlatılamadı", error)
                isRecording = false
                timerJob?.cancel()
                status = error.localizedMessage ?: "Mikrofon açılamadı."
            }
        }
    }

    private suspend fun processSegmentStream(
        channel: Channel<AudioSegmentEvent>,
        referenceWords: List<String>,
    ) {
        val rec = recognizer ?: return
        for (incoming in channel) {
            var current = incoming
            if (!current.isSegmentFinal) {
                while (true) {
                    val next = channel.tryReceive().getOrNull() ?: break
                    current = next
                    if (next.isSegmentFinal) break
                }
            }

            val spoken = try {
                rec.transcribe(current.samples)
            } catch (e: Exception) {
                Log.e(TAG, "ASR hatası", e)
                continue
            }

            val segmentWords = spoken.split(Regex("\\s+")).filter(String::isNotBlank)
            if (current.isSegmentFinal && segmentWords.isNotEmpty()) {
                committedWords.addAll(segmentWords)
            }

            val combined = if (current.isSegmentFinal) {
                committedWords.toList()
            } else {
                committedWords + segmentWords
            }

            if (combined.isEmpty()) continue
            lastHeardSnippet = combined.takeLast(7).joinToString(" ")

            val updated = alignRecitation(
                reference = referenceWords,
                heardRaw = combined,
                final = false,
                strictness = settings.strictness,
            )
            val displayAlignment = if (current.isSegmentFinal) {
                updated
            } else {
                updated.copy(pendingAttemptHeard = null)
            }
            alignment = displayAlignment

            // Trigger gentle haptic cues on newly completed ayahs or newly detected errors.
            val completedNow = countCompletedAyahs(displayAlignment)
            val errorNow = displayAlignment.wrongCount + displayAlignment.missingCount
            if (displayAlignment.isComplete) {
                triggerHaptic(HapticCue.SESSION_COMPLETE)
            } else if (completedNow > lastCompletedAyahCount) {
                triggerHaptic(HapticCue.AYAH_DONE)
            } else if (errorNow > lastErrorCount || (current.isSegmentFinal && displayAlignment.pendingAttemptHeard != null)) {
                triggerHaptic(HapticCue.ERROR_WORD)
            }
            lastCompletedAyahCount = completedNow
            lastErrorCount = errorNow

            status = when {
                displayAlignment.isComplete -> "Mâşâallah! Seçili aralık eksiksiz tamamlandı."
                displayAlignment.pendingAttemptHeard != null ->
                    "Tekrar dene (duyulan: ${displayAlignment.pendingAttemptHeard}) · İpucu alabilirsin"
                displayAlignment.wrongCount > 0 -> "Farklı kelime algılandı · kırmızı işareti kontrol et"
                displayAlignment.missingCount > 0 -> "Atlanan kelime var · turuncu işareti kontrol et"
                else -> "Canlı takip · ${activeAyah}. ayet (${displayAlignment.matchedCount}/${referenceWords.size})"
            }

            if (displayAlignment.isComplete && settings.autoStopOnComplete && isRecording) {
                viewModelScope.launch { finishRecording(autoCompleted = true) }
            }
        }
    }

    private fun countCompletedAyahs(result: RecitationAlignmentResult): Int {
        val byAyah = rangeSlots.groupBy { it.ayah }
        return byAyah.values.count { slots ->
            slots.isNotEmpty() && slots.all { result.words.getOrNull(it.globalIndex)?.status == WordStatus.CORRECT }
        }
    }

    private suspend fun finishRecording(autoCompleted: Boolean = false) {
        if (!isRecording || isStopping) return
        isStopping = true
        timerJob?.cancel()
        if (!autoCompleted) status = "Son kelimeler tamamlanıyor…"
        try {
            recorder.stopRecording()
            isRecording = false
            audioLevel = 0f
            waveformBars = List(18) { 0.08f }
            segmentChannel?.close()
            segmentChannel = null
            recognitionJob?.join()
            recognitionJob = null

            val referenceWords = rangeSlots.map { it.text }
            val finalAlignment = alignRecitation(
                reference = referenceWords,
                heardRaw = committedWords.toList(),
                final = true,
                strictness = settings.strictness,
            )
            alignment = finalAlignment

            val durationSec = ((System.currentTimeMillis() - recordingStartMs) / 1000L).toInt().coerceAtLeast(1)
            elapsedSeconds = durationSec

            if (committedWords.isNotEmpty() && (finalAlignment.matchedCount > 0 || finalAlignment.wrongCount > 0)) {
                recordCompletedSession(finalAlignment, durationSec)
            }

            status = when {
                committedWords.isEmpty() -> "Ses algılanmadı. Mikrofona yakın okuyup tekrar dene."
                finalAlignment.isComplete -> "Mâşâallah! Tüm aralık (${finalAlignment.matchedCount} kelime) doğru okundu."
                finalAlignment.wrongCount > 0 || finalAlignment.missingCount > 0 ->
                    "Tamamlandı · ${finalAlignment.matchedCount} doğru, ${finalAlignment.wrongCount} hatalı, ${finalAlignment.missingCount} atlama"
                else -> "Durduruldu · ${finalAlignment.matchedCount}/${referenceWords.size} kelime okundu"
            }
        } catch (error: Exception) {
            Log.e(TAG, "Kayıt sonlandırma hatası", error)
            status = "Sonlandırma hatası: ${error.localizedMessage ?: "Bilinmeyen hata"}"
        } finally {
            isRecording = false
            isStopping = false
            audioLevel = 0f
            waveformBars = List(18) { 0.08f }
        }
    }

    private fun recordCompletedSession(finalAlignment: RecitationAlignmentResult, durationSec: Int) {
        val slotsByAyah = rangeSlots.groupBy { it.ayah }
        val newlyMastered = mutableSetOf<String>()
        val weakMap = weakAyahCounts.toMutableMap()
        val mistakes = mutableListOf<MistakeDetail>()
        val weakAyahNums = mutableListOf<Int>()

        for ((ayahNum, slots) in slotsByAyah) {
            val feedbacks = slots.mapNotNull { slot ->
                finalAlignment.words.getOrNull(slot.globalIndex)?.let { slot to it }
            }
            if (feedbacks.isEmpty()) continue
            val allCorrect = feedbacks.all { (_, fb) -> fb.status == WordStatus.CORRECT }
            val ayahKey = "$selectedSurah:$ayahNum"
            if (allCorrect) {
                newlyMastered += ayahKey
                // Reduce mistake weight when user masters a previously weak ayah!
                val prevWeak = weakMap[ayahKey] ?: 0
                if (prevWeak <= 1) weakMap.remove(ayahKey) else weakMap[ayahKey] = prevWeak - 1
            } else {
                val ayahErrors = feedbacks.filter { (_, fb) ->
                    fb.status == WordStatus.WRONG_WORD || fb.status == WordStatus.MISSING
                }
                if (ayahErrors.isNotEmpty()) {
                    weakAyahNums += ayahNum
                    weakMap[ayahKey] = (weakMap[ayahKey] ?: 0) + ayahErrors.size
                    for ((slot, fb) in ayahErrors) {
                        mistakes += MistakeDetail(slot.ayah, fb.reference, fb.heard, fb.status)
                    }
                }
            }
        }

        if (newlyMastered.isNotEmpty()) {
            masteredAyahs = masteredAyahs + newlyMastered
            repo.saveMasteredAyahs(masteredAyahs)
        }
        weakAyahCounts = weakMap
        repo.saveWeakAyahCounts(weakMap)

        val record = SessionRecord(
            id = UUID.randomUUID().toString(),
            surah = selectedSurah,
            startAyah = startAyah,
            endAyah = endAyah,
            matchedWords = finalAlignment.matchedCount,
            totalWords = rangeSlots.size,
            errorWords = finalAlignment.wrongCount + finalAlignment.missingCount,
            completedAyahs = newlyMastered.size,
            durationSeconds = durationSec,
            timestampMs = System.currentTimeMillis(),
            dayKey = LocalDate.now().toString(),
        )
        sessions = (listOf(record) + sessions).take(80)
        repo.saveSessions(sessions)

        sessionSummary = SessionSummary(
            surah = selectedSurah,
            surahName = surahName(selectedSurah),
            startAyah = startAyah,
            endAyah = endAyah,
            matchedWords = finalAlignment.matchedCount,
            totalWords = rangeSlots.size,
            wrongWords = finalAlignment.wrongCount,
            missingWords = finalAlignment.missingCount,
            completedAyahs = newlyMastered.size,
            durationSeconds = durationSec,
            accuracyPercent = record.accuracyPercent,
            isFullComplete = finalAlignment.isComplete,
            mistakes = mistakes,
            weakAyahNumbers = weakAyahNums.distinct(),
        )
    }

    override fun onCleared() {
        timerJob?.cancel()
        cleanupScope.launch {
            runCatching { recorder.stopRecording() }
            runCatching { recognizer?.release() }
            recognizer = null
        }
        super.onCleared()
    }

    companion object {
        private const val TAG = "QuranTrackerVM"
    }
}
