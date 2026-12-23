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
import com.whispercpp.whisper.RecitationAlignmentResult
import com.whispercpp.whisper.WordFeedback
import com.whispercpp.whisper.WordStatus
import com.whispercpp.whisper.alignRecitation
import com.whispercpp.whisper.stripPrependedBasmala
import com.whispercppdemo.asr.QuranRecognizer
import com.whispercppdemo.recorder.AudioSegmentEvent
import com.whispercppdemo.recorder.Recorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray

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
)

data class RangeWordSlot(
    val globalIndex: Int,
    val surah: Int,
    val ayah: Int,
    val wordIndexInAyah: Int,
    val text: String,
)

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

class MainScreenViewModel(application: Application) : AndroidViewModel(application) {
    var modelReady by mutableStateOf(false)
        private set
    var isRecording by mutableStateOf(false)
        private set
    var isStopping by mutableStateOf(false)
        private set
    var memorizationMode by mutableStateOf(true)
        private set
    var status by mutableStateOf("Çevrimdışı Kur’an modeli hazırlanıyor…")
        private set
    var audioLevel by mutableFloatStateOf(0f)
        private set
    var lastHeardSnippet by mutableStateOf("")
        private set

    var selectedSurah by mutableIntStateOf(1)
        private set
    var startAyah by mutableIntStateOf(1)
        private set
    var endAyah by mutableIntStateOf(7)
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

    private val allVerses = mutableListOf<QuranVerse>()
    private val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val recorder = Recorder()
    private var recognizer: QuranRecognizer? = null
    private var segmentChannel: Channel<AudioSegmentEvent>? = null
    private var recognitionJob: Job? = null

    private val committedWords = mutableListOf<String>()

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

    init {
        viewModelScope.launch {
            try {
                status = "Kur’an metni ve 35 MB çevrimdışı model yükleniyor…"
                val loadedSurahs = withContext(Dispatchers.IO) {
                    loadQuran()
                    recognizer = QuranRecognizer.createFromAssets(getApplication<Application>().assets)
                    (1..114).mapNotNull { number ->
                        val count = allVerses.asSequence().filter { it.surah == number }.maxOfOrNull { it.ayah }
                            ?: return@mapNotNull null
                        SurahInfo(number, surahNames[number - 1], count)
                    }
                }
                surahs = loadedSurahs
                refreshSelectedRange()
                modelReady = true
                status = "Çevrimdışı hazır · Fâtiha 1–7 seçili"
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
    }

    private fun resetProgressOnly() {
        committedWords.clear()
        revealedHints = emptySet()
        lastHeardSnippet = ""
        alignment = RecitationAlignmentResult(
            words = rangeSlots.map { WordFeedback(WordStatus.PENDING, it.text, null) },
            cursorIndex = 0,
            matchedCount = 0,
            wrongCount = 0,
            missingCount = 0,
            isComplete = false,
        )
    }

    fun selectSurah(number: Int) {
        if (isRecording) return
        val info = surahs.firstOrNull { it.number == number } ?: return
        selectedSurah = number
        startAyah = 1
        endAyah = minOf(7, info.ayahCount)
        refreshSelectedRange()
        status = "${info.name} ($startAyah–$endAyah) seçildi · okumaya hazır"
    }

    fun updateRange(newStart: Int, newEnd: Int) {
        if (isRecording) return
        val maxAyah = surahs.firstOrNull { it.number == selectedSurah }?.ayahCount ?: 1
        val clampedStart = newStart.coerceIn(1, maxAyah)
        val clampedEnd = newEnd.coerceIn(clampedStart, maxAyah)
        if (clampedStart == startAyah && clampedEnd == endAyah) return
        startAyah = clampedStart
        endAyah = clampedEnd
        refreshSelectedRange()
        val surahName = surahs.firstOrNull { it.number == selectedSurah }?.name ?: "$selectedSurah. sure"
        status = "$surahName ($startAyah–$endAyah) seçildi · ${rangeSlots.size} kelime"
    }

    fun toggleMemorizationMode() {
        memorizationMode = !memorizationMode
    }

    fun revealNextHint() {
        if (rangeSlots.isEmpty()) return
        val cursor = alignment.cursorIndex.coerceAtMost(rangeSlots.lastIndex)
        revealedHints = revealedHints + cursor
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

    fun resetRecitation() {
        if (isRecording) return
        resetProgressOnly()
        status = "Sıfırlandı · okumaya başlayabilirsin"
    }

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
        viewModelScope.launch {
            try {
                resetProgressOnly()
                val referenceWords = rangeSlots.map { it.text }
                val channel = Channel<AudioSegmentEvent>(Channel.UNLIMITED)
                segmentChannel = channel

                recognitionJob = viewModelScope.launch {
                    processSegmentStream(channel, referenceWords)
                }

                recorder.startRecording(
                    onSegment = { event -> channel.trySend(event) },
                    onLevel = { level -> audioLevel = level },
                    onError = { error ->
                        Log.e(TAG, "Mikrofon kaydı başarısız", error)
                        viewModelScope.launch {
                            isRecording = false
                            audioLevel = 0f
                            segmentChannel?.close()
                            segmentChannel = null
                            recognitionJob?.cancel()
                            recognitionJob = null
                            status = error.localizedMessage ?: "Mikrofon başlatılamadı."
                        }
                    },
                )
                isRecording = true
                status = "Dinliyor · okuyuşun canlı takip ediliyor"
            } catch (error: Exception) {
                Log.e(TAG, "Kayıt başlatılamadı", error)
                isRecording = false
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
            // Drain any stale non-final snapshots so live tracking always reflects the freshest audio,
            // while never dropping finalized utterance segments.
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
            if (current.isSegmentFinal) {
                if (segmentWords.isNotEmpty()) {
                    committedWords.addAll(segmentWords)
                }
            }

            val combined = if (current.isSegmentFinal) {
                committedWords.toList()
            } else {
                committedWords + segmentWords
            }

            if (combined.isEmpty()) continue
            lastHeardSnippet = combined.takeLast(6).joinToString(" ")

            val updated = alignRecitation(referenceWords, combined, final = false)
            // Only show a retry prompt after the user pauses (isSegmentFinal), never mid-word.
            val displayAlignment = if (current.isSegmentFinal) {
                updated
            } else {
                updated.copy(pendingAttemptHeard = null)
            }
            alignment = displayAlignment

            status = when {
                displayAlignment.isComplete -> "Mâşâallah! Seçili aralık eksiksiz tamamlandı."
                displayAlignment.pendingAttemptHeard != null ->
                    "Tekrar dene (duyulan: ${displayAlignment.pendingAttemptHeard}) veya İpucu'na bas"
                displayAlignment.wrongCount > 0 -> "Farklı kelime algılandı · kırmızı işareti kontrol et"
                displayAlignment.missingCount > 0 -> "Atlanan kelime var · turuncu işareti kontrol et"
                else -> "Canlı takip · ${activeAyah}. ayet (${displayAlignment.matchedCount}/${referenceWords.size})"
            }

            if (displayAlignment.isComplete && isRecording) {
                viewModelScope.launch { finishRecording(autoCompleted = true) }
            }
        }
    }

    private suspend fun finishRecording(autoCompleted: Boolean = false) {
        if (!isRecording || isStopping) return
        isStopping = true
        if (!autoCompleted) status = "Son kelimeler tamamlanıyor…"
        try {
            recorder.stopRecording()
            isRecording = false
            audioLevel = 0f
            segmentChannel?.close()
            segmentChannel = null
            recognitionJob?.join()
            recognitionJob = null

            val referenceWords = rangeSlots.map { it.text }
            val finalAlignment = alignRecitation(referenceWords, committedWords.toList(), final = true)
            alignment = finalAlignment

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
        }
    }

    override fun onCleared() {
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
