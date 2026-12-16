package com.demongroker.stash.ui.library

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.unit.dp
import com.demongroker.stash.data.FakeData
import com.demongroker.stash.data.StashState
import com.demongroker.stash.data.LibraryFilter
import com.demongroker.stash.data.StashTitle
import com.demongroker.stash.data.SubtitleState
import com.demongroker.stash.ui.components.PosterArt
import com.demongroker.stash.ui.components.SubtitleBadge
import com.demongroker.stash.util.Format

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
  initialFilter: String,
  onOpenTitle: (String) -> Unit,
) {
  var query by rememberSaveable { mutableStateOf("") }
  var filter by rememberSaveable { mutableStateOf(initialFilter) }
  var selected by remember { mutableStateOf(setOf<String>()) }
  var note by remember { mutableStateOf<String?>(null) }
  val titles = StashState.titles.ifEmpty {
    if (StashState.scanning || StashState.scanned) emptyList() else FakeData.titles
  }
  val filtered = LibraryFilter.apply(titles, filter, query)
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val treeLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
    if (uri != null) scope.launch { StashState.setSafTree(context.applicationContext, uri) }
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      // Library has no TopAppBar, so the root owns the status-bar inset here.
      .windowInsetsPadding(WindowInsets.statusBars),
  ) {
    OutlinedTextField(
      value = query,
      onValueChange = { query = it },
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 8.dp),
      singleLine = true,
      shape = RoundedCornerShape(12.dp),
      leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search") },
      placeholder = { Text("Search titles") },
    )
    // Right-edge fade so the chip row reads as scrollable instead of ending mid-word.
    Box(modifier = Modifier.fillMaxWidth()) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState())
          .padding(start = 16.dp, end = 28.dp, top = 4.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        LibraryFilter.chips.forEach { (key, label) ->
          FilterChip(
            selected = filter == key,
            onClick = { filter = key },
            label = { Text(label) },
          )
        }
      }
      // matchParentSize does not influence the parent's measurement; fillMaxHeight
      // directly here stretched the chips Box over the whole remaining column and
      // clipped the banner, scan row and grid to zero height. The outer Box takes
      // the parent's size; the inner one is then a normal 32 dp strip.
      Box(modifier = Modifier.matchParentSize()) {
        Box(
          modifier = Modifier
            .align(Alignment.CenterEnd)
            .fillMaxHeight()
            .width(32.dp)
            .background(
              Brush.horizontalGradient(
                0f to Color.Transparent,
                0.45f to MaterialTheme.colorScheme.background.copy(alpha = 0.85f),
                1f to MaterialTheme.colorScheme.background,
              ),
            ),
        )
      }
    }
    if (!StashState.safScanned) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "External subs: not scanned",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.weight(1f),
        )
        TextButton(onClick = { treeLauncher.launch(null) }) {
          Text("Add folder")
        }
      }
    } else {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = if (StashState.subtitleFiles == 0) {
            "External subs scanned: 0 files — folder may be wrong"
          } else {
            "External subs scanned: ${StashState.subtitleFiles} files"
          },
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.weight(1f),
        )
        TextButton(onClick = { treeLauncher.launch(null) }) {
          Text("Add folder")
        }
      }
    }
    if (selected.isNotEmpty()) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "${selected.size} selected",
          style = MaterialTheme.typography.titleMedium,
          modifier = Modifier.weight(1f),
        )
        TextButton(onClick = { note = "Share (${selected.size}) arrives in a later stage" }) { Text("Share") }
        TextButton(onClick = { note = "Compress (${selected.size}) arrives in M4" }) { Text("Compress") }
        TextButton(onClick = { selected = emptySet(); note = null }) { Text("Clear") }
      }
    }
    note?.let { line ->
      Text(
        text = line,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
      )
    }
    if (StashState.scanning) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        CircularProgressIndicator(modifier = Modifier.width(20.dp), strokeWidth = 2.dp)
        Text(
          text = if (titles.isEmpty()) "Scanning your library…" else "Scanning your library… ${titles.size} found",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    if (StashState.scanning && titles.isEmpty()) {
      // Banner + scan row stay above; show a centered state instead of a blank area.
      Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = "Scanning your library…",
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    } else if (filtered.isEmpty()) {
      EmptyLibrary(onShowAll = { filter = LibraryFilter.ALL; query = "" })
    } else {
      BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val columns = if (maxWidth >= 840.dp) GridCells.Fixed(4) else GridCells.Fixed(2)
        LazyVerticalGrid(
          columns = columns,
          modifier = Modifier.fillMaxSize(),
          contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          items(filtered, key = { it.id }) { title ->
            PosterTile(
              title = title,
              selected = title.id in selected,
              onClick = {
                if (selected.isEmpty()) onOpenTitle(title.id) else selected = selected - title.id
              },
              onLongClick = {
                selected = if (title.id in selected) selected - title.id else selected + title.id
              },
            )
          }
        }
      }
    }
  }
}

private fun posterVerdict(state: SubtitleState): String = when (state) {
  SubtitleState.MISSING -> "needs subtitles"
  SubtitleState.DRIFT -> "subtitles out of sync"
  SubtitleState.MISMATCH -> "subtitle mismatch"
  SubtitleState.OK -> "subtitles OK"
  SubtitleState.NOT_SCANNED -> "not scanned"
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PosterTile(
  title: StashTitle,
  selected: Boolean,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
) {
  Box(
    modifier = Modifier
      .aspectRatio(2f / 3f)
      .clip(RoundedCornerShape(16.dp))
      .semantics {
        contentDescription = "${title.name}, ${posterVerdict(title.subtitleState)}"
      }
      .combinedClickable(onClick = onClick, onLongClick = onLongClick)
      .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f) else Color.Transparent),
  ) {
    PosterArt(title = title, modifier = Modifier.matchParentSize(), cornerRadius = 16.dp)
    SubtitleBadge(
      state = title.subtitleState,
      driftSeconds = title.driftSeconds,
      modifier = Modifier
        .align(Alignment.TopEnd)
        .padding(8.dp),
    )
    Column(
      modifier = Modifier
        .align(Alignment.BottomStart)
        .fillMaxWidth()
        .background(
          Brush.verticalGradient(
            listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f)),
          ),
        )
        .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
      Text(
        text = title.name,
        style = MaterialTheme.typography.bodyLarge,
        color = Color.White,
        maxLines = 2,
      )
      Text(
        text = buildString {
          title.year?.let { append(it).append(" · ") }
          append(Format.bytes(title.sizeBytes))
        },
        style = MaterialTheme.typography.labelMedium,
        color = Color.White.copy(alpha = 0.78f),
      )
    }
  }
}

@Composable
private fun EmptyLibrary(onShowAll: () -> Unit) {
  Column(
    modifier = Modifier
      .fillMaxSize()
      .padding(32.dp),
    verticalArrangement = Arrangement.Center,
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Text(
      text = "Nothing matches this filter",
      style = MaterialTheme.typography.titleLarge,
    )
    TextButton(onClick = onShowAll) {
      Text("Show all titles")
    }
  }
}
