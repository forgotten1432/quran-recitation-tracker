package com.whispercppdemo.ui.main

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.whispercppdemo.data.RecitationBookmark
import com.whispercppdemo.ui.theme.LocalQuranPalette

private enum class LibraryFilter(val label: String) {
    ALL("Tümü (114)"),
    PRAYER("Namaz Sureleri"),
    JUZ30("30. Cüz"),
    BOOKMARKS("Yer İmlerim"),
}

@Composable
fun LibraryTab(
    viewModel: MainScreenViewModel,
    onJumpToStudio: (surah: Int, start: Int, end: Int?) -> Unit,
) {
    val p = LocalQuranPalette.current
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(LibraryFilter.ALL) }

    val filteredSurahs = remember(viewModel.surahs, query, filter) {
        val q = query.trim().lowercase()
        val base = when (filter) {
            LibraryFilter.ALL -> viewModel.surahs
            LibraryFilter.PRAYER -> viewModel.surahs.filter { it.number == 1 || it.number >= 105 }
            LibraryFilter.JUZ30 -> viewModel.surahs.filter { it.number >= 78 }
            LibraryFilter.BOOKMARKS -> emptyList()
        }
        if (q.isEmpty()) base
        else base.filter { it.number.toString() == q || it.name.lowercase().contains(q) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Sure adı veya numarası ara…", color = p.muted) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = p.muted) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Default.Close, contentDescription = "Temizle", tint = p.muted)
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        )

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LibraryFilter.entries.forEach { item ->
                val selected = item == filter
                val label = if (item == LibraryFilter.BOOKMARKS && viewModel.bookmarks.isNotEmpty()) {
                    "${item.label} (${viewModel.bookmarks.size})"
                } else {
                    item.label
                }
                Surface(
                    color = if (selected) p.emerald else p.surface,
                    shape = RoundedCornerShape(99.dp),
                    border = BorderStroke(1.dp, if (selected) p.emerald else p.border),
                    modifier = Modifier.clip(RoundedCornerShape(99.dp)).clickable { filter = item },
                ) {
                    Text(
                        text = label,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (selected) (if (p.isDark) androidx.compose.ui.graphics.Color(0xFF072219) else androidx.compose.ui.graphics.Color.White) else p.ink,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                }
            }
        }

        if (filter == LibraryFilter.BOOKMARKS) {
            if (viewModel.bookmarks.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(24.dp),
                    ) {
                        Icon(Icons.Default.Bookmark, contentDescription = null, tint = p.gold, modifier = Modifier.size(36.dp))
                        Text("Henüz yer imi eklemedin", style = MaterialTheme.typography.titleMedium, color = p.ink)
                        Text(
                            "Tilavet ekranındaki yer imi simgesine dokunarak sık çalıştığın aralıkları kaydedebilirsin.",
                            style = MaterialTheme.typography.bodySmall,
                            color = p.muted,
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(viewModel.bookmarks, key = { it.id }) { bm ->
                        BookmarkCard(
                            bookmark = bm,
                            onOpen = { onJumpToStudio(bm.surah, bm.startAyah, bm.endAyah) },
                            onDelete = { viewModel.removeBookmark(bm.id) },
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(filteredSurahs, key = { it.number }) { surah ->
                    val mastered = viewModel.masteredCountForSurah(surah.number)
                    SurahDirectoryCard(
                        surah = surah,
                        masteredCount = mastered,
                        isSelected = surah.number == viewModel.selectedSurah,
                        onClick = { onJumpToStudio(surah.number, 1, minOf(7, surah.ayahCount)) },
                    )
                }
            }
        }
    }
}

@Composable
private fun BookmarkCard(
    bookmark: RecitationBookmark,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    val p = LocalQuranPalette.current
    Surface(
        color = p.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, p.border),
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onOpen),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier.size(38.dp).clip(CircleShape).background(p.goldContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.Bookmark, contentDescription = null, tint = p.gold, modifier = Modifier.size(20.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(bookmark.label, style = MaterialTheme.typography.titleMedium, color = p.ink)
                Text(
                    "${bookmark.surah}. sure · ${bookmark.startAyah}–${bookmark.endAyah}. ayetler",
                    style = MaterialTheme.typography.bodySmall,
                    color = p.muted,
                )
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.DeleteOutline, contentDescription = "Sil", tint = p.muted)
            }
        }
    }
}

@Composable
private fun SurahDirectoryCard(
    surah: SurahInfo,
    masteredCount: Int,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val p = LocalQuranPalette.current
    val progress = if (surah.ayahCount > 0) (masteredCount.toFloat() / surah.ayahCount).coerceIn(0f, 1f) else 0f

    Surface(
        color = p.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, if (isSelected) p.emerald else p.border),
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(if (isSelected) p.emerald else p.emeraldContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = surah.number.toString(),
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = if (isSelected) (if (p.isDark) androidx.compose.ui.graphics.Color(0xFF072219) else androidx.compose.ui.graphics.Color.White) else p.emerald,
                    )
                }

                Column(Modifier.weight(1f)) {
                    Text(
                        text = surah.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = p.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${if (surah.isMedinan) "Medenî" else "Mekkî"} · ${surah.ayahCount} ayet",
                        style = MaterialTheme.typography.bodySmall,
                        color = p.muted,
                    )
                }

                if (masteredCount > 0) {
                    StudioBadge("$masteredCount/${surah.ayahCount}", p.goldContainer, p.gold)
                }
            }

            if (masteredCount > 0) {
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
