package com.whispercppdemo.ui.main

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.whispercpp.whisper.WordStatus

private val green = Color(0xFF16734A)
private val amber = Color(0xFFB76E00)
private val red = Color(0xFFB3261E)
private val muted = Color(0xFF7B8381)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(viewModel: MainScreenViewModel) {
    val context = LocalContext.current
    val selectedVerse = viewModel.selectedVerses.firstOrNull { it.ayah == viewModel.currentAyah }
    val feedback = selectedVerse?.let(viewModel::feedbackFor).orEmpty()
    val readWordCount = feedback.count {
        it.status == WordStatus.CORRECT || it.status == WordStatus.HARAKA_ERROR ||
            it.status == WordStatus.WRONG_WORD || it.status == WordStatus.EXTRA
    }
    val wordErrorCount = feedback.count {
        it.status == WordStatus.MISSING || it.status == WordStatus.EXTRA || it.status == WordStatus.WRONG_WORD
    }
    val harakaErrorCount = feedback.count { it.status == WordStatus.HARAKA_ERROR }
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
            }

            if (!viewModel.modelReady) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            } else {
                Card(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("Ezber modu", style = MaterialTheme.typography.titleLarge, color = green, fontWeight = FontWeight.SemiBold)
                        Text("Ayet metni ekranda gösterilmez", style = MaterialTheme.typography.bodyMedium, color = muted)
                        Divider()
                        Text(
                            "${viewModel.selectedSurah}. sure · ${viewModel.currentAyah}. ayet",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color(0xFF37443F)
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MetricCard("Okunan", readWordCount.toString(), green, Modifier.weight(1f))
                            MetricCard("Kelime farkı", wordErrorCount.toString(), red, Modifier.weight(1f))
                            MetricCard("Hareke farkı", harakaErrorCount.toString(), amber, Modifier.weight(1f))
                        }
                        Text(
                            if (viewModel.isRecording) "Okumaya devam et; değerlendirme canlı güncellenir."
                            else "Sure ve ayet aralığını seçip okumayı başlat.",
                            style = MaterialTheme.typography.bodySmall,
                            color = muted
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
private fun MetricCard(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(
        modifier.background(Color(0xFFF7F7F3), RoundedCornerShape(12.dp)).padding(vertical = 12.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(value, color = color, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Text(label, color = muted, style = MaterialTheme.typography.labelSmall, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}
