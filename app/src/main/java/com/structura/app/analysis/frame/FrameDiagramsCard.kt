package com.structura.app.analysis.frame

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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import java.util.Locale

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

private fun fmt2(v: Double): String = String.format(Locale.US, "%.2f", v)
