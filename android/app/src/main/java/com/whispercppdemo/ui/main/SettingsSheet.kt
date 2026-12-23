package com.whispercppdemo.ui.main

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.whispercpp.whisper.MatchingStrictness
import com.whispercppdemo.data.MicSourceMode
import com.whispercppdemo.data.PausePreset
import com.whispercppdemo.data.StudyMode
import com.whispercppdemo.ui.theme.AmiriFontFamily
import com.whispercppdemo.ui.theme.AppThemeMode
import com.whispercppdemo.ui.theme.LocalQuranPalette
import com.whispercppdemo.ui.theme.paletteFor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: MainScreenViewModel,
    onClose: () -> Unit,
) {
    val p = LocalQuranPalette.current
    val s = viewModel.settings
    var showResetConfirm by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = p.bg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = p.bg),
                title = { Text("Ayarlar", fontWeight = FontWeight.Bold, color = p.ink) },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.Default.Close, contentDescription = "Kapat", tint = p.ink)
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 14.dp),
            contentPadding = PaddingValues(top = 4.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                SettingsGroupCard("Görünüm & Mushaf Hattı") {
                    Text("Tema", style = MaterialTheme.typography.labelLarge, color = p.ink)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppThemeMode.entries.forEach { mode ->
                            val preview = paletteFor(mode)
                            val selected = s.themeMode == mode
                            Surface(
                                color = preview.surface,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) p.emerald else preview.border,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { viewModel.updateTheme(mode) },
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Box(Modifier.size(12.dp).clip(CircleShape).background(preview.bg))
                                        Box(Modifier.size(12.dp).clip(CircleShape).background(preview.emerald))
                                        Box(Modifier.size(12.dp).clip(CircleShape).background(preview.gold))
                                    }
                                    Text(
                                        mode.label,
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = preview.ink,
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Arapça Yazı Boyutu", style = MaterialTheme.typography.labelLarge, color = p.ink)
                        Text("${s.arabicFontSizeSp.toInt()} sp", style = MaterialTheme.typography.labelMedium, color = p.emerald)
                    }
                    Slider(
                        value = s.arabicFontSizeSp,
                        onValueChange = viewModel::updateFontSize,
                        valueRange = 22f..38f,
                        steps = 7,
                        colors = SliderDefaults.colors(thumbColor = p.emerald, activeTrackColor = p.emerald),
                    )
                    Surface(
                        color = p.surfaceElevated,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, p.border),
                    ) {
                        Text(
                            text = "بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ",
                            fontFamily = AmiriFontFamily,
                            fontSize = s.arabicFontSizeSp.sp,
                            lineHeight = (s.arabicFontSizeSp * 1.6f).sp,
                            color = p.ink,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp, horizontal = 12.dp),
                        )
                    }

                    Spacer(Modifier.height(4.dp))
                    Text("Varsayılan Çalışma Modu", style = MaterialTheme.typography.labelLarge, color = p.ink)
                    StudyMode.entries.forEach { mode ->
                        RadioOptionRow(
                            title = mode.label,
                            subtitle = mode.subtitle,
                            selected = s.studyMode == mode,
                            onClick = { viewModel.updateStudyMode(mode) },
                        )
                    }
                }
            }

            item {
                SettingsGroupCard("Ses Tanıma & Takip Motoru") {
                    Text("Eşleştirme Hassasiyeti", style = MaterialTheme.typography.labelLarge, color = p.ink)
                    MatchingStrictness.entries.forEach { strictness ->
                        RadioOptionRow(
                            title = strictness.label,
                            subtitle = strictness.subtitle,
                            selected = s.strictness == strictness,
                            onClick = { viewModel.updateStrictness(strictness) },
                        )
                    }

                    Divider(color = p.border)
                    Text("Duraklama Süresi (Nefes / Ayet Arası)", style = MaterialTheme.typography.labelLarge, color = p.ink)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PausePreset.entries.forEach { preset ->
                            val selected = s.pausePreset == preset
                            Surface(
                                color = if (selected) p.emeraldContainer else p.surfaceElevated,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, if (selected) p.emerald else p.border),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { viewModel.updatePausePreset(preset) },
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text(
                                        preset.label,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (selected) p.emerald else p.ink,
                                    )
                                    Text(preset.secondsLabel, fontSize = 11.sp, color = p.muted)
                                }
                            }
                        }
                    }

                    Divider(color = p.border)
                    Text("Mikrofon Kaynağı", style = MaterialTheme.typography.labelLarge, color = p.ink)
                    MicSourceMode.entries.forEach { mic ->
                        RadioOptionRow(
                            title = mic.label,
                            subtitle = mic.subtitle,
                            selected = s.micSource == mic,
                            onClick = { viewModel.updateMicSource(mic) },
                        )
                    }

                    Divider(color = p.border)
                    SwitchOptionRow(
                        title = "Canlı Duyulan Metni Göster",
                        subtitle = "Modelin o an duyduğu son kelimeleri ses çubuğunun yanında gösterir",
                        checked = s.showLiveTranscript,
                        onCheckedChange = viewModel::updateShowLiveTranscript,
                    )
                }
            }

            item {
                SettingsGroupCard("Deneyim & Günlük Hedef") {
                    SwitchOptionRow(
                        title = "Titreşim Geri Bildirimi",
                        subtitle = "Ayet tamamlandığında veya hata algılandığında hafif titreşim verir",
                        checked = s.hapticFeedback,
                        onCheckedChange = viewModel::updateHapticFeedback,
                    )
                    SwitchOptionRow(
                        title = "Okurken Ekranı Açık Tut",
                        subtitle = "Tilavet sırasında telefon ekranının kapanmasını engeller",
                        checked = s.keepScreenOn,
                        onCheckedChange = viewModel::updateKeepScreenOn,
                    )
                    SwitchOptionRow(
                        title = "Bitince Otomatik Durdur",
                        subtitle = "Seçilen ayet aralığı tamamlanınca kaydı otomatik bitirir",
                        checked = s.autoStopOnComplete,
                        onCheckedChange = viewModel::updateAutoStopOnComplete,
                    )

                    Divider(color = p.border)
                    Text("Günlük Ayet Hedefi", style = MaterialTheme.typography.labelLarge, color = p.ink)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(5, 10, 15, 20, 30, 50).forEach { goal ->
                            val selected = s.dailyAyahGoal == goal
                            Surface(
                                color = if (selected) p.emerald else p.surfaceElevated,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, if (selected) p.emerald else p.border),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { viewModel.updateDailyGoal(goal) },
                            ) {
                                Text(
                                    text = goal.toString(),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (selected) (if (p.isDark) Color(0xFF072219) else Color.White) else p.ink,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 8.dp),
                                )
                            }
                        }
                    }
                }
            }

            item {
                var showPrivacyDialog by remember { mutableStateOf(false) }
                var showLicenseDialog by remember { mutableStateOf(false) }

                SettingsGroupCard("Güncelleme, Gizlilik & Hakkında") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "Sürüm v${com.whispercppdemo.BuildConfig.VERSION_NAME} (${com.whispercppdemo.BuildConfig.VERSION_CODE})",
                                style = MaterialTheme.typography.labelLarge,
                                color = p.ink,
                            )
                            Text(
                                text = viewModel.updateStatusMessage ?: "Kalıcı üretim imzalı sürüm",
                                style = MaterialTheme.typography.bodySmall,
                                color = p.muted,
                            )
                        }
                        OutlinedButton(
                            onClick = { viewModel.checkForUpdates(manual = true) },
                            enabled = !viewModel.isCheckingUpdate,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, p.emerald.copy(alpha = 0.5f)),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = if (viewModel.isCheckingUpdate) "Kontrol…" else "Denetle",
                                color = p.emerald,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }

                    Divider(color = p.border)

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { showPrivacyDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, p.border),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Gizlilik Politikası", color = p.ink, fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = { showLicenseDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, p.border),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Lisanslar", color = p.ink, fontSize = 12.sp)
                        }
                    }

                    OutlinedButton(
                        onClick = { showResetConfirm = true },
                        border = BorderStroke(1.dp, p.crimson.copy(alpha = 0.5f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = p.crimson),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("İstatistik ve Oturum Geçmişini Sıfırla")
                    }
                }

                if (showPrivacyDialog) {
                    AlertDialog(
                        onDismissRequest = { showPrivacyDialog = false },
                        title = { Text("Gizlilik Politikası", fontWeight = FontWeight.Bold) },
                        text = {
                            Text(
                                text = "• Mikrofon sesi yalnızca cihaz belleğinde (RAM) çevrimdışı olarak işlenir; asla kaydedilmez ve hiçbir sunucuya gönderilmez.\n\n" +
                                    "• Tema, yer imi ve ezber istatistikleri yalnızca telefonunuzun yerel depolamasında saklanır.\n\n" +
                                    "• İnternet izni sadece isteğe bağlı sürüm güncelleme kontrolü için kullanılır; kişisel veri veya ses iletilmez.\n\n" +
                                    "• Reklam, analitik veya kullanıcı takibi yoktur.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        },
                        confirmButton = {
                            TextButton(onClick = { showPrivacyDialog = false }) { Text("Tamam") }
                        },
                    )
                }

                if (showLicenseDialog) {
                    AlertDialog(
                        onDismissRequest = { showLicenseDialog = false },
                        title = { Text("Açık Kaynak & Metin Lisansları", fontWeight = FontWeight.Bold) },
                        text = {
                            Text(
                                text = "• Kur’an-ı Kerîm Metni (6.236 ayet):\nTanzil Project — CC BY 3.0 (tanzil.net, kaynak metin değiştirilmeden kullanılır).\n\n" +
                                    "• Çevrimdışı Ses Tanıma Modeli:\nAbdou/quran-asr-small — MIT License.\n\n" +
                                    "• Çıkarım Motoru:\nk2-fsa/sherpa-onnx — Apache 2.0 License.\n\n" +
                                    "• Arapça Mushaf Hattı:\nAmiri Font — SIL Open Font License 1.1.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        },
                        confirmButton = {
                            TextButton(onClick = { showLicenseDialog = false }) { Text("Kapat") }
                        },
                    )
                }
            }
        }
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("İstatistikler sıfırlansın mı?") },
            text = { Text("Tüm oturum geçmişi, ezberlenen ayet sayacı ve tekrar listesi silinecek. Ayarların ve yer imlerin korunur.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearAllStats()
                        showResetConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = p.crimson),
                ) { Text("Sıfırla") }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) { Text("Vazgeç") }
            },
        )
    }
}

@Composable
private fun SettingsGroupCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    val p = LocalQuranPalette.current
    Surface(
        color = p.surface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, p.border),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = p.emerald)
            content()
        }
    }
}

@Composable
private fun RadioOptionRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val p = LocalQuranPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) p.emeraldContainer.copy(alpha = 0.55f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RadioButton(
            selected = selected,
            onClick = onClick,
            colors = RadioButtonDefaults.colors(selectedColor = p.emerald),
        )
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = p.ink)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = p.muted)
        }
    }
}

@Composable
private fun SwitchOptionRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val p = LocalQuranPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = p.ink)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = p.muted)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = p.emerald),
        )
    }
}
