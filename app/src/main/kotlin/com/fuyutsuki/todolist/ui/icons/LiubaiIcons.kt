package com.fuyutsuki.todolist.ui.icons

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Custom razor-thin minimalist line icons (1.45dp stroke) tailored for Liubai.
 */
@Composable
fun CalendarIcon(
  color: Color,
  modifier: Modifier = Modifier,
  size: Dp = 20.dp,
) {
  Canvas(modifier = modifier.size(size)) {
    val stroke = 1.45.dp.toPx()
    val inset = stroke * 1.4f
    val topY = this.size.height * 0.22f
    val boxHeight = this.size.height - topY - inset
    val boxWidth = this.size.width - inset * 2
    drawRoundRect(
      color = color,
      topLeft = Offset(inset, topY),
      size = Size(boxWidth, boxHeight),
      cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
      style = Stroke(width = stroke),
    )
    val headerY = topY + boxHeight * 0.30f
    drawLine(
      color = color,
      start = Offset(inset, headerY),
      end = Offset(this.size.width - inset, headerY),
      strokeWidth = stroke,
    )
    val pin1X = this.size.width * 0.32f
    val pin2X = this.size.width * 0.68f
    drawLine(
      color = color,
      start = Offset(pin1X, inset * 0.7f),
      end = Offset(pin1X, topY + stroke * 0.5f),
      strokeWidth = stroke,
      cap = StrokeCap.Round,
    )
    drawLine(
      color = color,
      start = Offset(pin2X, inset * 0.7f),
      end = Offset(pin2X, topY + stroke * 0.5f),
      strokeWidth = stroke,
      cap = StrokeCap.Round,
    )
    // Single quiet focal dot inside calendar
    drawCircle(
      color = color,
      radius = 1.3.dp.toPx(),
      center = Offset(this.size.width * 0.5f, headerY + (this.size.height - inset - headerY) * 0.52f),
    )
  }
}

@Composable
fun SearchIcon(
  color: Color,
  modifier: Modifier = Modifier,
  size: Dp = 18.dp,
) {
  Canvas(modifier = modifier.size(size)) {
    val stroke = 1.45.dp.toPx()
    val r = this.size.minDimension * 0.31f
    val center = Offset(this.size.width * 0.43f, this.size.height * 0.43f)
    drawCircle(
      color = color,
      radius = r,
      center = center,
      style = Stroke(width = stroke),
    )
    val handleStart = Offset(center.x + r * 0.72f, center.y + r * 0.72f)
    val handleEnd = Offset(this.size.width * 0.86f, this.size.height * 0.86f)
    drawLine(
      color = color,
      start = handleStart,
      end = handleEnd,
      strokeWidth = stroke,
      cap = StrokeCap.Round,
    )
  }
}

@Composable
fun PlusIcon(
  color: Color,
  modifier: Modifier = Modifier,
  size: Dp = 18.dp,
) {
  Canvas(modifier = modifier.size(size)) {
    val stroke = 1.55.dp.toPx()
    val pad = this.size.minDimension * 0.22f
    val midX = this.size.width / 2f
    val midY = this.size.height / 2f
    drawLine(color, Offset(midX, pad), Offset(midX, this.size.height - pad), stroke, StrokeCap.Round)
    drawLine(color, Offset(pad, midY), Offset(this.size.width - pad, midY), stroke, StrokeCap.Round)
  }
}

@Composable
fun CloseIcon(
  color: Color,
  modifier: Modifier = Modifier,
  size: Dp = 16.dp,
) {
  Canvas(modifier = modifier.size(size)) {
    val stroke = 1.45.dp.toPx()
    val pad = this.size.minDimension * 0.26f
    drawLine(color, Offset(pad, pad), Offset(this.size.width - pad, this.size.height - pad), stroke, StrokeCap.Round)
    drawLine(color, Offset(this.size.width - pad, pad), Offset(pad, this.size.height - pad), stroke, StrokeCap.Round)
  }
}

@Composable
fun ChevronIcon(
  color: Color,
  pointingRight: Boolean,
  modifier: Modifier = Modifier,
  size: Dp = 18.dp,
) {
  Canvas(modifier = modifier.size(size)) {
    val stroke = 1.5.dp.toPx()
    val midY = this.size.height / 2f
    val topY = this.size.height * 0.24f
    val botY = this.size.height * 0.76f
    val xA = if (pointingRight) this.size.width * 0.36f else this.size.width * 0.64f
    val xB = if (pointingRight) this.size.width * 0.64f else this.size.width * 0.36f
    drawLine(color, Offset(xA, topY), Offset(xB, midY), stroke, StrokeCap.Round)
    drawLine(color, Offset(xB, midY), Offset(xA, botY), stroke, StrokeCap.Round)
  }
}

@Composable
fun ArrowUpIcon(
  color: Color,
  modifier: Modifier = Modifier,
  size: Dp = 16.dp,
) {
  Canvas(modifier = modifier.size(size)) {
    val stroke = 1.6.dp.toPx()
    val midX = this.size.width / 2f
    val topY = this.size.height * 0.22f
    val botY = this.size.height * 0.78f
    drawLine(color, Offset(midX, botY), Offset(midX, topY), stroke, StrokeCap.Round)
    drawLine(color, Offset(this.size.width * 0.26f, this.size.height * 0.45f), Offset(midX, topY), stroke, StrokeCap.Round)
    drawLine(color, Offset(this.size.width * 0.74f, this.size.height * 0.45f), Offset(midX, topY), stroke, StrokeCap.Round)
  }
}

@Composable
fun ExportIcon(
  color: Color,
  modifier: Modifier = Modifier,
  size: Dp = 19.dp,
) {
  Canvas(modifier = modifier.size(size)) {
    val stroke = 1.45.dp.toPx()
    val midX = this.size.width / 2f
    val arrowTop = this.size.height * 0.16f
    val arrowBot = this.size.height * 0.62f
    drawLine(color, Offset(midX, arrowBot), Offset(midX, arrowTop), stroke, StrokeCap.Round)
    drawLine(color, Offset(this.size.width * 0.32f, this.size.height * 0.34f), Offset(midX, arrowTop), stroke, StrokeCap.Round)
    drawLine(color, Offset(this.size.width * 0.68f, this.size.height * 0.34f), Offset(midX, arrowTop), stroke, StrokeCap.Round)

    val left = this.size.width * 0.20f
    val right = this.size.width * 0.80f
    val trayTop = this.size.height * 0.56f
    val trayBot = this.size.height * 0.84f
    drawLine(color, Offset(left, trayTop), Offset(left, trayBot), stroke, StrokeCap.Round)
    drawLine(color, Offset(left, trayBot), Offset(right, trayBot), stroke, StrokeCap.Round)
    drawLine(color, Offset(right, trayBot), Offset(right, trayTop), stroke, StrokeCap.Round)
  }
}

@Composable
fun TrashIcon(
  color: Color,
  modifier: Modifier = Modifier,
  size: Dp = 18.dp,
) {
  Canvas(modifier = modifier.size(size)) {
    val stroke = 1.4.dp.toPx()
    val w = this.size.width
    val h = this.size.height
    drawLine(color, Offset(w * 0.20f, h * 0.28f), Offset(w * 0.80f, h * 0.28f), stroke, StrokeCap.Round)
    drawLine(color, Offset(w * 0.38f, h * 0.18f), Offset(w * 0.62f, h * 0.18f), stroke, StrokeCap.Round)
    val path = androidx.compose.ui.graphics.Path().apply {
      moveTo(w * 0.28f, h * 0.28f)
      lineTo(w * 0.32f, h * 0.82f)
      lineTo(w * 0.68f, h * 0.82f)
      lineTo(w * 0.72f, h * 0.28f)
    }
    drawPath(path, color = color, style = Stroke(width = stroke, join = StrokeJoin.Round, cap = StrokeCap.Round))
  }
}

@Composable
fun SyncIcon(
  color: Color,
  modifier: Modifier = Modifier,
  size: Dp = 18.dp,
) {
  Canvas(modifier = modifier.size(size)) {
    val stroke = 1.45.dp.toPx()
    val w = this.size.width
    val h = this.size.height
    val inset = stroke * 1.4f
    val rect = Size(w - inset * 2, h - inset * 2)
    drawArc(
      color = color,
      startAngle = -145f,
      sweepAngle = 125f,
      useCenter = false,
      topLeft = Offset(inset, inset),
      size = rect,
      style = Stroke(width = stroke, cap = StrokeCap.Round),
    )
    drawArc(
      color = color,
      startAngle = 35f,
      sweepAngle = 125f,
      useCenter = false,
      topLeft = Offset(inset, inset),
      size = rect,
      style = Stroke(width = stroke, cap = StrokeCap.Round),
    )
    // Minimalist directional ticks on both arcs
    drawLine(color, Offset(w * 0.72f, h * 0.20f), Offset(w * 0.85f, h * 0.34f), stroke, StrokeCap.Round)
    drawLine(color, Offset(w * 0.85f, h * 0.34f), Offset(w * 0.68f, h * 0.36f), stroke, StrokeCap.Round)
    drawLine(color, Offset(w * 0.28f, h * 0.80f), Offset(w * 0.15f, h * 0.66f), stroke, StrokeCap.Round)
    drawLine(color, Offset(w * 0.15f, h * 0.66f), Offset(w * 0.32f, h * 0.64f), stroke, StrokeCap.Round)
  }
}
