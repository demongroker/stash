package com.demongroker.stash.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.demongroker.stash.data.CompressJobEntity
import com.demongroker.stash.data.CompressManager
import com.demongroker.stash.data.StashTitle
import kotlinx.coroutines.launch
import kotlin.math.roundToLong

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompressSheet(
  title: StashTitle,
  snackbarHostState: SnackbarHostState,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var bitrate by remember { mutableIntStateOf(2000) }
  var lastStartClick by remember { mutableLongStateOf(0L) }
  val sheetSnack = remember { SnackbarHostState() }
  val active = CompressManager.activeJob()
  val jobs = CompressManager.jobs
  val srcGb = title.sizeBytes / (1024.0 * 1024.0 * 1024.0)
  val estBytes = ((title.durationMs / 1000.0) * (bitrate + 128) * 1000 / 8).toLong()

  ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
    Box {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp)
        .padding(bottom = 28.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text("Compress", style = MaterialTheme.typography.headlineSmall)
      Text(
        "${title.name} · ${CompressManager.fmtSize(title.sizeBytes)} · ${title.vcodec.ifBlank { "video" }} ${title.width}×${title.height}",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        "Output: HEVC ${title.width}×${title.height}, target ${"%.1f".format(bitrate / 1000.0)} Mbps, MP4; AAC audio copied directly, other audio codecs transcoded to AAC.",
        style = MaterialTheme.typography.bodySmall,
      )
      Text("Quality preset", style = MaterialTheme.typography.labelLarge)
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(1500, 2000, 2500).forEach { kbps ->
          FilterChip(
            selected = bitrate == kbps,
            onClick = { bitrate = kbps },
            label = { Text("HEVC ~${"%.1f".format(kbps / 1000.0)} Mbps") },
          )
        }
      }
      Text(
        "Estimated output ≈ ${CompressManager.fmtSize(estBytes)} (from ${title.durationMs / 60000} min source duration; ${"%.0f".format((estBytes - title.sizeBytes) * 100.0 / title.sizeBytes.coerceAtLeast(1))}% vs source)",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        "Runs while the screen is on — keep Stash in the foreground. The phone will get warm; it pauses at 70 °C and aborts at 75 °C. Original stays untouched until you remove it after verification.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(Modifier.height(4.dp))
      Button(
        onClick = {
          val now = System.currentTimeMillis()
          if (now - lastStartClick < 800) return@Button
          lastStartClick = now
          val id = CompressManager.enqueue(context, title, bitrate)
          scope.launch {
            if (id == null) sheetSnack.showSnackbar("A compress job is already running")
            else sheetSnack.showSnackbar("Compress queued — ${title.name}")
          }
        },
        enabled = active == null,
        modifier = Modifier.fillMaxWidth(),
      ) { Text(if (active == null) "Start compress" else "A job is already running") }

      if (jobs.isNotEmpty()) {
        HorizontalDivider(Modifier.padding(vertical = 6.dp))
        Text("Queue", style = MaterialTheme.typography.titleMedium)
        jobs.forEach { job ->
          CompressJobRow(job, sheetSnack)
        }
      }
    }
    SnackbarHost(hostState = sheetSnack, modifier = Modifier.align(Alignment.BottomCenter))
    }
  }
}

@Composable
private fun CompressJobRow(job: CompressJobEntity, snackbarHostState: SnackbarHostState) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val activeStatus = job.status in setOf("QUEUED", "RUNNING", "PAUSED", "VERIFYING")
  val etaSec = if (job.status == "RUNNING" && job.fps > 1f && job.framesTotal > 0) {
    ((job.framesTotal - job.framesDone) / job.fps).roundToLong()
  } else null
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      if (activeStatus) {
        CircularProgressIndicator(
          progress = { job.progress.coerceIn(0f, 1f) },
          modifier = Modifier.size(28.dp),
          strokeWidth = 3.dp,
        )
        Spacer(Modifier.width(10.dp))
      }
      Column(modifier = Modifier.weight(1f)) {
        Text(job.titleName, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
        val line = when (job.status) {
          "QUEUED" -> "Queued"
          "RUNNING" -> "${(job.progress * 100).toInt()}% · ${job.framesDone}/${job.framesTotal} frames" +
            (etaSec?.let { " · ETA ${it}s" } ?: "") + " · ${"%.0f".format(job.fps)} fps"
          "PAUSED" -> job.message ?: "Paused"
          "VERIFYING" -> "Verifying output…"
          "DONE" -> job.message ?: "Done"
          "FAILED" -> "Failed: ${job.message ?: "unknown error"}"
          "CANCELLED" -> "Cancelled"
          else -> job.status
        }
        Text(
          line,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        if (job.status == "DONE") {
          Text(
            "Saved ${job.outputName ?: "compressed.mp4"} next to the original",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
    Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
      if (job.status in setOf("QUEUED", "RUNNING", "PAUSED")) {
        TextButton(onClick = { CompressManager.cancel(context, job.id) }) { Text("Cancel") }
      }
      if (job.status == "DONE") {
        TextButton(onClick = {
          scope.launch {
            val hidden = CompressManager.hideOriginal(context, job)
            if (!hidden) {
              snackbarHostState.showSnackbar("Couldn't remove the original")
            } else {
              val result = snackbarHostState.showSnackbar(
                message = "Original removed — ${job.outputName ?: "compressed file"} is now the film",
                actionLabel = "Undo",
                duration = SnackbarDuration.Long,
              )
              if (result == SnackbarResult.ActionPerformed) {
                CompressManager.restoreOriginal(context, job)
              } else {
                CompressManager.purgeOriginal(context, job)
              }
            }
          }
        }) { Text("Remove original") }
        TextButton(onClick = { CompressManager.dismiss(context, job.id) }) { Text("Dismiss") }
      }
      if (job.status in setOf("FAILED", "CANCELLED")) {
        TextButton(onClick = { CompressManager.dismiss(context, job.id) }) { Text("Dismiss") }
      }
    }
    HorizontalDivider(Modifier.padding(top = 4.dp))
  }
}
