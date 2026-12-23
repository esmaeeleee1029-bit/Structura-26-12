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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FrameDiagramsCard(
    elements: List<FrameElement2D>,
    report: FrameAnalysisReport,
    selectedElementId: String? = null,
    onSelectElement: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (elements.isEmpty()) return

    val defaultId = remember(elements) {
        elements.firstOrNull { it.id == "B1-AB" || it.id == "BEAM_AB" }?.id ?: elements.first().id
    }
    var localSelectedId by remember(elements) { mutableStateOf(defaultId) }
    val activeSelectedId = selectedElementId ?: localSelectedId

    val selectedElement = elements.firstOrNull { it.id == activeSelectedId } ?: elements.first()
    val elementResult = report.elementResults[selectedElement.id]
    val stations = elementResult?.stations.orEmpty()

    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = "مخططات القوى الداخلية (SFD / BMD)",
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
                        onClick = {
                            localSelectedId = el.id
                            onSelectElement?.invoke(el.id)
                        },
                        label = { Text(el.label) }
                    )
                }
            }
                        Spacer(modifier = Modifier.height(10.dp))

            if (stations.isEmpty()) {
                Text(
                    text = "لا توجد محطات نتائج متاحة للعنصر ${selectedElement.label}.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val iStation = stations.first()
                val midStation = stations[stations.size / 2]
                val jStation = stations.last()

                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(
                        text = "V (kN) — i: ${fmt2(iStation.shearKN)} | mid: ${fmt2(midStation.shearKN)} | j: ${fmt2(jStation.shearKN)}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "M (kN·m) — i: ${fmt2(iStation.momentKNm)} | mid: ${fmt2(midStation.momentKNm)} | j: ${fmt2(jStation.momentKNm)}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                ForceDiagramCanvas(
                    title = "SFD — ${selectedElement.label}",
                    values = stations.map { it.shearKN },
                    unit = "kN",
                    accentColor = MaterialTheme.colorScheme.secondary
                )
                Spacer(modifier = Modifier.height(8.dp))
                ForceDiagramCanvas(
                    title = "BMD — ${selectedElement.label}",
                    values = stations.map { it.momentKNm },
                    unit = "kN·m",
                    accentColor = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun ForceDiagramCanvas(
    title: String,
    values: List<Double>,
    unit: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    if (values.isEmpty()) return

    val minVal = values.minOrNull() ?: 0.0
    val maxVal = values.maxOrNull() ?: 0.0
    val absMax = max(abs(minVal), abs(maxVal)).coerceAtLeast(1e-6)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = accentColor
                )
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(
                        text = "min=${fmt2(minVal)} | max=${fmt2(maxVal)} $unit",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp)
            ) {
                val w = size.width
                val h = size.height
                val zeroY = h / 2f

                drawLine(
                    color = Color.Gray.copy(alpha = 0.55f),
                    start = Offset(0f, zeroY),
                    end = Offset(w, zeroY),
                    strokeWidth = 2f
                )

                if (values.size == 1) {
                    val y = (zeroY - (values.first() / absMax) * (h * 0.42f)).toFloat()
                    drawLine(
                        color = accentColor,
                        start = Offset(0f, zeroY),
                        end = Offset(0f, y),
                        strokeWidth = 4f
                    )
                    return@Canvas
                }

                val stepX = w / (values.size - 1).coerceAtLeast(1)
                val curvePath = Path()
                val fillPath = Path().apply {
                    moveTo(0f, zeroY)
                }

                values.forEachIndexed { idx, v ->
                    val x = idx * stepX
                    val y = (zeroY - (v / absMax) * (h * 0.42f)).toFloat()
                    if (idx == 0) curvePath.moveTo(x, y) else curvePath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }

                fillPath.lineTo((values.size - 1) * stepX, zeroY)
                fillPath.close()

                drawPath(
                    path = fillPath,
                    color = accentColor.copy(alpha = 0.18f)
                )
                drawPath(
                    path = curvePath,
                    color = accentColor,
                    style = Stroke(
                        width = 4f,
                        cap = StrokeCap.Round
                    )
                )
            }
        }
    }
}

private fun fmt2(v: Double): String = String.format(Locale.US, "%.2f", v)
