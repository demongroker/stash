package com.demongroker.stash.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.demongroker.stash.data.StashState
import com.demongroker.stash.data.StashTitle
import com.demongroker.stash.data.SubtitleWriter
import com.demongroker.stash.sub.Cue
import com.demongroker.stash.sub.SubtitleLogic
import com.demongroker.stash.sub.SubtitleProbe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

/**
 * M2 Fix subs sheet: candidate .srt variants for the film, first-three-cue
 * preview, ±10 s nudge (0.05 s slider step, snapped to 0.5 s), and "Apply as copy"
 * writing <name>.synced.srt next to the video without touching the original.
 * Nudge + selection are rememberSaveable so they survive rotation mid-sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FixSubsSheet(
  title: StashTitle,
  onDismiss: () -> Unit,
  onApplied: (createdUri: String, fileName: String) -> Unit,
  onFailed: () -> Unit = {},
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val candidates = remember(title.id, StashState.subFiles) { StashState.candidatesFor(title) }
  var selectedIndex by rememberSaveable { mutableIntStateOf(0) }
  // Hundredths of a second: range ±1000 = ±10 s, slider step ≈ 0.05 s, snapped to 0.5 s.
  var nudgeTenths by rememberSaveable { mutableIntStateOf(0) }
  var rawText by remember(candidates) { mutableStateOf<String?>(null) }
  var cues by remember(candidates) { mutableStateOf<List<Cue>>(emptyList()) }
  var busy by remember { mutableStateOf(false) }

  val candidate = candidates.getOrNull(selectedIndex.coerceIn(0, (candidates.size - 1).coerceAtLeast(0)))
  val snapSeconds = (nudgeTenths / 100.0 * 2).roundToInt() / 2.0 // snap to 0.5 s
  val offsetMs = (snapSeconds * 1000).toLong()

  LaunchedEffect(candidate?.second) {
    rawText = null
    cues = emptyList()
    if (candidate != null) {
      val text = withContext(Dispatchers.IO) {
        SubtitleProbe.readText(context, android.net.Uri.parse(candidate.second))
      }
      rawText = text
    }
  }
  LaunchedEffect(rawText, offsetMs) {
    val raw = rawText ?: return@LaunchedEffect
    val ext = SubtitleLogic.extensionOf(candidate?.first ?: "srt")
    val shifted = SubtitleLogic.shiftSubtitleText(ext, raw, offsetMs)
    cues = withContext(Dispatchers.Default) { SubtitleLogic.parseCues(ext, shifted, 3) }
  }

  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp)
        .padding(bottom = 28.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text("Fix subs — ${title.name}", style = MaterialTheme.typography.titleLarge)
      if (candidates.isEmpty()) {
        Text(
          "No matching external subtitle file found for this film.",
          style = MaterialTheme.typography.bodyLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(onClick = onDismiss) { Text("Close") }
        return@Column
      }
      if (kotlin.math.abs(title.driftSeconds) > 10) {
        Text(
          "Drift is ${kotlin.math.abs(title.driftSeconds)} s — beyond the ±10 s nudge. Apply as copy alone won't clear the verdict.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.error,
        )
      }
      Text(
        "Candidates (${candidates.size})",
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      candidates.forEachIndexed { index, (name, _) ->
        Row(verticalAlignment = Alignment.CenterVertically) {
          RadioButton(selected = index == selectedIndex, onClick = { selectedIndex = index })
          Text(name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        }
      }
      Text(
        "Nudge: ${if (snapSeconds >= 0) "+" else ""}${String.format(Locale.US, "%.1f", snapSeconds)} s",
        style = MaterialTheme.typography.titleMedium,
      )
      Slider(
        value = nudgeTenths.toFloat(),
        onValueChange = { nudgeTenths = it.roundToInt() },
        valueRange = -1000f..1000f,
        steps = 399,
      )
      Text(
        "Preview (first 3 cues, shifted)",
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (cues.isEmpty()) {
        Text(
          if (rawText == null) "Reading candidate…" else "No readable cues in this candidate.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      } else {
        cues.forEach { cue ->
          Text("${fmt(cue.startMs)} → ${fmt(cue.endMs)}", style = MaterialTheme.typography.labelMedium)
          Text(cue.text, style = MaterialTheme.typography.bodyMedium)
        }
      }
      Button(
        enabled = !busy && rawText != null && candidate != null,
        onClick = {
          val c = candidate ?: return@Button
          val raw = rawText ?: return@Button
          busy = true
          val ext = SubtitleLogic.extensionOf(c.first)
          // Output copies are always readable SRT-style; ASS/SSA shifted as text is
          // kept as-is with .srt name only when source is already srt/vtt.
          val shifted = SubtitleLogic.shiftSubtitleText(ext, raw, offsetMs)
          val outName = SubtitleLogic.syncedName(StashState.videoFileName(title))
          scope.launch {
            val uri = SubtitleWriter.writeCopy(context, title, outName, shifted)
            busy = false
            if (uri != null) {
              onApplied(uri.toString(), outName)
            } else {
              onFailed()
            }
          }
        },
        modifier = Modifier.fillMaxWidth(),
      ) { Text(if (busy) "Writing…" else "Apply as copy") }
      Text(
        "Writes ${
          SubtitleLogic.syncedName(StashState.videoFileName(title))
        } next to the video. The original subtitle file is untouched.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      TextButton(onClick = onDismiss) { Text("Cancel") }
    }
  }
}

private fun fmt(ms: Long): String {
  val h = ms / 3_600_000
  val m = (ms / 60_000) % 60
  val s = (ms / 1_000) % 60
  val frac = ms % 1_000
  return String.format(Locale.US, "%02d:%02d:%02d,%03d", h, m, s, frac)
}
