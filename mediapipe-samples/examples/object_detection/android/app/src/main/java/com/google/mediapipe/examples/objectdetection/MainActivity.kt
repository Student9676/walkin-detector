/*
 * Copyright 2022 The TensorFlow Authors. All Rights Reserved.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *             http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.google.mediapipe.examples.objectdetection

import android.Manifest
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.OrientationEventListener
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.mediapipe.examples.common.ui.MediaPipeTheme
import android.view.WindowManager

/** Main activity for the MediaPipe Object Detector Android sample app. */
class MainActivity : ComponentActivity() {
    private var orientationListener: OrientationEventListener? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        enableEdgeToEdge()
        orientationListener =
            object : OrientationEventListener(this) {
                override fun onOrientationChanged(orientation: Int) {
                    if (orientation == ORIENTATION_UNKNOWN) return
                    val target =
                        when (orientation) {
                            in 330..359, in 0..30 -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                            in 60..120 -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
                            in 150..210 -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT
                            in 240..300 -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                            else -> return
                        }
                    if (requestedOrientation != target) {
                        requestedOrientation = target
                    }
                }
            }
        setContent {
            MediaPipeTheme {
                val context = LocalContext.current
                val detectorViewModel: ObjectDetectorViewModel =
                    viewModel(factory = ObjectDetectorViewModel.factory(context.applicationContext))
                val uiState by detectorViewModel.uiState.collectAsStateWithLifecycle()

                val permissionLauncher =
                    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                        detectorViewModel.updateCameraPermission(granted)
                    }

                val mediaPickerLauncher =
                    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                        if (uri != null) {
                            detectorViewModel.detectGalleryUri(uri)
                        }
                    }

                LaunchedEffect(Unit) {
                    val granted =
                        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                            PackageManager.PERMISSION_GRANTED
                    detectorViewModel.updateCameraPermission(granted)
                }

                LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                    val granted =
                        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                            PackageManager.PERMISSION_GRANTED
                    detectorViewModel.updateCameraPermission(granted)
                }

                ObjectDetectorScreen(
                    uiState = uiState,
                    analyzerExecutor = detectorViewModel.cameraAnalyzerExecutor,
                    onSelectTab = detectorViewModel::selectTab,
                    onRequestCameraPermission = {
                        permissionLauncher.launch(Manifest.permission.CAMERA)
                    },
                    onFlipCamera = detectorViewModel::toggleCameraLens,
                    onToggleFlash = detectorViewModel::toggleFlash,
                    onUpdateFlashBrightness = detectorViewModel::updateFlashBrightness,
                    onFlashCapabilitiesChanged = detectorViewModel::updateFlashCapabilities,
                    onCameraFrame = detectorViewModel::analyzeCameraFrame,
                    onCameraUnavailable = detectorViewModel::setCameraUnavailable,
                    onPickMedia = { mediaPickerLauncher.launch(arrayOf("image/*", "video/*")) },
                    onTrySample = detectorViewModel::detectSampleImage,
                    onSelectModel = detectorViewModel::selectModel,
                    onSelectDelegate = detectorViewModel::selectDelegate,
                    onSelectMaxResults = detectorViewModel::selectMaxResults,
                    onUpdateThreshold = detectorViewModel::updateThreshold,
                    onUseCpuDelegate = detectorViewModel::switchToCpuDelegate,
                    onRetryInitialization = detectorViewModel::retryInitialization,
                    onLoadLogs = detectorViewModel::loadHourlyLogGroups,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        orientationListener?.takeIf { it.canDetectOrientation() }?.enable()
    }

    override fun onPause() {
        orientationListener?.disable()
        super.onPause()
    }

    override fun onDestroy() {
        orientationListener?.disable()
        orientationListener = null
        super.onDestroy()
    }
}
