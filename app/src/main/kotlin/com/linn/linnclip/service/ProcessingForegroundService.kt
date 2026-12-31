package com.linn.linnclip.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import com.linn.linnclip.MainActivity
import com.linn.linnclip.R
import com.linn.linnclip.presentation.common.AppStrings

/**
 * Foreground service that keeps the app process alive while an AI job is
 * processing, so polling/upload/download continue when the user switches
 * apps or turns the screen off. It does no work itself: the ViewModels
 * still own the job; this only holds the process in the foreground and
 * shows the stage/progress notification. One job at a time is assumed
 * (the server already enforces a single running job per user), so there
 * is a single service instance and a single notification.
 *
 * Platform APIs only (no NotificationCompat): the project has no explicit
 * androidx.core dependency.
 */
class ProcessingForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val title = intent?.getStringExtra(EXTRA_TITLE)
            ?: AppStrings.t("AI လုပ်ဆောင်မှု", "AI Processing")
        val message = intent?.getStringExtra(EXTRA_MESSAGE)
            ?: AppStrings.t("လုပ်ဆောင်နေပါတယ်…", "Processing…")
        val progress = intent?.getIntExtra(EXTRA_PROGRESS, NO_PROGRESS) ?: NO_PROGRESS
        try {
            val notification = buildProcessingNotification(
                context = this,
                title = title,
                message = message,
                progressPercent = if (progress in 0..100) progress else null,
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            ProcessingServiceController.markRunning(true)
        } catch (error: Exception) {
            // Never let a foreground-service problem crash the job: the
            // processing continues without the notification.
            ProcessingServiceController.markRunning(false)
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        ProcessingServiceController.markRunning(false)
        try {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } catch (error: Exception) {
            // Already stopped; nothing to clean up.
        }
        super.onDestroy()
    }

    /** Android 15 dataSync time limit reached: stop cleanly. */
    override fun onTimeout(startId: Int) {
        ProcessingServiceController.markRunning(false)
        stopSelf()
    }

    companion object {
        const val NOTIFICATION_ID = 4201
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_MESSAGE = "extra_message"
        const val EXTRA_PROGRESS = "extra_progress"
        const val NO_PROGRESS = -1
    }
}

/** Build the ongoing processing notification (single-language text). */
private fun buildProcessingNotification(
    context: Context,
    title: String,
    message: String,
    progressPercent: Int?,
): Notification {
    ensureNotificationChannel(context)
    val openAppIntent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or
            Intent.FLAG_ACTIVITY_CLEAR_TOP or
            Intent.FLAG_ACTIVITY_SINGLE_TOP
    }
    val contentIntent = PendingIntent.getActivity(
        context,
        ProcessingForegroundService.NOTIFICATION_ID,
        openAppIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        Notification.Builder(context, CHANNEL_ID)
    } else {
        @Suppress("DEPRECATION")
        Notification.Builder(context)
    }
    builder
        .setSmallIcon(R.mipmap.ic_launcher)
        .setContentTitle(title)
        .setContentText(message)
        .setStyle(Notification.BigTextStyle().bigText(message))
        .setContentIntent(contentIntent)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setCategory(Notification.CATEGORY_SERVICE)
        .setVisibility(Notification.VISIBILITY_PUBLIC)
    if (progressPercent != null) {
        // Real upload progress only; other stages stay indeterminate,
        // matching the processing screens (no invented percentage).
        builder.setProgress(100, progressPercent.coerceIn(0, 100), false)
    } else {
        builder.setProgress(100, 0, true)
    }
    return builder.build()
}

private const val CHANNEL_ID = "linnclip_processing"

private fun ensureNotificationChannel(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val manager = context.getSystemService(NotificationManager::class.java) ?: return
    if (manager.getNotificationChannel(CHANNEL_ID) != null) return
    val channel = NotificationChannel(
        CHANNEL_ID,
        AppStrings.t("AI လုပ်ဆောင်မှု", "AI Processing"),
        NotificationManager.IMPORTANCE_LOW,
    )
    channel.description = AppStrings.t(
        "AI လုပ်ဆောင်နေစဉ် တိုးတက်မှု ပြသသည်",
        "Shows progress while AI processing is running",
    )
    channel.setShowBadge(false)
    manager.createNotificationChannel(channel)
}

/**
 * Start/update/stop entry points used by the processing screens.
 * Every call is best-effort: a failure (permission denied, background
 * start restriction, OEM quirk) must never crash or block the job.
 */
object ProcessingServiceController {

    @Volatile
    private var running: Boolean = false

    @Volatile
    private var lastTitle: String? = null

    @Volatile
    private var lastMessage: String? = null

    @Volatile
    private var lastProgress: Int? = null

    @Volatile
    private var lastUpdateAtMs: Long = 0L

    internal fun markRunning(value: Boolean) {
        running = value
        if (!value) {
            lastTitle = null
            lastMessage = null
            lastProgress = null
            lastUpdateAtMs = 0L
        }
    }

    /**
     * Start the service, or update its notification when the stage or
     * upload progress changes. [progressPercent] is the real upload
     * percent, or null for an indeterminate stage.
     */
    fun startOrUpdate(
        context: Context,
        title: String,
        message: String,
        progressPercent: Int?,
    ) {
        val now = SystemClock.elapsedRealtime()
        if (running && title == lastTitle && message == lastMessage &&
            progressPercent == lastProgress
        ) {
            return
        }
        // Upload updates arrive per percent; throttle those to about
        // twice a second. Stage changes (no percent) and 100% always go.
        if (running && progressPercent != null && progressPercent < 100 &&
            now - lastUpdateAtMs < 500L
        ) {
            return
        }
        lastTitle = title
        lastMessage = message
        lastProgress = progressPercent
        lastUpdateAtMs = now

        val appContext = context.applicationContext
        val intent = Intent(appContext, ProcessingForegroundService::class.java).apply {
            putExtra(ProcessingForegroundService.EXTRA_TITLE, title)
            putExtra(ProcessingForegroundService.EXTRA_MESSAGE, message)
            putExtra(
                ProcessingForegroundService.EXTRA_PROGRESS,
                progressPercent ?: ProcessingForegroundService.NO_PROGRESS,
            )
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                appContext.startForegroundService(intent)
            } else {
                appContext.startService(intent)
            }
        } catch (error: Exception) {
            // Includes SecurityException and, on Android 12+,
            // ForegroundServiceStartNotAllowedException when a stage
            // update arrives while the app is backgrounded. If the
            // service is already running, refresh its notification
            // directly instead; otherwise just carry on without it.
            if (running) {
                try {
                    val manager =
                        appContext.getSystemService(NotificationManager::class.java)
                    manager?.notify(
                        ProcessingForegroundService.NOTIFICATION_ID,
                        buildProcessingNotification(
                            context = appContext,
                            title = title,
                            message = message,
                            progressPercent = progressPercent,
                        ),
                    )
                } catch (ignored: Exception) {
                    // Notification refresh is best-effort only.
                }
            }
        }
    }

    /** Stop the service and remove its notification. Safe to call twice. */
    fun stop(context: Context) {
        val appContext = context.applicationContext
        markRunning(false)
        try {
            appContext.stopService(
                Intent(appContext, ProcessingForegroundService::class.java),
            )
        } catch (error: Exception) {
            // Already stopped; nothing to clean up.
        }
        try {
            val manager = appContext.getSystemService(NotificationManager::class.java)
            manager?.cancel(ProcessingForegroundService.NOTIFICATION_ID)
        } catch (error: Exception) {
            // Already removed; nothing to clean up.
        }
    }
}
