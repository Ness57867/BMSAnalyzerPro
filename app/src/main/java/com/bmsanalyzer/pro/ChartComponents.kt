package com.bmsanalyzer.pro

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.DecimalFormat
import java.time.Duration
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/** Serie de datos alineada con la lista de marcas de tiempo. Los valores nulos se dibujan como huecos. */
data class ChartSeries(val name: String, val unit: String, val color: Color, val values: List<Double?>)

private val timestampParser = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
private val axisTimeFormat = DateTimeFormatter.ofPattern("HH:mm")
private val axisDateFormat = DateTimeFormatter.ofPattern("dd/MM")

private fun parseTimestamp(text: String): LocalDateTime? =
    try { LocalDateTime.parse(text.trim(), timestampParser) } catch (e: Exception) { null }

fun formatValue(v: Double?): String = v?.let { DecimalFormat("0.###").format(it) } ?: "—"

private fun tickPattern(range: Double) = when {
    range < 0.1 -> "0.000"
    range < 1.0 -> "0.00"
    range < 10.0 -> "0.0"
    else -> "0"
}

private fun axisStamp(text: String): Pair<String, String> {
    val t = parseTimestamp(text) ?: return text to ""
    return t.format(axisTimeFormat) to t.format(axisDateFormat)
}

private fun elapsedText(from: LocalDateTime, to: LocalDateTime): String {
    val s = Duration.between(from, to).seconds.coerceAtLeast(0L)
    return "%02d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60)
}

/**
 * Gráfica de líneas con ejes etiquetados con unidades. Al tocar o arrastrar horizontalmente
 * sobre la gráfica, se marca el punto más cercano en el tiempo y se muestra su resumen debajo.
 */
@Composable
fun InteractiveChart(
    timestamps: List<String>,
    series: List<ChartSeries>,
    yTitle: String,
    modifier: Modifier = Modifier,
    details: (Int) -> List<String> = { emptyList() }
) {
    val n = timestamps.size
    val allValues = series.flatMap { s -> s.values.filterNotNull() }
    val rawLo = allValues.minOrNull() ?: 0.0
    val rawHi = allValues.maxOrNull() ?: 1.0
    val pad = if (rawHi - rawLo < 1e-9) 0.5 else (rawHi - rawLo) * 0.08
    val lo = rawLo - pad
    val range = (rawHi + pad) - lo
    val tickFormat = DecimalFormat(tickPattern(range))

    val startTime = remember(timestamps) { timestamps.firstNotNullOfOrNull { parseTimestamp(it) } }
    var selected by remember(timestamps, series) { mutableStateOf<Int?>(null) }
    var widthPx by remember { mutableFloatStateOf(0f) }

    val density = LocalDensity.current
    val padLeft = with(density) { 58.dp.toPx() }
    val padTop = with(density) { 22.dp.toPx() }
    val padRight = with(density) { 14.dp.toPx() }
    val padBottom = with(density) { 60.dp.toPx() }
    val textMeasurer = rememberTextMeasurer()
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val labelStyle = TextStyle(color = labelColor, fontSize = 10.sp)
    val titleStyle = TextStyle(color = labelColor, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    val gridColor = labelColor.copy(alpha = 0.2f)
    val cursorColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)

    fun indexAt(x: Float): Int? {
        if (n == 0 || widthPx <= 0f) return null
        if (n == 1) return 0
        val plotW = (widthPx - padLeft - padRight).coerceAtLeast(1f)
        val fraction = ((x - padLeft) / plotW).coerceIn(0f, 1f)
        return (fraction * (n - 1)).roundToInt()
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            series.forEach { s ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).background(s.color, CircleShape))
                    Spacer(Modifier.width(4.dp))
                    Text("${s.name} (${s.unit})", fontSize = 12.sp)
                }
            }
        }

        Card(Modifier.fillMaxWidth().height(280.dp)) {
            Canvas(
                Modifier.fillMaxSize()
                    .onSizeChanged { widthPx = it.width.toFloat() }
                    .pointerInput(timestamps, series) {
                        detectTapGestures { offset -> indexAt(offset.x)?.let { selected = it } }
                    }
                    .pointerInput(timestamps, series) {
                        detectHorizontalDragGestures(
                            onDragStart = { offset -> indexAt(offset.x)?.let { selected = it } },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                indexAt(change.position.x)?.let { selected = it }
                            }
                        )
                    }
            ) {
                val plotLeft = padLeft
                val plotTop = padTop
                val plotWidth = size.width - padLeft - padRight
                val plotHeight = size.height - padTop - padBottom

                fun xOf(i: Int): Float = plotLeft + plotWidth * i / (n - 1).coerceAtLeast(1).toFloat()
                fun yOf(v: Double): Float = plotTop + plotHeight - ((v - lo) / range).toFloat() * plotHeight

                // Título del eje vertical con unidad
                drawText(textMeasurer.measure(yTitle, titleStyle), topLeft = Offset(0f, 0f))

                // Rejilla y etiquetas del eje vertical
                for (i in 0..4) {
                    val fraction = i / 4f
                    val y = plotTop + plotHeight - fraction * plotHeight
                    drawLine(gridColor, Offset(plotLeft, y), Offset(plotLeft + plotWidth, y), strokeWidth = 1f)
                    val label = textMeasurer.measure(tickFormat.format(lo + fraction * range), labelStyle)
                    drawText(label, topLeft = Offset(plotLeft - label.size.width - 6.dp.toPx(), y - label.size.height / 2f))
                }

                // Etiquetas del eje horizontal: hora y fecha de cada marca
                if (n > 0) {
                    val tickCount = 4
                    for (k in 0 until tickCount) {
                        val idx = (k * (n - 1)) / (tickCount - 1)
                        val (timeText, dateText) = axisStamp(timestamps[idx])
                        val t = textMeasurer.measure(timeText, labelStyle)
                        val d = textMeasurer.measure(dateText, labelStyle)
                        val left = (xOf(idx) - t.size.width / 2f).coerceAtMost(size.width - t.size.width).coerceAtLeast(0f)
                        val top = plotTop + plotHeight + 4.dp.toPx()
                        drawText(t, topLeft = Offset(left, top))
                        drawText(d, topLeft = Offset(left, top + t.size.height))
                    }
                }

                // Título del eje horizontal
                val xTitle = textMeasurer.measure("Fecha y hora (HH:mm dd/MM)", titleStyle)
                drawText(xTitle, topLeft = Offset(plotLeft + plotWidth / 2f - xTitle.size.width / 2f, size.height - xTitle.size.height))

                // Curvas
                if (n >= 2 && plotWidth > 0f) {
                    series.forEach { s ->
                        val path = Path()
                        var pen = false
                        s.values.forEachIndexed { i, v ->
                            if (v == null) {
                                pen = false
                            } else {
                                val x = xOf(i)
                                val y = yOf(v)
                                if (pen) path.lineTo(x, y) else { path.moveTo(x, y); pen = true }
                            }
                        }
                        drawPath(path, s.color, style = Stroke(width = 2.dp.toPx()))
                    }
                }

                // Punto seleccionado
                selected?.let { idx ->
                    if (idx in 0 until n) {
                        val x = xOf(idx)
                        drawLine(cursorColor, Offset(x, plotTop), Offset(x, plotTop + plotHeight), strokeWidth = 1.dp.toPx())
                        series.forEach { s ->
                            s.values.getOrNull(idx)?.let { v -> drawCircle(s.color, radius = 5.dp.toPx(), center = Offset(x, yOf(v))) }
                        }
                    }
                }
            }
        }

        // Resumen del punto tocado
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val idx = selected?.takeIf { it in 0 until n }
                if (idx == null) {
                    Text("Toca o desliza sobre la gráfica para ver el resumen de un punto.", fontSize = 12.sp, color = labelColor)
                } else {
                    val current = parseTimestamp(timestamps[idx])
                    Text("Muestra ${idx + 1} de $n", fontWeight = FontWeight.Bold)
                    Text("Fecha y hora: ${timestamps[idx]}", fontSize = 12.sp)
                    if (startTime != null && current != null) {
                        Text("Tiempo desde el inicio: ${elapsedText(startTime, current)} (hh:mm:ss)", fontSize = 12.sp)
                    }
                    series.forEach { s ->
                        val v = s.values.getOrNull(idx)
                        Text(
                            if (v == null) "${s.name}: sin dato" else "${s.name}: ${formatValue(v)} ${s.unit}",
                            fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = s.color
                        )
                    }
                    details(idx).forEach { Text(it, fontSize = 12.sp) }
                }
            }
        }
    }
}
