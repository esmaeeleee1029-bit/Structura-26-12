package com.structura.app.analysis.frame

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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlin.math.max

@Composable
fun FrameDiagramsCard(
    elements: List<FrameElement2D>,
    report: FrameAnalysisReport,
    modifier: Modifier = Modifier
) {
    if (elements.isEmpty()) return

    var selectedElementId by remember(elements) {
        mutableStateOf(
            elements.firstOrNull { it.id == "BEAM_AB" }?.id ?: elements.first().id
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

            val maxV = stations.maxOf { kotlin.math.abs(it.shearKN) }
            val maxM = stations.maxOf { kotlin.math.abs(it.momentKNm) }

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
    strokeColor: Color,
    fillColor: Color
) {
    val maxAbs = max(1e-6, stations.maxOf { kotlin.math.abs(valueSelector(it)) })
    val totalLen = max(1e-6, stations.last().distanceMeters - stations.first().distanceMeters)

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(130.dp)
    ) {
        val padH = 12.dp.toPx()
        val usableW = max(1f, size.width - padH * 2f)
        val midY = size.height / 2f
        val scaleY = (size.height * 0.42f) / maxAbs.toFloat()

        // خط الأساس (العنصر)
        drawLine(
            color = Color.Gray.copy(alpha = 0.7f),
            start = Offset(padH, midY),
            end = Offset(size.width - padH, midY),
            strokeWidth = 2f
        )

        val fillPath = Path().apply {
            moveTo(padH, midY)
            stations.forEach { st ->
                val x = padH + (((st.distanceMeters - stations.first().distanceMeters) / totalLen).toFloat() * usableW)
                val y = (midY - (valueSelector(st) * scaleY)).toFloat()
                lineTo(x, y)
            }
            lineTo(padH + usableW, midY)
            close()
        }
        drawPath(path = fillPath, color = fillColor)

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
    }
}

private fun fmt2(v: Double): String = String.format(Locale.US, "%.2f", v)
