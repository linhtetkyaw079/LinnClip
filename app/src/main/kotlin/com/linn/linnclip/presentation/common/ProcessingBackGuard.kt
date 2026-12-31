package com.linn.linnclip.presentation.common

import android.os.SystemClock
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.linn.linnclip.service.ProcessingServiceController

/** Second back press must land within this window to cancel. */
private const val BACK_CONFIRM_WINDOW_MS = 2000L

/**
 * Warn-first back handling shared by every processing screen.
 *
 * Returns the leave handler to give BOTH the system BackHandler and the
 * on-screen back arrow, so they behave identically:
 * - Not running (error / cancelled / completed): leaves immediately.
 * - Running, first press: shows a single-language warning Toast only.
 * - Running, second press within [BACK_CONFIRM_WINDOW_MS]: stops the
 *   foreground service, then runs [onLeave] (the screen's existing
 *   cancel-and-leave logic).
 */
@Composable
fun rememberProcessingLeaveHandler(
    isRunning: Boolean,
    onLeave: () -> Unit,
): () -> Unit {
    val context = LocalContext.current
    val runningState = rememberUpdatedState(isRunning)
    val leaveState = rememberUpdatedState(onLeave)
    var lastPressAtMs by remember { mutableLongStateOf(0L) }
    return remember(context) {
        {
            if (!runningState.value) {
                lastPressAtMs = 0L
                ProcessingServiceController.stop(context)
                leaveState.value()
            } else {
                val now = SystemClock.elapsedRealtime()
                if (lastPressAtMs != 0L &&
                    now - lastPressAtMs <= BACK_CONFIRM_WINDOW_MS
                ) {
                    lastPressAtMs = 0L
                    ProcessingServiceController.stop(context)
                    leaveState.value()
                } else {
                    lastPressAtMs = now
                    Toast.makeText(
                        context,
                        AppStrings.t(
                            "နောက်တစ်ကြိမ် နှိပ်ရင် လုပ်ငန်း ပယ်ဖျက်ပါမယ်",
                            "Press back again to cancel",
                        ),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        }
    }
}
