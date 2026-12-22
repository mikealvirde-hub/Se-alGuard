package com.mike.senalguard

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.min

@Composable
fun DualMiniTrendChart(
    mobileDbmHistory: List<Int>,
    wifiDbmHistory: List<Int>,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(110.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(SgColors.ConsoleBg)
    ) {
        val w = size.width
        val h = size.height
        val padX = 18f
        val padY = 18f
        val plotW = (w - padX * 2f).coerceAtLeast(1f)
        val plotH = (h - padY * 2f).coerceAtLeast(1f)

        val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
        for (i in 0..3) {
            val y = padY + (plotH * i / 3f)
            drawLine(
                color = Color(0x18FFFFFF),
                start = Offset(padX, y),
                end = Offset(w - padX, y),
                strokeWidth = 1f,
                pathEffect = dash
            )
        }

        fun yForDbm(dbm: Int, minDbm: Float, maxDbm: Float): Float {
            val clamped = dbm.toFloat().coerceIn(minDbm, maxDbm)
            val norm = (clamped - minDbm) / (maxDbm - minDbm)
            return padY + plotH * (1f - norm)
        }

        fun drawSeries(values: List<Int>, minDbm: Float, maxDbm: Float, lineColor: Color) {
            if (values.isEmpty()) return
            val path = Path()
            val fill = Path()
            val count = values.size
            val stepX = if (count <= 1) 0f else plotW / (count - 1).toFloat()
            values.forEachIndexed { idx, v ->
                val x = if (count <= 1) padX + plotW else padX + idx * stepX
                val y = yForDbm(v, minDbm, maxDbm)
                if (idx == 0) {
                    path.moveTo(x, y)
                    fill.moveTo(x, h - padY)
                    fill.lineTo(x, y)
                } else {
                    path.lineTo(x, y)
                    fill.lineTo(x, y)
                }
            }
            val lastX = if (count <= 1) padX + plotW else padX + (count - 1) * stepX
            val lastY = yForDbm(values.last(), minDbm, maxDbm)
            fill.lineTo(lastX, h - padY)
            fill.close()

            drawPath(
                path = fill,
                brush = Brush.verticalGradient(
                    colors = listOf(lineColor.copy(alpha = 0.24f), Color.Transparent),
                    startY = padY,
                    endY = h - padY
                )
            )
            drawPath(
                path = path,
                color = lineColor,
                style = Stroke(width = 3.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            drawCircle(color = lineColor, radius = 6f, center = Offset(lastX, lastY))
            drawCircle(color = SgColors.Bg, radius = 2.5f, center = Offset(lastX, lastY))
        }

        drawSeries(mobileDbmHistory, -120f, -60f, SgColors.Mint)
        drawSeries(wifiDbmHistory, -95f, -35f, SgColors.Purple)
    }
}

@Composable
fun MobileSignalTimelineChart(
    dbmHistory: List<Int>,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(175.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(SgColors.ConsoleBg)
    ) {
        val w = size.width
        val h = size.height
        val padLeft = 72f
        val padRight = 22f
        val padTop = 18f
        val padBottom = 26f
        val plotW = (w - padLeft - padRight).coerceAtLeast(1f)
        val plotH = (h - padTop - padBottom).coerceAtLeast(1f)

        val minDbm = -120f
        val maxDbm = -60f
        fun yOf(dbm: Float): Float {
            val norm = ((dbm - minDbm) / (maxDbm - minDbm)).coerceIn(0f, 1f)
            return padTop + plotH * (1f - norm)
        }

        // Bandas de referencia LTE/3G (Excelente / Buena / Media / Borde)
        drawRect(
            color = Color(0x1634D399),
            topLeft = Offset(padLeft, yOf(-60f)),
            size = androidx.compose.ui.geometry.Size(plotW, yOf(-80f) - yOf(-60f))
        )
        drawRect(
            color = Color(0x126EE7B7),
            topLeft = Offset(padLeft, yOf(-80f)),
            size = androidx.compose.ui.geometry.Size(plotW, yOf(-90f) - yOf(-80f))
        )
        drawRect(
            color = Color(0x12FBBF24),
            topLeft = Offset(padLeft, yOf(-90f)),
            size = androidx.compose.ui.geometry.Size(plotW, yOf(-100f) - yOf(-90f))
        )
        drawRect(
            color = Color(0x14F87171),
            topLeft = Offset(padLeft, yOf(-100f)),
            size = androidx.compose.ui.geometry.Size(plotW, yOf(-120f) - yOf(-100f))
        )

        val textPaint = Paint().apply {
            color = android.graphics.Color.parseColor("#9CA3AF")
            textSize = 24f
            isAntiAlias = true
            typeface = Typeface.MONOSPACE
        }

        listOf(-60, -80, -90, -100, -120).forEach { lvl ->
            val y = yOf(lvl.toFloat())
            drawLine(
                color = Color(0x24FFFFFF),
                start = Offset(padLeft, y),
                end = Offset(w - padRight, y),
                strokeWidth = 1f
            )
            drawContext.canvas.nativeCanvas.drawText("$lvl", 10f, y + 8f, textPaint)
        }

        if (dbmHistory.isNotEmpty()) {
            val path = Path()
            val fill = Path()
            val n = dbmHistory.size
            val step = if (n <= 1) 0f else plotW / (n - 1).toFloat()
            dbmHistory.forEachIndexed { idx, value ->
                val x = if (n <= 1) padLeft + plotW else padLeft + idx * step
                val y = yOf(value.toFloat())
                if (idx == 0) {
                    path.moveTo(x, y)
                    fill.moveTo(x, padTop + plotH)
                    fill.lineTo(x, y)
                } else {
                    path.lineTo(x, y)
                    fill.lineTo(x, y)
                }
            }
            val lastX = if (n <= 1) padLeft + plotW else padLeft + (n - 1) * step
            val lastY = yOf(dbmHistory.last().toFloat())
            fill.lineTo(lastX, padTop + plotH)
            fill.close()

            val lastVal = dbmHistory.last()
            val lineColor = when {
                lastVal >= -85 -> SgColors.Mint
                lastVal >= -100 -> SgColors.Amber
                else -> SgColors.Red
            }

            drawPath(
                path = fill,
                brush = Brush.verticalGradient(
                    colors = listOf(lineColor.copy(alpha = 0.28f), Color.Transparent),
                    startY = padTop,
                    endY = padTop + plotH
                )
            )
            drawPath(
                path = path,
                color = lineColor,
                style = Stroke(width = 4f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            drawCircle(color = lineColor, radius = 7f, center = Offset(lastX, lastY))
            drawCircle(color = SgColors.Bg, radius = 3f, center = Offset(lastX, lastY))
        }
    }
}

@Composable
fun WifiChannelOverlapChart(
    aps: List<WifiApInfo>,
    is5Ghz: Boolean,
    connectedChannel: Int?,
    recommendedChannel: Int?,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(190.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(SgColors.ConsoleBg)
    ) {
        val w = size.width
        val h = size.height
        val padLeft = 66f
        val padRight = 24f
        val padTop = 20f
        val padBottom = 34f
        val plotW = (w - padLeft - padRight).coerceAtLeast(1f)
        val plotH = (h - padTop - padBottom).coerceAtLeast(1f)

        val axisChannels = if (is5Ghz) {
            listOf(36, 40, 44, 48, 52, 60, 64, 100, 116, 132, 149, 153, 157, 161, 165)
        } else {
            (1..13).toList()
        }

        val labelPaint = Paint().apply {
            color = android.graphics.Color.parseColor("#9CA3AF")
            textSize = 22f
            isAntiAlias = true
            textAlign = Paint.Align.CENTER
            typeface = Typeface.MONOSPACE
        }
        val yPaint = Paint().apply {
            color = android.graphics.Color.parseColor("#6B7280")
            textSize = 21f
            isAntiAlias = true
            typeface = Typeface.MONOSPACE
        }

        fun yForRssi(rssi: Int): Float {
            val clamped = rssi.toFloat().coerceIn(-100f, -30f)
            val norm = (clamped - (-100f)) / 70f
            return padTop + plotH * (1f - norm)
        }

        listOf(-40, -60, -80, -100).forEach { lvl ->
            val y = yForRssi(lvl)
            drawLine(
                color = Color(0x1CFFFFFF),
                start = Offset(padLeft, y),
                end = Offset(w - padRight, y),
                strokeWidth = 1f
            )
            drawContext.canvas.nativeCanvas.drawText("$lvl", 10f, y + 7f, yPaint)
        }

        fun xForChannel(ch: Int): Float {
            val idx = axisChannels.indexOf(ch)
            if (idx >= 0) {
                return padLeft + (plotW * idx.toFloat() / max(1, axisChannels.size - 1))
            }
            val minCh = axisChannels.first().toFloat()
            val maxCh = axisChannels.last().toFloat()
            val norm = ((ch.toFloat() - minCh) / max(1f, maxCh - minCh)).coerceIn(0f, 1f)
            return padLeft + plotW * norm
        }

        axisChannels.forEachIndexed { idx, ch ->
            val x = padLeft + (plotW * idx.toFloat() / max(1, axisChannels.size - 1))
            val isRec = (recommendedChannel == ch)
            labelPaint.color = if (isRec) {
                android.graphics.Color.parseColor("#34D399")
            } else {
                android.graphics.Color.parseColor("#9CA3AF")
            }
            if (!is5Ghz || idx % 2 == 0 || isRec || ch == connectedChannel) {
                drawContext.canvas.nativeCanvas.drawText("$ch", x, h - 10f, labelPaint)
            }
            if (isRec) {
                drawLine(
                    color = Color(0x4034D399),
                    start = Offset(x, padTop),
                    end = Offset(x, padTop + plotH),
                    strokeWidth = 2f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                )
            }
        }

        val bandAps = aps.filter { it.is5Ghz == is5Ghz }.take(12)
        val palette = listOf(
            Color(0xFFA78BFA),
            Color(0xFF60A5FA),
            Color(0xFFFBBF24),
            Color(0xFFF87171),
            Color(0xFF2DD4BF)
        )

        bandAps.forEachIndexed { index, ap ->
            val cx = xForChannel(ap.channel)
            val peakY = yForRssi(ap.rssiDbm)
            val baseY = padTop + plotH
            val halfWidth = if (is5Ghz) {
                when {
                    ap.widthMhz >= 80 -> plotW * 0.14f
                    ap.widthMhz >= 40 -> plotW * 0.085f
                    else -> plotW * 0.055f
                }
            } else {
                val perCh = plotW / max(1f, (axisChannels.size - 1).toFloat())
                perCh * if (ap.widthMhz >= 40) 4.0f else 2.15f
            }

            val leftX = max(padLeft, cx - halfWidth)
            val rightX = min(w - padRight, cx + halfWidth)

            val strokeColor = if (ap.isConnected || ap.channel == connectedChannel) {
                SgColors.Mint
            } else {
                palette[index % palette.size]
            }

            val curve = Path().apply {
                moveTo(leftX, baseY)
                quadraticTo(cx, peakY - (baseY - peakY) * 0.45f, rightX, baseY)
            }
            val fill = Path().apply {
                moveTo(leftX, baseY)
                quadraticTo(cx, peakY - (baseY - peakY) * 0.45f, rightX, baseY)
                close()
            }

            drawPath(path = fill, color = strokeColor.copy(alpha = if (ap.isConnected) 0.28f else 0.12f))
            drawPath(
                path = curve,
                color = strokeColor,
                style = Stroke(width = if (ap.isConnected) 4f else 2.5f, cap = StrokeCap.Round)
            )
        }
    }
}
