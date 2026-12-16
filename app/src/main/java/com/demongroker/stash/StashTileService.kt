package com.demongroker.stash

import android.content.ComponentName
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.demongroker.stash.data.StashState

/**
 * Quick Settings tile "Stash scan": active while ScanService runs.
 * Tap when idle starts the existing foreground scan; tap while a scan is
 * running opens the app (never starts a second scan).
 */
class StashTileService : TileService() {
  override fun onStartListening() {
    super.onStartListening()
    refresh()
  }

  override fun onClick() {
    super.onClick()
    if (isLocked) {
      unlockAndRun { handleClick() }
    } else {
      handleClick()
    }
  }

  private fun handleClick() {
    if (ScanService.running || StashState.scanning) {
      openApp()
    } else {
      ScanService.start(this)
      refresh()
    }
  }

  private fun openApp() {
    val intent = android.content.Intent(this, MainActivity::class.java).apply {
      action = MainActivity.ACTION_OPEN_TODAY
      flags = android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP
    }
    runCatching { startActivityAndCollapse(intent) }
  }

  private fun refresh() {
    val active = ScanService.running || StashState.scanning
    runCatching {
      val tile = qsTile ?: return
      tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
      tile.label = "Stash scan"
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        tile.subtitle = if (active) "Scanning…" else "Idle"
      }
      tile.icon = Icon.createWithResource(this, R.drawable.ic_tile)
      tile.updateTile()
    }
  }

  companion object {
    fun requestUpdate(context: android.content.Context) {
      runCatching {
        requestListeningState(context, ComponentName(context, StashTileService::class.java))
      }
    }
  }
}
