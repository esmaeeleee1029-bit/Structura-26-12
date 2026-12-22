package com.structura.app.analysis.frame

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FrameAnalysisScreen(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val controller = remember { FrameAnalysisController(context) }
    var uiState by remember { mutableStateOf(controller.loadInitialState()) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val createCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            val (nextState, csv) = controller.exportSelectedCaseCsv(uiState)
            uiState = nextState
            if (csv != null) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(csv.toByteArray(Charsets.UTF_8))
                    }
                }.onSuccess {
                    scope.launch { snackbarHostState.showSnackbar("تم حفظ ملف CSV بنجاح") }
                }.onFailure {
                    scope.launch { snackbarHostState.showSnackbar("تعذر حفظ الملف: ${it.message}") }
                }
            }
        }
    }

    val activeReport = uiState.reports[uiState.selectedCaseId]
    val nodesList = remember(uiState.project.nodes) {
        (uiState.project.nodes as? Map<*, *>)?.values?.filterIsInstance<FrameNode2D>()
            ?: uiState.project.nodes.toList()
    }
    val elementsList = remember(uiState.project.elements) {
        (uiState.project.elements as? Map<*, *>)?.values?.filterIsInstance<FrameElement2D>()
            ?: uiState.project.elements.toList()
    }
    val loadCasesList = remember(uiState.project.loadCases) {
        (uiState.project.loadCases as? Map<*, *>)?.values?.filterIsInstance<FrameLoadCase>()
            ?: uiState.project.loadCases.toList()
    }
    val nodeLabels = remember(nodesList) {
        nodesList.associate { node -> node.id to node.label }
    }
    val designReport = uiState.lastDesignReport ?: activeReport?.let { rep ->
        FrameDesignEngine.designReport(
            report = rep,
            elements = elementsList
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("تحليل الإطار المستوي — التطبيق 1") }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    loadCasesList.forEach { lc ->
                        FilterChip(
                            selected = lc.id == uiState.selectedCaseId,
                            onClick = { uiState = controller.selectCase(uiState, lc.id) },
                            label = { Text("${lc.name} (${lc.id})") }
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { uiState = controller.runAnalysis(uiState) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("تشغيل التحليل")
                    }
                    OutlinedButton(
                        onClick = {
                            val caseId = uiState.selectedCaseId.ifBlank { "FRAME" }
                            createCsvLauncher.launch("structura_frame_${caseId}.csv")
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("تصدير CSV")
                    }
                }
            }

            item {
                OutlinedButton(
                    onClick = {
                        uiState = controller.resetToApp1()
                        scope.launch { snackbarHostState.showSnackbar("تمت استعادة نموذج التطبيق الأول") }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("استعادة قالب التطبيق الأول (C20 / B1 / C1)")
                }
            }

            item {
                Text(
                    text = "اصطلاح الإشارات: Rz يتبع المحور العالمي Z (موجب للأعلى، سالب للأسفل). التصميم المبدئي وفق ACI 318 (fc'=20 MPa, fy=420 MPa).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (uiState.errorMessage != null) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        )
                    ) {
                        Text(
                            text = uiState.errorMessage.orEmpty(),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            if (activeReport != null) {
                item {
                    SummaryCard(report = activeReport)
                }

                item {
                    Text(
                        text = "ردود أفعال المساند",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                items(activeReport.supportReactions.entries.toList(), key = { entry -> entry.key }) { entry ->
                    val nodeId = entry.key
                    val rxn = entry.value
                    val label = nodeLabels[nodeId] ?: "Node $nodeId"
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(text = "$label (#$nodeId)", fontWeight = FontWeight.Medium)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Rx = ${fmt2(rxn[0])} kN  |  Rz = ${fmt2(rxn[1])} kN  |  My = ${fmt2(rxn[2])} kN·m",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }

                item {
                    Text(
                        text = "ملخص العناصر الداخلية",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                items(elementsList, key = { el -> el.id }) { el ->
                    val res = activeReport.elementResults[el.id]
                    if (res != null) {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "${el.label} (${el.section.name} ${el.section.widthCm.toInt()}×${el.section.depthCm.toInt()} cm)",
                                    fontWeight = FontWeight.Medium
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Max |M| = ${fmt2(res.maxMomentAbsKNm)} kN·m  |  Max |V| = ${fmt2(res.maxShearAbsKNm)} kN",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                }

                if (designReport != null) {
                    item {
                        Text(
                            text = "التصميم والتدقيق الإنشائي (${designReport.loadCaseId})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    items(designReport.beamDesigns, key = { beam -> "beam_${beam.elementId}" }) { beam ->
                        val container = if (beam.shearOk) {
                            MaterialTheme.colorScheme.surfaceVariant
                        } else {
                            MaterialTheme.colorScheme.errorContainer
                        }
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = container)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "جائز ${beam.label} — تسليح وكانات",
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "عزم علوي: ${fmt2(beam.topMomentKNm)} kN·m  |  عزم سفلي: ${fmt2(beam.bottomMomentKNm)} kN·m",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    text = "قص أقصى: ${fmt2(beam.maxShearKN)} kN  |  ${beam.notes}",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }

                    items(designReport.columnDesigns, key = { col -> "col_${col.elementId}" }) { col ->
                        val container = if (col.isSafe) {
                            MaterialTheme.colorScheme.surfaceVariant
                        } else {
                            MaterialTheme.colorScheme.errorContainer
                        }
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = container)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "عمود ${col.label} — ${if (col.isSafe) "آمن مبدئياً" else "تنبيه إنشائي"}",
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "N = ${fmt2(col.axialKN)} kN  |  M = ${fmt2(col.momentKNm)} kN·m  |  e = ${fmt1(col.eccentricityMm)} mm",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    text = col.notes,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                }
            }

            if (!uiState.lastCsvPreview.isNullOrBlank()) {
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "معاينة آخر CSV",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                OutlinedButton(
                                    onClick = {
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/csv"
                                            putExtra(Intent.EXTRA_TEXT, uiState.lastCsvPreview)
                                        }
                                        context.startActivity(
                                            Intent.createChooser(shareIntent, "مشاركة نتائج CSV")
                                        )
                                    }
                                ) {
                                    Text("مشاركة")
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = uiState.lastCsvPreview.orEmpty().take(900),
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryCard(report: FrameAnalysisReport) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = "حالة التحميل: ${report.loadCaseName} (${report.loadCaseId})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "أقصى عزم في الجائز: ${fmt2(report.maxBeamMomentKNm)} kN·m",
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = "الموقع: x = ${fmt2(report.maxBeamMomentStationM)} m",
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

private fun fmt1(v: Double): String = String.format(Locale.US, "%.1f", v)

private fun fmt2(v: Double): String = String.format(Locale.US, "%.2f", v)
