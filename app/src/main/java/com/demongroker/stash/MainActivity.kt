package com.demongroker.stash

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.demongroker.stash.data.StashState
import com.demongroker.stash.ui.StashApp
import com.demongroker.stash.ui.theme.StashTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
  private val videoPermission =
    if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_VIDEO
    else Manifest.permission.READ_EXTERNAL_STORAGE

  /** One scan per activity instance; resumes reload the cached result instead. */
  private var scanRequested = false

  private val notificationLauncher =
    registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
      // Shown or not, the foreground ScanService still runs; this only lets the
      // scan-progress notification be visible on Android 13+.
    }

  private val permissionLauncher =
    registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
      // Granted or not: a refused permission just means an empty library + a
      // re-prompt, the app keeps working.
      scanRequested = false
      if (hasVideoPermission()) requestScanIfNeeded()
    }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      StashTheme {
        StashApp()
      }
    }
    lifecycleScope.launch {
      StashState.loadCached(applicationContext)
      if (hasVideoPermission()) {
        requestScanIfNeeded()
      } else {
        permissionLauncher.launch(videoPermission)
      }
      askNotificationPermission()
    }
  }

  /** Android 13+: POST_NOTIFICATIONS so the scan notification is visible. */
  private fun askNotificationPermission() {
    if (Build.VERSION.SDK_INT < 33) return
    val granted = ContextCompat.checkSelfPermission(
      this,
      Manifest.permission.POST_NOTIFICATIONS,
    ) == PackageManager.PERMISSION_GRANTED
    if (!granted) notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
  }

  override fun onResume() {
    super.onResume()
    // The scan lives in ScanService; pick up whatever it wrote every time the
    // screen comes back (including after HyperOS froze the process).
    lifecycleScope.launch {
      StashState.loadCached(applicationContext)
      if (hasVideoPermission()) requestScanIfNeeded()
    }
  }

  private fun hasVideoPermission(): Boolean =
    ContextCompat.checkSelfPermission(this, videoPermission) == PackageManager.PERMISSION_GRANTED

  private fun requestScanIfNeeded() {
    if (scanRequested || StashState.scanning) return
    scanRequested = true
    ScanService.start(applicationContext)
  }
}
