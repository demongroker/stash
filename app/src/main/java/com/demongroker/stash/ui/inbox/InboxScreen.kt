package com.demongroker.stash.ui.inbox

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.demongroker.stash.data.InboxStore
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InboxScreen() {
  val clipboard = LocalClipboardManager.current
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()
  val fmt = remember { SimpleDateFormat("d MMM HH:mm", Locale.getDefault()) }
  val context = androidx.compose.ui.platform.LocalContext.current

  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text("Stash Inbox") },
        actions = {
          if (InboxStore.entries.isNotEmpty()) {
            TextButton(onClick = { InboxStore.clear(context) }) { Text("Clear") }
          }
        },
      )
    },
    snackbarHost = { SnackbarHost(snackbarHostState) },
  ) { padding ->
    if (InboxStore.entries.isEmpty()) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .padding(padding)
          .padding(24.dp),
        verticalArrangement = Arrangement.Center,
      ) {
        Text(
          text = "Nothing shared in yet.",
          style = MaterialTheme.typography.titleMedium,
        )
        Text(
          text = "Share a video or a link from another app to Stash — it lands here, ready to copy or open.",
          style = MaterialTheme.typography.bodyLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(top = 8.dp),
        )
      }
    } else {
      LazyColumn(modifier = Modifier.fillMaxSize().padding(padding)) {
        items(InboxStore.entries, key = { it.id }) { entry ->
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clickable {
                clipboard.setText(AnnotatedString(entry.value))
                scope.launch { snackbarHostState.showSnackbar("Copied to clipboard") }
              }
              .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = if (entry.kind == "video") "VIDEO · ${entry.label.ifBlank { "shared file" }}" else "LINK",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                text = entry.value,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 3,
              )
              Text(
                text = fmt.format(Date(entry.addedAt)),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            TextButton(onClick = { InboxStore.remove(context, entry.id) }) { Text("Remove") }
          }
          HorizontalDivider()
        }
      }
    }
  }
}
