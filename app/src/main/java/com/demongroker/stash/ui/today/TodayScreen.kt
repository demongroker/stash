package com.demongroker.stash.ui.today

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.demongroker.stash.data.FakeData
import com.demongroker.stash.ui.theme.Palette
import com.demongroker.stash.util.Format
import com.demongroker.stash.util.HeatState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(onOpenFilter: (String) -> Unit) {
  Scaffold(
    topBar = {
      TopAppBar(title = { Text("Stash", style = MaterialTheme.typography.displaySmall) })
    },
  ) { padding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding)
        .verticalScroll(rememberScrollState())
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      StorageRing()
      HeatAndBatteryPill()
      ActionCard(
        title = "Needs subtitles (${FakeData.needsSubtitlesCount})",
        detail = "Films with no subtitle track at all",
        onClick = { onOpenFilter("nosubs") },
      )
      ActionCard(
        title = "Heavy files (${FakeData.heavyFilesCount})",
        detail = "One outlier at 5.5 Mbps, 4.5 GB",
        onClick = { onOpenFilter("heavy") },
      )
      ActionCard(
        title = "New since yesterday (${FakeData.newSinceYesterdayCount})",
        detail = "Clips that landed in Download",
        onClick = { onOpenFilter("new") },
      )
    }
  }
}

@Composable
private fun StorageRing() {
  val used = Format.usedFraction(FakeData.STORAGE_TOTAL_BYTES, FakeData.STORAGE_FREE_BYTES)
  val percent = "${(used * 100).toInt()}% used"
  Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
    Canvas(
      modifier = Modifier
        .size(200.dp)
        .semantics { contentDescription = "Storage ring, $percent" },
    ) {
      val strokeWidth = 18.dp.toPx()
      val inset = strokeWidth / 2f
      val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
      drawArc(
        color = Palette.Hairline,
        startAngle = -90f,
        sweepAngle = 360f,
        useCenter = false,
        topLeft = Offset(inset, inset),
        size = arcSize,
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
      )
      drawArc(
        color = Palette.Mint,
        startAngle = -90f,
        sweepAngle = 360f * used,
        useCenter = false,
        topLeft = Offset(inset, inset),
        size = arcSize,
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
      )
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      Text(
        text = percent,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.SemiBold,
      )
      Text(
        text = "${Format.bytes(FakeData.STORAGE_FREE_BYTES)} free",
        style = MaterialTheme.typography.bodyLarge,
        color = Palette.TextSecondary,
      )
      Text(
        text = "of ${Format.bytes(FakeData.STORAGE_TOTAL_BYTES)}",
        style = MaterialTheme.typography.bodyLarge,
        color = Palette.TextTertiary,
      )
    }
  }
}

@Composable
private fun HeatAndBatteryPill() {
  // Neutral below 70 °C, amber 70-74, red >=75 (spec). Only amber/red carry the warning icon.
  val heatState = Format.heatState(FakeData.HEAT_CELSIUS)
  val heatColor: Color = when (heatState) {
    HeatState.RED -> Palette.ErrorRed
    HeatState.AMBER -> Palette.Warn
    HeatState.OK -> Palette.TextSecondary
  }
  Surface(
    shape = RoundedCornerShape(50),
    color = heatColor.copy(alpha = 0.16f),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      if (heatState != HeatState.OK) {
        Icon(Icons.Default.Warning, null, tint = heatColor, modifier = Modifier.size(16.dp))
      }
      Text(
        text = "${FakeData.HEAT_CELSIUS} °C · Battery ${FakeData.BATTERY_PERCENT}%",
        style = MaterialTheme.typography.labelMedium,
        color = heatColor,
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ActionCard(title: String, detail: String, onClick: () -> Unit) {
  Card(
    onClick = onClick,
    modifier = Modifier.fillMaxWidth(),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    shape = RoundedCornerShape(12.dp),
  ) {
    Row(
      modifier = Modifier.padding(16.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text = title, style = MaterialTheme.typography.titleLarge)
        Text(
          text = detail,
          style = MaterialTheme.typography.bodyLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Icon(Icons.Default.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
  }
}
