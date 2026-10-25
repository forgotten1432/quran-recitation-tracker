package com.whispercppdemo.ui.main

import android.app.Application
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.whispercpp.whisper.WhisperContext
import com.whispercpp.whisper.WordFeedback
import com.whispercpp.whisper.compareQuranWords
import com.whispercppdemo.recorder.Recorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.channels.Channel
import org.json.JSONArray

data class QuranVerse(val surah: Int, val ayah: Int, val text: String) {
    val words: List<String> get() = text.trim().split(Regex("\\s+")).filter(String::isNotBlank)
}

data class SurahInfo(val number: Int, val name: String, val ayahCount: Int)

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
    var isTranscribing by mutableStateOf(false)
        private set
    var isStopping by mutableStateOf(false)
        private set
    var status by mutableStateOf("Uygulama hazırlanıyor…")
        private set
    var transcript by mutableStateOf("")
        private set
    var selectedSurah by mutableStateOf(1)
        private set
    var startAyah by mutableStateOf(1)
        private set
    var endAyah by mutableStateOf(7)
        private set
    var currentAyah by mutableStateOf(1)
        private set

    val results = mutableStateMapOf<String, List<WordFeedback>>()
    private val verses = mutableListOf<QuranVerse>()
    private val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val recorder = Recorder()
    private var whisper: WhisperContext? = null
    private var audioUpdates: Channel<FloatArray>? = null
    private var liveRecognitionJob: kotlinx.coroutines.Job? = null
    private var activeVerse: QuranVerse? = null

    val surahs: List<SurahInfo>
        get() = (1..114).mapNotNull { number ->
            val count = verses.asSequence().filter { it.surah == number }.maxOfOrNull { it.ayah } ?: return@mapNotNull null
            SurahInfo(number, surahNames[number - 1], count)
        }

    val selectedVerses: List<QuranVerse>
        get() = verses.filter { it.surah == selectedSurah && it.ayah in startAyah..endAyah }

    init {
        viewModelScope.launch {
            try {
                status = "Kur’an metni ve model yükleniyor…"
                withContext(Dispatchers.IO) {
                    loadQuran()
                    whisper = WhisperContext.createContextFromAsset(
                        getApplication<Application>().assets,
                        "models/ggml-quran-f16.bin"
                    )
                }
                modelReady = true
                status = "Çevrimdışı hazır · Fâtiha 1. ayeti seçili"
            } catch (error: Exception) {
                Log.e(TAG, "Uygulama başlatılamadı", error)
                status = "Hazırlık başarısız: ${error.localizedMessage ?: "Model veya Kur’an verisi açılamadı."}"
            }
        }
    }

    private fun loadQuran() {
        val json = getApplication<Application>().assets.open("quran.json").bufferedReader().use { it.readText() }
        val array = JSONArray(json)
        for (index in 0 until array.length()) {
            val item = array.getJSONObject(index)
            verses += QuranVerse(item.getInt("surah"), item.getInt("ayah"), item.getString("text"))
        }
        check(verses.size == 6236) { "Kur’an verisi eksik: ${verses.size} ayet yüklendi." }
    }

    fun selectSurah(number: Int) {
        selectedSurah = number
        startAyah = 1
        endAyah = minOf(7, surahs.firstOrNull { it.number == number }?.ayahCount ?: 1)
        currentAyah = 1
        transcript = ""
        status = "${surahNames[number - 1]} suresi seçildi."
    }

    fun updateStartAyah(value: Int) {
        val maxAyah = surahs.firstOrNull { it.number == selectedSurah }?.ayahCount ?: 1
        startAyah = value.coerceIn(1, maxAyah)
        if (endAyah < startAyah) endAyah = startAyah
        currentAyah = startAyah
    }

    fun updateEndAyah(value: Int) {
        val maxAyah = surahs.firstOrNull { it.number == selectedSurah }?.ayahCount ?: 1
        endAyah = value.coerceIn(startAyah, maxAyah)
        if (currentAyah !in startAyah..endAyah) currentAyah = startAyah
    }

    fun selectCurrentAyah(ayah: Int) {
        if (ayah in startAyah..endAyah) currentAyah = ayah
    }

    fun toggleRecording() {
        if (!modelReady) return
        if (isRecording) {
            viewModelScope.launch { finishRecording() }
        } else {
            viewModelScope.launch {
                try {
                    val verse = verses.firstOrNull { it.surah == selectedSurah && it.ayah == currentAyah }
                    if (verse == null) {
                        status = "Seçilen ayet bulunamadı."
                        return@launch
                    }
                    activeVerse = verse
                    results[verseKey(verse)] = verse.words.map { WordFeedback(com.whispercpp.whisper.WordStatus.PENDING, it, null) }
                    transcript = ""
                    val updates = Channel<FloatArray>(Channel.CONFLATED)
                    audioUpdates = updates
                    liveRecognitionJob = viewModelScope.launch {
                        for (audio in updates) processAudioUpdate(verse, audio, final = false)
                    }
                    recorder.startRecording({ audio -> updates.trySend(audio) }) { error ->
                        Log.e(TAG, "Mikrofon kaydı başarısız", error)
                        viewModelScope.launch {
                            isRecording = false
                            audioUpdates?.close()
                            audioUpdates = null
                            liveRecognitionJob?.cancel()
                            liveRecognitionJob = null
                            isTranscribing = false
                            status = error.localizedMessage ?: "Mikrofon kaydı başlatılamadı."
                        }
                    }
                    isRecording = true
                    status = "Canlı takip başladı · ayeti oku."
                } catch (error: Exception) {
                    Log.e(TAG, "Kayıt başlatılamadı", error)
                    isRecording = false
                    status = error.localizedMessage ?: "Mikrofon açılamadı."
                }
            }
        }
    }

    private suspend fun finishRecording() {
        if (!isRecording) return
        isStopping = true
        status = "Son okuyuş kontrol ediliyor…"
        try {
            val audio = recorder.stopRecording()
            isRecording = false
            audioUpdates?.close()
            audioUpdates = null
            liveRecognitionJob?.join()
            liveRecognitionJob = null
            val verse = activeVerse
            if (audio.isEmpty() || verse == null) {
                status = "Ses kaydı alınamadı. Ayeti yeniden okuyabilirsin."
                return
            }
            processAudioUpdate(verse, audio, final = true)
        } catch (error: Exception) {
            Log.e(TAG, "Okuyuş çözümlenemedi", error)
            status = "Çözümleme başarısız: ${error.localizedMessage ?: "Bilinmeyen hata"}"
        } finally {
            isRecording = false
            isTranscribing = false
            isStopping = false
            activeVerse = null
        }
    }

    private suspend fun processAudioUpdate(verse: QuranVerse, audio: FloatArray, final: Boolean) {
        if (audio.size < 16000 * 2) return
        isTranscribing = true
        if (isRecording) status = "Canlı okuyuş çözümleniyor…"
        try {
            val transcription = whisper?.transcribeData(audio, printTimestamp = false)
            val spoken = transcription?.text.orEmpty().replace(Regex("\\s+"), " ").trim()
            if (spoken.isBlank() || (transcription?.noSpeechProbability ?: 1f) >= 0.6f) return
            transcript = spoken
            val feedback = compareQuranWords(verse.words, spoken.split(Regex("\\s+")), markUnheardTailMissing = final)
            results[verseKey(verse)] = feedback
            val foundHaraka = feedback.any { it.status == com.whispercpp.whisper.WordStatus.HARAKA_ERROR }
            val foundWordError = feedback.any {
                it.status == com.whispercpp.whisper.WordStatus.MISSING ||
                    it.status == com.whispercpp.whisper.WordStatus.EXTRA ||
                    it.status == com.whispercpp.whisper.WordStatus.WRONG_WORD
            }
            status = when {
                final && !foundHaraka && !foundWordError -> "Ayet tamamlandı · okuyuş doğru görünüyor."
                foundHaraka -> "Hareke farkı algılandı · turuncu işaretli kelimeyi kontrol et."
                foundWordError -> "Kelime farkı algılandı · kırmızı işaretleri kontrol et."
                final -> "Ayet karşılaştırıldı · sonuç ses tanıma tahminidir."
                else -> "Canlı takip · okudukça metin güncelleniyor."
            }
        } catch (error: Exception) {
            Log.e(TAG, "Canlı okuyuş çözümlenemedi", error)
            if (isRecording) status = "Canlı çözümleme sürüyor; ses kaydı devam ediyor."
        } finally {
            isTranscribing = false
        }
    }

    fun feedbackFor(verse: QuranVerse): List<WordFeedback> = results[verseKey(verse)].orEmpty()

    fun retryCurrentAyah() {
        results.remove("$selectedSurah:$currentAyah")
        transcript = ""
        status = "${currentAyah}. ayeti yeniden okuyabilirsin."
    }

    private fun verseKey(verse: QuranVerse) = "${verse.surah}:${verse.ayah}"

    override fun onCleared() {
        cleanupScope.launch {
            runCatching { recorder.stopRecording() }
            whisper?.release()
            whisper = null
        }
        super.onCleared()
    }

    companion object {
        private const val TAG = "QuranRecitation"
    }
}
