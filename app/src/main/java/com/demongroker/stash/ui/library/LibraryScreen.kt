package com.demongroker.stash.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.demongroker.stash.data.FakeData
import com.demongroker.stash.data.LibraryFilter
import com.demongroker.stash.data.StashTitle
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
  val filtered = LibraryFilter.apply(FakeData.titles, filter, query)

  Column(modifier = Modifier.fillMaxSize()) {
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
      Box(
        modifier = Modifier
          .align(Alignment.CenterEnd)
          .fillMaxHeight()
          .width(24.dp)
          .background(
            Brush.horizontalGradient(
              listOf(Color.Transparent, MaterialTheme.colorScheme.background),
            ),
          ),
      )
    }
    if (filtered.isEmpty()) {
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
            PosterTile(title = title, onClick = { onOpenTitle(title.id) })
          }
        }
      }
    }
  }
}

@Composable
private fun PosterTile(title: StashTitle, onClick: () -> Unit) {
  Box(
    modifier = Modifier
      .aspectRatio(2f / 3f)
      .clip(RoundedCornerShape(16.dp))
      .clickable(onClick = onClick),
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
