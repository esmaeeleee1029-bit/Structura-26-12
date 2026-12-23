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
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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

private fun Any.readNumberByNameContains(vararg keywords: String): Double? {
    for (method in javaClass.methods) {
        val name = method.name.lowercase(Locale.US)
        if (method.parameterCount == 0 && keywords.any { k -> name.contains(k) }) {
            val value = runCatching { method.invoke(this) }.getOrNull()
            when (value) {
                is Double -> if (value.isFinite()) return value
                is Float -> if (value.isFinite()) return value.toDouble()
                is Int -> return value.toDouble()
                is Long -> return value.toDouble()
            }
        }
    }

    var cls: Class<*>? = javaClass
    while (cls != null && cls != Any::class.java) {
        for (field in cls.declaredFields) {
            val fname = field.name.lowercase(Locale.US)
            if (keywords.any { k -> fname.contains(k) }) {
                val value = runCatching {
                    field.isAccessible = true
                    field.get(this)
                }.getOrNull()
                when (value) {
                    is Double -> if (value.isFinite()) return value
                    is Float -> if (value.isFinite()) return value.toDouble()
                    is Int -> return value.toDouble()
                    is Long -> return value.toDouble()
                }
            }
        }
        cls = cls.superclass
    }
    return null
}

private fun Any.nodeX(): Double =
    readNumberByNameContains("xm", "xmeter", "coordx", "posx")
        ?: readNumberByNameContains("x")
        ?: 0.0

private fun Any.nodeZ(): Double =
    readNumberByNameContains("zm", "zmeter", "coordz", "posz")
        ?: readNumberByNameContains("z")
        ?: readNumberByNameContains("y")
        ?: 0.0

private fun Any.boolProp(vararg getters: String): Boolean =
    getters.any { name ->
        runCatching { javaClass.getMethod(name).invoke(this) as? Boolean }.getOrNull() == true
    }

private fun Any.isBeamElement(): Boolean {
    val roleObj = runCatching { javaClass.getMethod("getRole").invoke(this) }.getOrNull()
        ?: runCatching { javaClass.getMethod("getElementRole").invoke(this) }.getOrNull()
    return roleObj?.toString()?.contains("BEAM", ignoreCase = true) == true
}

@Composable
fun FrameGeometryCard(
    nodes: List<FrameNode2D>,
    elements: List<FrameElement2D>,
    selectedElementId: String? = null,
    modifier: Modifier = Modifier
) {
    if (nodes.isEmpty() || elements.isEmpty()) return

    val nodeById = remember(nodes) { nodes.associateBy { it.id } }

    val minX = nodes.minOf { it.nodeX() }
    val maxX = nodes.maxOf { it.nodeX() }
    val minZ = nodes.minOf { it.nodeZ() }
    val maxZ = nodes.maxOf { it.nodeZ() }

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
    val beamLabelBgPaint = remember {
        Paint().apply {
            isAntiAlias = true
            color = android.graphics.Color.argb(225, 243, 237, 247)
        }
    }

    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "مخطط الإطار والأبعاد الهندسية",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "L=${fmt2(spanX)}m | H=${fmt2(heightZ)}m",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    softWrap = false
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
                        Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(250.dp)
            ) {
                val padLeft = 74.dp.toPx()
                val padRight = 74.dp.toPx()
                val padTop = 40.dp.toPx()
                val padBottom = 56.dp.toPx()

                val drawW = max(1f, size.width - padLeft - padRight)
                val drawH = max(1f, size.height - padTop - padBottom)
                val scale = min((drawW / spanX).toFloat(), (drawH / heightZ).toFloat())

                val usedW = (spanX * scale).toFloat()
                val usedH = (heightZ * scale).toFloat()
                val offsetX = padLeft + (drawW - usedW) / 2f
                val offsetY = padTop + (drawH - usedH) / 2f

                fun toScreen(x: Double, z: Double): Offset {
                    val sx = offsetX + ((x - minX) * scale).toFloat()
                    val sy = offsetY + ((maxZ - z) * scale).toFloat()
                    return Offset(sx, sy)
                }

                val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)

                val dimX = offsetX - 24.dp.toPx()
                drawLine(
                    color = Color.Gray.copy(alpha = 0.60f),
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

                val dimY = offsetY + usedH + 34.dp.toPx()
                drawLine(
                    color = Color.Gray.copy(alpha = 0.60f),
                    start = Offset(offsetX, dimY),
                    end = Offset(offsetX + usedW, dimY),
                    strokeWidth = 2f
                )

                elements.forEach { el ->
                    val n1 = nodeById[el.startNodeId] ?: return@forEach
                    val n2 = nodeById[el.endNodeId] ?: return@forEach
                    val x1 = n1.nodeX()
                    val z1 = n1.nodeZ()
                    val x2 = n2.nodeX()
                    val z2 = n2.nodeZ()

                    val p1 = toScreen(x1, z1)
                    val p2 = toScreen(x2, z2)

                    val isSelected = el.id == selectedElementId
                    val isBeam = el.isBeamElement()
                    val color = when {
                        isSelected -> Color(0xFFC62828)
                        isBeam -> Color(0xFF1565C0)
                        else -> Color(0xFF2E7D32)
                    }

                    drawLine(
                        color = color,
                        start = p1,
                        end = p2,
                        strokeWidth = if (isSelected) 10f else 7f,
                        cap = StrokeCap.Round
                    )

                    val lengthM = hypot(x2 - x1, z2 - z1)
                    val mid = Offset((p1.x + p2.x) / 2f, (p1.y + p2.y) / 2f)
                    val centerX = offsetX + usedW / 2f
                    val isLeftSide = mid.x <= centerX

                    drawContext.canvas.nativeCanvas.apply {
                        if (isBeam) {
                            val beamLabelPaint = Paint(dimPaint).apply {
                                textSize = 22f
                                textAlign = Paint.Align.CENTER
                            }
                            val labelText = "${el.label} (${fmt2(lengthM)}m)"
                            val textW = beamLabelPaint.measureText(labelText)
                            val centerLabelX = ((p1.x + p2.x) / 2f).coerceIn(
                                padLeft + textW / 2f,
                                size.width - padRight - textW / 2f
                            )
                            val labelY = min(p1.y, p2.y) - 26f
                            drawRect(
                                centerLabelX - textW / 2f - 6f,
                                labelY - 22f,
                                centerLabelX + textW / 2f + 6f,
                                labelY + 6f,
                                beamLabelBgPaint
                            )
                            drawText(labelText, centerLabelX, labelY, beamLabelPaint)
                        } else if (isLeftSide) {
                            dimPaint.textAlign = Paint.Align.LEFT
                            drawText("${el.label} ${fmt2(lengthM)}m", mid.x + 14f, mid.y, dimPaint)
                        } else {
                            dimPaint.textAlign = Paint.Align.LEFT
                            drawText("${el.label} ${fmt2(lengthM)}m", p2.x.coerceAtLeast(p1.x) + 14f, mid.y, dimPaint)
                        }
                    }
                }

                nodes.forEach { n ->
                    val p = toScreen(n.nodeX(), n.nodeZ())
                    val ux = n.boolProp("getRestraintUx", "getUx", "getFixedX", "getRestrainedX")
                    val uz = n.boolProp("getRestraintUz", "getUz", "getFixedZ", "getRestrainedZ")
                    val ry = n.boolProp("getRestraintRy", "getRy", "getFixedY", "getRestrainedRy")

                    if (ux && uz && ry) {
                        drawRect(
                            color = Color.DarkGray,
                            topLeft = Offset(p.x - 16f, p.y + 8f),
                            size = Size(32f, 10f)
                        )
                    } else if (ux && uz) {
                        val tri = Path().apply {
                            moveTo(p.x, p.y + 8f)
                            lineTo(p.x - 13f, p.y + 24f)
                            lineTo(p.x + 13f, p.y + 24f)
                            close()
                        }
                        drawPath(tri, color = Color.DarkGray)
                    }
                }

                nodes.forEachIndexed { index, n ->
                    val p = toScreen(n.nodeX(), n.nodeZ())
                    drawCircle(color = Color.White, radius = 8f, center = p)
                    drawCircle(color = Color.Black, radius = 8f, center = p, style = Stroke(width = 3f))

                    val isTop = n.nodeZ() >= (minZ + maxZ) / 2.0
                    val labelY = if (isTop) p.y - 16f else p.y + 42f + (if (index % 2 == 0) 0f else 12f)
                    drawContext.canvas.nativeCanvas.apply {
                        textPaint.textAlign = Paint.Align.CENTER
                        drawText(n.label, p.x, labelY, textPaint)
                    }
                }

                drawContext.canvas.nativeCanvas.apply {
                    dimPaint.textAlign = Paint.Align.CENTER
                    drawText("L=${fmt2(spanX)} m", offsetX + usedW / 2f, dimY + 22f, dimPaint)

                    dimPaint.textAlign = Paint.Align.RIGHT
                    drawText("H=${fmt2(heightZ)}m", dimX - 6f, offsetY + usedH / 2f, dimPaint)
                }
            }
        }
    }
}

private fun fmt2(v: Double): String = String.format(Locale.US, "%.2f", v)
