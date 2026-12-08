package com.example.ui.components

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalLibiamaColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun GelAmbientBackground(modifier: Modifier = Modifier) {
  val ext = LocalLibiamaColors.current
  val primary = MaterialTheme.colorScheme.primary
  val secondary = MaterialTheme.colorScheme.secondary
  val tertiary = MaterialTheme.colorScheme.tertiary

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val alphaScale = if (ext.isDark) 0.16f else 0.11f
      drawCircle(
        brush = Brush.radialGradient(
          colors = listOf(primary.copy(alpha = alphaScale), Color.Transparent),
          center = Offset(size.width * 0.18f, size.height * 0.14f),
          radius = size.width * 0.65f
        ),
        radius = size.width * 0.65f,
        center = Offset(size.width * 0.18f, size.height * 0.14f)
      )
      drawCircle(
        brush = Brush.radialGradient(
          colors = listOf(secondary.copy(alpha = alphaScale * 0.9f), Color.Transparent),
          center = Offset(size.width * 0.86f, size.height * 0.36f),
          radius = size.width * 0.6f
        ),
        radius = size.width * 0.6f,
        center = Offset(size.width * 0.86f, size.height * 0.36f)
      )
      drawCircle(
        brush = Brush.radialGradient(
          colors = listOf(tertiary.copy(alpha = alphaScale * 0.65f), Color.Transparent),
          center = Offset(size.width * 0.42f, size.height * 0.88f),
          radius = size.width * 0.55f
        ),
        radius = size.width * 0.55f,
        center = Offset(size.width * 0.42f, size.height * 0.88f)
      )
    }
  }
}

@Composable
fun GelPanel(
  modifier: Modifier = Modifier,
  onClick: (() -> Unit)? = null,
  accentColor: Color? = null,
  contentPadding: PaddingValues = PaddingValues(16.dp),
  content: @Composable ColumnScope.() -> Unit
) {
  val ext = LocalLibiamaColors.current
  val shape = RoundedCornerShape(24.dp)
  val borderBrush = if (accentColor != null) {
    Brush.verticalGradient(listOf(accentColor.copy(alpha = 0.6f), accentColor.copy(alpha = 0.2f)))
  } else {
    Brush.verticalGradient(listOf(ext.gelBorderTop, ext.gelBorderBottom))
  }

  val clickableMod = if (onClick != null) {
    modifier.clip(shape).clickable(onClick = onClick)
  } else {
    modifier
  }

  Surface(
    modifier = clickableMod,
    shape = shape,
    color = ext.gelSurface,
    shadowElevation = if (ext.isDark) 8.dp else 5.dp,
    tonalElevation = 2.dp,
    border = BorderStroke(1.dp, borderBrush)
  ) {
    Column(
      modifier = Modifier.padding(contentPadding),
      content = content
    )
  }
}

@Composable
fun ExpandableGelCard(
  title: String,
  subtitle: String,
  icon: ImageVector,
  modifier: Modifier = Modifier,
  trailingBadge: (@Composable () -> Unit)? = null,
  initiallyExpanded: Boolean = false,
  expandedContent: @Composable ColumnScope.() -> Unit
) {
  var expanded by remember { mutableStateOf(initiallyExpanded) }
  GelPanel(
    modifier = modifier.animateContentSize(spring(dampingRatio = 0.8f, stiffness = 360f)),
    onClick = { expanded = !expanded }
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Box(
        modifier = Modifier
          .size(40.dp)
          .clip(RoundedCornerShape(14.dp))
          .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
      ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
      }
      Spacer(modifier = Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
      trailingBadge?.invoke()
      Spacer(modifier = Modifier.width(4.dp))
      Icon(
        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
        contentDescription = if (expanded) "Contraer" else "Expandir",
        tint = MaterialTheme.colorScheme.onSurfaceVariant
      )
    }
    AnimatedVisibility(visible = expanded) {
      Column(modifier = Modifier.padding(top = 12.dp)) {
        expandedContent()
      }
    }
  }
}

data class ContextMenuAction(
  val label: String,
  val icon: ImageVector? = null,
  val onClick: () -> Unit
)

@Composable
fun ThreeDotActionMenu(
  actions: List<ContextMenuAction>,
  modifier: Modifier = Modifier,
  contentDescription: String = "Más opciones"
) {
  var expanded by remember { mutableStateOf(false) }
  Box(modifier = modifier) {
    IconButton(
      onClick = { expanded = true },
      modifier = Modifier.minimumInteractiveComponentSize()
    ) {
      Icon(Icons.Rounded.MoreVert, contentDescription = contentDescription)
    }
    DropdownMenu(
      expanded = expanded,
      onDismissRequest = { expanded = false }
    ) {
      actions.forEach { item ->
        DropdownMenuItem(
          text = { Text(item.label) },
          leadingIcon = item.icon?.let { ic -> { Icon(ic, contentDescription = null, modifier = Modifier.size(18.dp)) } },
          onClick = {
            expanded = false
            item.onClick()
          }
        )
      }
    }
  }
}

@Composable
fun GelFloatingButton(
  text: String,
  icon: ImageVector,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  testTag: String? = null
) {
  val ext = LocalLibiamaColors.current
  val brush = Brush.horizontalGradient(listOf(ext.gradientStart, ext.gradientEnd))
  val mod = (if (testTag != null) modifier.testTag(testTag) else modifier)
    .minimumInteractiveComponentSize()
    .height(48.dp)
    .clip(RoundedCornerShape(24.dp))
    .background(if (enabled) brush else Brush.horizontalGradient(listOf(Color.Gray.copy(0.3f), Color.Gray.copy(0.3f))))

  Button(
    onClick = onClick,
    enabled = enabled,
    colors = ButtonDefaults.buttonColors(
      containerColor = Color.Transparent,
      contentColor = if (ext.isDark) Color(0xFF041A28) else Color.White,
      disabledContainerColor = Color.Transparent,
      disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
    ),
    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
    modifier = mod
  ) {
    Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(18.dp))
    Spacer(modifier = Modifier.width(8.dp))
    Text(text = text, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
  }
}

@Composable
fun StatusPill(
  label: String,
  color: Color,
  modifier: Modifier = Modifier
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(50),
    color = color.copy(alpha = 0.14f),
    border = BorderStroke(1.dp, color.copy(alpha = 0.36f))
  ) {
    Text(
      text = label,
      color = color,
      style = MaterialTheme.typography.labelMedium,
      fontWeight = FontWeight.SemiBold,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
    )
  }
}

@Composable
fun OfflineModeChip(modifier: Modifier = Modifier) {
  val ext = LocalLibiamaColors.current
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(50),
    color = ext.onlineAccent.copy(alpha = 0.14f),
    border = BorderStroke(1.dp, ext.onlineAccent.copy(alpha = 0.42f))
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
      Icon(Icons.Rounded.WifiOff, contentDescription = "Operación local", tint = ext.onlineAccent, modifier = Modifier.size(14.dp))
      Spacer(modifier = Modifier.width(5.dp))
      Text("Local sin Internet", color = ext.onlineAccent, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
    }
  }
}

/**
 * Modern Frosted Gel Living Core replacing the old radar visual.
 * Smooth breathing aura that reflects active reception / audio level elegantly.
 */
@Composable
fun GelLivingCore(
  isActive: Boolean,
  audioLevel: Float,
  centerIcon: ImageVector,
  headline: String,
  sublabel: String,
  modifier: Modifier = Modifier,
  size: Dp = 136.dp
) {
  val ext = LocalLibiamaColors.current
  val primary = MaterialTheme.colorScheme.primary
  val secondary = MaterialTheme.colorScheme.secondary
  val infinite = rememberInfiniteTransition(label = "gel_core")

  val breathe by infinite.animateFloat(
    initialValue = 0.88f,
    targetValue = 1.04f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = if (isActive) 1400 else 2800),
      repeatMode = RepeatMode.Reverse
    ),
    label = "breathe"
  )

  val smoothLevel by animateFloatAsState(
    targetValue = audioLevel.coerceIn(0f, 1f),
    animationSpec = spring(dampingRatio = 0.7f, stiffness = 360f),
    label = "audio_lvl"
  )

  Column(
    modifier = modifier,
    horizontalAlignment = Alignment.CenterHorizontally
  ) {
    Box(
      modifier = Modifier.size(size),
      contentAlignment = Alignment.Center
    ) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        val baseR = (this.size.minDimension / 2f) * 0.92f
        val dynamicR = baseR * (0.76f + smoothLevel * 0.22f) * breathe

        drawCircle(
          brush = Brush.radialGradient(
            colors = listOf(
              primary.copy(alpha = if (isActive) 0.34f else 0.16f),
              secondary.copy(alpha = if (isActive) 0.18f else 0.08f),
              Color.Transparent
            ),
            center = center,
            radius = dynamicR
          ),
          radius = dynamicR,
          center = center
        )
      }

      Box(
        modifier = Modifier
          .size(size * 0.58f)
          .clip(RoundedCornerShape(28.dp))
          .background(
            Brush.linearGradient(
              listOf(
                ext.gradientStart.copy(alpha = if (isActive) 0.95f else 0.75f),
                ext.gradientEnd.copy(alpha = if (isActive) 0.95f else 0.75f)
              )
            )
          )
          .border(1.5.dp, Color.White.copy(alpha = 0.45f), RoundedCornerShape(28.dp)),
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = centerIcon,
          contentDescription = null,
          tint = if (ext.isDark) Color(0xFF041A28) else Color.White,
          modifier = Modifier.size(34.dp)
        )
      }
    }

    Spacer(modifier = Modifier.height(6.dp))
    Text(headline, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    Text(sublabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
  }
}

@Composable
fun LiveWaveformStrip(
  bars: List<Float>,
  isActive: Boolean,
  modifier: Modifier = Modifier
) {
  val primary = MaterialTheme.colorScheme.primary
  val secondary = MaterialTheme.colorScheme.secondary
  val muted = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.22f)

  Canvas(
    modifier = modifier
      .fillMaxWidth()
      .height(38.dp)
  ) {
    val count = bars.size.coerceAtLeast(1)
    val gap = 4.dp.toPx()
    val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(3f)
    val maxH = size.height

    bars.forEachIndexed { idx, value ->
      val normalized = if (isActive) value.coerceIn(0.08f, 1f) else 0.10f
      val h = maxH * normalized
      val x = idx * (barWidth + gap)
      val y = (maxH - h) / 2f
      drawRoundRect(
        brush = if (isActive) Brush.verticalGradient(listOf(primary, secondary)) else Brush.verticalGradient(listOf(muted, muted)),
        topLeft = Offset(x, y),
        size = Size(barWidth, h),
        cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
      )
    }
  }
}

@Composable
fun GelSkeletonCard(modifier: Modifier = Modifier) {
  val infinite = rememberInfiniteTransition(label = "skeleton")
  val alpha by infinite.animateFloat(
    initialValue = 0.28f,
    targetValue = 0.62f,
    animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
    label = "skel_alpha"
  )
  GelPanel(modifier = modifier.fillMaxWidth()) {
    Box(
      modifier = Modifier
        .fillMaxWidth(0.55f)
        .height(16.dp)
        .clip(RoundedCornerShape(8.dp))
        .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha))
    )
    Spacer(modifier = Modifier.height(10.dp))
    Box(
      modifier = Modifier
        .fillMaxWidth(0.9f)
        .height(12.dp)
        .clip(RoundedCornerShape(6.dp))
        .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha * 0.7f))
    )
  }
}

@Composable
fun ConfirmationToastPill(
  message: String?,
  modifier: Modifier = Modifier
) {
  val ext = LocalLibiamaColors.current
  AnimatedVisibility(visible = !message.isNullOrBlank(), modifier = modifier) {
    Surface(
      shape = RoundedCornerShape(50),
      color = ext.gelSurfaceElevated,
      shadowElevation = 10.dp,
      border = BorderStroke(1.dp, ext.onlineAccent.copy(alpha = 0.55f))
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
      ) {
        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = ext.onlineAccent, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = message.orEmpty(),
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis
        )
      }
    }
  }
}

@Composable
fun ResidentAvatar(
  name: String,
  photoPath: String?,
  size: Dp = 46.dp,
  modifier: Modifier = Modifier
) {
  val ext = LocalLibiamaColors.current
  val bitmapState by produceState<ImageBitmap?>(initialValue = null, key1 = photoPath) {
    value = if (!photoPath.isNullOrBlank()) {
      withContext(Dispatchers.IO) {
        runCatching {
          val f = File(photoPath)
          if (f.exists()) BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap() else null
        }.getOrNull()
      }
    } else null
  }

  val initials = remember(name) {
    name.trim().split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }.ifBlank { "L" }
  }

  val bmp = bitmapState
  if (bmp != null) {
    Image(
      bitmap = bmp,
      contentDescription = "Foto de $name",
      contentScale = ContentScale.Crop,
      modifier = modifier
        .size(size)
        .clip(CircleShape)
        .border(1.5.dp, ext.gelBorderTop, CircleShape)
    )
  } else {
    Box(
      modifier = modifier
        .size(size)
        .clip(CircleShape)
        .background(Brush.linearGradient(listOf(ext.gradientStart.copy(alpha = 0.85f), ext.gradientEnd.copy(alpha = 0.85f))))
        .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape),
      contentAlignment = Alignment.Center
    ) {
      Text(
        text = initials,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = if (ext.isDark) Color(0xFF041A28) else Color.White
      )
    }
  }
}
