/*
 * Copyright 2026 The MediaPipe Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.google.mediapipe.examples.objectdetection

import android.annotation.SuppressLint
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraCharacteristics
import android.hardware.display.DisplayManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.net.Uri
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.ScaleGestureDetector
import android.view.WindowManager
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.AspectRatio
import androidx.camera.core.Camera
import androidx.camera.core.CameraControl
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.delay
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mediapipe.examples.common.ui.MediaPipeTopBar
import com.google.mediapipe.examples.common.ui.MetadataBadge
import com.google.mediapipe.examples.common.ui.SegmentedOptionRow
import com.google.mediapipe.examples.common.ui.StatusErrorBanner
import java.util.Locale
import java.util.concurrent.ExecutorService
import kotlin.math.min
import kotlin.math.roundToInt

import kotlinx.coroutines.launch
import android.os.SystemClock
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.input.pointer.PointerEventPass

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ObjectDetectorScreen(
    uiState: ObjectDetectorUiState,
    analyzerExecutor: ExecutorService,
    onSelectTab: (DetectorTab) -> Unit,
    onRequestCameraPermission: () -> Unit,
    onFlipCamera: () -> Unit,
    onToggleFlash: () -> Unit,
    onUpdateFlashBrightness: (Int) -> Unit,
    onFlashCapabilitiesChanged: (Boolean, Boolean, Int, Int) -> Unit,
    onCameraFrame: (ImageProxy) -> Unit,
    onCameraUnavailable: (String?) -> Unit,
    onPickMedia: () -> Unit,
    onTrySample: () -> Unit,
    onSelectModel: (ObjectModel) -> Unit,
    onSelectDelegate: (DetectorDelegate) -> Unit,
    onSelectMaxResults: (Int) -> Unit,
    onUpdateThreshold: (Float) -> Unit,
    onUseCpuDelegate: () -> Unit,
    onRetryInitialization: () -> Unit,
    onLoadLogs: suspend () -> List<LocalEventLogger.HourlyLogGroup>,
    modifier: Modifier = Modifier,
) {
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showLogs by rememberSaveable { mutableStateOf(false) }
    var showBatterySaverOverlay by rememberSaveable { mutableStateOf(false) }
    var lastTouchTimeMs by rememberSaveable { mutableLongStateOf(SystemClock.elapsedRealtime()) }

    LaunchedEffect(showBatterySaverOverlay, showLogs, showSettings) {
        if (showBatterySaverOverlay || showLogs) return@LaunchedEffect
        while (true) {
            val elapsedMs = SystemClock.elapsedRealtime() - lastTouchTimeMs
            val remainingMs = 30_000L - elapsedMs
            if (remainingMs <= 0L) {
                showBatterySaverOverlay = true
                break
            }
            delay(remainingMs.coerceAtMost(1_000L))
        }
    }

    if (showLogs) {
        SavedLogsScreen(
            onLoadLogs = onLoadLogs,
            onBack = { showLogs = false },
            modifier = modifier,
        )
        return
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.changes.any { it.pressed }) {
                            lastTouchTimeMs = SystemClock.elapsedRealtime()
                        }
                    }
                }
            },
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            topBar = {
                MediaPipeTopBar(
                    title = stringResource(R.string.app_name),
                    subtitle = "${uiState.model.displayName} · ${uiState.delegate.displayName}",
                    onSettingsClick = { showSettings = true },
                    settingsContentDescription = stringResource(R.string.cd_open_settings),
                    actions = {
                        TextButton(
                            onClick = { showBatterySaverOverlay = true },
                            modifier = Modifier.testTag("battery_saver_button"),
                        ) {
                            Text(
                                text = "Battery Saver",
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        TextButton(
                            onClick = { showLogs = true },
                            modifier = Modifier.testTag("logs_button"),
                        ) {
                            Text(
                                text = "Logs",
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    },
                )
            },
            bottomBar = {
                NavigationBar {
                    NavigationBarItem(
                        selected = uiState.selectedTab == DetectorTab.CAMERA,
                        onClick = { onSelectTab(DetectorTab.CAMERA) },
                        icon = {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_baseline_photo_camera_24),
                                contentDescription = null,
                            )
                        },
                        label = { Text(stringResource(R.string.menu_camera)) },
                        modifier = Modifier.testTag("tab_camera"),
                    )
                    NavigationBarItem(
                        selected = uiState.selectedTab == DetectorTab.GALLERY,
                        onClick = { onSelectTab(DetectorTab.GALLERY) },
                        icon = {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_baseline_photo_library_24),
                                contentDescription = null,
                            )
                        },
                        label = { Text(stringResource(R.string.menu_gallery)) },
                        modifier = Modifier.testTag("tab_gallery"),
                    )
                }
            },
        ) { innerPadding ->
            Column(
                modifier = Modifier.fillMaxSize().padding(innerPadding).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AnimatedVisibility(
                    visible = uiState.errorMessage != null,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically(),
                ) {
                    uiState.errorMessage?.let { message ->
                        val isGpuError = uiState.errorCode == ObjectDetectorHelper.GPU_ERROR
                        StatusErrorBanner(
                            message = message,
                            actionLabel =
                                stringResource(
                                    if (isGpuError) R.string.action_use_cpu else R.string.action_retry
                                ),
                            onAction = if (isGpuError) onUseCpuDelegate else onRetryInitialization,
                        )
                    }
                }

                when (uiState.selectedTab) {
                    DetectorTab.CAMERA -> {
                        CameraDetectionPane(
                            uiState = uiState,
                            analyzerExecutor = analyzerExecutor,
                            onRequestCameraPermission = onRequestCameraPermission,
                            onFlipCamera = onFlipCamera,
                            onToggleFlash = onToggleFlash,
                            onUpdateFlashBrightness = onUpdateFlashBrightness,
                            onFlashCapabilitiesChanged = onFlashCapabilitiesChanged,
                            onCameraFrame = onCameraFrame,
                            onCameraUnavailable = onCameraUnavailable,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    DetectorTab.GALLERY -> {
                        GalleryDetectionPane(
                            uiState = uiState,
                            onPickMedia = onPickMedia,
                            onTrySample = onTrySample,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        if (showSettings) {
            ModalBottomSheet(
                onDismissRequest = { showSettings = false },
                modifier = Modifier.testTag("settings_sheet"),
            ) {
                SettingsSheetContent(
                    selectedModel = uiState.model,
                    selectedDelegate = uiState.delegate,
                    maxResults = uiState.maxResults,
                    threshold = uiState.threshold,
                    onSelectModel = onSelectModel,
                    onSelectDelegate = onSelectDelegate,
                    onSelectMaxResults = onSelectMaxResults,
                    onUpdateThreshold = onUpdateThreshold,
                    onDismiss = { showSettings = false },
                )
            }
        }

        if (showBatterySaverOverlay) {
            BatterySaverOverlayScreen(
                onDismiss = {
                    showBatterySaverOverlay = false
                    lastTouchTimeMs = SystemClock.elapsedRealtime()
                },
            )
        }
    }
}

private const val COLLAPSED_LOG_LINE_COUNT = 5

@Composable
private fun SavedLogsScreen(
    onLoadLogs: suspend () -> List<LocalEventLogger.HourlyLogGroup>,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var logGroups by remember { mutableStateOf<List<LocalEventLogger.HourlyLogGroup>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    val expandedHours = remember { mutableStateMapOf<String, Boolean>() }
    val coroutineScope = rememberCoroutineScope()

    fun refresh() {
        isLoading = true
        coroutineScope.launch {
            logGroups = onLoadLogs()
            isLoading = false
        }
    }

    LaunchedEffect(Unit) { refresh() }
    BackHandler(onBack = onBack)

    Scaffold(
        modifier = modifier.fillMaxSize().testTag("logs_screen"),
        topBar = {
            MediaPipeTopBar(
                title = "Saved Logs",
                subtitle = "Last 7 days",
                actions = {
                    TextButton(onClick = ::refresh, modifier = Modifier.testTag("logs_refresh_button")) {
                        Text(text = "Refresh", color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                    TextButton(onClick = onBack, modifier = Modifier.testTag("logs_back_button")) {
                        Text(text = "Back", color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                },
            )
        },
    ) { innerPadding ->
        when {
            isLoading -> {
                Box(
                    modifier = Modifier.fillMaxSize().padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }
            logGroups.isEmpty() -> {
                Box(
                    modifier = Modifier.fillMaxSize().padding(innerPadding).padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "No saved logs yet.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(innerPadding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    items(items = logGroups, key = { it.id }) { group ->
                        val isExpanded = expandedHours[group.id] == true
                        val canExpand = group.lines.size > COLLAPSED_LOG_LINE_COUNT
                        val visibleText =
                            if (isExpanded || !canExpand) {
                                group.lines.joinToString(separator = "\n")
                            } else {
                                group.lines.take(COLLAPSED_LOG_LINE_COUNT).joinToString(separator = "\n")
                            }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = group.formattedHeader,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                SelectionContainer {
                                    Text(
                                        text = visibleText,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        lineHeight = 16.sp,
                                        modifier =
                                            Modifier.fillMaxWidth()
                                                .horizontalScroll(rememberScrollState())
                                                .padding(12.dp),
                                    )
                                }
                            }
                            if (canExpand) {
                                TextButton(
                                    onClick = { expandedHours[group.id] = !isExpanded },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.testTag("toggle_hour_${group.id}"),
                                ) {
                                    Text(
                                        text =
                                            if (isExpanded) "Show less"
                                            else "Show all ${group.lines.size} lines",
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CameraDetectionPane(
    uiState: ObjectDetectorUiState,
    analyzerExecutor: ExecutorService,
    onRequestCameraPermission: () -> Unit,
    onFlipCamera: () -> Unit,
    onToggleFlash: () -> Unit,
    onUpdateFlashBrightness: (Int) -> Unit,
    onFlashCapabilitiesChanged: (Boolean, Boolean, Int, Int) -> Unit,
    onCameraFrame: (ImageProxy) -> Unit,
    onCameraUnavailable: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (!uiState.hasCameraPermission) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.weight(1f).fillMaxWidth().testTag("camera_permission_card"),
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(28.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_baseline_photo_camera_24),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(48.dp),
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = stringResource(R.string.camera_permission_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.camera_permission_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    Button(
                        onClick = onRequestCameraPermission,
                        modifier = Modifier.testTag("grant_camera_button"),
                    ) {
                        Text(stringResource(R.string.action_grant_camera))
                    }
                }
            }
        } else {
            Surface(
                color = Color.Black,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(24.dp)),
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    CameraPreviewWithAnalyzer(
                        isFrontCamera = uiState.isFrontCamera,
                        isFlashEnabled = uiState.isFlashEnabled,
                        torchStrengthLevel = uiState.torchStrengthLevel,
                        isTorchStrengthSupported = uiState.isTorchStrengthSupported,
                        analyzerExecutor = analyzerExecutor,
                        onFrame = onCameraFrame,
                        onCameraUnavailable = onCameraUnavailable,
                        onFlashCapabilitiesChanged = onFlashCapabilitiesChanged,
                    )
                    DoorwayLineOverlay(
                        doorLineX = ObjectDetectorViewModel.DOOR_LINE_X,
                        modifier = Modifier.fillMaxSize(),
                    )
                    uiState.liveResult?.let { frame ->
                        ObjectOverlayCanvas(frame = frame, modifier = Modifier.fillMaxSize())
                    }
                    uiState.cameraUnavailableMessage?.let { msg ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.92f),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.align(Alignment.Center).padding(24.dp),
                        ) {
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                }
            }

// Single reused SoundPool for enter (wav) and leave (mp3) tones from assets.
            val context = LocalContext.current
            val soundPool =
                remember {
                    SoundPool.Builder()
                        .setMaxStreams(1)
                        .setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_ALARM)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build()
                        )
                        .build()
                }
            var enterSoundId by remember { mutableStateOf<Int?>(null) }
            var leaveSoundId by remember { mutableStateOf<Int?>(null) }

            DisposableEffect(context) {
                enterSoundId =
                    runCatching {
                        context.assets.openFd("enter_tone.wav").use { afd ->
                            soundPool.load(afd, 1)
                        }
                    }.getOrNull()
                leaveSoundId =
                    runCatching {
                        context.assets.openFd("leave_tone.mp3").use { afd ->
                            soundPool.load(afd, 1)
                        }
                    }.getOrNull()

                onDispose {
                    soundPool.release()
                }
            }

            LaunchedEffect(uiState.dummyEventSeq) {
                if (uiState.dummyEventSeq > 0) {
                    val soundId =
                        if (uiState.isEnter) enterSoundId else leaveSoundId
                    val audioManager =
                        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                    val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM)
                    val targetVol = (maxVol * 0.6f).roundToInt().coerceIn(0, maxVol)
                    val previousVol = audioManager.getStreamVolume(AudioManager.STREAM_ALARM)

                    audioManager.setStreamVolume(AudioManager.STREAM_ALARM, targetVol, 0)
                    soundId?.let { id ->
                        soundPool.play(id, 1f, 1f, 1, 0, 1f)
                    }
                    delay(500L)
                    audioManager.setStreamVolume(AudioManager.STREAM_ALARM, previousVol, 0)
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().testTag("dummy_timer_box"),
            ) {
                Text(
                    text = uiState.dummyTimerStatus,
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }

            DummyLightStatusPanel(
                dummyLightOn = uiState.dummyLightOn,
                logs = uiState.dummyLogs,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MetadataBadge(
                    label = stringResource(R.string.label_inference_time),
                    value = uiState.liveResult?.let { "${it.inferenceTimeMs} ms" } ?: "—",
                    modifier = Modifier.weight(1f).testTag("camera_inference_time"),
                )
                MetadataBadge(
                    label = stringResource(R.string.label_objects),
                    value = uiState.liveResult?.detections?.size?.toString() ?: "0",
                    modifier = Modifier.weight(1f).testTag("camera_object_count"),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val flashStateText =
                    stringResource(
                        if (uiState.isFlashEnabled) R.string.flash_state_on
                        else R.string.flash_state_off
                    )
                val flashLabel =
                    when {
                        !uiState.hasFlashUnit -> stringResource(R.string.action_flash_unavailable)
                        uiState.isFlashEnabled -> stringResource(R.string.action_flash_always_on)
                        else -> stringResource(R.string.action_flash_off)
                    }
                val flashIcon =
                    if (uiState.isFlashEnabled) R.drawable.ic_flash_on_24
                    else R.drawable.ic_flash_off_24
                val flashModifier =
                    Modifier.weight(1f)
                        .testTag("flash_toggle_button")
                        .semantics(mergeDescendants = true) { stateDescription = flashStateText }

                if (uiState.isFlashEnabled) {
                    Button(
                        onClick = onToggleFlash,
                        enabled = uiState.hasFlashUnit,
                        modifier = flashModifier,
                    ) {
                        Icon(
                            painter = painterResource(id = flashIcon),
                            contentDescription = stringResource(R.string.cd_toggle_flash),
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(flashLabel)
                    }
                } else {
                    FilledTonalButton(
                        onClick = onToggleFlash,
                        enabled = uiState.hasFlashUnit,
                        modifier = flashModifier,
                    ) {
                        Icon(
                            painter = painterResource(id = flashIcon),
                            contentDescription = stringResource(R.string.cd_toggle_flash),
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(flashLabel)
                    }
                }

                FilledTonalButton(
                    onClick = onFlipCamera,
                    modifier = Modifier.weight(1f).testTag("flip_camera_button"),
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_flip_camera_24),
                        contentDescription = stringResource(R.string.action_switch_camera),
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        stringResource(
                            if (uiState.isFrontCamera) R.string.camera_lens_front
                            else R.string.camera_lens_back
                        )
                    )
                }
            }

            AnimatedVisibility(
                visible = uiState.isFlashEnabled && uiState.hasFlashUnit,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                FlashBrightnessPanel(
                    level = uiState.torchStrengthLevel,
                    maxLevel = uiState.maxTorchStrengthLevel,
                    isSupported = uiState.isTorchStrengthSupported,
                    onLevelChange = onUpdateFlashBrightness,
                )
            }
        }
    }
}

@Composable
private fun FlashBrightnessPanel(
    level: Int,
    maxLevel: Int,
    isSupported: Boolean,
    onLevelChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.fillMaxWidth().testTag("flash_brightness_panel"),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (isSupported && maxLevel > 1) {
                val safeLevel = level.coerceIn(1, maxLevel)
                val percent = ((safeLevel.toFloat() / maxLevel.toFloat()) * 100f).roundToInt()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.label_flash_brightness),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "$percent% ($safeLevel/$maxLevel)",
                        style = MaterialTheme.typography.labelLarge,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.testTag("flash_brightness_value"),
                    )
                }
                Slider(
                    value = safeLevel.toFloat(),
                    onValueChange = { raw -> onLevelChange(raw.roundToInt().coerceIn(1, maxLevel)) },
                    valueRange = 1f..maxLevel.toFloat(),
                    steps = if (maxLevel in 2..12) maxLevel - 2 else 0,
                    modifier = Modifier.testTag("flash_brightness_slider"),
                )
            } else {
                Text(
                    text = stringResource(R.string.flash_brightness_unsupported),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("flash_brightness_unsupported"),
                )
            }
        }
    }
}

@SuppressLint("UnsafeOptInUsageError")
@Composable
private fun CameraPreviewWithAnalyzer(
    isFrontCamera: Boolean,
    isFlashEnabled: Boolean,
    torchStrengthLevel: Int,
    isTorchStrengthSupported: Boolean,
    analyzerExecutor: ExecutorService,
    onFrame: (ImageProxy) -> Unit,
    onCameraUnavailable: (String?) -> Unit,
    onFlashCapabilitiesChanged: (Boolean, Boolean, Int, Int) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var boundPreview by remember { mutableStateOf<Preview?>(null) }
    var boundAnalysis by remember { mutableStateOf<ImageAnalysis?>(null) }
    var zoomOptions by remember(isFrontCamera) { mutableStateOf<List<CameraZoomOption>>(emptyList()) }
    var selectedCameraId by remember(isFrontCamera) { mutableStateOf<String?>(null) }
    var targetZoomRatio by remember(isFrontCamera) { mutableFloatStateOf(DEFAULT_ZOOM_RATIO) }
    var liveZoomRatio by remember(isFrontCamera) { mutableFloatStateOf(DEFAULT_ZOOM_RATIO) }
    var hasAppliedInitialWideLens by remember(isFrontCamera) { mutableStateOf(false) }
    var minZoomRatio by remember(isFrontCamera) { mutableFloatStateOf(1f) }
    var maxZoomRatio by remember(isFrontCamera) { mutableFloatStateOf(1f) }
    var defaultMinZoom by remember(isFrontCamera) { mutableFloatStateOf(1f) }
    var defaultMaxZoom by remember(isFrontCamera) { mutableFloatStateOf(1f) }
    val latestTorchStrength by rememberUpdatedState(torchStrengthLevel)
    val latestStrengthSupported by rememberUpdatedState(isTorchStrengthSupported)
    val latestFlashEnabled by rememberUpdatedState(isFlashEnabled)

    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FIT_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    LaunchedEffect(boundCamera) {
        val camera = boundCamera ?: return@LaunchedEffect
        val state = camera.cameraInfo.zoomState.value
        val curMin = state?.minZoomRatio ?: 1f
        val curMax = state?.maxZoomRatio ?: 1f
        minZoomRatio = curMin
        maxZoomRatio = curMax
        val initial = state?.zoomRatio ?: 1f
        liveZoomRatio = initial

        val scaleDetector =
            ScaleGestureDetector(
                context,
                object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                    override fun onScale(detector: ScaleGestureDetector): Boolean {
                        val current = camera.cameraInfo.zoomState.value
                        val minZ = current?.minZoomRatio ?: 1f
                        val maxZ = current?.maxZoomRatio ?: 1f
                        val next = ((current?.zoomRatio ?: liveZoomRatio) * detector.scaleFactor).coerceIn(minZ, maxZ)
                        targetZoomRatio = next
                        liveZoomRatio = next
                        camera.cameraControl.setZoomRatio(next)
                        return true
                    }
                },
            )
        previewView.setOnTouchListener { view, event ->
            scaleDetector.onTouchEvent(event)
            if (event.action == android.view.MotionEvent.ACTION_UP) {
                view.performClick()
            }
            true
        }
    }

    DisposableEffect(context) {
        val displayManager = context.getSystemService(DisplayManager::class.java)
        val displayListener =
            object : DisplayManager.DisplayListener {
                override fun onDisplayAdded(displayId: Int) = Unit
                override fun onDisplayRemoved(displayId: Int) = Unit
                override fun onDisplayChanged(displayId: Int) {
                    val display = previewView.display ?: return
                    if (display.displayId == displayId) {
                        val rotation = display.rotation
                        boundPreview?.targetRotation = rotation
                        boundAnalysis?.targetRotation = rotation
                    }
                }
            }
        displayManager?.registerDisplayListener(
            displayListener,
            Handler(Looper.getMainLooper()),
        )
        onDispose { displayManager?.unregisterDisplayListener(displayListener) }
    }

    DisposableEffect(Unit) {
        val future = ProcessCameraProvider.getInstance(context)
        val listener = Runnable {
            runCatching { cameraProvider = future.get() }
                .onFailure { onCameraUnavailable("Camera unavailable: ${it.message}") }
        }
        future.addListener(listener, ContextCompat.getMainExecutor(context))
        onDispose {
            boundCamera?.cameraControl?.enableTorch(false)
            boundCamera = null
            boundPreview = null
            boundAnalysis = null
            cameraProvider?.unbindAll()
        }
    }

    LaunchedEffect(cameraProvider, isFrontCamera, selectedCameraId) {
        val provider = cameraProvider ?: return@LaunchedEffect
        val preferredFacing =
            if (isFrontCamera) CameraSelector.LENS_FACING_FRONT
            else CameraSelector.LENS_FACING_BACK
        val fallbackFacing =
            if (isFrontCamera) CameraSelector.LENS_FACING_BACK
            else CameraSelector.LENS_FACING_FRONT
        val preferredSelector =
            if (isFrontCamera) CameraSelector.DEFAULT_FRONT_CAMERA
            else CameraSelector.DEFAULT_BACK_CAMERA
        val fallbackSelector =
            if (isFrontCamera) CameraSelector.DEFAULT_BACK_CAMERA
            else CameraSelector.DEFAULT_FRONT_CAMERA

        val (defaultSelector, activeFacing) =
            when {
                runCatching { provider.hasCamera(preferredSelector) }.getOrDefault(false) ->
                    preferredSelector to preferredFacing
                runCatching { provider.hasCamera(fallbackSelector) }.getOrDefault(false) ->
                    fallbackSelector to fallbackFacing
                else -> {
                    boundCamera = null
                    zoomOptions = emptyList()
                    onFlashCapabilitiesChanged(false, false, 1, 1)
                    onCameraUnavailable("No camera hardware available on this device.")
                    return@LaunchedEffect
                }
            }

        val selector =
            selectedCameraId?.let { targetId ->
                CameraSelector.Builder()
                    .addCameraFilter { infos ->
                        val matched =
                            infos.filter { info ->
                                runCatching { Camera2CameraInfo.from(info).cameraId }.getOrNull() ==
                                    targetId
                            }
                        matched.ifEmpty { infos.filter { it.lensFacing == activeFacing }.take(1) }
                    }
                    .build()
            } ?: defaultSelector

        onCameraUnavailable(null)
        boundCamera = null
        boundPreview = null
        boundAnalysis = null
        provider.unbindAll()

        val initialRotation = previewView.display?.rotation

        @Suppress("DEPRECATION")
        val preview =
            Preview.Builder()
                .setTargetAspectRatio(AspectRatio.RATIO_4_3)
                .apply { initialRotation?.let { setTargetRotation(it) } }
                .build()
                .also { it.setSurfaceProvider(previewView.surfaceProvider) }

        @Suppress("DEPRECATION")
        val analysis =
            ImageAnalysis.Builder()
                .setTargetAspectRatio(AspectRatio.RATIO_4_3)
                .apply { initialRotation?.let { setTargetRotation(it) } }
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                .build()
                .also { it.setAnalyzer(analyzerExecutor, onFrame) }

        try {
            val camera = provider.bindToLifecycle(lifecycleOwner, selector, preview, analysis)
            boundCamera = camera
            boundPreview = preview
            boundAnalysis = analysis

            val info = camera.cameraInfo
            val zoomState = info.zoomState.value
            val curMin = zoomState?.minZoomRatio ?: 1f
            val curMax = zoomState?.maxZoomRatio ?: 1f
            minZoomRatio = curMin
            maxZoomRatio = curMax
            if (selectedCameraId == null) {
                defaultMinZoom = curMin
                defaultMaxZoom = curMax
            }

            val builtOptions =
                discoverZoomOptions(
                    provider = provider,
                    facing = activeFacing,
                    defaultCameraInfo =
                        runCatching { defaultSelector.filter(provider.availableCameraInfos).firstOrNull() }
                            .getOrNull(),
                    activeCameraInfo = info,
                    fallbackMinZoom = defaultMinZoom,
                    fallbackMaxZoom = defaultMaxZoom,
                )
            zoomOptions = builtOptions

            // If the logical camera cannot zoom down to 0.4x, switch once to the widest separate lens.
            if (!hasAppliedInitialWideLens && selectedCameraId == null) {
                hasAppliedInitialWideLens = true
                val widestLens =
                    builtOptions.firstOrNull {
                        it.cameraId != null && it.sortKey < curMin && it.sortKey < 0.95f
                    }
                if (widestLens != null && curMin > DEFAULT_ZOOM_RATIO) {
                    targetZoomRatio = 1f
                    selectedCameraId = widestLens.cameraId
                    return@LaunchedEffect
                }
            }

            val clampedZoom = targetZoomRatio.coerceIn(curMin, curMax)
            if (selectedCameraId != null) {
                camera.cameraControl.setZoomRatio(1f)
                liveZoomRatio = 1f
            } else {
                camera.cameraControl.setZoomRatio(clampedZoom)
                liveZoomRatio = clampedZoom
            }

            val hasFlash = info.hasFlashUnit()
            val strengthSupported = hasFlash && info.isTorchStrengthSupported
            val maxLevel =
                if (strengthSupported) info.maxTorchStrengthLevel.coerceAtLeast(1) else 1
            val defaultLevel =
                if (strengthSupported) {
                    info.torchStrengthLevel.value?.takeIf { it > 0 }?.coerceIn(1, maxLevel)
                        ?: maxLevel
                } else {
                    1
                }
            onFlashCapabilitiesChanged(hasFlash, strengthSupported, maxLevel, defaultLevel)
        } catch (exc: Exception) {
            boundCamera = null
            zoomOptions = emptyList()
            onFlashCapabilitiesChanged(false, false, 1, 1)
            Log.e(ObjectDetectorHelper.TAG, "CameraX bind failed", exc)
            onCameraUnavailable("Failed to open camera: ${exc.message}")
        }
    }

    LaunchedEffect(boundCamera, isFlashEnabled) {
        val camera = boundCamera ?: return@LaunchedEffect
        val info = camera.cameraInfo
        if (!info.hasFlashUnit()) return@LaunchedEffect
        val control = camera.cameraControl
        val mainExecutor = ContextCompat.getMainExecutor(context)

        if (isFlashEnabled && latestStrengthSupported && info.isTorchStrengthSupported) {
            val maxLevel = info.maxTorchStrengthLevel.coerceAtLeast(1)
            val clamped = latestTorchStrength.coerceIn(1, maxLevel)
            control.setTorchStrengthLevel(clamped).logTorchFailure(
                executor = mainExecutor,
                message = "Failed to set initial torch strength level",
            )
        }

        control.enableTorch(isFlashEnabled).logTorchFailure(
            executor = mainExecutor,
            message = "Failed to update torch state",
        )
    }

    LaunchedEffect(boundCamera, torchStrengthLevel, isTorchStrengthSupported) {
        val camera = boundCamera ?: return@LaunchedEffect
        val info = camera.cameraInfo
        if (!latestFlashEnabled || !info.hasFlashUnit()) return@LaunchedEffect
        if (!isTorchStrengthSupported || !info.isTorchStrengthSupported) return@LaunchedEffect
        val maxLevel = info.maxTorchStrengthLevel.coerceAtLeast(1)
        val clamped = torchStrengthLevel.coerceIn(1, maxLevel)
        camera.cameraControl.setTorchStrengthLevel(clamped).logTorchFailure(
            executor = ContextCompat.getMainExecutor(context),
            message = "Failed to set torch strength level",
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = { previewView },
            modifier = Modifier.fillMaxSize().testTag("camera_preview"),
        )
        if (zoomOptions.size > 1) {
            ZoomOptionsBar(
                options = zoomOptions,
                selectedCameraId = selectedCameraId,
                currentZoomRatio = liveZoomRatio,
                onSelectOption = { option ->
                    if (option.cameraId != null && option.cameraId != selectedCameraId) {
                        targetZoomRatio = 1f
                        selectedCameraId = option.cameraId
                    } else if (option.cameraId == null && selectedCameraId != null) {
                        targetZoomRatio = option.zoomRatio
                        selectedCameraId = null
                    } else {
                        val clamped = option.zoomRatio.coerceIn(minZoomRatio, maxZoomRatio)
                        targetZoomRatio = clamped
                        liveZoomRatio = clamped
                        boundCamera?.cameraControl?.setZoomRatio(clamped)
                    }
                },
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp),
            )
        }
    }
}

private const val DEFAULT_ZOOM_RATIO = 1.0f

private data class CameraZoomOption(
    val label: String,
    val sortKey: Float,
    val cameraId: String? = null,
    val zoomRatio: Float = 1f,
)

@androidx.annotation.OptIn(ExperimentalCamera2Interop::class)
private fun discoverZoomOptions(
    provider: ProcessCameraProvider,
    facing: Int,
    defaultCameraInfo: CameraInfo?,
    activeCameraInfo: CameraInfo,
    fallbackMinZoom: Float,
    fallbackMaxZoom: Float,
): List<CameraZoomOption> {
    val options = mutableListOf<CameraZoomOption>()
    val defaultInfo = defaultCameraInfo ?: activeCameraInfo
    val defaultId = runCatching { Camera2CameraInfo.from(defaultInfo).cameraId }.getOrNull()
    val defaultFocal =
        runCatching {
            Camera2CameraInfo.from(defaultInfo)
                .getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
                ?.firstOrNull()
        }.getOrNull()

    val sameFacingInfos = provider.availableCameraInfos.filter { it.lensFacing == facing }
    val seenFactors = mutableListOf<Float>()

    fun addIfDistinct(option: CameraZoomOption) {
        if (seenFactors.none { kotlin.math.abs(it - option.sortKey) < 0.12f }) {
            seenFactors.add(option.sortKey)
            options.add(option)
        }
    }

    // 1. Check separate wider physical/logical cameras (e.g., S10+ ultra-wide camera ID).
    if (defaultFocal != null && defaultFocal > 0f) {
        for (info in sameFacingInfos) {
            val camId = runCatching { Camera2CameraInfo.from(info).cameraId }.getOrNull() ?: continue
            if (camId == defaultId) continue
            val focal =
                runCatching {
                    Camera2CameraInfo.from(info)
                        .getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
                        ?.firstOrNull()
                }.getOrNull() ?: continue
            if (focal < defaultFocal * 0.85f) {
                val factor = (focal / defaultFocal).coerceIn(0.3f, 0.9f)
                addIfDistinct(
                    CameraZoomOption(
                        label = "${formatZoomLabel(factor)}x",
                        sortKey = factor,
                        cameraId = camId,
                        zoomRatio = 1f,
                    )
                )
            }
        }
    }

    // 2. Check logical camera zoom range (ultra-wide via minZoomRatio < 1f).
    val activeZoom = defaultInfo.zoomState.value
    val minZ = activeZoom?.minZoomRatio ?: fallbackMinZoom
    val maxZ = activeZoom?.maxZoomRatio ?: fallbackMaxZoom

    if (minZ < 0.95f) {
        addIfDistinct(
            CameraZoomOption(
                label = "${formatZoomLabel(minZ)}x",
                sortKey = minZ,
                cameraId = null,
                zoomRatio = minZ,
            )
        )
    }

    // 3. Always include 1x (default lens).
    addIfDistinct(
        CameraZoomOption(
            label = "1x",
            sortKey = 1f,
            cameraId = null,
            zoomRatio = 1f,
        )
    )

    // 4. Add standard optical/digital zoom stops within maxZoomRatio.
    for (stop in listOf(2f, 3f, 5f, 10f)) {
        if (stop <= maxZ + 0.05f) {
            addIfDistinct(
                CameraZoomOption(
                    label = "${formatZoomLabel(stop)}x",
                    sortKey = stop,
                    cameraId = null,
                    zoomRatio = stop.coerceAtMost(maxZ),
                )
            )
        }
    }

    return options.sortedBy { it.sortKey }
}

private fun formatZoomLabel(zoom: Float): String {
    val rounded = (zoom * 10f).roundToInt() / 10f
    return if (rounded % 1f == 0f) rounded.toInt().toString()
    else String.format(Locale.US, "%.1f", rounded)
}

@Composable
private fun ZoomOptionsBar(
    options: List<CameraZoomOption>,
    selectedCameraId: String?,
    currentZoomRatio: Float,
    onSelectOption: (CameraZoomOption) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = Color.Black.copy(alpha = 0.50f),
        shape = RoundedCornerShape(24.dp),
        modifier = modifier.padding(horizontal = 12.dp).testTag("zoom_options_bar"),
    ) {
        Row(
            modifier =
                Modifier.horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            options.forEach { option ->
                val isSelected =
                    if (option.cameraId != null) {
                        selectedCameraId == option.cameraId
                    } else {
                        selectedCameraId == null &&
                            kotlin.math.abs(currentZoomRatio - option.zoomRatio) < 0.15f
                    }
                Surface(
                    color =
                        if (isSelected) MaterialTheme.colorScheme.primary
                        else Color.Transparent,
                    shape = RoundedCornerShape(18.dp),
                    modifier =
                        Modifier.clip(RoundedCornerShape(18.dp))
                            .clickable { onSelectOption(option) }
                            .testTag("zoom_option_${option.label}"),
                ) {
                    Text(
                        text = option.label,
                        style = MaterialTheme.typography.labelLarge,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary else Color.White,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

private fun com.google.common.util.concurrent.ListenableFuture<Void>.logTorchFailure(
    executor: java.util.concurrent.Executor,
    message: String,
) {
    addListener(
        {
            runCatching { get() }
                .onFailure { err ->
                    val cause = err.cause ?: err
                    if (cause !is CameraControl.OperationCanceledException) {
                        Log.w(ObjectDetectorHelper.TAG, message, cause)
                    }
                }
        },
        executor,
    )
}

@Composable
private fun GalleryDetectionPane(
    uiState: ObjectDetectorUiState,
    onPickMedia: () -> Unit,
    onTrySample: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.weight(1f).fillMaxWidth().testTag("detection_canvas"),
        ) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                when {
                    uiState.galleryBitmap != null -> {
                        Image(
                            bitmap = uiState.galleryBitmap.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                        uiState.galleryResult?.let { frame ->
                            ObjectOverlayCanvas(frame = frame, modifier = Modifier.fillMaxSize())
                        }
                    }
                    uiState.galleryVideoUri != null -> {
                        VideoPlaybackView(
                            uri = uiState.galleryVideoUri,
                            modifier = Modifier.fillMaxSize(),
                        )
                        uiState.galleryResult?.let { frame ->
                            ObjectOverlayCanvas(frame = frame, modifier = Modifier.fillMaxSize())
                        }
                    }
                    else -> {
                        Column(
                            modifier = Modifier.padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_baseline_photo_library_24),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(48.dp),
                            )
                            Text(
                                text = stringResource(R.string.gallery_empty_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = stringResource(R.string.gallery_empty_body),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }

                if (uiState.isDetectingGallery) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                            Text(stringResource(R.string.status_detecting))
                        }
                    }
                }
            }
        }

        if (uiState.galleryResult != null) {
            val result = uiState.galleryResult
            val topObject =
                result.detections.firstOrNull()?.let {
                    String.format(Locale.US, "%s %.2f", it.label, it.score)
                } ?: "None"
            Row(
                modifier = Modifier.fillMaxWidth().testTag("gallery_metrics_row"),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MetadataBadge(
                    label = stringResource(R.string.label_inference_time),
                    value = "${result.inferenceTimeMs} ms",
                    modifier = Modifier.weight(0.85f).testTag("metric_inference_time"),
                )
                MetadataBadge(
                    label = stringResource(R.string.label_objects),
                    value = result.detections.size.toString(),
                    modifier = Modifier.weight(0.65f).testTag("metric_object_count"),
                )
                MetadataBadge(
                    label = stringResource(R.string.label_top_object),
                    value = topObject,
                    modifier = Modifier.weight(1.3f).testTag("metric_top_object"),
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = onTrySample,
                enabled = !uiState.isDetectingGallery,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f).testTag("try_sample_button"),
            ) {
                Text(stringResource(R.string.action_try_sample))
            }
            Button(
                onClick = onPickMedia,
                enabled = !uiState.isDetectingGallery,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f).testTag("pick_media_button"),
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_baseline_add_24),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.action_pick_media))
            }
        }
    }
}

@Composable
private fun VideoPlaybackView(uri: Uri, modifier: Modifier = Modifier) {
    AndroidView(
        factory = { context ->
            VideoView(context).apply {
                setVideoURI(uri)
                setOnPreparedListener { mp ->
                    mp.setVolume(0f, 0f)
                    start()
                }
            }
        },
        update = { view -> view.setVideoURI(uri) },
        modifier = modifier,
    )
}

@Composable
private fun DoorwayLineOverlay(doorLineX: Float, modifier: Modifier = Modifier) {
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f) }
    val lineColor = Color(0xCCFFD54F)
    val textMeasurer = rememberTextMeasurer()

    Canvas(modifier = modifier.testTag("doorway_line_overlay")) {
        val x = doorLineX.coerceIn(0f, 1f) * size.width
        drawLine(
            color = lineColor,
            start = Offset(x, 0f),
            end = Offset(x, size.height),
            strokeWidth = 2.dp.toPx(),
            pathEffect = dashEffect,
        )
        val labelStyle = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold)
        val doorLabel = textMeasurer.measure("DOOR", style = labelStyle)
        drawText(
            textLayoutResult = doorLabel,
            color = lineColor,
            topLeft = Offset((x - doorLabel.size.width - 6.dp.toPx()).coerceAtLeast(4.dp.toPx()), 8.dp.toPx()),
        )
    }
}

@Composable
private fun DummyLightStatusPanel(
    dummyLightOn: Boolean,
    logs: List<String>,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier.fillMaxWidth().testTag("dummy_light_panel"),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = if (dummyLightOn) "Status: Entered" else "Status: Left",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color =
                    if (dummyLightOn) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("dummy_light_status"),
            )
            if (logs.isEmpty()) {
                Text(
                    text = "No enter/leave events yet",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Column(
                    modifier =
                        Modifier.fillMaxWidth()
                            .height(56.dp)
                            .verticalScroll(rememberScrollState())
                            .testTag("dummy_light_log"),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    logs.forEach { entry ->
                        Text(
                            text = entry,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            lineHeight = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ObjectOverlayCanvas(frame: DetectionFrame, modifier: Modifier = Modifier) {
    val boxColor = MaterialTheme.colorScheme.tertiary
    val labelTextColor = MaterialTheme.colorScheme.onTertiary
    val textMeasurer = rememberTextMeasurer()

    Canvas(modifier = modifier.testTag("object_overlay")) {
        val imgW = frame.imageWidth.toFloat().coerceAtLeast(1f)
        val imgH = frame.imageHeight.toFloat().coerceAtLeast(1f)
        val scale = min(size.width / imgW, size.height / imgH)
        val offsetX = (size.width - imgW * scale) / 2f
        val offsetY = (size.height - imgH * scale) / 2f
        val strokePx = 2.5.dp.toPx()
        val cornerPx = 8.dp.toPx()
        val padH = 6.dp.toPx()
        val padV = 3.dp.toPx()

        for (obj in frame.detections) {
            val left = offsetX + obj.left * scale
            val top = offsetY + obj.top * scale
            val boxW = (obj.right - obj.left) * scale
            val boxH = (obj.bottom - obj.top) * scale

            drawRoundRect(
                color = boxColor,
                topLeft = Offset(left, top),
                size = Size(boxW, boxH),
                cornerRadius = CornerRadius(cornerPx, cornerPx),
                style = Stroke(width = strokePx),
            )

            val caption = String.format(Locale.US, "%s %.2f", obj.label, obj.score)
            val measured =
                textMeasurer.measure(
                    text = caption,
                    style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                )
            val pillW = measured.size.width + padH * 2f
            val pillH = measured.size.height + padV * 2f
            val pillX = left.coerceIn(0f, (size.width - pillW).coerceAtLeast(0f))
            val pillY =
                if (top - pillH >= 0f) top - pillH else (top + strokePx).coerceAtMost((size.height - pillH).coerceAtLeast(0f))

            drawRoundRect(
                color = boxColor,
                topLeft = Offset(pillX, pillY),
                size = Size(pillW, pillH),
                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
            )
            drawText(
                textLayoutResult = measured,
                color = labelTextColor,
                topLeft = Offset(pillX + padH, pillY + padV),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsSheetContent(
    selectedModel: ObjectModel,
    selectedDelegate: DetectorDelegate,
    maxResults: Int,
    threshold: Float,
    onSelectModel: (ObjectModel) -> Unit,
    onSelectDelegate: (DetectorDelegate) -> Unit,
    onSelectMaxResults: (Int) -> Unit,
    onUpdateThreshold: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    val models = ObjectModel.entries
    val delegates = DetectorDelegate.entries
    val maxResultOptions = listOf(1, 3, 5)
    val modelLabel = stringResource(R.string.label_model)

    Column(
        modifier =
            Modifier.fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(R.string.settings_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
        )

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = modelLabel,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                models.forEach { model ->
                    FilterChip(
                        selected = model == selectedModel,
                        onClick = {
                            if (!model.supportsGpu && selectedDelegate == DetectorDelegate.GPU) {
                                onSelectDelegate(DetectorDelegate.CPU)
                            }
                            onSelectModel(model)
                        },
                        label = { Text(model.shortLabel) },
                        modifier = Modifier.testTag("option_${modelLabel}_${model.shortLabel}"),
                    )
                }
            }
        }

        if (selectedModel.supportsGpu) {
            SegmentedOptionRow(
                label = stringResource(R.string.label_delegate),
                options = delegates.map { it.displayName },
                selectedIndex = delegates.indexOf(selectedDelegate),
                onSelect = { index -> onSelectDelegate(delegates[index]) },
            )
        }

        SegmentedOptionRow(
            label = stringResource(R.string.label_max_results),
            options = maxResultOptions.map { it.toString() },
            selectedIndex = maxResultOptions.indexOf(maxResults).coerceAtLeast(0),
            onSelect = { index -> onSelectMaxResults(maxResultOptions[index]) },
        )

        HorizontalDivider()

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.label_confidence_threshold),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = String.format(Locale.US, "%.2f", threshold),
                    style = MaterialTheme.typography.titleMedium,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("threshold_value"),
                )
            }
            Slider(
                value = threshold,
                onValueChange = { raw ->
                    val stepped = (raw * 10f).roundToInt() / 10f
                    onUpdateThreshold(stepped.coerceIn(0.1f, 0.9f))
                },
                valueRange = 0.1f..0.9f,
                steps = 7,
                modifier = Modifier.testTag("threshold_slider"),
            )
        }

        Button(
            onClick = onDismiss,
            modifier =
                Modifier.fillMaxWidth().padding(bottom = 16.dp).testTag("settings_done_button"),
        ) {
            Text(stringResource(R.string.action_done))
        }
    }
}

fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

@Composable
private fun BatterySaverOverlayScreen(
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val window = remember(context) { context.findActivity()?.window }
    val originalBrightness =
        remember {
            window?.attributes?.screenBrightness
                ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        }

    var isSleeping by remember { mutableStateOf(false) }
    var batteryStatusText by remember { mutableStateOf("Checking battery...") }
    var holdProgress by remember { mutableStateOf(0f) }
    var isHolding by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    // 5-second idle inactivity timer when active
    LaunchedEffect(isSleeping) {
        if (!isSleeping) {
            delay(5000L)
            isSleeping = true
        }
    }

    // Window brightness management for sleep mode vs active overlay
    DisposableEffect(isSleeping) {
        window?.let { w ->
            val lp = w.attributes
            lp.screenBrightness = if (isSleeping) 0.01f else originalBrightness
            w.attributes = lp
        }
        onDispose {
            window?.let { w ->
                val lp = w.attributes
                lp.screenBrightness = originalBrightness
                w.attributes = lp
            }
        }
    }

    // Battery status receiver
    DisposableEffect(context) {
        val receiver =
            object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
                    val pct = if (level >= 0 && scale > 0) (level * 100) / scale else -1
                    val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                    val isCharging =
                        status == BatteryManager.BATTERY_STATUS_CHARGING ||
                            status == BatteryManager.BATTERY_STATUS_FULL
                    val statusStr = if (isCharging) "Charging" else "Unplugged"
                    batteryStatusText =
                        if (pct >= 0) "$pct% • $statusStr" else "Battery info unavailable"
                }
            }
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val intent = context.registerReceiver(receiver, filter)
        intent?.let { receiver.onReceive(context, it) }
        onDispose {
            try {
                context.unregisterReceiver(receiver)
            } catch (_: Exception) {}
        }
    }

    Box(
        modifier =
            Modifier.fillMaxSize()
                .background(if (isSleeping) Color.Black else Color.Black.copy(alpha = 0.95f))
                .testTag("battery_saver_overlay")
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = {
                            if (isSleeping) {
                                isSleeping = false
                            }
                        }
                    )
                },
        contentAlignment = Alignment.Center,
    ) {
        if (isSleeping) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.padding(24.dp),
            ) {
                Text(
                    text = "Tap anywhere to wake overlay",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.DarkGray,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize().padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_baseline_photo_camera_24),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = batteryStatusText,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                Text(
                    text =
                        "Battery Saver Mode Active\nCamera detection, tracking, and timers are running in the background.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )

                Spacer(modifier = Modifier.height(48.dp))

                val secondsRemaining =
                    remember(holdProgress) {
                        String.format(Locale.US, "%.1f", 3.0f * (1f - holdProgress))
                    }
                Button(
                    onClick = {},
                    modifier =
                        Modifier.fillMaxWidth(0.8f)
                            .height(56.dp)
                            .testTag("unlock_battery_saver_button")
                            .pointerInput(Unit) {
                                awaitPointerEventScope {
                                    while (true) {
                                        val down = awaitPointerEvent().changes.firstOrNull { it.pressed }
                                        if (down != null) {
                                            isHolding = true
                                            holdProgress = 0f
                                            val job =
                                                coroutineScope.launch {
                                                    val startTime = System.currentTimeMillis()
                                                    val duration = 3000L
                                                    while (isHolding) {
                                                        val elapsed =
                                                            System.currentTimeMillis() - startTime
                                                        holdProgress =
                                                            min(
                                                                1f,
                                                                elapsed.toFloat() / duration.toFloat(),
                                                            )
                                                        if (holdProgress >= 1f) {
                                                            onDismiss()
                                                            break
                                                        }
                                                        delay(40L)
                                                    }
                                                }
                                            while (true) {
                                                val event = awaitPointerEvent()
                                                if (event.changes.none { it.pressed }) {
                                                    break
                                                }
                                            }
                                            isHolding = false
                                            holdProgress = 0f
                                            job.cancel()
                                        }
                                    }
                                }
                            },
                ) {
                    Text(
                        text =
                            if (isHolding) "Hold to unlock: ${secondsRemaining}s"
                            else "Hold to Unlock (3s)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                if (holdProgress > 0f) {
                    LinearProgressIndicator(
                        progress = { holdProgress },
                        modifier = Modifier.fillMaxWidth(0.8f).height(6.dp).clip(RoundedCornerShape(3.dp)),
                    )
                }
            }
        }
    }
}
