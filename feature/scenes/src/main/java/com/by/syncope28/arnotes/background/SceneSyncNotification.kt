package com.by.syncope28.arnotes.background

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.by.syncope28.arnotes.feature.scenes.R
import com.by.syncope28.arnotes.data.remote.NetworkProblem

private const val CHANNEL_ID = "scene_sync"
private const val NOTIFICATION_ID = 1

internal class SceneSyncNotification(private val context: Context, private val workId: String) {
    private val manager = context.getSystemService(NotificationManager::class.java)
    private var showingProgress = false
    private var lastProgressAt = 0L

    init {
        if (Build.VERSION.SDK_INT >= 26) {
            manager?.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.scene_sync_channel),
                    NotificationManager.IMPORTANCE_LOW
                )
            )
        }
    }

    fun showProgress(loadedScenes: Int) {
        val now = SystemClock.elapsedRealtime()
        if (showingProgress && now - lastProgressAt < 500L) return

        val notification = builder()
            .setContentTitle(context.getString(R.string.scene_sync_loading))
            .setContentText(context.getString(R.string.scene_sync_progress, loadedScenes))
            .setProgress(0, 0, true)
            .setOngoing(true)
            .setTimeoutAfter(60_000L)
            .build()
        if (post(notification)) {
            showingProgress = true
            lastProgressAt = now
        }
    }

    fun showResult(problem: NetworkProblem?) {
        val title = if (problem == null) R.string.scene_sync_success else R.string.scene_sync_failure
        val notification = builder()
            .setContentTitle(context.getString(title))
            .setContentText(problem?.let { context.getString(it.message) })
            .setAutoCancel(true)
            .build()
        if (post(notification)) showingProgress = false
    }

    fun clearProgress() {
        if (showingProgress) manager?.cancel(workId, NOTIFICATION_ID)
    }

    private fun builder() = NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(android.R.drawable.stat_notify_sync)
        .setOnlyAlertOnce(true)

    private fun post(notification: Notification): Boolean {
        val service = manager ?: return false
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false

        service.notify(workId, NOTIFICATION_ID, notification)
        return true
    }
}
