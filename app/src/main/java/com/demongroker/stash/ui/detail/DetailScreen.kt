package com.demongroker.stash.ui.detail

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalConfiguration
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.demongroker.stash.data.FakeData
import com.demongroker.stash.data.StashState
import com.demongroker.stash.data.StashTitle
import com.demongroker.stash.data.SubtitleState
import com.demongroker.stash.ui.components.PosterArt
import com.demongroker.stash.ui.components.SubtitleBadge
import com.demongroker.stash.util.Format
import kotlinx.coroutines.launch
import com.demongroker.stash.ScanService
import com.demongroker.stash.data.SubtitleWriter
import androidx.compose.material3.SnackbarDuration
import android.net.Uri

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun DetailScreen(titleId: String, onBack: () -> Unit) {
  val title = StashState.find(titleId) ?: FakeData.findTitle(titleId)
  val context = LocalContext.current
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()
  var showFix by remember { mutableStateOf(false) }
  var showCompress by remember { mutableStateOf(false) }
  val explain: (String) -> Unit = { action ->
    scope.launch { snackbarHostState.showSnackbar("$action arrives in a later stage") }
  }
  val playInVela: suspend (android.content.Context, com.demongroker.stash.data.StashTitle, SnackbarHostState) -> Unit =
    { ctx, t, host ->
      val uri = SubtitleWriter.videoUri(ctx, t)
      if (uri == null) {
        host.showSnackbar("Couldn't locate the video in the granted folder")
      } else {
        val view = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
          setDataAndType(uri, "video/*")
          addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val vela = android.content.Intent(view).apply { `package` = "app.vela.player" }
        val launched = runCatching { ctx.startActivity(vela) }.isSuccess
        if (!launched) {
          runCatching {
            ctx.startActivity(android.content.Intent.createChooser(view, "Play with"))
          }.onFailure { host.showSnackbar("No app available to play this video") }
        }
      }
    }

  val shareVideo: suspend (android.content.Context, com.demongroker.stash.data.StashTitle, SnackbarHostState) -> Unit =
    { ctx, t, host ->
      val uri = SubtitleWriter.videoUri(ctx, t)
      if (uri == null) {
        host.showSnackbar("Couldn't locate the video in the granted folder")
      } else {
        val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
          type = "video/*"
          putExtra(android.content.Intent.EXTRA_STREAM, uri)
          clipData = android.content.ClipData.newRawUri(t.name, uri)
          addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = android.content.Intent.createChooser(send, "Share ${t.name}").apply {
          addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val ok = runCatching { ctx.startActivity(chooser) }.isSuccess
        if (!ok) host.showSnackbar("No app available to share this video")
      }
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
    bottomBar = { ActionRow(titleName = title.name, onPlay = { scope.launch { playInVela(context, title, snackbarHostState) } }, onFix = { showFix = true }, onCompress = { showCompress = true }, onShare = { scope.launch { shareVideo(context, title, snackbarHostState) } }) },
  ) { padding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding)
        .verticalScroll(rememberScrollState())
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Baron's M0 note: the poster used to fill the whole viewport and push
      // the metadata chips and subtitle verdict below the fold. Cap it at 40 %
      // of the screen height (2:3 width follows).
      BoxWithConstraints(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.TopCenter,
      ) {
        val maxPosterHeight = LocalConfiguration.current.screenHeightDp.dp * 0.40f
        val posterHeight = minOf(maxWidth * 1.5f, maxPosterHeight)
        val posterWidth = posterHeight * (2f / 3f)
        PosterArt(
          title = title,
          modifier = Modifier.size(posterWidth, posterHeight),
          cornerRadius = 16.dp,
          letterSize = 64.sp,
          loadWidthPx = 1000,
        )
      }
      Text(text = title.name, style = MaterialTheme.typography.displaySmall)
      if (title.path.isNotBlank()) {
        val clipboard = LocalClipboardManager.current
        Text(
          text = "Path: ${title.path}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
              onClick = {},
              onLongClick = {
                clipboard.setText(AnnotatedString(title.path))
                scope.launch { snackbarHostState.showSnackbar("Path copied") }
              },
            ),
        )
      }
      ChipRow(title)
      Text(
        text = "SUBTITLES",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (title.tracks.isEmpty()) {
        Text(
          text = title.detail.ifEmpty { "No subtitle tracks found for this file" },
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
      if (title.detail.isNotBlank()) {
        Text(
          text = "Verdict: ${title.detail}",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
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
  if (showCompress) {
    CompressSheet(
      title = title,
      snackbarHostState = snackbarHostState,
      onDismiss = { showCompress = false },
    )
  }
  if (showFix) {
    FixSubsSheet(
      title = title,
      onDismiss = { showFix = false },
      onFailed = {
        scope.launch {
          snackbarHostState.showSnackbar("Couldn't write the copy — check the folder grant")
        }
      },
      onApplied = { createdUri, fileName ->
        showFix = false
        scope.launch {
          val result = snackbarHostState.showSnackbar(
            message = "Applied $fileName (original untouched)",
            actionLabel = "Undo",
            duration = SnackbarDuration.Long,
          )
          if (result == androidx.compose.material3.SnackbarResult.ActionPerformed) {
            SubtitleWriter.delete(context.applicationContext, Uri.parse(createdUri))
          }
          runCatching { ScanService.start(context.applicationContext) }
        }
      },
    )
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
  titleName: String,
  onPlay: () -> Unit,
  onFix: () -> Unit,
  onCompress: () -> Unit,
  onShare: () -> Unit,
) {
  // 2x2 layout so all four actions stay on screen (the old single row clipped
  // "Share" off the right edge on the POCO).
  Surface(color = MaterialTheme.colorScheme.surface) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
          onClick = onPlay,
          modifier = Modifier
            .weight(1f)
            .heightIn(min = 56.dp)
            .semantics { contentDescription = "Play $titleName in Vela" },
        ) { Text("Play in Vela") }
        OutlinedButton(
          onClick = onFix,
          modifier = Modifier
            .weight(1f)
            .heightIn(min = 56.dp)
            .semantics { contentDescription = "Fix subtitles for $titleName" },
        ) { Text("Fix subs") }
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
          onClick = onCompress,
          modifier = Modifier
            .weight(1f)
            .heightIn(min = 56.dp)
            .semantics { contentDescription = "Compress $titleName" },
        ) { Text("Compress") }
        OutlinedButton(
          onClick = onShare,
          modifier = Modifier
            .weight(1f)
            .heightIn(min = 56.dp)
            .semantics { contentDescription = "Share $titleName" },
        ) { Text("Share") }
      }
    }
  }
}
