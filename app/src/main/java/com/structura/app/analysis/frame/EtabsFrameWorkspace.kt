package com.structura.app.analysis.frame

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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

enum class EtabsViewMode(val label: String) {
    MODEL("Model"),
    SFD("SFD"),
    BMD("BMD"),
    AXIAL("Axial N"),
    ACI_DC("ACI D/C")
}

enum class EtabsBottomTab(val label: String) {
    SUMMARY("الملخص"),
    REACTIONS("ردود الأفعال"),
    DESIGN("ACI 318")
}

data class EtabsWorkflowReadiness(
    val hasCodeAndUnits: Boolean = true,
    val hasAxes: Boolean = true,
    val hasMaterialsAndSections: Boolean,
    val hasGeometry: Boolean,
    val hasSupports: Boolean,
    val hasLoads: Boolean,
    val hasAnalysisReport: Boolean,
    val hasDesignReport: Boolean
) {
    val canRunAnalysis: Boolean
        get() = hasMaterialsAndSections && hasGeometry && hasSupports && hasLoads

    val canRunDesign: Boolean
        get() = canRunAnalysis && hasAnalysisReport
}
@Composable
fun EtabsFrameWorkspace(
    loadCaseTitle: String,
    codeLabel: String = "ACI 318-08",
    unitsLabel: String = "kN-m, MPa",
    nodes: List<FrameNode2D>,
    elements: List<FrameElement2D>,
    selectedElementId: String?,
    onSelectElement: (String) -> Unit,
    report: FrameAnalysisReport?,
    designReport: FrameDesignReport?,
    readiness: EtabsWorkflowReadiness,
    onRunAnalysis: () -> Unit,
    onExportCsv: () -> Unit,
    onAddNode: () -> Unit,
    onAddElement: () -> Unit,
    onRestoreApp1Template: () -> Unit,
    summaryContent: @Composable () -> Unit,
    diagramsContent: @Composable (EtabsViewMode) -> Unit,
    reactionsContent: @Composable () -> Unit,
    designContent: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    var viewMode by rememberSaveable { mutableStateOf(EtabsViewMode.MODEL) }
    var bottomTab by rememberSaveable { mutableStateOf(EtabsBottomTab.SUMMARY) }
    var activeStep by rememberSaveable { mutableStateOf(1) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // شريط علوي بنمط ETABS (الكود + الواحدات + حالة الجاهزية)
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "ETABS Frame — $loadCaseTitle",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = "$codeLabel | $unitsLabel",
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // أزرار التنفيذ الرئيسية
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            activeStep = 9
                            onRunAnalysis()
                        },
                        enabled = readiness.canRunAnalysis,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("تشغيل التحليل")
                    }
                    OutlinedButton(
                        onClick = onExportCsv,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("تصدير CSV")
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            activeStep = 4
                            onAddNode()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("+ عقدة جديدة")
                    }
                    OutlinedButton(
                        onClick = {
                            activeStep = 4
                            onAddElement()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("+ عنصر جديد")
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                OutlinedButton(
                    onClick = {
                        activeStep = 3
                        onRestoreApp1Template()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("استعادة قالب التطبيق الأول (C20 / B1 / C1)")
                }
            }
        }

        // مستكشف تسلسل الخطوات (1 - 10)
        val steps = listOf(
            1 to "1. الكود والواحدات",
            2 to "2. المحاور",
            3 to "3. التعريف",
            4 to "4. الرسم",
            5 to "5. المساند",
            6 to "6. الأحمال",
            7 to "7-8. الزلازل",
            9 to "9. الصلابة [K]",
            10 to "10. ACI 318"
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            steps.forEach { (num, title) ->
                val done = when (num) {
                    1 -> readiness.hasCodeAndUnits
                    2 -> readiness.hasAxes
                    3 -> readiness.hasMaterialsAndSections
                    4 -> readiness.hasGeometry
                    5 -> readiness.hasSupports
                    6 -> readiness.hasLoads
                    7 -> readiness.hasLoads
                    9 -> readiness.hasAnalysisReport
                    10 -> readiness.hasDesignReport
                    else -> false
                }
                FilterChip(
                    selected = activeStep == num,
                    onClick = {
                        activeStep = num
                        when (num) {
                            1, 2, 3, 4, 5, 6, 7 -> viewMode = EtabsViewMode.MODEL
                            9 -> {
                                viewMode = EtabsViewMode.BMD
                                bottomTab = EtabsBottomTab.REACTIONS
                            }
                            10 -> {
                                viewMode = EtabsViewMode.ACI_DC
                                bottomTab = EtabsBottomTab.DESIGN
                            }
                        }
                    },
                    label = { Text(if (done) "✓ $title" else title) }
                )
            }
        }

        // نافذة العرض الرئيسية (تبديل أوضاع ETABS)
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    EtabsViewMode.entries.forEach { mode ->
                        val enabled = mode == EtabsViewMode.MODEL || report != null
                        FilterChip(
                            selected = viewMode == mode,
                            onClick = { if (enabled) viewMode = mode },
                            enabled = enabled,
                            label = { Text(mode.label) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                if (viewMode == EtabsViewMode.MODEL) {
                    FrameGeometryCard(
                        nodes = nodes,
                        elements = elements,
                        selectedElementId = selectedElementId,
                        onSelectElement = onSelectElement,
                        report = report
                    )
                } else {
                    diagramsContent(viewMode)
                }
            }
        }

        // لوحة الجداول والملخصات السفلية
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    EtabsBottomTab.entries.forEach { tab ->
                        FilterChip(
                            selected = bottomTab == tab,
                            onClick = { bottomTab = tab },
                            label = { Text(tab.label) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                when (bottomTab) {
                    EtabsBottomTab.SUMMARY -> summaryContent()
                    EtabsBottomTab.REACTIONS -> reactionsContent()
                    EtabsBottomTab.DESIGN -> designContent()
                }
            }
        }
    }
}
