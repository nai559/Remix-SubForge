package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Speaker
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.screens.EqualizerScreen
import com.example.ui.screens.ExportScreen
import com.example.ui.screens.PresetsScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.screens.ToneGeneratorScreen
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.SubAmber
import com.example.ui.theme.SubAmberBright
import com.example.ui.theme.SubAmberContainer
import com.example.ui.theme.SubForgeTheme
import com.example.ui.theme.TextMuted
import com.example.viewmodel.SubForgeViewModel

enum class SubForgeDestination(
    val routeId: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    TONE("tone", R.string.nav_tone, Icons.Filled.Speaker, Icons.Outlined.Speaker),
    STUDIO("studio", R.string.nav_studio, Icons.Filled.GraphicEq, Icons.Outlined.GraphicEq),
    EQ("equalizer", R.string.nav_eq, Icons.Filled.Equalizer, Icons.Outlined.Equalizer),
    PRESETS("presets", R.string.nav_presets, Icons.Filled.Bookmarks, Icons.Outlined.Bookmarks),
    EXPORT("export", R.string.nav_export, Icons.Filled.FileDownload, Icons.Outlined.FileDownload)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(ObsidianCanvas.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(ObsidianCanvas.toArgb())
        )
        setContent {
            SubForgeTheme {
                SubForgeApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubForgeApp(
    viewModel: SubForgeViewModel = viewModel()
) {
    val context = LocalContext.current
    var currentTab by rememberSaveable { mutableStateOf(SubForgeDestination.TONE) }
    var showMicRationaleDialog by remember { mutableStateOf(false) }

    val config by viewModel.config.collectAsStateWithLifecycle()
    val trackMetadata by viewModel.trackMetadata.collectAsStateWithLifecycle()
    val isLoadingTrack by viewModel.isLoadingTrack.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    val isLiveListening by viewModel.isLiveListening.collectAsStateWithLifecycle()
    val playbackProgress by viewModel.playbackProgress.collectAsStateWithLifecycle()
    val positionMs by viewModel.positionMs.collectAsStateWithLifecycle()
    val spectrum by viewModel.spectrum.collectAsStateWithLifecycle()
    val customPresets by viewModel.customPresets.collectAsStateWithLifecycle()
    val activePresetId by viewModel.activePresetId.collectAsStateWithLifecycle()
    val selectedExportFormat by viewModel.selectedExportFormat.collectAsStateWithLifecycle()
    val exportSampleRate by viewModel.exportSampleRate.collectAsStateWithLifecycle()
    val exportState by viewModel.exportState.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()

    // Bass Tone Generator state
    val isTonePlaying by viewModel.isTonePlaying.collectAsStateWithLifecycle()
    val toneFrequencyHz by viewModel.toneFrequencyHz.collectAsStateWithLifecycle()
    val toneVolume by viewModel.toneVolume.collectAsStateWithLifecycle()
    val isToneAutoSweeping by viewModel.isToneAutoSweeping.collectAsStateWithLifecycle()
    val toneSmoothGlide by viewModel.toneSmoothGlide.collectAsStateWithLifecycle()
    val tonePadMode by viewModel.tonePadMode.collectAsStateWithLifecycle()
    val activeTonePadHz by viewModel.activeTonePadHz.collectAsStateWithLifecycle()
    val isBassDropRunning by viewModel.isBassDropRunning.collectAsStateWithLifecycle()
    val toneOutputLevel by viewModel.toneOutputLevel.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusBanner()
        }
    }

    // Back navigation from secondary tabs returns to Bass Tone home tab
    BackHandler(enabled = currentTab != SubForgeDestination.TONE) {
        currentTab = SubForgeDestination.TONE
    }

    // Zero-permission SAF Audio File Picker (MP3, WAV, M4A, FLAC, OGG)
    val openAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importAudioFile(uri)
        }
    }

    // Zero-permission SAF Document Creator for exporting WAV / FLAC / M4A / M4R
    val createExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        if (uri != null) {
            viewModel.exportToUri(uri)
        }
    }

    // Runtime RECORD_AUDIO permission for Live Auto Rebass Listening
    val micPermissionDeniedMsg = stringResource(R.string.mic_permission_denied)
    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.startLiveMicMode()
        } else {
            viewModel.stopLiveMicMode()
            viewModel.showMessage(micPermissionDeniedMsg)
        }
    }

    if (showMicRationaleDialog) {
        AlertDialog(
            onDismissRequest = { showMicRationaleDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Enable Live Listen Mode") },
            text = {
                Text(
                    text = stringResource(R.string.mic_permission_rationale),
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showMicRationaleDialog = false
                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                ) {
                    Text("Continue")
                }
            },
            dismissButton = {
                TextButton(onClick = { showMicRationaleDialog = false }) {
                    Text("Not Now")
                }
            }
        )
    }

    val handleLiveListenToggle: () -> Unit = {
        if (isLiveListening) {
            viewModel.stopLiveMicMode()
        } else {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                viewModel.startLiveMicMode()
            } else {
                showMicRationaleDialog = true
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.GraphicEq,
                                contentDescription = null,
                                tint = SubAmberBright,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Surface(
                                shape = MaterialTheme.shapes.extraSmall,
                                color = SubAmberContainer
                            ) {
                                Text(
                                    text = if (currentTab == SubForgeDestination.TONE) {
                                        "${toneFrequencyHz.toInt()} Hz SINE"
                                    } else {
                                        "${config.targetCenterHz.toInt()} Hz"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SubAmberBright,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
            },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp
                    ) {
                        SubForgeDestination.entries.forEach { dest ->
                            val selected = currentTab == dest
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = dest },
                                modifier = Modifier.testTag("nav_${dest.routeId}"),
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(dest.labelRes),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = SubAmberBright,
                                    selectedTextColor = SubAmberBright,
                                    indicatorColor = SubAmberContainer,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        modifier = Modifier
                            .fillMaxHeight()
                            .statusBarsPadding(),
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        Column(
                            modifier = Modifier.fillMaxHeight(),
                            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)
                        ) {
                            SubForgeDestination.entries.forEach { dest ->
                                val selected = currentTab == dest
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { currentTab = dest },
                                    modifier = Modifier.testTag("nav_${dest.routeId}"),
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = stringResource(dest.labelRes)
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = stringResource(dest.labelRes),
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = SubAmberBright,
                                        selectedTextColor = SubAmberBright,
                                        indicatorColor = SubAmberContainer,
                                        unselectedIconColor = TextMuted,
                                        unselectedTextColor = TextMuted
                                    )
                                )
                            }
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    when (currentTab) {
                        SubForgeDestination.TONE -> ToneGeneratorScreen(
                            frequencyHz = toneFrequencyHz,
                            volume = toneVolume,
                            isPlaying = isTonePlaying,
                            isAutoSweeping = isToneAutoSweeping,
                            smoothGlide = toneSmoothGlide,
                            padMode = tonePadMode,
                            activePadHz = activeTonePadHz,
                            isBassDropRunning = isBassDropRunning,
                            outputLevel = toneOutputLevel,
                            onTogglePlayStop = { viewModel.toggleTonePlayStop() },
                            onSetFrequency = { viewModel.setToneFrequency(it) },
                            onStepFrequency = { viewModel.stepToneFrequency(it) },
                            onSetVolume = { viewModel.setToneVolume(it) },
                            onSetSmoothGlide = { viewModel.setToneSmoothGlide(it) },
                            onSetPadMode = { viewModel.setTonePadMode(it) },
                            onToggleAutoSweep = { viewModel.toggleToneAutoSweep() },
                            onTriggerBassDrop = { viewModel.triggerBassDrop() },
                            onPresetPadPress = { viewModel.onBassPresetPadPress(it) },
                            onPresetPadRelease = { viewModel.onBassPresetPadRelease() }
                        )

                        SubForgeDestination.STUDIO -> StudioScreen(
                            config = config,
                            trackMetadata = trackMetadata,
                            isLoadingTrack = isLoadingTrack,
                            isPlaying = isPlaying,
                            isLiveListening = isLiveListening,
                            playbackProgress = playbackProgress,
                            positionMs = positionMs,
                            spectrum = spectrum,
                            onImportAudioClick = {
                                openAudioLauncher.launch(arrayOf("audio/*"))
                            },
                            onLiveListenToggle = handleLiveListenToggle,
                            onSelectReferenceTrack = { viewModel.loadReferenceTrack(it, autoPlay = true) },
                            onTogglePlayPause = { viewModel.togglePlayPause() },
                            onSeek = { viewModel.seekTo(it) },
                            onAutoRebassClick = { viewModel.runAutoRebassRebuild() },
                            onUpdateConfig = { transform -> viewModel.updateConfig(transform = transform) }
                        )

                        SubForgeDestination.EQ -> EqualizerScreen(
                            config = config,
                            evaluateCurve = { freqs -> viewModel.evaluateEqCurve(freqs) },
                            onUpdateBand = { idx, gain -> viewModel.updateEqBand(idx, gain) },
                            onApplyQuickCurve = { gains -> viewModel.applyQuickEqCurve(gains) },
                            onUpdatePreamp = { db -> viewModel.updateConfig { it.copy(preampDb = db) } },
                            onFlattenEq = { viewModel.flattenEq() }
                        )

                        SubForgeDestination.PRESETS -> PresetsScreen(
                            factoryPresets = viewModel.factoryPresets,
                            customPresets = customPresets,
                            activePresetId = activePresetId,
                            onApplyPreset = { preset ->
                                viewModel.applyPreset(preset)
                                currentTab = SubForgeDestination.STUDIO
                            },
                            onSaveCustomPreset = { name -> viewModel.saveCurrentAsPreset(name) },
                            onDeleteCustomPreset = { id -> viewModel.deleteCustomPreset(id) }
                        )

                        SubForgeDestination.EXPORT -> ExportScreen(
                            config = config,
                            trackMetadata = trackMetadata,
                            selectedFormat = selectedExportFormat,
                            sampleRate = exportSampleRate,
                            exportState = exportState,
                            suggestedFileName = viewModel.suggestedExportFileName(),
                            onSelectFormat = { viewModel.selectExportFormat(it) },
                            onSelectSampleRate = { viewModel.selectExportSampleRate(it) },
                            onLaunchExportPicker = {
                                createExportLauncher.launch(viewModel.suggestedExportFileName())
                            }
                        )
                    }
                }
            }
        }
    }
}
