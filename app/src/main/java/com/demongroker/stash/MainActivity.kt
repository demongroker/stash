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

  private val permissionLauncher =
    registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
      // Granted or not: a refused permission just means an empty library + a
      // re-prompt, the app keeps working.
      lifecycleScope.launch { StashState.refresh(applicationContext) }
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
      val granted = ContextCompat.checkSelfPermission(this@MainActivity, videoPermission) ==
        PackageManager.PERMISSION_GRANTED
      if (granted) {
        StashState.refresh(applicationContext)
      } else {
        permissionLauncher.launch(videoPermission)
      }
    }
  }
}
