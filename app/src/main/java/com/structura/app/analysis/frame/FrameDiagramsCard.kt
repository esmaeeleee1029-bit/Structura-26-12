package com.structura.app.analysis.frame

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FrameDiagramsCard(
    elements: List<FrameElement2D>,
    report: FrameAnalysisReport,
    modifier: Modifier = Modifier
) {
    if (elements.isEmpty()) return

    var selectedElementId by remember(elements) {
        mutableStateOf(
            elements.firstOrNull { it.id == "B1-AB" || it.id == "BEAM_AB" }?.id ?: elements.first().id
        )
    }

    val selectedElement = elements.firstOrNull { it.id == selectedElementId } ?: elements.first()
    val stations = report.elementResults[selectedElement.id]?.stations.orEmpty()

    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = "مخططات القوى الداخلية (BMD / SFD)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                elements.forEach { el ->
                    FilterChip(
                        selected = el.id == selectedElement.id,
                        onClick = { selectedElementId = el.id },
                        label = { Text(el.label) }
                    )
                }
            }

            if (stations.size < 2) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "لا توجد محطات كافية لرسم المخطط لهذا العنصر.",
                    style = MaterialTheme.typography.bodySmall
                )
                return@Column
            }

            val maxV = stations.maxOf { abs(it.shearKN) }
            val maxM = stations.maxOf { abs(it.momentKNm) }

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "SFD — القص (Max |V| = ${fmt2(maxV)} kN)",
                style = MaterialTheme.typography.labelLarge,
                color = Color(0xFF1565C0)
            )
            Spacer(modifier = Modifier.height(4.dp))
            ForceDiagramCanvas(
                stations = stations,
                valueSelector = { it.shearKN },
                unitLabel = "kN",
                strokeColor = Color(0xFF1565C0),
                fillColor = Color(0x331565C0)
            )

            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "BMD — العزوم (Max |M| = ${fmt2(maxM)} kN·m)",
                style = MaterialTheme.typography.labelLarge,
                color = Color(0xFFC62828)
            )
            Spacer(modifier = Modifier.height(4.dp))
            ForceDiagramCanvas(
                stations = stations,
                valueSelector = { it.momentKNm },
                unitLabel = "kN·m",
                strokeColor = Color(0xFFC62828),
                fillColor = Color(0x33C62828)
            )
        }
    }
}
@Composable
private fun ForceDiagramCanvas(
    stations: List<ElementStationForce>,
    valueSelector: (ElementStationForce) -> Double,
    unitLabel: String,
    strokeColor: Color,
    fillColor: Color
) {
    val startVal = valueSelector(stations.first())
    val midVal = valueSelector(stations[stations.size / 2])
    val endVal = valueSelector(stations.last())

    val maxAbs = max(1e-6, stations.maxOf { abs(valueSelector(it)) })
    val totalLen = max(1e-6, stations.last().distanceMeters - stations.first().distanceMeters)

    val labelPaint = remember {
        Paint().apply {
            isAntiAlias = true
            textSize = 28f
            color = android.graphics.Color.DKGRAY
        }
    }

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(152.dp)
    ) {
        val padH = 12.dp.toPx()
        val topLabelSpace = 18.dp.toPx()
        val bottomLabelSpace = 18.dp.toPx()
        val plotTop = topLabelSpace
        val plotBottom = size.height - bottomLabelSpace
        val plotHeight = max(1f, plotBottom - plotTop)
        val usableW = max(1f, size.width - padH * 2f)
        val midY = plotTop + plotHeight / 2f
        val scaleY = (plotHeight * 0.44f) / maxAbs.toFloat()

        // خطوط مرجعية متقطعة للحدود العليا والسفلى
        val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
        drawLine(
            color = Color.Gray.copy(alpha = 0.25f),
            start = Offset(padH, plotTop),
            end = Offset(size.width - padH, plotTop),
            strokeWidth = 1.5f,
            pathEffect = dash
        )
        drawLine(
            color = Color.Gray.copy(alpha = 0.25f),
            start = Offset(padH, plotBottom),
            end = Offset(size.width - padH, plotBottom),
            strokeWidth = 1.5f,
            pathEffect = dash
        )

        // خط الأساس (محور الصفر)
        drawLine(
            color = Color.Gray.copy(alpha = 0.75f),
            start = Offset(padH, midY),
            end = Offset(size.width - padH, midY),
            strokeWidth = 2f
        )

        // رسم التظليل مقسوماً حسب إشارة كل محطة لمنع تداخل الأشكال
        stations.zipWithNext().forEach { (a, b) ->
            val va = valueSelector(a)
            val vb = valueSelector(b)
            val xa = padH + (((a.distanceMeters - stations.first().distanceMeters) / totalLen).toFloat() * usableW)
            val xb = padH + (((b.distanceMeters - stations.first().distanceMeters) / totalLen).toFloat() * usableW)
            val ya = (midY - (va * scaleY)).toFloat()
            val yb = (midY - (vb * scaleY)).toFloat()

            if (va * vb < 0.0) {
                val t = abs(va) / (abs(va) + abs(vb))
                val xZero = xa + (xb - xa) * t.toFloat()
                drawPath(
                    path = Path().apply {
                        moveTo(xa, midY)
                        lineTo(xa, ya)
                        lineTo(xZero, midY)
                        close()
                    },
                    color = fillColor
                )
                drawPath(
                    path = Path().apply {
                        moveTo(xZero, midY)
                        lineTo(xb, yb)
                        lineTo(xb, midY)
                        close()
                    },
                    color = fillColor
                )
            } else {
                drawPath(
                    path = Path().apply {
                        moveTo(xa, midY)
                        lineTo(xa, ya)
                        lineTo(xb, yb)
                        lineTo(xb, midY)
                        close()
                    },
                    color = fillColor
                )
            }
        }

        // منحنى القوة
        val linePath = Path().apply {
            stations.forEachIndexed { idx, st ->
                val x = padH + (((st.distanceMeters - stations.first().distanceMeters) / totalLen).toFloat() * usableW)
                val y = (midY - (valueSelector(st) * scaleY)).toFloat()
                if (idx == 0) moveTo(x, y) else lineTo(x, y)
            }
        }
        drawPath(
            path = linePath,
            color = strokeColor,
            style = Stroke(width = 3f, cap = StrokeCap.Round)
        )

        // نقاط المحطات الرئيسية
        val pts = listOf(
            padH to startVal,
            (padH + usableW / 2f) to midVal,
            (padH + usableW) to endVal
        )
        pts.forEach { (x, v) ->
            val y = (midY - (v * scaleY)).toFloat()
            drawCircle(color = strokeColor, radius = 4.5f, center = Offset(x, y))
        }

        // تسميات القيم (بداية / منتصف / نهاية)
        drawContext.canvas.nativeCanvas.apply {
            labelPaint.textAlign = Paint.Align.LEFT
            drawText("i: ${fmt2(startVal)} $unitLabel", padH, plotTop - 6f, labelPaint)

            labelPaint.textAlign = Paint.Align.CENTER
            drawText("mid: ${fmt2(midVal)} $unitLabel", padH + usableW / 2f, size.height - 4f, labelPaint)

            labelPaint.textAlign = Paint.Align.RIGHT
            drawText("j: ${fmt2(endVal)} $unitLabel", padH + usableW, plotTop - 6f, labelPaint)
        }
    }
}

private fun fmt2(v: Double): String = String.format(Locale.US, "%.2f", v)
