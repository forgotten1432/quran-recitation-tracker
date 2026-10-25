package com.whispercppdemo.ui.main

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.core.content.ContextCompat
import com.whispercpp.whisper.WordFeedback
import com.whispercpp.whisper.WordStatus

private val green = Color(0xFF16734A)
private val amber = Color(0xFFB76E00)
private val red = Color(0xFFB3261E)
private val muted = Color(0xFF7B8381)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(viewModel: MainScreenViewModel) {
    val context = LocalContext.current
    val microphonePermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) viewModel.toggleRecording()
    }

    Scaffold(
        containerColor = Color(0xFFF7F7F3),
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Kur’an Okuyuş Takip", fontWeight = FontWeight.SemiBold)
                        Text("Kişisel · Çevrimdışı", style = MaterialTheme.typography.labelSmall, color = muted)
                    }
                }
            )
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SelectionPanel(viewModel)
                StatusPanel(
                    status = viewModel.status,
                    ready = viewModel.modelReady,
                    recording = viewModel.isRecording,
                    busy = viewModel.isTranscribing || viewModel.isStopping
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(
                        onClick = {
                            if (viewModel.isRecording) viewModel.toggleRecording()
                            else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                                viewModel.toggleRecording()
                            } else microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        enabled = viewModel.modelReady && !viewModel.isStopping && (!viewModel.isTranscribing || viewModel.isRecording),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (viewModel.isRecording) red else Color(0xFF12644A)
                        ),
                        modifier = Modifier.weight(1f).height(54.dp)
                    ) {
                        Icon(if (viewModel.isRecording) Icons.Default.Stop else Icons.Default.Mic, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (viewModel.isRecording) "Takibi durdur" else "Canlı okumayı başlat")
                    }
                    OutlinedButton(
                        onClick = viewModel::retryCurrentAyah,
                        enabled = viewModel.modelReady && !viewModel.isRecording && !viewModel.isTranscribing && !viewModel.isStopping,
                        modifier = Modifier.height(54.dp)
                    ) { Text("Yeniden") }
                }
                if (viewModel.transcript.isNotBlank()) {
                    Text("Tanıma çıktısı", style = MaterialTheme.typography.labelMedium, color = muted)
                    Text(
                        viewModel.transcript,
                        modifier = Modifier.fillMaxWidth().background(Color.White, RoundedCornerShape(12.dp)).padding(12.dp),
                        fontSize = 18.sp,
                        textAlign = TextAlign.Right,
                        color = Color(0xFF33413B)
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LegendDot(green); Text("Doğru", style = MaterialTheme.typography.labelSmall)
                    LegendDot(amber); Text("Hareke", style = MaterialTheme.typography.labelSmall)
                    LegendDot(red); Text("Kelime", style = MaterialTheme.typography.labelSmall)
                    LegendDot(muted); Text("Bekliyor", style = MaterialTheme.typography.labelSmall)
                }
            }

            if (!viewModel.modelReady) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(viewModel.selectedVerses, key = { "${it.surah}:${it.ayah}" }) { verse ->
                        VerseCard(
                            verse = verse,
                            feedback = viewModel.feedbackFor(verse),
                            selected = verse.ayah == viewModel.currentAyah,
                            onClick = { viewModel.selectCurrentAyah(verse.ayah) }
                        )
                    }
                    item {
                        Text(
                            "Kur’an metni © 2007–2021 Tanzil Project · CC BY 3.0 · Lisans ve kaynak",
                            modifier = Modifier.fillMaxWidth().clickable {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://tanzil.net/docs/Text_License")))
                            }.padding(vertical = 8.dp),
                            color = muted,
                            style = MaterialTheme.typography.labelSmall,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectionPanel(viewModel: MainScreenViewModel) {
    var expanded by remember { mutableStateOf(false) }
    var startText by remember(viewModel.selectedSurah, viewModel.startAyah) { mutableStateOf(viewModel.startAyah.toString()) }
    var endText by remember(viewModel.selectedSurah, viewModel.endAyah) { mutableStateOf(viewModel.endAyah.toString()) }
    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Okuma aralığı", style = MaterialTheme.typography.labelLarge, color = Color(0xFF40554B))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("${viewModel.selectedSurah}. ${viewModel.surahs.firstOrNull { it.number == viewModel.selectedSurah }?.name ?: "Sure"}", maxLines = 1)
                    }
                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }, modifier = Modifier.heightIn(max = 360.dp)) {
                        viewModel.surahs.forEach { surah ->
                            DropdownMenuItem(
                                text = { Text("${surah.number}. ${surah.name}") },
                                onClick = { expanded = false; viewModel.selectSurah(surah.number) }
                            )
                        }
                    }
                }
                NumberField("Başla", startText, { startText = it; it.toIntOrNull()?.let(viewModel::updateStartAyah) }, Modifier.width(82.dp))
                NumberField("Bitir", endText, { endText = it; it.toIntOrNull()?.let(viewModel::updateEndAyah) }, Modifier.width(82.dp))
            }
            Text("Bir ayet seç. Okurken kelime ve hareke karşılaştırması canlı güncellenir.", color = muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun NumberField(label: String, value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = { input -> if (input.length <= 4 && input.all { it.isDigit() }) onValueChange(input) },
        modifier = modifier,
        label = { Text(label, maxLines = 1) },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyMedium,
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number)
    )
}

@Composable
private fun StatusPanel(status: String, ready: Boolean, recording: Boolean, busy: Boolean) {
    val color = if (ready) green else amber
    Row(
        Modifier.fillMaxWidth().background(Color.White, RoundedCornerShape(12.dp)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Box(Modifier.size(10.dp).background(if (recording) red else color, CircleShape))
        Text(status, style = MaterialTheme.typography.bodySmall, color = Color(0xFF37443F), modifier = Modifier.weight(1f))
        if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        else Text(if (ready) "Cihazda" else "Hazırlanıyor", style = MaterialTheme.typography.labelSmall, color = color)
    }
}

@Composable
private fun LegendDot(color: Color) {
    Box(Modifier.size(7.dp).background(color, CircleShape))
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun VerseCard(verse: QuranVerse, feedback: List<WordFeedback>, selected: Boolean, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = if (selected) Color(0xFFEFF5EF) else Color.White),
        border = if (selected) androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF96B7A5)) else null
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("${verse.surah} : ${verse.ayah}", color = muted, style = MaterialTheme.typography.labelMedium)
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                val words = if (feedback.isEmpty()) verse.words.map { WordFeedback(WordStatus.MISSING, it, null) } else feedback
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(11.dp, Alignment.Start),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    words.forEach { word ->
                        val display = word.reference ?: word.heard.orEmpty()
                        val color = when {
                            feedback.isEmpty() -> muted
                            word.status == WordStatus.PENDING -> muted
                            word.status == WordStatus.CORRECT -> green
                            word.status == WordStatus.HARAKA_ERROR -> green
                            else -> red
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                buildWordText(display, word.harakaDifferences, color),
                                fontSize = 27.sp,
                                fontFamily = FontFamily.Serif,
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.headlineSmall.copy(textDirection = TextDirection.ContentOrRtl)
                            )
                            if (word.status == WordStatus.HARAKA_ERROR && word.heard != null) {
                                Text("duyulan: ${word.heard}", style = MaterialTheme.typography.labelSmall, color = amber, fontSize = 9.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun buildWordText(word: String, badLetters: Set<Int>, color: Color): AnnotatedString = buildAnnotatedString {
    var index = 0
    var letterIndex = -1
    while (index < word.length) {
        val start = index
        val first = word.codePointAt(index)
        index += Character.charCount(first)
        if (!isMark(first)) letterIndex++
        while (index < word.length) {
            val next = word.codePointAt(index)
            if (!isMark(next)) break
            index += Character.charCount(next)
        }
        val piece = word.substring(start, index)
        val pieceColor = if (letterIndex in badLetters) amber else color
        pushStyle(SpanStyle(color = pieceColor, fontWeight = FontWeight.Medium))
        append(piece)
        pop()
    }
}

private fun isMark(codePoint: Int): Boolean =
    Character.getType(codePoint) == Character.NON_SPACING_MARK.toInt() ||
        Character.getType(codePoint) == Character.COMBINING_SPACING_MARK.toInt()
