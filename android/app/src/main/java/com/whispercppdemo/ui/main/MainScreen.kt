package com.whispercppdemo.ui.main

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.whispercppdemo.ui.theme.LocalQuranPalette

private enum class MainTab(val label: String) {
    STUDIO("Tilavet"),
    LIBRARY("Sureler"),
    STATS("İstatistik"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(viewModel: MainScreenViewModel) {
    val p = LocalQuranPalette.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    var activeTab by remember { mutableStateOf(MainTab.STUDIO) }
    var showSettings by remember { mutableStateOf(false) }
    var showMicPermissionDialog by remember { mutableStateOf(false) }

    val onboardingMicLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        viewModel.completeOnboarding()
    }

    val microphonePermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.toggleRecording()
        } else {
            showMicPermissionDialog = true
        }
    }

    LaunchedEffect(viewModel.hapticEventTick) {
        if (viewModel.hapticEventTick > 0) {
            when (viewModel.lastHapticCue) {
                HapticCue.AYAH_DONE, HapticCue.SESSION_COMPLETE ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                HapticCue.ERROR_WORD ->
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                HapticCue.NONE -> Unit
            }
        }
    }

    if (!viewModel.settings.hasCompletedOnboarding) {
        OnboardingScreen(
            onRequestMicAndFinish = {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                    viewModel.completeOnboarding()
                } else {
                    onboardingMicLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            },
            onFinishWithoutMic = { viewModel.completeOnboarding() },
        )
        return
    }

    if (showSettings) {
        SettingsScreen(
            viewModel = viewModel,
            onClose = { showSettings = false },
        )
        return
    }

    Scaffold(
        containerColor = p.bg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = p.bg),
                title = {
                    Column {
                        Text(
                            text = when (activeTab) {
                                MainTab.STUDIO -> "Kur’an Ezber Stüdyosu"
                                MainTab.LIBRARY -> "Sureler & Yer İmleri"
                                MainTab.STATS -> "Hafızlık İstatistikleri"
                            },
                            fontWeight = FontWeight.Bold,
                            color = p.ink,
                            fontSize = 19.sp,
                        )
                        Text(
                            text = if (viewModel.modelReady) {
                                "Çevrimdışı · ${viewModel.settings.strictness.label} mod"
                            } else {
                                "Model yükleniyor…"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (viewModel.modelReady) p.emerald else p.amber,
                        )
                    }
                },
                actions = {
                    if (viewModel.availableUpdate != null) {
                        IconButton(onClick = { showSettings = true }) {
                            Icon(Icons.Default.SystemUpdate, contentDescription = "Güncelleme var", tint = p.gold)
                        }
                    }
                    IconButton(onClick = { showSettings = true }) {
                        Icon(Icons.Default.Settings, contentDescription = "Ayarlar", tint = p.ink)
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = p.navBarBg,
                tonalElevation = 0.dp,
            ) {
                NavigationBarItem(
                    selected = activeTab == MainTab.STUDIO,
                    onClick = { activeTab = MainTab.STUDIO },
                    icon = { Icon(Icons.Default.Mic, contentDescription = null) },
                    label = { Text(MainTab.STUDIO.label, fontSize = 11.sp) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = p.emerald,
                        selectedTextColor = p.emerald,
                        indicatorColor = p.emeraldContainer,
                        unselectedIconColor = p.muted,
                        unselectedTextColor = p.muted,
                    ),
                )
                NavigationBarItem(
                    selected = activeTab == MainTab.LIBRARY,
                    onClick = { if (!viewModel.isRecording) activeTab = MainTab.LIBRARY },
                    icon = { Icon(Icons.Default.MenuBook, contentDescription = null) },
                    label = { Text(MainTab.LIBRARY.label, fontSize = 11.sp) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = p.emerald,
                        selectedTextColor = p.emerald,
                        indicatorColor = p.emeraldContainer,
                        unselectedIconColor = p.muted,
                        unselectedTextColor = p.muted,
                    ),
                )
                NavigationBarItem(
                    selected = activeTab == MainTab.STATS,
                    onClick = { if (!viewModel.isRecording) activeTab = MainTab.STATS },
                    icon = { Icon(Icons.Default.BarChart, contentDescription = null) },
                    label = { Text(MainTab.STATS.label, fontSize = 11.sp) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = p.emerald,
                        selectedTextColor = p.emerald,
                        indicatorColor = p.emeraldContainer,
                        unselectedIconColor = p.muted,
                        unselectedTextColor = p.muted,
                    ),
                )
            }
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            when (activeTab) {
                MainTab.STUDIO -> StudioTab(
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
                    onOpenSurahPicker = { if (!viewModel.isRecording) activeTab = MainTab.LIBRARY },
                )
                MainTab.LIBRARY -> LibraryTab(
                    viewModel = viewModel,
                    onJumpToStudio = { surah, start, end ->
                        viewModel.selectSurah(surah, start, end)
                        activeTab = MainTab.STUDIO
                    },
                )
                MainTab.STATS -> StatsTab(
                    viewModel = viewModel,
                    onPracticeRange = { surah, start, end ->
                        viewModel.selectSurah(surah, start, end)
                        activeTab = MainTab.STUDIO
                    },
                )
            }
        }
    }

    if (showMicPermissionDialog) {
        AlertDialog(
            onDismissRequest = { showMicPermissionDialog = false },
            title = { Text("Mikrofon İzni Gerekli", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Tilavetinizi çevrimdışı takip edebilmek için mikrofon iznine ihtiyaç var. Ayarlar'dan Mikrofon iznini açabilirsiniz.",
                    style = MaterialTheme.typography.bodySmall,
                )
            },
            confirmButton = {
                Button(onClick = {
                    showMicPermissionDialog = false
                    val intent = Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null),
                    )
                    context.startActivity(intent)
                }) { Text("Ayarları Aç") }
            },
            dismissButton = {
                TextButton(onClick = { showMicPermissionDialog = false }) { Text("Kapat") }
            },
        )
    }

    viewModel.availableUpdate?.let { update ->
        AlertDialog(
            onDismissRequest = viewModel::dismissUpdateDialog,
            title = { Text("Yeni Sürüm Hazır (v${update.versionName})", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = update.releaseNotes.take(400),
                    style = MaterialTheme.typography.bodySmall,
                )
            },
            confirmButton = {
                Button(onClick = {
                    val target = update.downloadUrl.ifBlank { update.releasePageUrl }
                    if (target.isNotBlank()) {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target)))
                        }
                    }
                    viewModel.dismissUpdateDialog()
                }) { Text("İndir ve Güncelle") }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissUpdateDialog) { Text("Daha Sonra") }
            },
        )
    }
}
