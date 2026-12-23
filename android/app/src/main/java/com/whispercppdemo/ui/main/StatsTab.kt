package com.whispercppdemo.ui.main

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.whispercppdemo.data.SessionRecord
import com.whispercppdemo.ui.theme.LocalQuranPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun StatsTab(
    viewModel: MainScreenViewModel,
    onPracticeRange: (surah: Int, start: Int, end: Int) -> Unit,
) {
    val p = LocalQuranPalette.current
    val dailyGoal = viewModel.settings.dailyAyahGoal
    val todayAyahs = viewModel.todayCompletedAyahs
    val goalProgress = (todayAyahs.toFloat() / dailyGoal.coerceAtLeast(1)).coerceIn(0f, 1f)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        contentPadding = PaddingValues(top = 4.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            DailyGoalHeroCard(
                todayAyahs = todayAyahs,
                dailyGoal = dailyGoal,
                progress = goalProgress,
                streakDays = viewModel.currentStreakDays,
            )
        }

        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KpiCard("Ezber Ayet", viewModel.masteredAyahs.size.toString(), p.emerald, Modifier.weight(1f))
                KpiCard("Doğruluk", "%${viewModel.averageAccuracyPercent}", p.gold, Modifier.weight(1f))
            }
        }

        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KpiCard("Okunan Kelime", viewModel.totalRecitedWords.toString(), p.hintBlue, Modifier.weight(1f))
                KpiCard("Toplam Süre", "${viewModel.totalStudyMinutes} dk", p.ink, Modifier.weight(1f))
            }
        }

        val weakAyahs = viewModel.topWeakAyahs
        if (weakAyahs.isNotEmpty()) {
            item {
                SectionTitle(
                    title = "Tekrar Gerektiren Ayetler",
                    subtitle = "Hata algılanan ayetleri tek dokunuşla çalış",
                )
            }
            items(weakAyahs, key = { "weak_${it.surah}_${it.ayah}" }) { weak ->
                WeakAyahRow(
                    entry = weak,
                    onPractice = { onPracticeRange(weak.surah, weak.ayah, weak.ayah) },
                )
            }
        }

        item {
            SectionTitle(
                title = "Son Çalışmalar",
                subtitle = if (viewModel.sessions.isEmpty()) "Henüz kayıtlı oturum yok" else "${viewModel.sessions.size} oturum kaydedildi",
            )
        }

        if (viewModel.sessions.isEmpty()) {
            item {
                Surface(
                    color = p.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, p.border),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Icons.Default.History, contentDescription = null, tint = p.muted)
                        Text(
                            "Tilavet sekmesinde bir ayet aralığı okuyup durdurduğunda doğruluk ve ilerleme istatistiklerin burada görünür.",
                            style = MaterialTheme.typography.bodySmall,
                            color = p.muted,
                        )
                    }
                }
            }
        } else {
            items(viewModel.sessions.take(20), key = { it.id }) { session ->
                SessionHistoryCard(
                    session = session,
                    surahName = viewModel.surahName(session.surah),
                    onRepeat = { onPracticeRange(session.surah, session.startAyah, session.endAyah) },
                )
            }
        }
    }
}

@Composable
private fun DailyGoalHeroCard(
    todayAyahs: Int,
    dailyGoal: Int,
    progress: Float,
    streakDays: Int,
) {
    val p = LocalQuranPalette.current
    Surface(
        color = p.surface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, p.border),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(modifier = Modifier.size(92.dp), contentAlignment = Alignment.Center) {
                val track = p.emeraldContainer
                val ring = p.emerald
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val stroke = Stroke(width = 10.dp.toPx(), cap = StrokeCap.Round)
                    val pad = 7.dp.toPx()
                    val sz = Size(size.width - pad * 2, size.height - pad * 2)
                    drawArc(track, 0f, 360f, false, Offset(pad, pad), sz, style = stroke)
                    drawArc(ring, -90f, 360f * progress, false, Offset(pad, pad), sz, style = stroke)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("$todayAyahs/$dailyGoal", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = p.ink)
                    Text("Ayet", fontSize = 11.sp, color = p.muted)
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("Günlük Ezber Hedefi", style = MaterialTheme.typography.titleMedium, color = p.ink)
                Text(
                    text = if (todayAyahs >= dailyGoal) {
                        "Bugünkü hedefini tamamladın! Devam edebilirsin."
                    } else {
                        "Hedefe ulaşmak için ${dailyGoal - todayAyahs} ayet kaldı."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = p.muted,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(99.dp))
                        .background(p.goldContainer)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Icon(Icons.Default.LocalFireDepartment, contentDescription = null, tint = p.gold, modifier = Modifier.size(16.dp))
                    Text(
                        text = if (streakDays > 0) "$streakDays günlük seri" else "Seriyi bugün başlat",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = p.gold,
                    )
                }
            }
        }
    }
}

@Composable
private fun KpiCard(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    val p = LocalQuranPalette.current
    Surface(
        color = p.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, p.border),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(value, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = accent)
            Text(label, style = MaterialTheme.typography.bodySmall, color = p.muted)
        }
    }
}

@Composable
private fun SectionTitle(title: String, subtitle: String) {
    val p = LocalQuranPalette.current
    Column(modifier = Modifier.padding(top = 4.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = p.ink)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = p.muted)
    }
}

@Composable
private fun WeakAyahRow(
    entry: WeakAyahEntry,
    onPractice: () -> Unit,
) {
    val p = LocalQuranPalette.current
    Surface(
        color = p.surface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, p.border),
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onPractice),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier.size(34.dp).clip(CircleShape).background(p.amberContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.WarningAmber, contentDescription = null, tint = p.amber, modifier = Modifier.size(18.dp))
            }
            Column(Modifier.weight(1f)) {
                Text("${entry.surahName} · ${entry.ayah}. Ayet", style = MaterialTheme.typography.labelLarge, color = p.ink)
                Text("${entry.mistakeCount} kayıtlı fark", style = MaterialTheme.typography.bodySmall, color = p.muted)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Çalış", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = p.emerald)
                Icon(Icons.Default.ArrowForward, contentDescription = null, tint = p.emerald, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun SessionHistoryCard(
    session: SessionRecord,
    surahName: String,
    onRepeat: () -> Unit,
) {
    val p = LocalQuranPalette.current
    val dateText = SimpleDateFormat("dd MMM · HH:mm", Locale("tr")).format(Date(session.timestampMs))
    val accColor = when {
        session.accuracyPercent >= 90 -> p.emerald
        session.accuracyPercent >= 70 -> p.gold
        else -> p.crimson
    }
    val accBg = when {
        session.accuracyPercent >= 90 -> p.emeraldContainer
        session.accuracyPercent >= 70 -> p.goldContainer
        else -> p.crimsonContainer
    }

    Surface(
        color = p.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, p.border),
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onRepeat),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = "$surahName · ${session.startAyah}–${session.endAyah}. ayet",
                    style = MaterialTheme.typography.labelLarge,
                    color = p.ink,
                )
                Text(
                    text = "$dateText · ${session.matchedWords}/${session.totalWords} kelime · ${formatDuration(session.durationSeconds)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = p.muted,
                )
            }
            StudioBadge("%${session.accuracyPercent}", accBg, accColor)
            Icon(Icons.Default.PlayArrow, contentDescription = "Tekrar çalış", tint = p.muted, modifier = Modifier.size(20.dp))
        }
    }
}
