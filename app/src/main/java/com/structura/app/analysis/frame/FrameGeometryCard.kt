package com.structura.app.analysis.frame

import android.graphics.Paint
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlin.math.abs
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

private fun Any.boolProp(vararg getters: String): Boolean {
    if (getters.any { name ->
            runCatching { javaClass.getMethod(name).invoke(this) as? Boolean }.getOrNull() == true
        }
    ) {
        return true
    }

    val targets = getters.map { it.removePrefix("get").removePrefix("is").lowercase(Locale.US) }
    var cls: Class<*>? = javaClass
    while (cls != null && cls != Any::class.java) {
        for (field in cls.declaredFields) {
            val fname = field.name.lowercase(Locale.US)
            if (targets.any { t -> fname == t || fname.contains(t) }) {
                val v = runCatching {
                    field.isAccessible = true
                    field.get(this)
                }.getOrNull()
                if (v is Boolean && v) return true
            }
        }
        cls = cls.superclass
    }
    return false
}

private fun Any.isBeamElement(): Boolean {
    val roleObj = runCatching { javaClass.getMethod("getRole").invoke(this) }.getOrNull()
        ?: runCatching { javaClass.getMethod("getElementRole").invoke(this) }.getOrNull()
    return roleObj?.toString()?.contains("BEAM", ignoreCase = true) == true
}

private fun distToSegment(p: Offset, a: Offset, b: Offset): Float {
    val vx = b.x - a.x
    val vy = b.y - a.y
    val lenSq = vx * vx + vy * vy
    if (lenSq <= 1e-5f) return hypot(p.x - a.x, p.y - a.y)
    val t = (((p.x - a.x) * vx + (p.y - a.y) * vy) / lenSq).coerceIn(0f, 1f)
    val projX = a.x + t * vx
    val projY = a.y + t * vy
    return hypot(p.x - projX, p.y - projY)
}

@Composable
fun FrameGeometryCard(
    nodes: List<FrameNode2D>,
    elements: List<FrameElement2D>,
    selectedElementId: String? = null,
    onSelectElement: ((String) -> Unit)? = null,
    report: FrameAnalysisReport? = null,
    modifier: Modifier = Modifier
) {
    if (nodes.isEmpty() || elements.isEmpty()) return

    var showLabels by remember { mutableStateOf(true) }
    var showDimensions by remember { mutableStateOf(true) }
    var showSupports by remember { mutableStateOf(true) }
    var showReferenceSpec by rememberSaveable { mutableStateOf(true) }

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
            textSize = 24f
            color = android.graphics.Color.rgb(33, 33, 33)
        }
    }
    val dimPaint = remember {
        Paint().apply {
            isAntiAlias = true
            textSize = 22f
            color = android.graphics.Color.rgb(21, 101, 192)
        }
    }
    val loadPaint = remember {
        Paint().apply {
            isAntiAlias = true
            textSize = 20f
            color = android.graphics.Color.rgb(183, 28, 28)
        }
    }
    val beamLabelBgPaint = remember {
        Paint().apply {
            isAntiAlias = true
            color = android.graphics.Color.argb(240, 243, 237, 247)
        }
    }

    val segmentsCache = remember { mutableListOf<Triple<String, Offset, Offset>>() }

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
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(
                        text = "L=${fmt2(spanX)}m | H=${fmt2(heightZ)}m",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = showLabels,
                    onClick = { showLabels = !showLabels },
                    label = { Text("التسميات") }
                )
                FilterChip(
                    selected = showDimensions,
                    onClick = { showDimensions = !showDimensions },
                    label = { Text("الأبعاد") }
                )
                FilterChip(
                    selected = showSupports,
                    onClick = { showSupports = !showSupports },
                    label = { Text("المساند") }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(285.dp)
                    .pointerInput(elements, onSelectElement) {
                        detectTapGestures { tapOffset ->
                            val hit = segmentsCache
                                .map { (id, a, b) -> id to distToSegment(tapOffset, a, b) }
                                .minByOrNull { it.second }
                            if (hit != null && hit.second <= 34f) {
                                onSelectElement?.invoke(hit.first)
                            }
                        }
                    }
            ) {
                segmentsCache.clear()

                val padLeft = 74.dp.toPx()
                val padRight = 74.dp.toPx()
                val padTop = 76.dp.toPx()
                val padBottom = 64.dp.toPx()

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
                val dimY = offsetY + usedH + 36.dp.toPx()

                if (showDimensions) {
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
                    drawLine(
                        color = Color.Gray.copy(alpha = 0.60f),
                        start = Offset(offsetX, dimY),
                        end = Offset(offsetX + usedW, dimY),
                        strokeWidth = 2f
                    )
                }
                                elements.forEach { el ->
                    val n1 = nodeById[el.startNodeId] ?: return@forEach
                    val n2 = nodeById[el.endNodeId] ?: return@forEach
                    val x1 = n1.nodeX()
                    val z1 = n1.nodeZ()
                    val x2 = n2.nodeX()
                    val z2 = n2.nodeZ()

                    val p1 = toScreen(x1, z1)
                    val p2 = toScreen(x2, z2)
                    segmentsCache.add(Triple(el.id, p1, p2))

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

                    if (isBeam) {
                        val topY = min(p1.y, p2.y) - 20f
                        val steps = 10
                        drawLine(
                            color = Color(0xFFC62828),
                            start = Offset(p1.x, topY),
                            end = Offset(p2.x, topY),
                            strokeWidth = 2f
                        )
                        for (i in 0..steps) {
                            val ax = p1.x + (p2.x - p1.x) * (i / steps.toFloat())
                            drawLine(
                                color = Color(0xFFC62828),
                                start = Offset(ax, topY),
                                end = Offset(ax, min(p1.y, p2.y) - 3f),
                                strokeWidth = 1.6f
                            )
                        }
                    }

                    if (showLabels) {
                        val lengthM = hypot(x2 - x1, z2 - z1)
                        val mid = Offset((p1.x + p2.x) / 2f, (p1.y + p2.y) / 2f)
                        val centerX = offsetX + usedW / 2f
                        val isLeftSide = mid.x <= centerX

                        drawContext.canvas.nativeCanvas.apply {
                            if (isBeam) {
                                val beamLabelPaint = Paint(dimPaint).apply {
                                    textSize = 19f
                                    textAlign = Paint.Align.CENTER
                                }
                                val labelText = "${el.label} (${fmt2(lengthM)}m)"
                                val textW = beamLabelPaint.measureText(labelText)
                                val centerLabelX = ((p1.x + p2.x) / 2f).coerceIn(
                                    padLeft + textW / 2f,
                                    size.width - padRight - textW / 2f
                                )
                                val labelY = (min(p1.y, p2.y) - 48f).coerceAtLeast(24f)
                                drawRect(
                                    centerLabelX - textW / 2f - 6f,
                                    labelY - 19f,
                                    centerLabelX + textW / 2f + 6f,
                                    labelY + 5f,
                                    beamLabelBgPaint
                                )
                                drawText(labelText, centerLabelX, labelY, beamLabelPaint)

                                loadPaint.textAlign = Paint.Align.LEFT
                                drawText("DL=30, LL=25 kN/m", p1.x + 4f, labelY - 22f, loadPaint)
                            } else if (isLeftSide) {
                                dimPaint.textAlign = Paint.Align.LEFT
                                drawText("${el.label} ${fmt2(lengthM)}m", mid.x + 14f, mid.y, dimPaint)
                            } else {
                                dimPaint.textAlign = Paint.Align.LEFT
                                drawText("${el.label} ${fmt2(lengthM)}m", p2.x.coerceAtLeast(p1.x) + 14f, mid.y, dimPaint)
                            }
                        }
                    }
                }

                if (showSupports) {
                    nodes.forEach { n ->
                        val p = toScreen(n.nodeX(), n.nodeZ())
                        val ux = n.boolProp(
                            "getRestrainUx", "isRestrainUx",
                            "getRestraintUx", "isRestraintUx",
                            "getUx", "getFixedX", "getRestrainedX"
                        )
                        val uz = n.boolProp(
                            "getRestrainUz", "isRestrainUz",
                            "getRestraintUz", "isRestraintUz",
                            "getUz", "getFixedZ", "getRestrainedZ"
                        )
                        val ry = n.boolProp(
                            "getRestrainRy", "isRestrainRy",
                            "getRestraintRy", "isRestraintRy",
                            "getRy", "getFixedY", "getRestrainedRy"
                        )

                        if (ux && uz && ry) {
                            drawRect(
                                color = Color.DarkGray,
                                topLeft = Offset(p.x - 18f, p.y + 8f),
                                size = Size(36f, 10f)
                            )
                            drawLine(
                                color = Color.DarkGray,
                                start = Offset(p.x - 22f, p.y + 18f),
                                end = Offset(p.x + 22f, p.y + 18f),
                                strokeWidth = 2.5f
                            )
                            for (h in -2..2) {
                                val hx = p.x + h * 7f
                                drawLine(
                                    color = Color.DarkGray,
                                    start = Offset(hx, p.y + 18f),
                                    end = Offset(hx - 6f, p.y + 28f),
                                    strokeWidth = 2f
                                )
                            }
                        } else if (ux && uz) {
                            val tri = Path().apply {
                                moveTo(p.x, p.y + 8f)
                                lineTo(p.x - 13f, p.y + 24f)
                                lineTo(p.x + 13f, p.y + 24f)
                                close()
                            }
                            drawPath(tri, color = Color.DarkGray)
                        } else if (uz || ux) {
                            drawCircle(
                                color = Color.DarkGray,
                                radius = 9f,
                                center = Offset(p.x, p.y + 17f)
                            )
                        }
                    }
                }

                nodes.forEachIndexed { index, n ->
                    val p = toScreen(n.nodeX(), n.nodeZ())
                    drawCircle(color = Color.White, radius = 8f, center = p)
                    drawCircle(color = Color.Black, radius = 8f, center = p, style = Stroke(width = 3f))

                    if (showLabels) {
                        val isTop = n.nodeZ() >= (minZ + maxZ) / 2.0
                        val labelY = if (isTop) p.y - 16f else p.y + 44f + (if (index % 2 == 0) 0f else 12f)
                        drawContext.canvas.nativeCanvas.apply {
                            textPaint.textAlign = Paint.Align.CENTER
                            drawText(n.label, p.x, labelY, textPaint)
                        }
                    }
                }

                if (showDimensions) {
                    drawContext.canvas.nativeCanvas.apply {
                        dimPaint.textAlign = Paint.Align.CENTER
                        drawText("L=${fmt2(spanX)} m", offsetX + usedW / 2f, dimY + 22f, dimPaint)

                        dimPaint.textAlign = Paint.Align.RIGHT
                        drawText("H=${fmt2(heightZ)}m", dimX - 6f, offsetY + usedH / 2f, dimPaint)
                    }
                }
            }

            val selectedEl = elements.firstOrNull { it.id == selectedElementId }
            if (selectedEl != null) {
                val stations = report?.elementResults?.get(selectedEl.id)?.stations.orEmpty()
                val vMax = stations.maxOfOrNull { abs(it.shearKN) }
                val mMax = stations.maxOfOrNull { abs(it.momentKNm) }

                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    shape = MaterialTheme.shapes.small
                ) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text(
                            text = if (vMax != null && mMax != null) {
                                "Selected: ${selectedEl.label} | |V|max=${fmt2(vMax)} kN | |M|max=${fmt2(mMax)} kN·m"
                            } else {
                                "Selected: ${selectedEl.label} (${selectedEl.startNodeId} -> ${selectedEl.endNodeId})"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showReferenceSpec = !showReferenceSpec },
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                shape = MaterialTheme.shapes.small
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "مرجع تطبيق 1 (ETABS17 — ACI 318-08)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (showReferenceSpec) "▲" else "▼",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    AnimatedVisibility(visible = showReferenceSpec) {
                        Column(
                            modifier = Modifier.padding(top = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    text = "Beam B1 (30x70 cm, 7m) | Col C1 (30x60 cm, 5m) | Fixed",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    text = "DL=30 kN/m, LL=25 kN/m | U1 = 1.4 DL + 1.7 LL",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    text = "fc'=20 MPa, fy=400 MPa, fyp=240 MPa | Steps 1-10",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun fmt2(v: Double): String = String.format(Locale.US, "%.2f", v)
