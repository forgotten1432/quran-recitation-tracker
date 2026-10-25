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
import com.whispercppdemo.media.decodeWaveFile
import com.whispercppdemo.recorder.Recorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File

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
    private var recordingFile: File? = null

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
        if (!modelReady || isTranscribing) return
        if (isRecording) {
            viewModelScope.launch { finishRecording() }
        } else {
            viewModelScope.launch {
                try {
                    recordingFile = File.createTempFile("quran-recitation-", ".wav", getApplication<Application>().cacheDir)
                    recorder.startRecording(recordingFile!!) { error ->
                        Log.e(TAG, "Mikrofon kaydı başarısız", error)
                        viewModelScope.launch {
                            isRecording = false
                            status = error.localizedMessage ?: "Mikrofon kaydı başlatılamadı."
                        }
                    }
                    isRecording = true
                    status = "${currentAyah}. ayeti oku; bitince kaydı durdur."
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
        isRecording = false
        isTranscribing = true
        status = "Okuyuş cihazda çözümleniyor…"
        val file = recordingFile
        try {
            recorder.stopRecording()
            if (file == null || !file.exists() || file.length() <= 44L) {
                status = "Ses kaydı alınamadı. Ayeti yeniden okuyabilirsin."
                return
            }
            val audio = withContext(Dispatchers.IO) { decodeWaveFile(file) }
            if (audio.isEmpty()) {
                status = "Ses kaydı boş. Mikrofon iznini ve girişini kontrol et."
                return
            }
            val transcription = whisper?.transcribeData(audio, printTimestamp = false)
            val spoken = transcription?.text.orEmpty()
                .replace(Regex("\\s+"), " ").trim()
            transcript = spoken
            val verse = verses.firstOrNull { it.surah == selectedSurah && it.ayah == currentAyah }
            if (verse == null || spoken.isBlank() || (transcription?.noSpeechProbability ?: 1f) >= 0.6f) {
                status = "Okuyuş anlaşılamadı. Biraz daha yakından ve tek ayet okuyup yeniden dene."
            } else {
                results[verseKey(verse)] = compareQuranWords(verse.words, spoken.split(Regex("\\s+")))
                status = "${currentAyah}. ayet karşılaştırıldı. Sonuç, ses tanıma tahminine dayanır."
            }
        } catch (error: Exception) {
            Log.e(TAG, "Okuyuş çözümlenemedi", error)
            status = "Çözümleme başarısız: ${error.localizedMessage ?: "Bilinmeyen hata"}"
        } finally {
            file?.delete()
            recordingFile = null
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
            recordingFile?.delete()
        }
        super.onCleared()
    }

    companion object {
        private const val TAG = "QuranRecitation"
    }
}
