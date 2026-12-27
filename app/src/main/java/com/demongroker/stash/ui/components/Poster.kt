package com.demongroker.stash.ui.components

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.demongroker.stash.data.StashTitle
import com.demongroker.stash.data.SubtitleState
import com.demongroker.stash.ui.theme.Palette
import com.demongroker.stash.util.PosterLoader

/** Local poster, then an automatic video frame, then a tinted letter tile. */
@Composable
fun PosterArt(
  title: StashTitle,
  modifier: Modifier = Modifier,
  cornerRadius: Dp = 16.dp,
  letterSize: TextUnit = 44.sp,
  loadWidthPx: Int = 480,
) {
  val context = LocalContext.current
  val base = Color.hsl(title.posterHue.toFloat(), 0.42f, 0.30f)
  val poster by produceState<Bitmap?>(initialValue = null, title.posterUri, title.videoUri, loadWidthPx) {
    val appContext = context.applicationContext
    var bitmap = title.posterUri
      ?.takeIf { it.isNotBlank() }
      ?.let { runCatching { PosterLoader.load(appContext, Uri.parse(it), loadWidthPx) }.getOrNull() }
    if (bitmap == null) {
      bitmap = title.videoUri
        ?.takeIf { it.isNotBlank() }
        ?.let { runCatching { PosterLoader.loadVideoFrame(appContext, Uri.parse(it), loadWidthPx) }.getOrNull() }
    }
    value = bitmap
  }
  Box(
    modifier = modifier
      .clip(RoundedCornerShape(cornerRadius))
      .background(Brush.verticalGradient(listOf(base, base.copy(alpha = 0.65f)))),
    contentAlignment = Alignment.Center,
  ) {
    if (poster != null) {
      Image(
        bitmap = poster!!.asImageBitmap(),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.matchParentSize(),
      )
    } else {
      Text(
        text = title.name.take(1).uppercase(),
        fontSize = letterSize,
        fontWeight = FontWeight.Bold,
        color = Color.White.copy(alpha = 0.35f),
      )
    }
  }
}

/** Subtitle health badge: icon + text, never colour alone. */
@Composable
fun SubtitleBadge(state: SubtitleState, driftSeconds: Int, modifier: Modifier = Modifier) {
  val (label, color) = when (state) {
    SubtitleState.OK -> "✓" to Palette.Mint
    SubtitleState.DRIFT -> "⚠ ${driftSeconds}s" to Palette.Warn
    SubtitleState.MISSING -> "no subs" to Palette.Warn
    SubtitleState.NOT_SCANNED -> "subs: not scanned" to Palette.TextTertiary
    SubtitleState.MISMATCH -> "⚠ mismatch" to Palette.ErrorRed
  }
  Text(
    text = label,
    style = MaterialTheme.typography.labelMedium,
    color = color,
    modifier = modifier
      .background(color.copy(alpha = 0.18f), RoundedCornerShape(50))
      .padding(horizontal = 8.dp, vertical = 3.dp),
  )
}
