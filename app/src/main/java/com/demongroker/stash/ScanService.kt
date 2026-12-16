package com.demongroker.stash

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.demongroker.stash.data.StashState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Runs the library scan as a dataSync foreground service so HyperOS cannot freeze
 * the process when the screen locks mid-scan. Stops itself when the scan ends.
 */
class ScanService : Service() {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

  override fun onCreate() {
    super.onCreate()
    createChannel()
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    val notification = buildNotification()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      startForeground(
        NOTIFICATION_ID,
        notification,
        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
      )
    } else {
      startForeground(NOTIFICATION_ID, notification)
    }
    running = true
    StashTileService.requestUpdate(this)
    scope.launch {
      StashState.refresh(applicationContext)
      running = false
      WidgetSnapshot.publish(applicationContext)
      StashTileService.requestUpdate(applicationContext)
      stopSelf()
    }
    return START_NOT_STICKY
  }

  override fun onDestroy() {
    running = false
    scope.cancel()
    StashTileService.requestUpdate(applicationContext)
    super.onDestroy()
  }

  override fun onBind(intent: Intent?): IBinder? = null

  private fun createChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val channel = NotificationChannel(
        CHANNEL_ID,
        "Library scan",
        NotificationManager.IMPORTANCE_LOW,
      )
      channel.setShowBadge(false)
      getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
    }
  }

  private fun buildNotification(): Notification =
    NotificationCompat.Builder(this, CHANNEL_ID)
      .setContentTitle("Stash is scanning your library")
      .setContentText("Indexing titles and checking subtitles")
      .setSmallIcon(android.R.drawable.stat_notify_sdcard)
      .setOngoing(true)
      .setSilent(true)
      .build()

  companion object {
    @Volatile var running: Boolean = false
    private const val CHANNEL_ID = "library_scan"
    private const val NOTIFICATION_ID = 41

    fun start(context: Context) {
      ContextCompat.startForegroundService(context, Intent(context, ScanService::class.java))
    }
  }
}
