package com.linn.linnclip.presentation.common

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.linn.linnclip.service.ProcessingServiceController

/**
 * Keeps the processing foreground service in sync with a processing
 * screen: starts it when the job starts, updates the notification when
 * the stage text or real upload progress changes, and stops it when the
 * job completes, fails or is cancelled ([isRunning] goes false).
 *
 * On Android 13+ the notification permission is requested once, when
 * processing first starts. Denying it never blocks the job; the service
 * still runs, its notification is just not shown in the shade.
 */
@Composable
fun ProcessingServiceEffect(
    isRunning: Boolean,
    title: String,
    message: String,
    progressPercent: Int?,
) {
    val context = LocalContext.current
    val runningState = rememberUpdatedState(isRunning)
    val titleState = rememberUpdatedState(title)
    val messageState = rememberUpdatedState(message)
    val progressState = rememberUpdatedState(progressPercent)
    var permissionRequested by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        // Refresh right away so the notification appears without
        // waiting for the next stage change.
        if (granted && runningState.value) {
            ProcessingServiceController.startOrUpdate(
                context = context,
                title = titleState.value,
                message = messageState.value,
                progressPercent = progressState.value,
            )
        }
    }

    LaunchedEffect(isRunning) {
        if (isRunning && !permissionRequested &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            permissionRequested = true
            try {
                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } catch (error: Exception) {
                // Permission prompt is best-effort; processing continues.
            }
        }
    }

    LaunchedEffect(isRunning, title, message, progressPercent) {
        if (isRunning) {
            ProcessingServiceController.startOrUpdate(
                context = context,
                title = title,
                message = message,
                progressPercent = progressPercent,
            )
        } else {
            ProcessingServiceController.stop(context)
        }
    }
}
