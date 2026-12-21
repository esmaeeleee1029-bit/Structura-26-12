package com.structura.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.structura.app.analysis.FrameMatrixSolver
import com.structura.app.analysis.FramePresetFactory
import com.structura.app.export.FrameCsvExporter
import com.structura.app.model.FrameDesignReport
import com.structura.app.model.FrameElement
import com.structura.app.model.FrameElementType
import com.structura.app.model.FrameNode
import com.structura.app.model.FrameSection
import com.structura.app.model.MaterialSpec
import com.structura.app.model.NodalLoad
import com.structura.app.model.NodeRestraints
import com.structura.app.storage.FrameScenarioStore
import com.structura.app.ui.FrameResultsDashboard
import java.util.Locale
import kotlin.math.abs
private enum class FrameSupportType(val label: String) {
    FIXED("مثبت (Fixed)"),
    PINNED("مفصلي (Pinned)")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    StructuraFrameScreen()
                }
            }
        }
    }
}
@Composable
fun StructuraFrameScreen() {
    val context = LocalContext.current

    var storiesText by remember { mutableStateOf("2") }
    var baysText by remember { mutableStateOf("2") }
    var storyHeightText by remember { mutableStateOf("3.2") }
    var bayWidthText by remember { mutableStateOf("4.5") }

    var colWidthText by remember { mutableStateOf("0.30") }
    var colDepthText by remember { mutableStateOf("0.40") }
    var beamWidthText by remember { mutableStateOf("0.25") }
    var beamDepthText by remember { mutableStateOf("0.50") }

    var fcMpaText by remember { mutableStateOf("25") }
    var distributedLoadText by remember { mutableStateOf("18.0") }
    var storyLoadsText by remember { mutableStateOf("18, 12") }
    var lateralLoadText by remember { mutableStateOf("20.0") }

    var frameSupportType by remember { mutableStateOf(FrameSupportType.FIXED) }

    var frameNodes by remember { mutableStateOf<List<FrameNode>>(emptyList()) }
    var frameElements by remember { mutableStateOf<List<FrameElement>>(emptyList()) }
    var frameReport by remember { mutableStateOf<FrameDesignReport?>(null) }
    var savedScenarios by remember { mutableStateOf(FrameScenarioStore.loadAll(context)) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    fun clearResults() {
        frameReport = null
        errorMessage = null
    }
        Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "STRUCTURA - تحليل الإطارات المستوية",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = storiesText,
                onValueChange = { storiesText = it; clearResults() },
                label = { Text("الطوابق") },
                modifier = Modifier.weight(1f),
                singleLine = true
            )
            OutlinedTextField(
                value = baysText,
                onValueChange = { baysText = it; clearResults() },
                label = { Text("الباكيات") },
                modifier = Modifier.weight(1f),
                singleLine = true
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = storyHeightText,
                onValueChange = { storyHeightText = it; clearResults() },
                label = { Text("ارتفاع الطابق (m)") },
                modifier = Modifier.weight(1f),
                singleLine = true
            )
            OutlinedTextField(
                value = bayWidthText,
                onValueChange = { bayWidthText = it; clearResults() },
                label = { Text("عرض الباكية (m)") },
                modifier = Modifier.weight(1f),
                singleLine = true
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = colWidthText,
                onValueChange = { colWidthText = it; clearResults() },
                label = { Text("عرض العمود (m)") },
                modifier = Modifier.weight(1f),
                singleLine = true
            )
            OutlinedTextField(
                value = colDepthText,
                onValueChange = { colDepthText = it; clearResults() },
                label = { Text("عمق العمود (m)") },
                modifier = Modifier.weight(1f),
                singleLine = true
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = beamWidthText,
                onValueChange = { beamWidthText = it; clearResults() },
                label = { Text("عرض الكمرة (m)") },
                modifier = Modifier.weight(1f),
                singleLine = true
            )
            OutlinedTextField(
                value = beamDepthText,
                onValueChange = { beamDepthText = it; clearResults() },
                label = { Text("عمق الكمرة (m)") },
                modifier = Modifier.weight(1f),
                singleLine = true
            )
        }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = fcMpaText,
                onValueChange = { fcMpaText = it; clearResults() },
                label = { Text("f'c (MPa)") },
                modifier = Modifier.weight(1f),
                singleLine = true
            )
            OutlinedTextField(
                value = distributedLoadText,
                onValueChange = { distributedLoadText = it; clearResults() },
                label = { Text("حمل افتراضي (kN/m)") },
                modifier = Modifier.weight(1f),
                singleLine = true
            )
        }

        OutlinedTextField(
            value = storyLoadsText,
            onValueChange = { storyLoadsText = it; clearResults() },
            label = { Text("أحمال الطوابق kN/m (مثال: 18, 12)") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        OutlinedTextField(
            value = lateralLoadText,
            onValueChange = { lateralLoadText = it; clearResults() },
            label = { Text("حمل جانبي علوي Fx (kN)") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        Text(text = "نوع مساند القاعدة", fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FrameSupportType.entries.forEach { supportType ->
                FilterChip(
                    selected = frameSupportType == supportType,
                    onClick = {
                        frameSupportType = supportType
                        clearResults()
                    },
                    label = { Text(supportType.label) }
                )
            }
        }
                Button(
            onClick = {
                try {
                    val stories = storiesText.toIntOrNull()?.coerceAtLeast(1)
                        ?: error("أدخل عدد طوابق صحيح.")
                    val bays = baysText.toIntOrNull()?.coerceAtLeast(1)
                        ?: error("أدخل عدد باكيات صحيح.")
                    val storyHeightM = storyHeightText.toDoubleOrNull()?.takeIf { it > 0.0 }
                        ?: error("ارتفاع الطابق غير صالح.")
                    val bayWidthM = bayWidthText.toDoubleOrNull()?.takeIf { it > 0.0 }
                        ?: error("عرض الباكية غير صالح.")
                    val colWidthM = colWidthText.toDoubleOrNull()?.takeIf { it > 0.0 }
                        ?: error("عرض العمود غير صالح.")
                    val colDepthM = colDepthText.toDoubleOrNull()?.takeIf { it > 0.0 }
                        ?: error("عمق العمود غير صالح.")
                    val beamWidthM = beamWidthText.toDoubleOrNull()?.takeIf { it > 0.0 }
                        ?: error("عرض الكمرة غير صالح.")
                    val beamDepthM = beamDepthText.toDoubleOrNull()?.takeIf { it > 0.0 }
                        ?: error("عمق الكمرة غير صالح.")
                    val fcMpa = fcMpaText.toDoubleOrNull()?.takeIf { it > 0.0 }
                        ?: error("قيمة f'c غير صالحة.")
                    val distributedLoad = distributedLoadText.toDoubleOrNull()
                        ?: error("قيمة الحمل الافتراضي غير صالحة.")
                    val fx = lateralLoadText.toDoubleOrNull()
                        ?: error("قيمة الحمل الجانبي غير صالحة.")

                    val concreteMaterial = MaterialSpec(
                        name = "Concrete",
                        fckOrFc = fcMpa
                    )

                    val columnSection = FrameSection(
                        name = "Col ${colWidthM}x${colDepthM}",
                        width = colWidthM,
                        depth = colDepthM,
                        material = concreteMaterial
                    )

                    val beamSection = FrameSection(
                        name = "Beam ${beamWidthM}x${beamDepthM}",
                        width = beamWidthM,
                        depth = beamDepthM,
                        material = concreteMaterial
                    )

                    val (rawNodes, elements) = FramePresetFactory.multiStoryFrame(
                        stories = stories,
                        bays = bays,
                        storyHeightM = storyHeightM,
                        bayWidthM = bayWidthM,
                        columnSection = columnSection,
                        beamSection = beamSection
                    )

                    val baseRestraints = when (frameSupportType) {
                        FrameSupportType.FIXED -> NodeRestraints(ux = true, uy = true, rz = true)
                        FrameSupportType.PINNED -> NodeRestraints(ux = true, uy = true, rz = false)
                    }

                    val configuredNodes = rawNodes.map { node ->
                        val isBase = abs(node.yM) < 1e-6 || (node.restraints.ux && node.restraints.uy)
                        if (isBase) node.copy(restraints = baseRestraints) else node
                    }

                    val parsedStoryLoads = storyLoadsText
                        .split(',', ' ')
                        .mapNotNull { it.trim().toDoubleOrNull() }
                        .ifEmpty { listOf(distributedLoad) }

                    val nodeById = configuredNodes.associateBy { it.id }
                    val levels = configuredNodes.map { it.yM }.distinct().sorted().drop(1)

                    val weightedElements = elements.map { el ->
                        if (el.type != FrameElementType.BEAM) return@map el
                        val y = nodeById[el.startNodeId]?.yM ?: return@map el
                        val levelIndex = levels.indexOfFirst { abs(it - y) < 1e-4 }
                        if (levelIndex < 0) return@map el
                        val w = parsedStoryLoads.getOrElse(levelIndex) { parsedStoryLoads.last() }
                        el.copy(distributedLoadKnM = w)
                    }

                    frameNodes = configuredNodes
                    frameElements = weightedElements

                    val topLeftNodeId = "N_${stories}_0"
                    frameReport = FrameMatrixSolver.solve(
                        nodes = configuredNodes,
                        elements = weightedElements,
                        nodalLoads = listOf(NodalLoad(nodeId = topLeftNodeId, fxKn = fx)),
                        title = "إطار $stories طابق × $bays باكيات (${frameSupportType.name})"
                    )
                    errorMessage = null
                } catch (ex: Exception) {
                    errorMessage = ex.message ?: "حدث خطأ أثناء التحليل."
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("تحليل الإطار")
                }
                        errorMessage?.let { msg ->
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = msg,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        frameReport?.let { report ->
            FrameResultsDashboard(
                frameReport = report,
                nodes = frameNodes,
                elements = frameElements,
                onExportCsv = {
                    FrameCsvExporter.exportAndShare(
                        context = context,
                        report = report,
                        nodes = frameNodes,
                        elements = frameElements
                    )
                }
            )

            Button(
                onClick = {
                    val maxColAxial = report.elements
                        .filter { it.type == FrameElementType.COLUMN }
                        .maxOfOrNull { it.axialKn } ?: 0.0
                    val maxBeamMom = report.elements
                        .filter { it.type == FrameElementType.BEAM }
                        .maxOfOrNull { it.maxMomentKnM } ?: 0.0
                    val maxBaseMz = report.reactions.maxOfOrNull { abs(it.mzKnM) } ?: 0.0
                    val overCount = report.elements.count { it.designStatus == "OVER" }

                    savedScenarios = FrameScenarioStore.saveScenario(
                        context = context,
                        title = report.title,
                        supportType = frameSupportType.name,
                        stories = storiesText.toIntOrNull() ?: 1,
                        bays = baysText.toIntOrNull() ?: 1,
                        maxColAxialKn = maxColAxial,
                        maxBeamMomentKnM = maxBeamMom,
                        maxBaseMzKnM = maxBaseMz,
                        maxDriftRatio = report.maxDriftRatio,
                        overstressedCount = overCount
                    )
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("حفظ الحالة للمقارنة (FIXED / PINNED)")
            }
        }

        if (savedScenarios.isNotEmpty()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "مقارنة الحالات المحفوظة (${savedScenarios.size})",
                            fontWeight = FontWeight.Bold
                        )
                        TextButton(
                            onClick = {
                                FrameScenarioStore.clearAll(context)
                                savedScenarios = emptyList()
                            }
                        ) {
                            Text("مسح")
                        }
                    }
                    savedScenarios.forEach { s ->
                        Text(
                            text = "• ${s.title} | Mz_base=${String.format(Locale.US, "%.1f", s.maxBaseMzKnM)} | Drift=${String.format(Locale.US, "%.4f", s.maxDriftRatio)} | OVER=${s.overstressedCount}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }
}
