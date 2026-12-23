package com.whispercppdemo.ui.main

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.whispercpp.whisper.WordFeedback
import com.whispercpp.whisper.WordStatus

private val PaperBg = Color(0xFFF7F5EE)
private val CardBg = Color(0xFFFFFFFF)
private val Emerald = Color(0xFF115E46)
private val EmeraldLight = Color(0xFFE7F4EE)
private val InkDark = Color(0xFF1E2924)
private val Amber = Color(0xFFB4690E)
private val AmberLight = Color(0xFFFFF3DD)
private val Crimson = Color(0xFFB3261E)
private val CrimsonLight = Color(0xFFFDECEB)
private val HintBlue = Color(0xFF2B5B84)
private val HintBlueLight = Color(0xFFEAF2FA)
private val Muted = Color(0xFF6B7570)
private val HiddenPillBg = Color(0xFFECEAE1)
private val HiddenPillBorder = Color(0xFFD9D5C7)

private fun toArabicDigits(number: Int): String {
    val arabicDigits = charArrayOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩')
    return number.toString().map { ch ->
        if (ch in '0'..'9') arabicDigits[ch - '0'] else ch
    }.joinToString("")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(viewModel: MainScreenViewModel) {
    val context = LocalContext.current
    var showSurahDialog by remember { mutableStateOf(false) }

    val microphonePermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) viewModel.toggleRecording()
    }

    val listState = rememberLazyListState()
    LaunchedEffect(viewModel.activeAyahListIndex, viewModel.isRecording) {
        if (viewModel.isRecording && viewModel.selectedVerses.isNotEmpty()) {
            listState.animateScrollToItem(viewModel.activeAyahListIndex)
        }
    }

    Scaffold(
        containerColor = PaperBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = PaperBg),
                title = {
                    Column {
                        Text(
                            "Kur’an Ezber Takip",
                            fontWeight = FontWeight.SemiBold,
                            color = InkDark,
                            fontSize = 18.sp,
                        )
                        Text(
                            if (viewModel.modelReady) "Çevrimdışı · Gerçek zamanlı" else "Model yükleniyor…",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (viewModel.modelReady) Emerald else Amber,
                        )
                    }
                },
                actions = {
                    FilterChip(
                        selected = viewModel.memorizationMode,
                        onClick = viewModel::toggleMemorizationMode,
                        label = { Text(if (viewModel.memorizationMode) "Ezber" else "Mushaf", fontSize = 12.sp) },
                        leadingIcon = {
                            Icon(
                                if (viewModel.memorizationMode) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        modifier = Modifier.padding(end = 12.dp),
                    )
                },
            )
        },
        bottomBar = {
            BottomControlDock(
                viewModel = viewModel,
                onMicClick = {
                    if (viewModel.isRecording) {
                        viewModel.toggleRecording()
                    } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                        viewModel.toggleRecording()
                    } else {
                        microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            RangeSelectionBar(
                viewModel = viewModel,
                onOpenSurahPicker = { showSurahDialog = true },
            )

            StatusAndMetricsStrip(viewModel = viewModel)

            if (!viewModel.modelReady) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator(color = Emerald)
                        Text(viewModel.status, color = Muted, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            } else {
                val slotsByAyah = remember(viewModel.rangeSlots) {
                    viewModel.rangeSlots.groupBy { it.ayah }
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(top = 2.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(viewModel.selectedVerses, key = { "${it.surah}:${it.ayah}" }) { verse ->
                        val ayahSlots = slotsByAyah[verse.ayah].orEmpty()
                        val isActiveAyah = verse.ayah == viewModel.activeAyah
                        AyahMemorizationCard(
                            verse = verse,
                            slots = ayahSlots,
                            feedbackList = viewModel.alignment.words,
                            cursorIndex = viewModel.alignment.cursorIndex,
                            pendingAttemptHeard = viewModel.alignment.pendingAttemptHeard,
                            memorizationMode = viewModel.memorizationMode,
                            revealedHints = viewModel.revealedHints,
                            isActiveAyah = isActiveAyah,
                            isRecording = viewModel.isRecording,
                            onWordTap = viewModel::toggleHintAt,
                        )
                    }
                }
            }
        }
    }

    if (showSurahDialog) {
        SurahPickerDialog(
            surahs = viewModel.surahs,
            selectedSurah = viewModel.selectedSurah,
            onDismiss = { showSurahDialog = false },
            onSelect = { surah ->
                showSurahDialog = false
                viewModel.selectSurah(surah.number)
            },
        )
    }
}

@Composable
private fun RangeSelectionBar(
    viewModel: MainScreenViewModel,
    onOpenSurahPicker: () -> Unit,
) {
    val currentSurah = viewModel.surahs.firstOrNull { it.number == viewModel.selectedSurah }
    var startText by remember(viewModel.selectedSurah, viewModel.startAyah) { mutableStateOf(viewModel.startAyah.toString()) }
    var endText by remember(viewModel.selectedSurah, viewModel.endAyah) { mutableStateOf(viewModel.endAyah.toString()) }

    Surface(
        color = CardBg,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Color(0xFFE7E4DA)),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(
                onClick = onOpenSurahPicker,
                enabled = viewModel.modelReady && !viewModel.isRecording,
                modifier = Modifier.weight(1f).height(48.dp),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp),
            ) {
                Text(
                    text = "${viewModel.selectedSurah}. ${currentSurah?.name ?: "Sure"}",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = InkDark,
                    fontWeight = FontWeight.Medium,
                )
            }

            CompactNumberInput(
                label = "Başla",
                value = startText,
                enabled = viewModel.modelReady && !viewModel.isRecording,
                onValueChange = { raw ->
                    startText = raw
                    raw.toIntOrNull()?.let { s ->
                        val e = endText.toIntOrNull() ?: viewModel.endAyah
                        viewModel.updateRange(s, maxOf(s, e))
                    }
                },
                modifier = Modifier.width(74.dp),
            )

            CompactNumberInput(
                label = "Bitir",
                value = endText,
                enabled = viewModel.modelReady && !viewModel.isRecording,
                onValueChange = { raw ->
                    endText = raw
                    raw.toIntOrNull()?.let { e ->
                        val s = startText.toIntOrNull() ?: viewModel.startAyah
                        viewModel.updateRange(s, e)
                    }
                },
                modifier = Modifier.width(74.dp),
            )
        }
    }
}

@Composable
private fun CompactNumberInput(
    label: String,
    value: String,
    enabled: Boolean,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { input -> if (input.length <= 3 && input.all(Char::isDigit)) onValueChange(input) },
        enabled = enabled,
        modifier = modifier,
        label = { Text(label, fontSize = 11.sp, maxLines = 1) },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyMedium.copy(textAlign = TextAlign.Center),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        shape = RoundedCornerShape(12.dp),
    )
}

@Composable
private fun StatusAndMetricsStrip(viewModel: MainScreenViewModel) {
    val total = viewModel.rangeSlots.size
    val matched = viewModel.alignment.matchedCount
    val errors = viewModel.alignment.wrongCount + viewModel.alignment.missingCount
    val progress = if (total > 0) (viewModel.alignment.cursorIndex.toFloat() / total).coerceIn(0f, 1f) else 0f

    Surface(
        color = CardBg,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, Color(0xFFE7E4DA)),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val dotColor = when {
                    viewModel.isRecording -> Crimson
                    viewModel.alignment.isComplete -> Emerald
                    else -> Muted
                }
                Box(Modifier.size(9.dp).background(dotColor, CircleShape))
                Text(
                    text = viewModel.status,
                    style = MaterialTheme.typography.bodySmall,
                    color = InkDark,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                MetricBadge("$matched/$total", EmeraldLight, Emerald)
                if (errors > 0) {
                    MetricBadge("$errors fark", CrimsonLight, Crimson)
                }
            }

            if (viewModel.isRecording) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Ses", style = MaterialTheme.typography.labelSmall, color = Muted)
                    LinearProgressIndicator(
                        progress = viewModel.audioLevel,
                        modifier = Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(99.dp)),
                        color = Emerald,
                        trackColor = Color(0xFFE6EBE8),
                    )
                    if (viewModel.lastHeardSnippet.isNotBlank() && !viewModel.memorizationMode) {
                        Text(
                            text = viewModel.lastHeardSnippet,
                            style = MaterialTheme.typography.labelSmall,
                            color = Muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            } else if (progress > 0f) {
                LinearProgressIndicator(
                    progress = progress,
                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(99.dp)),
                    color = Emerald,
                    trackColor = Color(0xFFE6EBE8),
                )
            }
        }
    }
}

@Composable
private fun MetricBadge(text: String, bg: Color, fg: Color) {
    Text(
        text = text,
        color = fg,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .background(bg, RoundedCornerShape(99.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AyahMemorizationCard(
    verse: QuranVerse,
    slots: List<RangeWordSlot>,
    feedbackList: List<WordFeedback>,
    cursorIndex: Int,
    pendingAttemptHeard: String?,
    memorizationMode: Boolean,
    revealedHints: Set<Int>,
    isActiveAyah: Boolean,
    isRecording: Boolean,
    onWordTap: (Int) -> Unit,
) {
    val borderColor by animateColorAsState(
        targetValue = if (isActiveAyah && isRecording) Emerald else Color(0xFFE7E4DA),
        label = "ayahBorder",
    )

    Surface(
        color = CardBg,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(if (isActiveAyah && isRecording) 1.5.dp else 1.dp, borderColor),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${verse.ayah}. Ayet",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isActiveAyah) Emerald else Muted,
                    fontWeight = FontWeight.SemiBold,
                )
                val ayahStatuses = slots.mapNotNull { feedbackList.getOrNull(it.globalIndex)?.status }
                val ayahDone = ayahStatuses.isNotEmpty() && ayahStatuses.all { it == WordStatus.CORRECT }
                if (ayahDone) {
                    MetricBadge("Tamamlandı", EmeraldLight, Emerald)
                }
            }

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for (slot in slots) {
                        val fb = feedbackList.getOrNull(slot.globalIndex)
                            ?: WordFeedback(WordStatus.PENDING, slot.text, null)
                        val isHinted = slot.globalIndex in revealedHints
                        val isCursor = slot.globalIndex == cursorIndex

                        WordChip(
                            text = slot.text,
                            feedback = fb,
                            memorizationMode = memorizationMode,
                            isHinted = isHinted,
                            isCursor = isCursor,
                            hasRetryWarning = isCursor && pendingAttemptHeard != null,
                            onClick = { onWordTap(slot.globalIndex) },
                        )
                    }

                    // Ornamental ayah end marker (single-line circular badge so parentheses never wrap)
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterVertically)
                            .padding(horizontal = 2.dp)
                            .clip(CircleShape)
                            .background(EmeraldLight.copy(alpha = 0.7f))
                            .border(1.dp, Emerald.copy(alpha = 0.35f), CircleShape)
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = toArabicDigits(verse.ayah),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Emerald,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }

            // Show brief explanation if any word in this ayah was flagged as wrong
            val wrongInAyah = slots.mapNotNull { feedbackList.getOrNull(it.globalIndex) }
                .filter { it.status == WordStatus.WRONG_WORD && !it.heard.isNullOrBlank() }
            if (wrongInAyah.isNotEmpty()) {
                val sample = wrongInAyah.last()
                Text(
                    text = "Duyulan: ${sample.heard}  →  Beklenen: ${sample.reference}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Crimson,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(CrimsonLight, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun WordChip(
    text: String,
    feedback: WordFeedback,
    memorizationMode: Boolean,
    isHinted: Boolean,
    isCursor: Boolean,
    hasRetryWarning: Boolean,
    onClick: () -> Unit,
) {
    val isHidden = memorizationMode && feedback.status == WordStatus.PENDING && !isHinted

    val bgColor = when {
        feedback.status == WordStatus.CORRECT -> EmeraldLight
        feedback.status == WordStatus.WRONG_WORD -> CrimsonLight
        feedback.status == WordStatus.MISSING -> AmberLight
        hasRetryWarning && isHidden -> CrimsonLight.copy(alpha = 0.65f)
        isHinted -> HintBlueLight
        isHidden -> HiddenPillBg
        else -> Color.Transparent
    }

    val textColor = when {
        feedback.status == WordStatus.CORRECT -> Emerald
        feedback.status == WordStatus.WRONG_WORD -> Crimson
        feedback.status == WordStatus.MISSING -> Amber
        isHinted -> HintBlue
        isHidden -> Color.Transparent // Keeps exact pill width so revealing causes zero layout jump!
        else -> InkDark
    }

    val borderColor = when {
        hasRetryWarning && feedback.status == WordStatus.PENDING -> Crimson
        isCursor && feedback.status == WordStatus.PENDING -> Emerald
        feedback.status == WordStatus.WRONG_WORD -> Crimson.copy(alpha = 0.45f)
        feedback.status == WordStatus.MISSING -> Amber.copy(alpha = 0.45f)
        isHidden -> HiddenPillBorder
        else -> Color.Transparent
    }

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .border(
                width = if (isCursor && feedback.status == WordStatus.PENDING) 1.5.dp else 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(10.dp),
            )
            .clickable(enabled = memorizationMode && feedback.status == WordStatus.PENDING, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = 24.sp,
            lineHeight = 36.sp,
            fontFamily = FontFamily.Serif,
            color = textColor,
        )
    }
}

@Composable
private fun BottomControlDock(
    viewModel: MainScreenViewModel,
    onMicClick: () -> Unit,
) {
    Surface(
        color = CardBg,
        shadowElevation = 6.dp,
        border = BorderStroke(1.dp, Color(0xFFE7E4DA)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (viewModel.memorizationMode) {
                OutlinedButton(
                    onClick = viewModel::revealNextHint,
                    enabled = viewModel.modelReady && viewModel.rangeSlots.isNotEmpty(),
                    modifier = Modifier.height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                ) {
                    Icon(Icons.Default.Lightbulb, contentDescription = "İpucu", tint = Amber, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("İpucu", color = InkDark, fontSize = 13.sp)
                }
            }

            Button(
                onClick = onMicClick,
                enabled = viewModel.modelReady && !viewModel.isStopping,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (viewModel.isRecording) Crimson else Emerald,
                ),
                modifier = Modifier.weight(1f).height(52.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(
                    if (viewModel.isRecording) Icons.Default.Stop else Icons.Default.Mic,
                    contentDescription = null,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = when {
                        viewModel.isStopping -> "Tamamlanıyor…"
                        viewModel.isRecording -> "Durdur"
                        else -> "Okumaya Başla"
                    },
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                )
            }

            OutlinedIconButton(
                onClick = viewModel::resetRecitation,
                enabled = viewModel.modelReady && !viewModel.isRecording && !viewModel.isStopping,
                modifier = Modifier.size(52.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(Icons.Default.Refresh, contentDescription = "Sıfırla", tint = InkDark)
            }
        }
    }
}

@Composable
private fun SurahPickerDialog(
    surahs: List<SurahInfo>,
    selectedSurah: Int,
    onDismiss: () -> Unit,
    onSelect: (SurahInfo) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(surahs, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) surahs
        else surahs.filter {
            it.number.toString() == q || it.name.lowercase().contains(q)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sure seç", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Sure adı veya numarası…") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                )
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                    items(filtered, key = { it.number }) { surah ->
                        val isSelected = surah.number == selectedSurah
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSelected) EmeraldLight else Color.Transparent)
                                .clickable { onSelect(surah) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "${surah.number}. ${surah.name}",
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isSelected) Emerald else InkDark,
                            )
                            Text(
                                "${surah.ayahCount} ayet",
                                style = MaterialTheme.typography.labelSmall,
                                color = Muted,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Kapat") }
        },
    )
}
