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

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.MediaStore
import android.util.Log
import androidx.camera.core.ImageProxy
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.objectdetector.ObjectDetectorResult
import com.google.protobuf.NullValue
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

enum class DetectorTab {
    CAMERA,
    GALLERY,
}

enum class ObjectModel(
    val index: Int,
    val displayName: String,
    val shortLabel: String,
    val supportsGpu: Boolean = true,
) {
    LITE0(ObjectDetectorHelper.MODEL_EFFICIENTDETV0, "EfficientDet Lite0", "Lite0"),
    LITE0_INT8(
        ObjectDetectorHelper.MODEL_EFFICIENTDETV0_INT8,
        "EfficientDet Lite0 (int8)",
        "Lite0 int8",
        supportsGpu = false,
    ),
    LITE2(ObjectDetectorHelper.MODEL_EFFICIENTDETV2, "EfficientDet Lite2", "Lite2"),
    SSD_MOBILENET_V2(
        ObjectDetectorHelper.MODEL_SSD_MOBILENETV2_FP32,
        "SSD MobileNetV2",
        "SSD fp32",
    ),
    SSD_MOBILENET_V2_FP16(
        ObjectDetectorHelper.MODEL_SSD_MOBILENETV2_FP16,
        "SSD MobileNetV2 (fp16)",
        "SSD fp16",
    ),
}

enum class DetectorDelegate(val index: Int, val displayName: String) {
    CPU(ObjectDetectorHelper.DELEGATE_CPU, "CPU"),
    GPU(ObjectDetectorHelper.DELEGATE_GPU, "GPU"),
}

data class ObjectDetectionOverlay(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val label: String,
    val score: Float,
)

data class DetectionFrame(
    val detections: List<ObjectDetectionOverlay>,
    val inferenceTimeMs: Long,
    val imageWidth: Int,
    val imageHeight: Int,
)

data class ObjectDetectorUiState(
    val selectedTab: DetectorTab = DetectorTab.CAMERA,
    val model: ObjectModel = ObjectModel.LITE0,
    val delegate: DetectorDelegate = DetectorDelegate.GPU,
    val maxResults: Int = ObjectDetectorHelper.MAX_RESULTS_DEFAULT,
    val threshold: Float = ObjectDetectorHelper.THRESHOLD_DEFAULT,
    val isFrontCamera: Boolean = false,
    val isFlashEnabled: Boolean = false,
    val hasFlashUnit: Boolean = false,
    val isTorchStrengthSupported: Boolean = false,
    val maxTorchStrengthLevel: Int = 1,
    val torchStrengthLevel: Int = 1,
    val hasCameraPermission: Boolean = false,
    val isDetectingGallery: Boolean = false,
    val cameraUnavailableMessage: String? = null,
    val liveResult: DetectionFrame? = null,
    val galleryBitmap: Bitmap? = null,
    val galleryVideoUri: Uri? = null,
    val galleryResult: DetectionFrame? = null,
    val dummyLightOn: Boolean = false,
    /** How many people the app currently believes are inside (never below zero). */
    val dummyOccupancy: Int = 0,
    val dummyTimerStatus: String = "Timer: Idle",
    val dummyEventSeq: Int = 0,
    val dummyLogs: List<String> = emptyList(),
    val errorMessage: String? = null,
    val errorCode: Int = ObjectDetectorHelper.OTHER_ERROR,
    val isEnter: Boolean = true
)

/** ViewModel that serializes MediaPipe object detection work off the main thread and exposes UI state. */
class ObjectDetectorViewModel(appContext: Context) : ViewModel() {

    private val context = appContext.applicationContext
    private val client = OkHttpClient()

    val cameraAnalyzerExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private val engineDispatcher = cameraAnalyzerExecutor.asCoroutineDispatcher()

    private val _uiState = MutableStateFlow(ObjectDetectorUiState())
    val uiState: StateFlow<ObjectDetectorUiState> = _uiState.asStateFlow()

    private var liveHelper: ObjectDetectorHelper? = null
    private var galleryJob: Job? = null
    private var videoOverlayJob: Job? = null
    private var lastGallerySampleUsed: Boolean = false
    private var lastGalleryMediaUri: Uri? = null
    private var hasUserSetTorchStrength: Boolean = false
    private val localLogger = LocalEventLogger(context)
    // One session per person in the doorway; see PersonSessionTracker for the rules.
    private val tracker =
        PersonSessionTracker(
            doorLineX = DOOR_LINE_X,
            disappearanceTimeoutMs = DISAPPEARANCE_TIMEOUT_MS,
            minHitsToEnter = MIN_HITS_TO_ENTER,
        )
    @Volatile private var lastInferenceMs: Long? = null
    private var disappearanceCheckJob: Job? = null

    init {
        // Periodic check ensures every person's 2.5s doorway timer fires even if frames pause.
        disappearanceCheckJob =
            viewModelScope.launch {
                while (true) {
                    delay(DISAPPEARANCE_CHECK_INTERVAL_MS)
                    if (_uiState.value.selectedTab == DetectorTab.CAMERA) {
                        val now = SystemClock.elapsedRealtime()
                        applyDoorwayEvents(tracker.checkTimeouts(now))
                        refreshTimerStatus(now)
                    }
                }
            }
    }

    private val listener =
        object : ObjectDetectorHelper.DetectorListener {
            override fun onError(error: String, errorCode: Int) {
                _uiState.update {
                    it.copy(
                        isDetectingGallery = false,
                        errorMessage = error,
                        errorCode = errorCode,
                    )
                }
            }

            override fun onResults(resultBundle: ObjectDetectorHelper.ResultBundle) {
                val frame = toDetectionFrame(resultBundle, frameIndex = 0)
                _uiState.update { it.copy(liveResult = frame) }

                if (_uiState.value.selectedTab != DetectorTab.CAMERA) return
                val result = resultBundle.results.firstOrNull()
                val imgW = resultBundle.inputImageWidth.toFloat().coerceAtLeast(1f)
                val imgH = resultBundle.inputImageHeight.toFloat().coerceAtLeast(1f)
                val now = SystemClock.elapsedRealtime()

                // Every detected person is tracked, not just the first one.
                val people =
                    result?.detections().orEmpty()
                        .filter { detection ->
                            detection.categories().firstOrNull()?.categoryName()
                                .equals("person", ignoreCase = true)
                        }
                        .map { detection ->
                            val box = detection.boundingBox()
                            PersonDetection(
                                cx = (((box.left + box.right) / 2f) / imgW).coerceIn(0f, 1f),
                                cy = (((box.top + box.bottom) / 2f) / imgH).coerceIn(0f, 1f),
                                score = detection.categories().firstOrNull()?.score() ?: 0f,
                            )
                        }

                lastInferenceMs = resultBundle.inferenceTime
                applyDoorwayEvents(tracker.update(people, now))
                refreshTimerStatus(now)
            }
        }

    /** Applies each enter/leave event, one signal per person. */
    private fun applyDoorwayEvents(events: List<DoorwayEvent>) {
        for (event in events) applyDoorwayEvent(event)
    }

    private fun applyDoorwayEvent(event: DoorwayEvent) {
        val timestamp = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        val isEnter = event.type == DoorwayEventType.ENTER
        val action = if (isEnter) "ENTER" else "LEAVE"
        var line = ""
        _uiState.update { state ->
            // Occupancy never goes below zero; the light mirrors "anyone inside".
            val inside =
                if (isEnter) state.dummyOccupancy + 1
                else (state.dummyOccupancy - 1).coerceAtLeast(0)
            line = "[$timestamp] DOORWAY -> $action person=${event.visitorId} (rule: ${event.rule}, inside=$inside)"
            state.copy(
                dummyOccupancy = inside,
                dummyLightOn = inside > 0,
                dummyEventSeq = state.dummyEventSeq + 1,
                dummyLogs = (listOf(line) + state.dummyLogs).take(MAX_DUMMY_LOGS),
                isEnter = isEnter
            )
        }
        // This is the single place every enter/leave passes through, one call per person.
        // Sending the event to Home Assistant
        val mediaType = "application/json".toMediaType()
        var jsonBody = ""
        if (isEnter) {
            jsonBody = """{"event": "enter"}"""
        } else {
            jsonBody = """{"event": "leave"}"""
        }
        val url = "http://192.168.68.67/api/webhook/6b2c7a308b168b3231eaf556c640682d"
        val request = Request.Builder()
            .url(url)
            .post(jsonBody.toRequestBody(mediaType))
            .build()
        val responseBody = try {
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    response.body?.string() ?: ""
                } else {
                    null
                }
            }
        } catch (e: Exception) {
            Log.e(DUMMY_LIGHT_TAG, "Webhook POST failed", e)
            null
        }

        Log.i(DUMMY_LIGHT_TAG, line)
        Log.d("POST_RESULT", responseBody ?: "${event.type} POST Request failed")
        localLogger.log(line, buildTroubleshootingDetails(event.elapsedMs))
        localLogger.log("POST_RESULT",responseBody ?: "${event.type} POST Request failed")
    }

    /**
     * Shows timers for any tracked person whose last observed position is still
     * on the doorway side, including people first detected on the room side.
     * Moving back into the room cancels their pending doorway-leave eligibility.
     */
    private fun refreshTimerStatus(nowMs: Long) {
        val pending =
            tracker.snapshot(nowMs).filter {
                it.onDoorSide && it.absentMs >= TIMER_VISIBLE_AFTER_MS
            }
        val status =
            if (pending.isEmpty()) {
                "Timer: Idle"
            } else {
                pending.joinToString(prefix = "Timer: ", separator = ", ") {
                    "${it.id} ${it.absentMs / 1_000L}s / ${DISAPPEARANCE_TIMEOUT_MS / 1_000.0}s"
                }
            }
        if (status != _uiState.value.dummyTimerStatus) {
            updateTimerStatus(status, pending.maxOfOrNull { it.absentMs })
        }
    }

    private fun buildTroubleshootingDetails(elapsedMs: Long? = null): String {
        val state = _uiState.value
        val tracks = tracker.snapshot(SystemClock.elapsedRealtime())
        val tracksStr =
            if (tracks.isEmpty()) {
                "none"
            } else {
                tracks.joinToString("|") {
                    "${it.id}@${String.format(Locale.US, "%.2f", it.cx)}," +
                        String.format(Locale.US, "%.2f", it.cy)
                }
            }
        val inferStr = lastInferenceMs?.toString() ?: "none"
        val elapsedStr = elapsedMs?.toString() ?: "none"
        return "status=${if (state.dummyLightOn) "ENTERED" else "LEFT"} " +
            "inside=${state.dummyOccupancy} " +
            "model=${state.model.shortLabel} delegate=${state.delegate.displayName} " +
            "threshold=${String.format(Locale.US, "%.2f", state.threshold)} " +
            "maxResults=${state.maxResults} " +
            "cam=${if (state.isFrontCamera) "FRONT" else "BACK"} " +
            "flash=${if (state.isFlashEnabled) "ON" else "OFF"} " +
            "doorLineX=${String.format(Locale.US, "%.2f", DOOR_LINE_X)} " +
            "people=${tracks.size} tracks=[$tracksStr] elapsedMs=$elapsedStr inferenceMs=$inferStr"
    }

    private fun updateTimerStatus(status: String, elapsedMs: Long? = null) {
        val timestamp = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        val line = "[$timestamp] $status"
        Log.i(DUMMY_LIGHT_TAG, line)
        localLogger.log(line, buildTroubleshootingDetails(elapsedMs))
        _uiState.update { it.copy(dummyTimerStatus = status) }
    }

    /** Clears camera-scoped tracks and their simulated occupancy when tracking context changes. */
    private fun resetDoorwayTracking() {
        tracker.reset()
        _uiState.update {
            it.copy(
                dummyLightOn = false,
                dummyOccupancy = 0,
                dummyTimerStatus = "Timer: Idle",
            )
        }
    }

    fun selectTab(tab: DetectorTab) {
        if (_uiState.value.selectedTab == tab) return
        videoOverlayJob?.cancel()
        // Frames stop while the camera tab is away; stale sessions must not fire later.
        resetDoorwayTracking()
        _uiState.update {
            it.copy(
                selectedTab = tab,
                errorMessage = null,
                liveResult = if (tab != DetectorTab.CAMERA) null else it.liveResult,
            )
        }
        if (tab == DetectorTab.GALLERY) {
            releaseLiveDetectorAsync()
        } else if (_uiState.value.hasCameraPermission) {
            prepareLiveDetector()
        }
    }

    fun updateCameraPermission(granted: Boolean) {
        val changed = _uiState.value.hasCameraPermission != granted
        _uiState.update { it.copy(hasCameraPermission = granted) }
        if (changed && granted && _uiState.value.selectedTab == DetectorTab.CAMERA) {
            prepareLiveDetector()
        } else if (!granted) {
            resetDoorwayTracking()
            releaseLiveDetectorAsync()
        }
    }

    fun toggleCameraLens() {
        // The image flips, so positions from the old camera no longer apply.
        resetDoorwayTracking()
        _uiState.update { it.copy(isFrontCamera = !it.isFrontCamera, liveResult = null) }
    }

    fun toggleFlash() {
        _uiState.update { state ->
            if (!state.hasFlashUnit) {
                state.copy(isFlashEnabled = false)
            } else {
                state.copy(isFlashEnabled = !state.isFlashEnabled)
            }
        }
    }

    fun updateFlashBrightness(level: Int) {
        _uiState.update { state ->
            if (!state.isTorchStrengthSupported || state.maxTorchStrengthLevel <= 1) {
                return@update state
            }
            val clamped = level.coerceIn(1, state.maxTorchStrengthLevel)
            if (state.torchStrengthLevel == clamped) {
                return@update state
            }
            hasUserSetTorchStrength = true
            state.copy(torchStrengthLevel = clamped)
        }
    }

    fun updateFlashCapabilities(
        hasFlashUnit: Boolean,
        isTorchStrengthSupported: Boolean,
        maxStrengthLevel: Int,
        defaultStrengthLevel: Int,
    ) {
        _uiState.update { state ->
            val safeMax = if (hasFlashUnit && isTorchStrengthSupported) maxStrengthLevel.coerceAtLeast(1) else 1
            val supported = hasFlashUnit && isTorchStrengthSupported && safeMax > 1
            val nextLevel =
                if (!supported) {
                    1
                } else if (hasUserSetTorchStrength) {
                    state.torchStrengthLevel.coerceIn(1, safeMax)
                } else {
                    defaultStrengthLevel.coerceIn(1, safeMax)
                }
            state.copy(
                hasFlashUnit = hasFlashUnit,
                isFlashEnabled = hasFlashUnit && state.isFlashEnabled,
                isTorchStrengthSupported = supported,
                maxTorchStrengthLevel = safeMax,
                torchStrengthLevel = nextLevel,
            )
        }
    }

    fun setCameraUnavailable(message: String?) {
        _uiState.update { it.copy(cameraUnavailableMessage = message) }
    }

    suspend fun loadHourlyLogGroups(): List<LocalEventLogger.HourlyLogGroup> =
        withContext(Dispatchers.IO) { localLogger.readHourlyLogGroups() }

    fun selectModel(model: ObjectModel) {
        if (_uiState.value.model == model) return
        _uiState.update { it.copy(model = model, liveResult = null, errorMessage = null) }
        reapplySettings()
    }

    fun selectDelegate(delegate: DetectorDelegate) {
        if (_uiState.value.delegate == delegate) return
        _uiState.update { it.copy(delegate = delegate, errorMessage = null) }
        reapplySettings()
    }

    fun selectMaxResults(maxResults: Int) {
        val clamped = maxResults.coerceIn(1, 5)
        if (_uiState.value.maxResults == clamped) return
        _uiState.update { it.copy(maxResults = clamped, errorMessage = null) }
        reapplySettings()
    }

    fun updateThreshold(threshold: Float) {
        val clamped = threshold.coerceIn(0.1f, 0.9f)
        if (_uiState.value.threshold == clamped) return
        _uiState.update { it.copy(threshold = clamped, errorMessage = null) }
        reapplySettings()
    }

    fun switchToCpuDelegate() {
        selectDelegate(DetectorDelegate.CPU)
    }

    fun retryInitialization() {
        _uiState.update { it.copy(errorMessage = null) }
        reapplySettings()
    }

    private fun reapplySettings() {
        val state = _uiState.value
        if (state.selectedTab == DetectorTab.CAMERA && state.hasCameraPermission) {
            prepareLiveDetector()
        } else if (state.selectedTab == DetectorTab.GALLERY) {
            when {
                lastGallerySampleUsed -> detectSampleImage()
                lastGalleryMediaUri != null -> detectGalleryUri(lastGalleryMediaUri!!)
            }
        }
    }

    fun prepareLiveDetector() {
        val snapshot = _uiState.value
        viewModelScope.launch {
            withContext(engineDispatcher) {
                val existing = liveHelper
                if (existing == null || existing.isClosed) {
                    liveHelper = createHelper(snapshot, RunningMode.LIVE_STREAM, listener)
                } else {
                    existing.threshold = snapshot.threshold
                    existing.maxResults = snapshot.maxResults
                    existing.currentDelegate = snapshot.delegate.index
                    existing.currentModel = snapshot.model.index
                    existing.runningMode = RunningMode.LIVE_STREAM
                    existing.setupObjectDetector()
                }
            }
        }
    }

    fun analyzeCameraFrame(imageProxy: ImageProxy) {
        val state = _uiState.value
        if (state.selectedTab != DetectorTab.CAMERA || !state.hasCameraPermission) {
            imageProxy.close()
            return
        }
        val helper = liveHelper
        if (helper == null || helper.isClosed) {
            imageProxy.close()
            return
        }
        helper.detectLivestreamFrame(imageProxy, isFrontCamera = state.isFrontCamera)
    }

    fun releaseLiveDetectorAsync() {
        cameraAnalyzerExecutor.execute {
            liveHelper?.clearObjectDetector()
            liveHelper = null
        }
    }

    fun detectSampleImage() {
        lastGallerySampleUsed = true
        lastGalleryMediaUri = null
        galleryJob?.cancel()
        videoOverlayJob?.cancel()
        val snapshot = _uiState.value
        _uiState.update {
            it.copy(
                isDetectingGallery = true,
                galleryVideoUri = null,
                galleryResult = null,
                errorMessage = null,
            )
        }
        galleryJob =
            viewModelScope.launch {
                val output =
                    withContext(engineDispatcher) {
                        val bitmap =
                            context.assets.open(ObjectDetectorHelper.SAMPLE_IMAGE_ASSET).use { stream ->
                                BitmapFactory.decodeStream(stream)
                            } ?: return@withContext null
                        val helper = createHelper(snapshot, RunningMode.IMAGE, listener)
                        try {
                            val bundle =
                                helper.detectImage(bitmap) ?: return@withContext null
                            bitmap to toDetectionFrame(bundle, frameIndex = 0)
                        } finally {
                            helper.clearObjectDetector()
                        }
                    }
                if (output != null) {
                    _uiState.update { state ->
                        state.copy(
                            isDetectingGallery = false,
                            galleryBitmap = output.first,
                            galleryResult = output.second,
                        )
                    }
                } else {
                    _uiState.update { state ->
                        state.copy(
                            isDetectingGallery = false,
                            errorMessage = state.errorMessage ?: "Failed to load sample image.",
                        )
                    }
                }
            }
    }

    fun detectGalleryUri(uri: Uri) {
        val mime = context.contentResolver.getType(uri).orEmpty()
        lastGallerySampleUsed = false
        lastGalleryMediaUri = uri
        galleryJob?.cancel()
        videoOverlayJob?.cancel()
        val snapshot = _uiState.value

        if (mime.startsWith("image")) {
            _uiState.update {
                it.copy(
                    isDetectingGallery = true,
                    galleryVideoUri = null,
                    galleryResult = null,
                    errorMessage = null,
                )
            }
            galleryJob =
                viewModelScope.launch {
                    val output =
                        withContext(engineDispatcher) {
                            val bitmap = decodeUriBitmap(uri) ?: return@withContext null
                            val helper = createHelper(snapshot, RunningMode.IMAGE, listener)
                            try {
                                val bundle =
                                    helper.detectImage(bitmap) ?: return@withContext null
                                bitmap to toDetectionFrame(bundle, frameIndex = 0)
                            } finally {
                                helper.clearObjectDetector()
                            }
                        }
                    if (output != null) {
                        _uiState.update {
                            it.copy(
                                isDetectingGallery = false,
                                galleryBitmap = output.first,
                                galleryResult = output.second,
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                isDetectingGallery = false,
                                errorMessage = it.errorMessage ?: "Failed to detect objects in image.",
                            )
                        }
                    }
                }
        } else if (mime.startsWith("video")) {
            _uiState.update {
                it.copy(
                    isDetectingGallery = true,
                    galleryBitmap = null,
                    galleryVideoUri = uri,
                    galleryResult = null,
                    errorMessage = null,
                )
            }
            galleryJob =
                viewModelScope.launch {
                    val bundle =
                        withContext(engineDispatcher) {
                            val helper = createHelper(snapshot, RunningMode.VIDEO, listener)
                            try {
                                helper.detectVideoFile(uri, VIDEO_INTERVAL_MS)
                            } finally {
                                helper.clearObjectDetector()
                            }
                        }
                    if (bundle != null && bundle.results.isNotEmpty()) {
                        _uiState.update { it.copy(isDetectingGallery = false) }
                        startVideoOverlayPlayback(bundle)
                    } else {
                        _uiState.update {
                            it.copy(
                                isDetectingGallery = false,
                                errorMessage = it.errorMessage ?: "Failed to detect objects in video.",
                            )
                        }
                    }
                }
        } else {
            _uiState.update { it.copy(errorMessage = "Unsupported media type.") }
        }
    }

    private fun createHelper(
        snapshot: ObjectDetectorUiState,
        runningMode: RunningMode,
        helperListener: ObjectDetectorHelper.DetectorListener?,
    ): ObjectDetectorHelper =
        ObjectDetectorHelper(
            threshold = snapshot.threshold,
            maxResults = snapshot.maxResults,
            currentDelegate = snapshot.delegate.index,
            currentModel = snapshot.model.index,
            runningMode = runningMode,
            context = context,
            objectDetectorListener = helperListener,
        )

    private fun startVideoOverlayPlayback(bundle: ObjectDetectorHelper.ResultBundle) {
        videoOverlayJob?.cancel()
        videoOverlayJob =
            viewModelScope.launch {
                for (i in bundle.results.indices) {
                    _uiState.update { it.copy(galleryResult = toDetectionFrame(bundle, i)) }
                    delay(VIDEO_INTERVAL_MS)
                }
            }
    }

    @Suppress("DEPRECATION")
    private fun decodeUriBitmap(uri: Uri): Bitmap? =
        runCatching {
            val raw =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val source = ImageDecoder.createSource(context.contentResolver, uri)
                    ImageDecoder.decodeBitmap(source)
                } else {
                    MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
                }
            if (raw.config == Bitmap.Config.ARGB_8888) raw
            else raw.copy(Bitmap.Config.ARGB_8888, false)
        }.getOrNull()

    override fun onCleared() {
        super.onCleared()
        disappearanceCheckJob?.cancel()
        videoOverlayJob?.cancel()
        localLogger.close()
        val existing = liveHelper
        liveHelper = null
        cameraAnalyzerExecutor.execute {
            existing?.clearObjectDetector()
            cameraAnalyzerExecutor.shutdown()
        }
    }

    companion object {
        private const val VIDEO_INTERVAL_MS = 300L
        const val DOOR_LINE_X = 0.5f
        private const val DISAPPEARANCE_TIMEOUT_MS = 2_500L
        // Frames a door-side newcomer must appear in before ENTER fires. 1 = immediately.
        // Raise to 2-3 if single-frame ghost detections turn the light on.
        private const val MIN_HITS_TO_ENTER = 1
        // A pending leave timer is only shown once a person has been missing this long.
        private const val TIMER_VISIBLE_AFTER_MS = 500L
        private const val DISAPPEARANCE_CHECK_INTERVAL_MS = 500L
        private const val DUMMY_LIGHT_TAG = "DummyLight"
        private const val MAX_DUMMY_LOGS = 20

        internal fun toDetectionFrame(
            bundle: ObjectDetectorHelper.ResultBundle,
            frameIndex: Int,
        ): DetectionFrame {
            val result: ObjectDetectorResult? = bundle.results.getOrNull(frameIndex)
            val width = bundle.inputImageWidth.coerceAtLeast(1)
            val height = bundle.inputImageHeight.coerceAtLeast(1)
            val overlays =
                result?.detections().orEmpty()
                    .filter { detection ->
                        detection.categories().firstOrNull()?.categoryName()
                            .equals("person", ignoreCase = true)
                    }
                    .map { detection ->
                        val box = detection.boundingBox()
                        val category = detection.categories().firstOrNull()
                        val score = category?.score() ?: 0f
                        val label =
                            category?.categoryName()?.takeIf { it.isNotBlank() } ?: "Object"
                        ObjectDetectionOverlay(
                            left = box.left,
                            top = box.top,
                            right = box.right,
                            bottom = box.bottom,
                            label = label,
                            score = score,
                        )
                    }
            return DetectionFrame(
                detections = overlays,
                inferenceTimeMs = bundle.inferenceTime,
                imageWidth = width,
                imageHeight = height,
            )
        }

        fun factory(appContext: Context): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return ObjectDetectorViewModel(appContext.applicationContext) as T
                }
            }
    }
}
