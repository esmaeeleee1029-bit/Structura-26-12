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
            
