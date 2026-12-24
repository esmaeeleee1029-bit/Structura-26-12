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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FrameAnalysisScreen(
    controller: FrameAnalysisController,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    var uiState by remember { mutableStateOf(controller.loadInitialState()) }
    val nodes = uiState.project.nodes
    val elements = uiState.project.elements
    val activeCaseId = uiState.selectedCaseId
    val activeReport = uiState.reports[activeCaseId]

    var selectedElementId by remember(elements) {
        mutableStateOf(
            elements.firstOrNull { it.id == "BEAM_AB" || it.id == "B1-AB" }?.id
                ?: elements.firstOrNull()?.id
        )
    }

    var workflowExpanded by rememberSaveable { mutableStateOf(false) }
    var exportMessage by rememberSaveable { mutableStateOf<String?>(null) }

    val workflowReport = remember(nodes, elements, activeReport, activeCaseId, uiState.project.distributedLoads) {
        FrameWorkflowBuilder.build(
            nodes = nodes,
            elements = elements,
            report = activeReport,
            activeCaseName = activeCaseId,
            distributedLoads = uiState.project.distributedLoads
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
                val cases = uiState.project.loadCases.map { it.id }.ifEmpty { listOf("U1", "DL", "LL") }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    cases.forEach { caseId ->
                        FilterChip(
                            selected = activeCaseId.equals(caseId, ignoreCase = true),
                            onClick = {
                                uiState = controller.selectCase(uiState, caseId)
                                exportMessage = null
                            },
                            label = {
                                val title = when (caseId) {
                                    App1FramePreset.CASE_U1 -> "U1 (1.4DL+1.7LL)"
                                    App1FramePreset.CASE_DEAD -> "Dead (DL)"
                                    App1FramePreset.CASE_LIVE -> "Live (LL)"
                                    else -> caseId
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
                                activeCaseName = activeCaseId
                            )
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/csv"
                                putExtra(Intent.EXTRA_SUBJECT, "Structura_10Step_${activeCaseId}.csv")
                                putExtra(Intent.EXTRA_TEXT, csvContent)
                            }
                            context.startActivity(
                                Intent.createChooser(sendIntent, "تصدير تقرير CSV (1-10)")
                            )
                            exportMessage = "تم تجهيز تقرير CSV للخطوات (1–10) للحالة $activeCaseId."
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("تصدير CSV")
                    }

                    Button(
                        onClick = {
                            uiState = controller.runAnalysis(uiState)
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
                        onClick = {
                            val nextIdx = nodes.size + 1
                            val maxX = nodes.maxOfOrNull { it.xMeters } ?: 0.0
                            uiState = controller.addNode(
                                state = uiState,
                                label = "N$nextIdx",
                                xMeters = maxX + 3.5,
                                zMeters = 0.0,
                                restrainUx = true,
                                restrainUz = true
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("+ عقدة جديدة")
                    }
                    OutlinedButton(
                        onClick = {
                            if (nodes.size >= 2) {
                                val a = nodes[nodes.size - 2].id
                                val b = nodes.last().id
                                uiState = controller.addElement(
                                    state = uiState,
                                    label = "B${elements.size + 1}",
                                    startNodeId = a,
                                    endNodeId = b,
                                    role = FrameElementRole.BEAM,
                                    widthCm = 30.0,
                                    depthCm = 60.0
                                )
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("+ عنصر جديد")
                    }
                }
            }

            item {
                OutlinedButton(
                    onClick = {
                        uiState = controller.resetToApp1()
                        exportMessage = null
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("استعادة قالب التطبيق الأول (C20 / B1 / C1)")
                }
            }

            item {
                Text(
                    text = "اصطلاح الإشارات: Rz للأعلى موجب. ACI 318 (fc'=${fmt2(workflowReport.step3Material.fcMPa)}, fy=${fmt2(workflowReport.step3Material.fyMPa)}, fyt=${fmt2(workflowReport.step3Material.fytMPa)} MPa)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            val statusBanner = uiState.errorMessage ?: exportMessage
            if (statusBanner != null) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small,
                        color = if (uiState.errorMessage != null) {
                            MaterialTheme.colorScheme.errorContainer
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                        }
                    ) {
                        Text(
                            text = statusBanner,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            item {
                WorkflowOverviewCard(workflow = workflowReport, activeCaseId = activeCaseId)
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
private fun WorkflowOverviewCard(
    workflow: FrameWorkflowReport,
    activeCaseId: String,
    modifier: Modifier = Modifier
) {
    val colCount = workflow.step3Sections.count { it.role.equals("COLUMN", ignoreCase = true) }
    val beamCount = workflow.step3Sections.count { it.role.equals("BEAM", ignoreCase = true) }
    val restrainedCount = workflow.step5Supports.count { it.ux || it.uz || it.ry }
    val totalLoadKnM = workflow.step6Loads.sumOf { it.qKNm }
    val maxMoment = workflow.step10AciChecks.maxOfOrNull { it.controllingMomentKNm } ?: 0.0
    val maxShear = workflow.step10AciChecks.maxOfOrNull { it.controllingShearKN } ?: 0.0
    val governing = workflow.step10AciChecks.maxByOrNull { it.utilizationRatio }?.elementLabel ?: "-"

    Card(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "ملخص المؤشرات — $activeCaseId",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "ACI: ${workflow.overallAciStatus().name}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = "العقد: ${workflow.step4NodeCount} (مقيدة: $restrainedCount) | الأعمدة: $colCount | الكمرات: $beamCount",
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                text = "الامتداد: ${fmt2(workflow.step4SpanM)} m | الارتفاع: ${fmt2(workflow.step4HeightM)} m | الأحمال: ${fmt2(totalLoadKnM)} kN/m",
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                text = "أقصى قص: ${fmt2(maxShear)} kN | أقصى عزم: ${fmt2(maxMoment)} kN·m | الاتزان: ${workflow.step9Equilibrium.statusLabel()}",
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                text = "مجموع Rx: ${fmt2(workflow.step9Equilibrium.sumRxKN)} | مجموع Rz: ${fmt2(workflow.step9Equilibrium.sumRzKN)} | الحاكم: $governing",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun WorkflowStepsSummaryCard(
    workflow: FrameWorkflowReport,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val rows = remember(workflow) {
        listOf(
            Triple(1, "الكود والواحدات", "${workflow.step1Units.code} (${workflow.step1Units.lengthUnit}, ${workflow.step1Units.forceUnit}, ${workflow.step1Units.stressUnit})"),
            Triple(2, "المحاور العامة", "${workflow.step2Axes.axesSystem} | ${workflow.step2Axes.signConvention}"),
            Triple(3, "المواد والمقاطع والتراكيب", "${workflow.step3Material.id} | مقاطع: ${workflow.step3Sections.size} | تراكيب: ${workflow.step3Combinations.size}"),
            Triple(4, "الأبعاد الهندسية", "L=${fmt2(workflow.step4SpanM)}m, H=${fmt2(workflow.step4HeightM)}m, عقد=${workflow.step4NodeCount}, عناصر=${workflow.step4ElementCount}"),
            Triple(5, "المساند", workflow.step5Supports.joinToString(", ") { "${it.nodeLabel}:${it.supportType}" }.ifEmpty { "-" }),
            Triple(6, "الحمولات الموزعة", workflow.step6Loads.joinToString(", ") { "${it.elementLabel}=${fmt2(it.qKNm)}" }.ifEmpty { "-" }),
            Triple(7, "الأحمال الجانبية والزلازل", workflow.step7And8Lateral.notes),
            Triple(9, "الاتزان وردود الأفعال", "${workflow.step9Equilibrium.statusLabel()} | ردود الأفعال: ${workflow.step9Reactions.size}"),
            Triple(10, "تدقيق ACI 318", "الحالة العامة: ${workflow.overallAciStatus().name} | عناصر: ${workflow.step10AciChecks.size}")
        )
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "خطوات سير العمل — ${workflow.projectTitle}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (expanded) "▲" else "▼",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Spacer(modifier = Modifier.height(2.dp))
                    rows.forEach { (stepNum, title, details) ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "$stepNum. $title",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = details,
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

private fun fmt2(value: Double): String =
    String.format(Locale.US, "%.2f", value)
