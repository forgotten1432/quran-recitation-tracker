package com.whispercppdemo.ui.main

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.whispercpp.whisper.WordFeedback
import com.whispercpp.whisper.WordStatus
import com.whispercppdemo.data.StudyMode
import com.whispercppdemo.ui.theme.AmiriFontFamily
import com.whispercppdemo.ui.theme.LocalQuranPalette

internal fun toArabicDigits(number: Int): String {
    val arabicDigits = charArrayOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩')
    return number.toString().map { ch ->
        if (ch in '0'..'9') arabicDigits[ch - '0'] else ch
    }.joinToString("")
}

internal fun formatDuration(seconds: Int): String {
    val m = seconds / 60
    val s = seconds % 60
    return "%02d:%02d".format(m, s)
}

@Composable
fun StudioTab(
    viewModel: MainScreenViewModel,
    onMicClick: () -> Unit,
    onOpenSurahPicker: () -> Unit,
) {
    val p = LocalQuranPalette.current
    val listState = rememberLazyListState()
    var showRangeDialog by remember { mutableStateOf(false) }

    LaunchedEffect(viewModel.activeAyahListIndex, viewModel.isRecording) {
        if (viewModel.isRecording && viewModel.selectedVerses.isNotEmpty()) {
            val headerOffset = if (viewModel.selectedSurah != 1 && viewModel.selectedSurah != 9 && viewModel.startAyah == 1) 1 else 0
            listState.animateScrollToItem(viewModel.activeAyahListIndex + headerOffset)
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            StudioHeaderCard(
                viewModel = viewModel,
                onOpenSurahPicker = onOpenSurahPicker,
                onOpenRangeDialog = { showRangeDialog = true },
            )

            StudyModeSelectorRow(
                currentMode = viewModel.settings.studyMode,
                enabled = !viewModel.isRecording,
                onSelect = viewModel::updateStudyMode,
            )

            LiveStatusBanner(viewModel = viewModel)

            if (!viewModel.modelReady) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(color = p.emerald)
                        Text(viewModel.status, color = p.muted, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            } else {
                val slotsByAyah = remember(viewModel.rangeSlots) {
                    viewModel.rangeSlots.groupBy { it.ayah }
                }
                val showBasmalaHeader =
                    viewModel.selectedSurah != 1 && viewModel.selectedSurah != 9 && viewModel.startAyah == 1

                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(top = 2.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (showBasmalaHeader) {
                        item(key = "basmala_header") {
                            BasmalaBanner()
                        }
                    }

                    items(viewModel.selectedVerses, key = { "${it.surah}:${it.ayah}" }) { verse ->
                        val ayahSlots = slotsByAyah[verse.ayah].orEmpty()
                        val isActiveAyah = verse.ayah == viewModel.activeAyah
                        AyahCard(
                            verse = verse,
                            slots = ayahSlots,
                            feedbackList = viewModel.alignment.words,
                            cursorIndex = viewModel.alignment.cursorIndex,
                            pendingAttemptHeard = viewModel.alignment.pendingAttemptHeard,
                            studyMode = viewModel.settings.studyMode,
                            arabicFontSizeSp = viewModel.settings.arabicFontSizeSp,
                            revealedHints = viewModel.revealedHints,
                            isActiveAyah = isActiveAyah,
                            isRecording = viewModel.isRecording,
                            isMastered = "${verse.surah}:${verse.ayah}" in viewModel.masteredAyahs,
                            onWordTap = viewModel::toggleHintAt,
                        )
                    }
                }
            }
        }

        StudioControlDock(
            viewModel = viewModel,
            onMicClick = onMicClick,
        )
    }

    if (showRangeDialog) {
        RangePickerDialog(
            surahName = viewModel.surahName(viewModel.selectedSurah),
            maxAyah = viewModel.currentSurahInfo?.ayahCount ?: 7,
            initialStart = viewModel.startAyah,
            initialEnd = viewModel.endAyah,
            onDismiss = { showRangeDialog = false },
            onApply = { s, e ->
                showRangeDialog = false
                viewModel.updateRange(s, e)
            },
        )
    }

    viewModel.sessionSummary?.let { summary ->
        SessionSummaryDialog(
            summary = summary,
            onDismiss = viewModel::dismissSummary,
            onRetry = {
                viewModel.dismissSummary()
                viewModel.resetRecitation()
            },
            onDrillWeak = {
                viewModel.dismissSummary()
                viewModel.drillWeakAyahs(summary.surah, summary.weakAyahNumbers)
            },
            onNextRange = {
                viewModel.advanceToNextRange()
            },
        )
    }
}

@Composable
private fun StudioHeaderCard(
    viewModel: MainScreenViewModel,
    onOpenSurahPicker: () -> Unit,
    onOpenRangeDialog: () -> Unit,
) {
    val p = LocalQuranPalette.current
    val info = viewModel.currentSurahInfo
    val canEdit = viewModel.modelReady && !viewModel.isRecording

    Surface(
        color = p.surface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, p.border),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                IconButton(
                    onClick = viewModel::goToPreviousRange,
                    enabled = canEdit && (viewModel.startAyah > 1 || viewModel.selectedSurah > 1),
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(Icons.Default.ChevronLeft, contentDescription = "Önceki aralık", tint = p.ink)
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = canEdit, onClick = onOpenSurahPicker)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "${viewModel.selectedSurah}. ${info?.name ?: "Sure"}",
                        style = MaterialTheme.typography.titleMedium,
                        color = p.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${viewModel.startAyah}–${viewModel.endAyah}. ayet · ${viewModel.rangeSlots.size} kelime",
                        style = MaterialTheme.typography.labelSmall,
                        color = p.emerald,
                    )
                }

                IconButton(
                    onClick = viewModel::advanceToNextRange,
                    enabled = canEdit && (viewModel.endAyah < (info?.ayahCount ?: 1) || viewModel.selectedSurah < 114),
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(Icons.Default.ChevronRight, contentDescription = "Sonraki aralık", tint = p.ink)
                }

                IconButton(
                    onClick = viewModel::toggleBookmarkForCurrentRange,
                    enabled = viewModel.modelReady,
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(
                        imageVector = if (viewModel.isCurrentRangeBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                        contentDescription = "Yer imi",
                        tint = if (viewModel.isCurrentRangeBookmarked) p.gold else p.muted,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                QuickRangeChip("Aralık: ${viewModel.startAyah}–${viewModel.endAyah}", enabled = canEdit, active = true) {
                    onOpenRangeDialog()
                }
                QuickRangeChip("5 Ayet", enabled = canEdit, active = false) { viewModel.applyQuickSpan(5) }
                QuickRangeChip("10 Ayet", enabled = canEdit, active = false) { viewModel.applyQuickSpan(10) }
                QuickRangeChip("Tam Sure", enabled = canEdit, active = false) { viewModel.applyQuickSpan(0) }
            }
        }
    }
}

@Composable
private fun QuickRangeChip(
    label: String,
    enabled: Boolean,
    active: Boolean,
    onClick: () -> Unit,
) {
    val p = LocalQuranPalette.current
    Surface(
        color = if (active) p.emeraldContainer else p.surfaceElevated,
        shape = RoundedCornerShape(99.dp),
        border = BorderStroke(1.dp, if (active) p.emerald.copy(alpha = 0.4f) else p.border),
        modifier = Modifier.clip(RoundedCornerShape(99.dp)).clickable(enabled = enabled, onClick = onClick),
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = if (active) p.emerald else p.muted,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
}

@Composable
private fun StudyModeSelectorRow(
    currentMode: StudyMode,
    enabled: Boolean,
    onSelect: (StudyMode) -> Unit,
) {
    val p = LocalQuranPalette.current
    Surface(
        color = p.surface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, p.border),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            StudyMode.entries.forEach { mode ->
                val selected = mode == currentMode
                val bg by animateColorAsState(
                    targetValue = if (selected) p.emerald else Color.Transparent,
                    label = "studyModeBg",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(bg)
                        .clickable(enabled = enabled) { onSelect(mode) }
                        .padding(vertical = 7.dp, horizontal = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = mode.label,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (selected) (if (p.isDark) Color(0xFF072219) else Color.White) else p.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveStatusBanner(viewModel: MainScreenViewModel) {
    val p = LocalQuranPalette.current
    val total = viewModel.rangeSlots.size
    val matched = viewModel.alignment.matchedCount
    val errors = viewModel.alignment.wrongCount + viewModel.alignment.missingCount
    val progress = if (total > 0) (viewModel.alignment.cursorIndex.toFloat() / total).coerceIn(0f, 1f) else 0f

    Surface(
        color = p.surface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, if (viewModel.isRecording) p.emerald.copy(alpha = 0.45f) else p.border),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val dotColor = when {
                    viewModel.isRecording -> p.crimson
                    viewModel.alignment.isComplete -> p.emerald
                    else -> p.muted
                }
                Box(Modifier.size(8.dp).background(dotColor, CircleShape))
                Text(
                    text = viewModel.status,
                    style = MaterialTheme.typography.bodySmall,
                    color = p.ink,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (viewModel.isRecording) {
                    Text(
                        text = formatDuration(viewModel.elapsedSeconds),
                        style = MaterialTheme.typography.labelSmall,
                        color = p.muted,
                    )
                }
                StudioBadge("$matched/$total", p.emeraldContainer, p.emerald)
                if (errors > 0) {
                    StudioBadge("$errors fark", p.crimsonContainer, p.crimson)
                }
            }

            if (viewModel.isRecording) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    LiveWaveformBars(
                        bars = viewModel.waveformBars,
                        barColor = p.emerald,
                        modifier = Modifier.weight(1f).height(22.dp),
                    )
                    if (viewModel.settings.showLiveTranscript && viewModel.lastHeardSnippet.isNotBlank()) {
                        Text(
                            text = viewModel.lastHeardSnippet,
                            fontFamily = AmiriFontFamily,
                            fontSize = 14.sp,
                            color = p.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 150.dp),
                        )
                    }
                }
            } else if (progress > 0f) {
                LinearProgressIndicator(
                    progress = progress,
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(99.dp)),
                    color = p.emerald,
                    trackColor = p.emeraldContainer,
                )
            }
        }
    }
}

@Composable
private fun LiveWaveformBars(
    bars: List<Float>,
    barColor: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        bars.forEach { level ->
            val clamped = level.coerceIn(0.10f, 1f)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(clamped)
                    .clip(RoundedCornerShape(99.dp))
                    .background(barColor.copy(alpha = 0.35f + 0.65f * clamped)),
            )
        }
    }
}

@Composable
private fun BasmalaBanner() {
    val p = LocalQuranPalette.current
    Surface(
        color = p.goldContainer.copy(alpha = 0.65f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, p.gold.copy(alpha = 0.35f)),
    ) {
        Text(
            text = "بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ",
            fontFamily = AmiriFontFamily,
            fontSize = 23.sp,
            color = p.gold,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp, horizontal = 12.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AyahCard(
    verse: QuranVerse,
    slots: List<RangeWordSlot>,
    feedbackList: List<WordFeedback>,
    cursorIndex: Int,
    pendingAttemptHeard: String?,
    studyMode: StudyMode,
    arabicFontSizeSp: Float,
    revealedHints: Set<Int>,
    isActiveAyah: Boolean,
    isRecording: Boolean,
    isMastered: Boolean,
    onWordTap: (Int) -> Unit,
) {
    val p = LocalQuranPalette.current
    val borderColor by animateColorAsState(
        targetValue = if (isActiveAyah && isRecording) p.emerald else p.border,
        label = "ayahCardBorder",
    )

    Surface(
        color = p.surface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(if (isActiveAyah && isRecording) 1.6.dp else 1.dp, borderColor),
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "${verse.ayah}. Ayet",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isActiveAyah) p.emerald else p.muted,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (isMastered) {
                        Icon(
                            Icons.Default.CheckCircle,
                            contentDescription = "Ezberlendi",
                            tint = p.gold,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
                val ayahStatuses = slots.mapNotNull { feedbackList.getOrNull(it.globalIndex)?.status }
                val ayahDone = ayahStatuses.isNotEmpty() && ayahStatuses.all { it == WordStatus.CORRECT }
                if (ayahDone) {
                    StudioBadge("Tamamlandı", p.emeraldContainer, p.emerald)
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
                        val isFirstWordAnchor =
                            studyMode == StudyMode.FIRST_WORD_HINT && slot.wordIndexInAyah == 0
                        val isHinted = slot.globalIndex in revealedHints || isFirstWordAnchor
                        val isCursor = slot.globalIndex == cursorIndex
                        val isHiddenMode = studyMode != StudyMode.OPEN_MUSHAF

                        MushafWordChip(
                            text = slot.text,
                            feedback = fb,
                            hidePending = isHiddenMode,
                            isHinted = isHinted,
                            isFirstAnchor = isFirstWordAnchor && fb.status == WordStatus.PENDING,
                            isCursor = isCursor,
                            hasRetryWarning = isCursor && pendingAttemptHeard != null,
                            fontSizeSp = arabicFontSizeSp,
                            onClick = { onWordTap(slot.globalIndex) },
                        )
                    }

                    // Single-line circular Arabic-Indic ayah medallion (never wraps across lines).
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterVertically)
                            .padding(horizontal = 2.dp)
                            .clip(CircleShape)
                            .background(p.goldContainer)
                            .border(1.dp, p.gold.copy(alpha = 0.45f), CircleShape)
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = toArabicDigits(verse.ayah),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = p.gold,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }

            val wrongInAyah = slots.mapNotNull { feedbackList.getOrNull(it.globalIndex) }
                .filter { it.status == WordStatus.WRONG_WORD && !it.heard.isNullOrBlank() }
            if (wrongInAyah.isNotEmpty()) {
                val sample = wrongInAyah.last()
                Text(
                    text = "Duyulan: ${sample.heard}  →  Beklenen: ${sample.reference}",
                    style = MaterialTheme.typography.labelSmall,
                    color = p.crimson,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(p.crimsonContainer, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun MushafWordChip(
    text: String,
    feedback: WordFeedback,
    hidePending: Boolean,
    isHinted: Boolean,
    isFirstAnchor: Boolean,
    isCursor: Boolean,
    hasRetryWarning: Boolean,
    fontSizeSp: Float,
    onClick: () -> Unit,
) {
    val p = LocalQuranPalette.current
    val isHidden = hidePending && feedback.status == WordStatus.PENDING && !isHinted

    val bgColor = when {
        feedback.status == WordStatus.CORRECT -> p.emeraldContainer
        feedback.status == WordStatus.WRONG_WORD -> p.crimsonContainer
        feedback.status == WordStatus.MISSING -> p.amberContainer
        hasRetryWarning && isHidden -> p.crimsonContainer.copy(alpha = 0.7f)
        isFirstAnchor -> p.goldContainer.copy(alpha = 0.75f)
        isHinted && feedback.status == WordStatus.PENDING -> p.hintBlueContainer
        isHidden -> p.hiddenPill
        else -> Color.Transparent
    }

    val textColor = when {
        feedback.status == WordStatus.CORRECT -> p.emerald
        feedback.status == WordStatus.WRONG_WORD -> p.crimson
        feedback.status == WordStatus.MISSING -> p.amber
        isFirstAnchor -> p.gold
        isHinted && feedback.status == WordStatus.PENDING -> p.hintBlue
        isHidden -> Color.Transparent // Keeps exact word width -> zero layout jump on reveal!
        else -> p.ink
    }

    val borderColor = when {
        hasRetryWarning && feedback.status == WordStatus.PENDING -> p.crimson
        isCursor && feedback.status == WordStatus.PENDING -> p.emerald
        feedback.status == WordStatus.WRONG_WORD -> p.crimson.copy(alpha = 0.45f)
        feedback.status == WordStatus.MISSING -> p.amber.copy(alpha = 0.45f)
        isHidden -> p.hiddenPillBorder
        else -> Color.Transparent
    }

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .border(
                width = if (isCursor && feedback.status == WordStatus.PENDING) 1.6.dp else 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(10.dp),
            )
            .clickable(enabled = hidePending && feedback.status == WordStatus.PENDING, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = fontSizeSp.sp,
            lineHeight = (fontSizeSp * 1.62f).sp,
            fontFamily = AmiriFontFamily,
            color = textColor,
        )
    }
}

@Composable
private fun StudioControlDock(
    viewModel: MainScreenViewModel,
    onMicClick: () -> Unit,
) {
    val p = LocalQuranPalette.current
    val pulseTransition = rememberInfiniteTransition(label = "micPulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulseScale",
    )

    Surface(
        color = p.surface,
        border = BorderStroke(1.dp, p.border),
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (viewModel.settings.studyMode != StudyMode.OPEN_MUSHAF) {
                OutlinedButton(
                    onClick = viewModel::revealNextHint,
                    enabled = viewModel.modelReady && viewModel.rangeSlots.isNotEmpty(),
                    modifier = Modifier.height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, p.border),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                ) {
                    Icon(Icons.Default.Lightbulb, contentDescription = "Kelime İpucu", tint = p.gold, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("İpucu", color = p.ink, fontSize = 13.sp)
                }
            } else {
                OutlinedIconButton(
                    onClick = viewModel::revealActiveAyahHints,
                    enabled = false,
                    modifier = Modifier.size(50.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Default.Visibility, contentDescription = null, tint = p.muted)
                }
            }

            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                if (viewModel.isRecording) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .scale(pulseScale)
                            .clip(RoundedCornerShape(16.dp))
                            .background(p.crimson.copy(alpha = 0.14f)),
                    )
                }
                Button(
                    onClick = onMicClick,
                    enabled = viewModel.modelReady && !viewModel.isStopping,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (viewModel.isRecording) p.crimson else p.emerald,
                        contentColor = if (p.isDark && !viewModel.isRecording) Color(0xFF072219) else Color.White,
                    ),
                    modifier = Modifier.fillMaxWidth().height(50.dp),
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
                            else -> "Tilaveti Başlat"
                        },
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                    )
                }
            }

            OutlinedIconButton(
                onClick = viewModel::resetRecitation,
                enabled = viewModel.modelReady && !viewModel.isRecording && !viewModel.isStopping,
                modifier = Modifier.size(50.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, p.border),
            ) {
                Icon(Icons.Default.Refresh, contentDescription = "Sıfırla", tint = p.ink)
            }
        }
    }
}

@Composable
private fun RangePickerDialog(
    surahName: String,
    maxAyah: Int,
    initialStart: Int,
    initialEnd: Int,
    onDismiss: () -> Unit,
    onApply: (Int, Int) -> Unit,
) {
    var startText by remember { mutableStateOf(initialStart.toString()) }
    var endText by remember { mutableStateOf(initialEnd.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("$surahName · Ayet Aralığı", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Toplam $maxAyah ayet içinde çalışmak istediğin aralığı belirle.", style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = startText,
                        onValueChange = { if (it.length <= 3 && it.all(Char::isDigit)) startText = it },
                        label = { Text("Başlangıç") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = endText,
                        onValueChange = { if (it.length <= 3 && it.all(Char::isDigit)) endText = it },
                        label = { Text("Bitiş") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val s = (startText.toIntOrNull() ?: initialStart).coerceIn(1, maxAyah)
                val e = (endText.toIntOrNull() ?: initialEnd).coerceIn(s, maxAyah)
                onApply(s, e)
            }) { Text("Uygula") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("İptal") }
        },
    )
}

@Composable
private fun SessionSummaryDialog(
    summary: SessionSummary,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
    onDrillWeak: () -> Unit,
    onNextRange: () -> Unit,
) {
    val p = LocalQuranPalette.current
    val ringColor = when {
        summary.accuracyPercent >= 90 -> p.emerald
        summary.accuracyPercent >= 70 -> p.gold
        else -> p.crimson
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = if (summary.isFullComplete) "Mâşâallah! Tamamlandı" else "Oturum Özeti",
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "${summary.surahName} · ${summary.startAyah}–${summary.endAyah}. ayet",
                    style = MaterialTheme.typography.bodySmall,
                    color = p.muted,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(modifier = Modifier.size(96.dp), contentAlignment = Alignment.Center) {
                    val trackColor = p.border
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val stroke = Stroke(width = 10.dp.toPx(), cap = StrokeCap.Round)
                        val pad = 8.dp.toPx()
                        val sz = Size(size.width - pad * 2, size.height - pad * 2)
                        drawArc(trackColor, 0f, 360f, false, Offset(pad, pad), sz, style = stroke)
                        drawArc(
                            ringColor,
                            -90f,
                            360f * (summary.accuracyPercent / 100f),
                            false,
                            Offset(pad, pad),
                            sz,
                            style = stroke,
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("%${summary.accuracyPercent}", fontWeight = FontWeight.Bold, fontSize = 22.sp, color = ringColor)
                        Text("Doğruluk", fontSize = 10.sp, color = p.muted)
                    }
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SummaryStatTile("Doğru", "${summary.matchedWords}/${summary.totalWords}", p.emerald, Modifier.weight(1f))
                    SummaryStatTile("Fark", "${summary.wrongWords + summary.missingWords}", p.crimson, Modifier.weight(1f))
                    SummaryStatTile("Süre", formatDuration(summary.durationSeconds), p.gold, Modifier.weight(1f))
                }

                if (summary.mistakes.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(p.surfaceElevated)
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text("Tekrar Edilecek Noktalar", style = MaterialTheme.typography.labelMedium, color = p.ink)
                        summary.mistakes.take(4).forEach { m ->
                            val label = if (m.status == WordStatus.MISSING) {
                                "${m.ayah}. ayet · Atlanan: ${m.expected}"
                            } else {
                                "${m.ayah}. ayet · ${m.heard ?: "?"} → ${m.expected}"
                            }
                            Text(label, style = MaterialTheme.typography.bodySmall, color = p.crimson)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (summary.weakAyahNumbers.isNotEmpty()) {
                    OutlinedButton(onClick = onDrillWeak) {
                        Text("Hatalıyı Çalış", fontSize = 12.sp)
                    }
                }
                Button(onClick = onNextRange) {
                    Text("Sonraki", fontSize = 12.sp)
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.Default.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onRetry) { Text("Tekrar") }
        },
    )
}

@Composable
private fun SummaryStatTile(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    val p = LocalQuranPalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(p.surfaceElevated)
            .padding(vertical = 8.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = color)
        Text(label, fontSize = 11.sp, color = p.muted)
    }
}

@Composable
internal fun StudioBadge(text: String, bg: Color, fg: Color) {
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
