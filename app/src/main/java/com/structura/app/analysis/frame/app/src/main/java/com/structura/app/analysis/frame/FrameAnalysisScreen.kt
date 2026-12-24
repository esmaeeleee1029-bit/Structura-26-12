package com.structura.app.analysis.frame

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FrameAnalysisScreen(
    controller: FrameAnalysisController,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    val nodes = controller.nodes
    val elements = controller.elements
    val activeCaseName = controller.activeCaseName
    val activeReport = controller.activeReport

    var selectedElementId by remember(elements) {
        mutableStateOf(
            elements.firstOrNull { it.id == "B1-AB" || it.id == "BEAM_AB" }?.id
                ?: elements.firstOrNull()?.id
        )
    }

    var workflowExpanded by rememberSaveable { mutableStateOf(false) }
    var exportMessage by rememberSaveable { mutableStateOf<String?>(null) }

    val workflowReport = remember(nodes, elements, activeReport, activeCaseName) {
        FrameWorkflowBuilder.build(
            nodes = nodes,
            elements = elements,
            report = activeReport,
            activeCaseName = activeCaseName
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "تحليل الإطار المستوي — Structura",
                        fontWeight = FontWeight.Bold
                    )
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                val cases = listOf("U1", "DL", "LL")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    cases.forEach { caseName ->
                        FilterChip(
                            selected = activeCaseName.equals(caseName, ignoreCase = true),
                            onClick = {
                                controller.selectLoadCase(caseName)
                                exportMessage = null
                            },
                            label = {
                                val title = when (caseName) {
                                    "U1" -> "U1 (U1)"
                                    "DL" -> "Dead (DL)"
                                    else -> "Live (LL)"
                                }
                                Text(title)
                            }
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val csvContent = FrameWorkflowCsvExporter.buildCsv(
                                workflow = workflowReport,
                                elements = elements,
                                activeCaseName = activeCaseName
                            )
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/csv"
                                putExtra(Intent.EXTRA_SUBJECT, "Structura_10Step_${activeCaseName}.csv")
                                putExtra(Intent.EXTRA_TEXT, csvContent)
                            }
                            context.startActivity(
                                Intent.createChooser(sendIntent, "تصدير تقرير CSV (1-10)")
                            )
                            exportMessage = "تم تجهيز تقرير CSV للخطوات (1–10) للحالة $activeCaseName."
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("تصدير CSV")
                    }

                    Button(
                        onClick = {
                            controller.runAnalysis()
                            exportMessage = null
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("تشغيل التحليل")
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { controller.addSampleElement() },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("+ عنصر جديد")
                    }
                    OutlinedButton(
                        onClick = { controller.addSampleNode() },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("+ عقدة جديدة")
                    }
                }
            }

            item {
                OutlinedButton(
                    onClick = {
                        controller.restoreDefaultTemplate()
                        exportMessage = null
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("استعادة قالب التطبيق الأول (C20 / B1 / C1)")
                }
            }
            item {
                Text(
                    text = "اصطلاح الإشارات: Rz للأعلى موجب. ACI 318 (fc'=20.0, fy=400.0, fyt=240.0 MPa)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (exportMessage != null) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                    ) {
                        Text(
                            text = exportMessage.orEmpty(),
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            item {
                FrameGeometryCard(
                    nodes = nodes,
                    elements = elements,
                    selectedElementId = selectedElementId,
                    onSelectElement = { selectedElementId = it },
                    report = activeReport
                )
            }

            if (activeReport != null) {
                item {
                    SummaryCard(report = activeReport)
                }

                item {
                    FrameDiagramsCard(
                        elements = elements,
                        report = activeReport,
                        selectedElementId = selectedElementId,
                        onSelectElement = { selectedElementId = it }
                    )
                }
            }

            item {
                WorkflowStepsSummaryCard(
                    workflow = workflowReport,
                    expanded = workflowExpanded,
                    onToggle = { workflowExpanded = !workflowExpanded }
                )
            }
        }
    }
}
@Composable
private fun SummaryCard(report: FrameAnalysisReport) {
    val maxMomentEntry = report.elementResults.values
        .flatMap { elRes -> elRes.stations.map { elRes.elementId to it } }
        .maxByOrNull { kotlin.math.abs(it.second.momentKNm) }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = "حالة التحميل: (${report.loadCaseName}) ${report.loadCaseName}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(6.dp))
            if (maxMomentEntry != null) {
                val (elId, st) = maxMomentEntry
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(
                        text = "Max Moment ($elId): M_max = ${fmt2(st.momentKNm)} kN·m @ x = ${fmt2(st.positionM)} m",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            } else {
                Text(
                    text = "تم إكمال التحليل الإنشائي بنجاح.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}

@Composable
private fun WorkflowStepsSummaryCard(
    workflow: FrameWorkflowReport,
    expanded: Boolean,
    onToggle: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggle() },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "مسار خطوات الحل والتنفيذ (1–10)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (expanded) "إخفاء التفاصيل" else "عرض ملخص الكود، المقاطع، الاتزان، وACI 318",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = workflow.overallAciStatus().name,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("1. الكود والواحدات: ${workflow.step1Units.code} (${workflow.step1Units.forceUnit}, ${workflow.step1Units.lengthUnit}, ${workflow.step1Units.stressUnit})")
                    Text("2. المحاور العامة: ${workflow.step2Axes.axesSystem}")
                    Text("3. المواد والتراكيب: fc'=${fmt2(workflow.step3Material.fcMPa)}, fy=${fmt2(workflow.step3Material.fyMPa)} MPa | ${workflow.step3Combinations.firstOrNull()?.formula.orEmpty()}")
                    if (workflow.step3Sections.isNotEmpty()) {
                        val secText = workflow.step3Sections.joinToString(" | ") { "${it.label}: ${it.formattedDimensions()}" }
                        Text("   المقاطع: $secText", style = MaterialTheme.typography.bodySmall)
                    }
                    Text("4. الهندسة: L=${fmt2(workflow.step4SpanM)}m, H=${fmt2(workflow.step4HeightM)}m (${workflow.step4NodeCount} عقد، ${workflow.step4ElementCount} عناصر)")
                    Text("5. المساند: ${workflow.step5Supports.joinToString(", ") { "${it.nodeLabel}=${it.supportType}" }}")
                    Text("6. الحمولات: ${workflow.step6Loads.joinToString(" | ") { "${it.elementLabel}: ${fmt2(it.qKNm)} kN/m" }}")
                    Text("7–8. الجانبية/الزلازل: ${workflow.step7And8Lateral.notes}")
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text(
                            text = "9. Equilibrium: ∑Rx=${fmt2(workflow.step9Equilibrium.sumRxKN)} kN | ∑Rz=${fmt2(workflow.step9Equilibrium.sumRzKN)} kN | ${workflow.step9Equilibrium.statusLabel()}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    val maxRatio = workflow.step10AciChecks.maxOfOrNull { it.utilizationRatio } ?: 0.0
                    Text("10. تدقيق ACI 318: أعلى نسبة استثمار = ${fmt2(maxRatio)} (${workflow.overallAciStatus().name})")
                }
            }
        }
    }
}

private fun fmt2(v: Double): String = String.format(Locale.US, "%.2f", v)
