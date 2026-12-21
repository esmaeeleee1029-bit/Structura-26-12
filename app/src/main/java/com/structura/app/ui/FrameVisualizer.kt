package com.structura.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.structura.app.export.FrameCsvExporter
import com.structura.app.model.FrameDesignReport
import com.structura.app.model.FrameElement
import com.structura.app.model.FrameElementType
import com.structura.app.model.FrameNode
import java.util.Locale
import kotlin.math.max

@Composable
fun FrameResultsDashboard(
    frameReport: FrameDesignReport,
    nodes: List<FrameNode>,
    elements: List<FrameElement>,
    onExportCsv: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    val columns = frameReport.elements.filter { it.type == FrameElementType.COLUMN }
    val beams = frameReport.elements.filter { it.type == FrameElementType.BEAM }

    val maxColAxial = columns.maxOfOrNull { it.axialKn } ?: 0.0
    val maxColMoment = columns.maxOfOrNull { it.maxMomentKnM } ?: 0.0
    val maxBeamShear = beams.maxOfOrNull { it.maxShearKn } ?: 0.0
    val maxBeamMoment = beams.maxOfOrNull { it.maxMomentKnM } ?: 0.0

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = frameReport.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "الأعمدة (${columns.size}): أقصى محورية ${fmt(maxColAxial)} kN | أقصى عزم ${fmt(maxColMoment)} kN.m"
                )
                Text(
                    text = "الكمرات (${beams.size}): أقصى قص ${fmt(maxBeamShear)} kN | أقصى عزم ${fmt(maxBeamMoment)} kN.m"
                )
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = {
                        if (onExportCsv != null) {
                            onExportCsv()
                        } else {
                            FrameCsvExporter.exportAndShare(
                                context = context,
                                report = frameReport,
                                nodes = nodes,
                                elements = elements
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("تصدير نتائج الإطار CSV")
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "المخطط الإنشائي للإطار والعقد",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                FrameSchematicCanvas(
                    nodes = nodes,
                    elements = elements
                )
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "العقد (${nodes.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    nodes.forEach { node ->
                        val isFixed = node.restraints.ux && node.restraints.uy && node.restraints.rz
                        val isPinned = node.restraints.ux && node.restraints.uy && !node.restraints.rz
                        val tag = when {
                            isFixed -> " [مثبت]"
                            isPinned -> " [مفصلي]"
                            else -> ""
                        }
                        AssistChip(
                            onClick = {},
                            label = {
                                Text("${node.id} (${fmt(node.xM)}, ${fmt(node.yM)})$tag")
                            }
                        )
                    }
                }
            }
        }

        if (frameReport.reactions.isNotEmpty()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "ردود الأفعال عند المساند (${frameReport.reactions.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    frameReport.reactions.forEach { r ->
                        Text(
                            text = "${r.nodeId}: Rx = ${fmt(r.rxKn)} kN | Ry = ${fmt(r.ryKn)} kN | Mz = ${fmt(r.mzKnM)} kN.m"
                        )
                        HorizontalDivider()
                    }
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "تفاصيل العناصر",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                frameReport.elements.forEach { el ->
                    val kind = if (el.type == FrameElementType.COLUMN) "عمود" else "كمرة"
                    Text(text = "${el.elementId} ($kind)", fontWeight = FontWeight.Bold)
                    Text(
                        text = "محورية: ${fmt(el.axialKn)} kN | قص: ${fmt(el.maxShearKn)} kN | عزم أقصى: ${fmt(el.maxMomentKnM)} kN.m"
                    )
                    Text(
                        text = "عزوم الأطراف: M1 = ${fmt(el.startMomentKnM)} | M2 = ${fmt(el.endMomentKnM)} kN.m",
                        style = MaterialTheme.typography.bodySmall
                    )
                    HorizontalDivider()
                }
            }
        }
    }
}

@Composable
private fun FrameSchematicCanvas(
    nodes: List<FrameNode>,
    elements: List<FrameElement>
) {
    if (nodes.isEmpty()) return

    val nodeMap = nodes.associateBy { it.id }
    val maxX = max(nodes.maxOf { it.xM }, 1.0)
    val maxY = max(nodes.maxOf { it.yM }, 1.0)

    val columnColor = Color(0xFF1565C0)
    val beamColor = Color(0xFF2E7D32)
    val supportColor = Color(0xFFC62828)
    val nodeColor = Color(0xFFEF6C00)

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(240.dp)
    ) {
        val padLeft = 36f
        val padRight = 36f
        val padTop = 28f
        val padBottom = 42f

        val drawW = max(size.width - padLeft - padRight, 1f)
        val drawH = max(size.height - padTop - padBottom, 1f)
        val scale = minOf(drawW / maxX.toFloat(), drawH / maxY.toFloat())

        fun toOffset(node: FrameNode): Offset {
            val x = padLeft + (node.xM.toFloat() * scale)
            val y = size.height - padBottom - (node.yM.toFloat() * scale)
            return Offset(x, y)
        }

        elements.forEach { el ->
            val n1 = nodeMap[el.startNodeId] ?: return@forEach
            val n2 = nodeMap[el.endNodeId] ?: return@forEach
            val p1 = toOffset(n1)
            val p2 = toOffset(n2)

            val strokeW = if (el.type == FrameElementType.COLUMN) 8f else 10f
            val color = if (el.type == FrameElementType.COLUMN) columnColor else beamColor

            drawLine(
                color = color,
                start = p1,
                end = p2,
                strokeWidth = strokeW
            )
        }

        nodes.forEach { node ->
            val p = toOffset(node)
            val isFixed = node.restraints.ux && node.restraints.uy && node.restraints.rz
            val isPinned = node.restraints.ux && node.restraints.uy && !node.restraints.rz

            when {
                isFixed -> {
                    val baseHalf = 14f
                    drawLine(
                        color = supportColor,
                        start = Offset(p.x - baseHalf, p.y),
                        end = Offset(p.x + baseHalf, p.y),
                        strokeWidth = 4f
                    )
                    val hatchPath = Path().apply {
                        moveTo(p.x - baseHalf, p.y + 12f)
                        lineTo(p.x + baseHalf, p.y + 12f)
                    }
                    drawPath(hatchPath, color = supportColor, style = Stroke(width = 5f))
                }

                isPinned -> {
                    val halfW = 12f
                    val h = 14f
                    val pinPath = Path().apply {
                        moveTo(p.x, p.y)
                        lineTo(p.x - halfW, p.y + h)
                        lineTo(p.x + halfW, p.y + h)
                        close()
                    }
                    drawPath(pinPath, color = supportColor, style = Stroke(width = 3f))
                    drawLine(
                        color = supportColor,
                        start = Offset(p.x - halfW - 3f, p.y + h + 4f),
                        end = Offset(p.x + halfW + 3f, p.y + h + 4f),
                        strokeWidth = 3f
                    )
                }
            }

            drawCircle(
                color = nodeColor,
                radius = 7f,
                center = p
            )
        }
    }
}

private fun fmt(value: Double): String = String.format(Locale.US, "%.2f", value)
