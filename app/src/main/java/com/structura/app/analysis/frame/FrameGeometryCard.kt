package com.structura.app.analysis.frame

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

@Composable
fun FrameGeometryCard(
    nodes: List<FrameNode2D>,
    elements: List<FrameElement2D>,
    selectedElementId: String? = null,
    modifier: Modifier = Modifier
) {
    if (nodes.isEmpty() || elements.isEmpty()) return

    val nodeById = remember(nodes) { nodes.associateBy { it.id } }

    val minX = nodes.minOf { it.x }
    val maxX = nodes.maxOf { it.x }
    val minZ = nodes.minOf { it.z }
    val maxZ = nodes.maxOf { it.z }

    val spanX = max(1.0, maxX - minX)
    val heightZ = max(1.0, maxZ - minZ)

    val textPaint = remember {
        Paint().apply {
            isAntiAlias = true
            textSize = 27f
            color = android.graphics.Color.rgb(33, 33, 33)
        }
    }
    val dimPaint = remember {
        Paint().apply {
            isAntiAlias = true
            textSize = 25f
            color = android.graphics.Color.rgb(21, 101, 192)
        }
    }

    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "مخطط الإطار والأبعاد الهندسية",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "L=${fmt2(spanX)}m | H=${fmt2(heightZ)}m",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(230.dp)
            ) {
                val padLeft = 56.dp.toPx()
                val padRight = 28.dp.toPx()
                val padTop = 26.dp.toPx()
                val padBottom = 46.dp.toPx()

                val drawW = max(1f, size.width - padLeft - padRight)
                val drawH = max(1f, size.height - padTop - padBottom)
                val scale = min(drawW / spanX.toFloat(), drawH / heightZ.toFloat())

                val usedW = spanX.toFloat() * scale
                val usedH = heightZ.toFloat() * scale
                val offsetX = padLeft + (drawW - usedW) / 2f
                val offsetY = padTop + (drawH - usedH) / 2f

                fun toScreen(x: Double, z: Double): Offset {
                    val sx = offsetX + ((x - minX) * scale).toFloat()
                    val sy = offsetY + ((maxZ - z) * scale).toFloat()
                    return Offset(sx, sy)
                }

                val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)

                // خطوط أبعاد الارتفاع (يسار الإطار)
                val dimX = offsetX - 28.dp.toPx()
                drawLine(
                    color = Color.Gray.copy(alpha = 0.55f),
                    start = Offset(dimX, offsetY),
                    end = Offset(dimX, offsetY + usedH),
                    strokeWidth = 2f
                )
                drawLine(
                    color = Color.Gray.copy(alpha = 0.35f),
                    start = Offset(dimX - 6f, offsetY),
                    end = Offset(offsetX, offsetY),
                    strokeWidth = 1.2f,
                    pathEffect = dash
                )
                drawLine(
                    color = Color.Gray.copy(alpha = 0.35f),
                    start = Offset(dimX - 6f, offsetY + usedH),
                    end = Offset(offsetX, offsetY + usedH),
                    strokeWidth = 1.2f,
                    pathEffect = dash
                )

                // خط بعد العرض الكلي (أسفل الإطار)
                val dimY = offsetY + usedH + 26.dp.toPx()
                drawLine(
                    color = Color.Gray.copy(alpha = 0.55f),
                    start = Offset(offsetX, dimY),
                    end = Offset(offsetX + usedW, dimY),
                    strokeWidth = 2f
                )

                // رسم العناصر وأطوالها
                elements.forEach { el ->
                    val n1 = nodeById[el.startNodeId] ?: return@forEach
                    val n2 = nodeById[el.endNodeId] ?: return@forEach
                    val p1 = toScreen(n1.x, n1.z)
                    val p2 = toScreen(n2.x, n2.z)

                    val isSelected = el.id == selectedElementId
                    val isBeam = el.role == FrameElementRole.BEAM
                    val color = when {
                        isSelected -> Color(0xFFC62828)
                        isBeam -> Color(0xFF1565C0)
                        else -> Color(0xFF2E7D32)
                    }
                    val strokeW = if (isSelected) 10f else 7f

                    drawLine(
                        color = color,
                        start = p1,
                        end = p2,
                        strokeWidth = strokeW,
                        cap = StrokeCap.Round
                    )

                    val lengthM = hypot(n2.x - n1.x, n2.z - n1.z)
                    val mid = Offset((p1.x + p2.x) / 2f, (p1.y + p2.y) / 2f)

                    drawContext.canvas.nativeCanvas.apply {
                        dimPaint.textAlign = Paint.Align.CENTER
                        if (isBeam) {
                            drawText(
                                "${el.label} (${fmt2(lengthM)}m)",
                                mid.x,
                                mid.y - 12f,
                                dimPaint
                            )
                        } else {
                            drawText(
                                "${el.label} ${fmt2(lengthM)}m",
                                mid.x + 46f,
                                mid.y,
                                dimPaint
                            )
                        }
                    }
                }

                // رسم المساند (تثبيت بسيط أسفل العقد المقيدة)
                nodes.forEach { n ->
                    val p = toScreen(n.x, n.z)
                    val isFixed = n.restraintUx && n.restraintUz && n.restraintRy
                    val isPinned = n.restraintUx && n.restraintUz

                    if (isFixed) {
                        drawRect(
                            color = Color.DarkGray,
                            topLeft = Offset(p.x - 14f, p.y),
                            size = androidx.compose.ui.geometry.Size(28f, 10f)
                        )
                    } else if (isPinned) {
                        val tri = Path().apply {
                            moveTo(p.x, p.y)
                            lineTo(p.x - 12f, p.y + 16f)
                            lineTo(p.x + 12f, p.y + 16f)
                            close()
                        }
                        drawPath(tri, color = Color.DarkGray)
                    }
                }

                // رسم العقد وتسمياتها
                nodes.forEach { n ->
                    val p = toScreen(n.x, n.z)
                    drawCircle(color = Color.White, radius = 8f, center = p)
                    drawCircle(color = Color.Black, radius = 8f, center = p, style = Stroke(width = 3f))

                    drawContext.canvas.nativeCanvas.apply {
                        textPaint.textAlign = Paint.Align.CENTER
                        drawText(n.label, p.x, p.y - 14f, textPaint)
                    }
                }

                // نصوص الأبعاد الكلية
                drawContext.canvas.nativeCanvas.apply {
                    dimPaint.textAlign = Paint.Align.CENTER
                    drawText("L=${fmt2(spanX)} m", offsetX + usedW / 2f, dimY + 24f, dimPaint)

                    dimPaint.textAlign = Paint.Align.RIGHT
                    drawText("H=${fmt2(heightZ)}m", dimX - 6f, offsetY + usedH / 2f, dimPaint)
                }
            }
        }
    }
}

private fun fmt2(v: Double): String = String.format(Locale.US, "%.2f", v)
