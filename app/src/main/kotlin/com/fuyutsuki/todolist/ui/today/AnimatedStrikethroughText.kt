package com.fuyutsuki.todolist.ui.today

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Renders text with a continuous left-to-right animated ink strikethrough across all wrapped lines.
 */
@Composable
fun AnimatedStrikethroughText(
  text: String,
  isCompleted: Boolean,
  activeColor: Color,
  completedColor: Color,
  strikeColor: Color,
  style: TextStyle,
  fontWeight: FontWeight,
  modifier: Modifier = Modifier,
) {
  val textColor by animateColorAsState(
    targetValue = if (isCompleted) completedColor else activeColor,
    animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
    label = "todoInkColor",
  )
  val strikeProgress by animateFloatAsState(
    targetValue = if (isCompleted) 1f else 0f,
    animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
    label = "todoStrikeProgress",
  )
  var layoutResult by remember(text) { mutableStateOf<TextLayoutResult?>(null) }

  Text(
    text = text,
    color = textColor,
    style = style.copy(fontWeight = fontWeight),
    onTextLayout = { layoutResult = it },
    modifier = modifier.drawWithContent {
      drawContent()
      val layout = layoutResult
      if (layout != null && strikeProgress > 0.001f) {
        val lineWidths = (0 until layout.lineCount).map { line ->
          (layout.getLineRight(line) - layout.getLineLeft(line)).coerceAtLeast(0f)
        }
        val totalWidth = lineWidths.sum()
        if (totalWidth > 0f) {
          var remaining = totalWidth * strikeProgress
          val strokeWidth = 1.25.dp.toPx()
          for (line in 0 until layout.lineCount) {
            if (remaining <= 0f) break
            val width = lineWidths[line]
            if (width <= 0f) continue
            val drawWidth = minOf(width, remaining)
            val startX = layout.getLineLeft(line)
            val y = (layout.getLineTop(line) + layout.getLineBottom(line)) * 0.52f
            drawLine(
              color = strikeColor,
              start = Offset(startX, y),
              end = Offset(startX + drawWidth, y),
              strokeWidth = strokeWidth,
              cap = StrokeCap.Round,
            )
            remaining -= width
          }
        }
      }
    },
  )
}
