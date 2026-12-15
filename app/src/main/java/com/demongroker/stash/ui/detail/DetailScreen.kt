package com.demongroker.stash.ui.detail

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.demongroker.stash.data.FakeData
import com.demongroker.stash.data.StashTitle
import com.demongroker.stash.data.SubtitleState
import com.demongroker.stash.ui.components.PosterArt
import com.demongroker.stash.ui.components.SubtitleBadge
import com.demongroker.stash.util.Format
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScreen(titleId: String, onBack: () -> Unit) {
  val title = FakeData.findTitle(titleId)
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()
  val explain: (String) -> Unit = { action ->
    scope.launch { snackbarHostState.showSnackbar("$action arrives in a later stage") }
  }

  if (title == null) {
    Scaffold(
      topBar = {
        TopAppBar(
          title = { Text("Not found") },
          navigationIcon = {
            IconButton(onClick = onBack) {
              Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
          },
        )
      },
    ) { padding ->
      Text(
        text = "That title is no longer in the library. Go back and rescan.",
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier
          .fillMaxSize()
          .padding(padding)
          .padding(24.dp),
      )
    }
    return
  }

  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text(title.name, maxLines = 1) },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
          }
        },
      )
    },
    snackbarHost = { SnackbarHost(snackbarHostState) },
    bottomBar = { ActionRow(onPlay = { explain("Play in Vela") }, onFix = { explain("Fix subs") }, onCompress = { explain("Compress") }, onShare = { explain("Share") }) },
  ) { padding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding)
        .verticalScroll(rememberScrollState())
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      PosterArt(
        title = title,
        modifier = Modifier
          .fillMaxWidth()
          .aspectRatio(2f / 3f),
        cornerRadius = 16.dp,
        letterSize = 96.sp,
      )
      Text(text = title.name, style = MaterialTheme.typography.displaySmall)
      ChipRow(title)
      Text(
        text = "SUBTITLES",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (title.tracks.isEmpty()) {
        Text(
          text = "No subtitle tracks found for this file",
          style = MaterialTheme.typography.bodyLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      } else {
        title.tracks.forEach { track ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = track.language.uppercase(),
              style = MaterialTheme.typography.labelMedium,
              modifier = Modifier.weight(1f),
            )
            Text(
              text = track.verdict,
              style = MaterialTheme.typography.bodyLarge,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.weight(2f),
            )
            SubtitleBadge(state = track.state, driftSeconds = title.driftSeconds)
          }
        }
      }
      if (title.subtitleState != SubtitleState.OK && title.tracks.isEmpty()) {
        Text(
          text = "Fix subs will compare a candidate .srt against the video duration and apply it as a copy.",
          style = MaterialTheme.typography.bodyLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun ChipRow(title: StashTitle) {
  val chips = listOf(
    "${title.height}p",
    title.vcodec,
    Format.bitrate(title.bitrateKbps),
    Format.duration(title.durationMs),
    Format.bytes(title.sizeBytes),
  )
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    chips.forEach { chip ->
      Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceVariant,
      ) {
        Text(
          text = chip,
          style = MaterialTheme.typography.labelMedium,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
      }
    }
  }
}

@Composable
private fun ActionRow(
  onPlay: () -> Unit,
  onFix: () -> Unit,
  onCompress: () -> Unit,
  onShare: () -> Unit,
) {
  Surface(color = MaterialTheme.colorScheme.surface) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState())
        .padding(horizontal = 16.dp, vertical = 10.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Button(onClick = onPlay, modifier = Modifier.heightIn(min = 56.dp)) { Text("Play in Vela") }
      OutlinedButton(onClick = onFix, modifier = Modifier.heightIn(min = 56.dp)) { Text("Fix subs") }
      OutlinedButton(onClick = onCompress, modifier = Modifier.heightIn(min = 56.dp)) { Text("Compress") }
      OutlinedButton(onClick = onShare, modifier = Modifier.heightIn(min = 56.dp)) { Text("Share") }
    }
  }
}
