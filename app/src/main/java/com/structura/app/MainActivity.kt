package com.structura.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.horizontalScroll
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
import com.structura.app.analysis.LoadCombinationEngine
import com.structura.app.analysis.MultiComboAnalysisResult
import com.structura.app.export.FrameCsvExporter
import com.structura.app.export.FrameProjectStorage
import com.structura.app.model.BuildingGridConfig
import com.structura.app.model.FrameDesignReport
import com.structura.app.model.FrameElement
import com.structura.app.model.FrameElementType
import com.structura.app.model.FrameNode
import com.structura.app.model.FrameProjectSnapshot
import com.structura.app.model.FrameSection
import com.structura.app.model.Material
import com.structura.app.model.NodalLoad
import com.structura.app.model.NodeRestraints
import com.structura.app.model.ViewMode
import com.structura.app.ui.BuildingGridViewport
import com.structura.app.ui.FrameResultsDashboard
import java.io.File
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
    var lateralLoadText by remember { mutableStateOf("20.0") }

    var frameSupportType by remember { mutableStateOf(FrameSupportType.FIXED) }
    var viewMode by remember { mutableStateOf(ViewMode.ELEVATION) }

    var frameNodes by remember { mutableStateOf<List<FrameNode>>(emptyList()) }
    var frameElements by remember { mutableStateOf<List<FrameElement>>(emptyList()) }
    var frameReport by remember { mutableStateOf<FrameDesignReport?>(null) }
    var multiResult by remember { mutableStateOf<MultiComboAnalysisResult?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var showLoadDialog by remember { mutableStateOf(false) }
    var savedProjects by remember { mutableStateOf<List<File>>(emptyList()) }

    fun clearResults() {
        frameReport = null
        multiResult = null
        statusMessage = null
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
                label = { Text("حمل موزع (kN/m)") },
                modifier = Modifier.weight(1f),
                singleLine = true
            )
        }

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
                        ?: error("قيمة الحمل الموزع غير صالحة.")
                    val fx = lateralLoadText.toDoubleOrNull()
                        ?: error("قيمة الحمل الجانبي غير صالحة.")

                    val concreteMaterial = Material(
                        name = "Concrete C${fcMpa.toInt()}",
                        fckOrFc = fcMpa,
                        fy = 420.0,
                        unitWeight = 25.0
                    )

                    val colSection = FrameSection(
                        name = "COL_${colWidthM}x${colDepthM}",
                        width = colWidthM,
                        depth = colDepthM,
                        material = concreteMaterial
                    )
                    val beamSection = FrameSection(
                        name = "BEAM_${beamWidthM}x${beamDepthM}",
                        width = beamWidthM,
                        depth = beamDepthM,
                        material = concreteMaterial
                    )

                    val (rawNodes, elements) = FramePresetFactory.multiStoryFrame(
                        stories = stories,
                        bayWidthM = bayWidthM,
                        storyHeightM = storyHeightM,
                        bays = bays,
                        columnSection = colSection,
                        beamSection = beamSection,
                        beamLoadKnM = distributedLoad
                    )

                    val baseRestraints = when (frameSupportType) {
                        FrameSupportType.FIXED -> NodeRestraints(ux = true, uy = true, rz = true)
                        FrameSupportType.PINNED -> NodeRestraints(ux = true, uy = true, rz = false)
                    }

                    val configuredNodes = rawNodes.map { node ->
                        val isBase = abs(node.yM) < 1e-6 || (node.restraints.ux && node.restraints.uy)
                        if (isBase) node.copy(restraints = baseRestraints) else node
                    }

                    frameNodes = configuredNodes
                    frameElements = elements

                    val topLeftNodeId = "N_${stories}_0"
                    val title = "إطار $stories طابق × $bays باكيات"
                    frameReport = FrameMatrixSolver.solve(
                        nodes = configuredNodes,
                        elements = elements,
                        nodalLoads = listOf(NodalLoad(nodeId = topLeftNodeId, fxKn = fx)),
                        title = title
                    )

                    val gridX = (0..bays).map { "X${it + 1}" }
                    val elevations = (0..stories).map { it * storyHeightM }
                    val cases = LoadCombinationEngine.defaultCases(
                        distributedLoadKnM = distributedLoad,
                        topLateralFxKn = fx
                    )
                    val combos = LoadCombinationEngine.defaultCombinations()
                    multiResult = LoadCombinationEngine.solveAll(
                        nodes = configuredNodes,
                        baseElements = elements,
                        topLeftNodeId = topLeftNodeId,
                        cases = cases,
                        combinations = combos,
                        title = title
                    )
                    statusMessage = "Grid: ${gridX.first()}..${gridX.last()} | Elev: ${elevations.last()}m"
                    errorMessage = null
                } catch (ex: Exception) {
                    errorMessage = ex.message ?: "حدث خطأ أثناء التحليل."
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("تحليل الإطار")
                }
                        statusMessage?.let { msg ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Text(text = msg, modifier = Modifier.padding(12.dp))
            }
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

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = viewMode == ViewMode.ELEVATION,
                onClick = { viewMode = ViewMode.ELEVATION },
                label = { Text("Elevation") }
            )
            FilterChip(
                selected = viewMode == ViewMode.PLAN,
                onClick = { viewMode = ViewMode.PLAN },
                label = { Text("Plan") }
            )
            Button(
                onClick = {
                    val cases = LoadCombinationEngine.defaultCases(
                        distributedLoadKnM = distributedLoadText.toDoubleOrNull() ?: 18.0,
                        topLateralFxKn = lateralLoadText.toDoubleOrNull() ?: 20.0
                    )
                    val snapshot = FrameProjectSnapshot(
                        title = frameReport?.title ?: "Structura_Frame",
                        stories = storiesText.toIntOrNull() ?: 2,
                        bays = baysText.toIntOrNull() ?: 2,
                        storyHeightM = storyHeightText.toDoubleOrNull() ?: 3.2,
                        bayWidthM = bayWidthText.toDoubleOrNull() ?: 4.5,
                        nodes = frameNodes,
                        elements = frameElements,
                        loadCases = cases,
                        combinations = LoadCombinationEngine.defaultCombinations()
                    )
                    val file = FrameProjectStorage.saveJson(context, snapshot)
                    statusMessage = "تم حفظ المشروع: ${file.name}"
                }
            ) {
                Text("حفظ JSON")
            }
            OutlinedButton(
                onClick = {
                    savedProjects = FrameProjectStorage.listSavedProjects(context)
                    showLoadDialog = true
                }
            ) {
                Text("تحميل JSON")
            }
        }

        if (showLoadDialog) {
            AlertDialog(
                onDismissRequest = { showLoadDialog = false },
                title = { Text("المشاريع المحفوظة (JSON)") },
                text = {
                    if (savedProjects.isEmpty()) {
                        Text("لا توجد مشاريع محفوظة بعد.")
                    } else {
                        Column(
                            modifier = Modifier.verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            savedProjects.forEach { file ->
                                TextButton(
                                    onClick = {
                                        try {
                                            val snap = FrameProjectStorage.loadJson(file)
                                            storiesText = snap.stories.toString()
                                            baysText = snap.bays.toString()
                                            storyHeightText = snap.storyHeightM.toString()
                                            bayWidthText = snap.bayWidthM.toString()

                                            val firstCol = snap.elements.firstOrNull { it.type == FrameElementType.COLUMN }
                                            val firstBeam = snap.elements.firstOrNull { it.type == FrameElementType.BEAM }
                                            firstCol?.section?.let { sec ->
                                                colWidthText = sec.width.toString()
                                                colDepthText = sec.depth.toString()
                                                fcMpaText = sec.material.fckOrFc.toInt().toString()
                                            }
                                            firstBeam?.let { beam ->
                                                beamWidthText = beam.section.width.toString()
                                                beamDepthText = beam.section.depth.toString()
                                                distributedLoadText = beam.distributedLoadKnM.toString()
                                            }

                                            val eqCase = snap.loadCases.firstOrNull { it.id == "EQX" }
                                            if (eqCase != null) {
                                                lateralLoadText = eqCase.topLateralFxKn.toString()
                                            }

                                            val baseNode = snap.nodes.firstOrNull { abs(it.yM) < 1e-6 }
                                            frameSupportType = if (baseNode?.restraints?.rz == false) {
                                                FrameSupportType.PINNED
                                            } else {
                                                FrameSupportType.FIXED
                                            }

                                            frameNodes = snap.nodes
                                            frameElements = snap.elements

                                            val topLeftNodeId = "N_${snap.stories}_0"
                                            val fx = lateralLoadText.toDoubleOrNull() ?: 0.0
                                            frameReport = FrameMatrixSolver.solve(
                                                nodes = snap.nodes,
                                                elements = snap.elements,
                                                nodalLoads = listOf(NodalLoad(nodeId = topLeftNodeId, fxKn = fx)),
                                                title = snap.title
                                            )

                                            val cases = snap.loadCases.ifEmpty {
                                                LoadCombinationEngine.defaultCases(
                                                    distributedLoadKnM = distributedLoadText.toDoubleOrNull() ?: 18.0,
                                                    topLateralFxKn = fx
                                                )
                                            }
                                            val combos = snap.combinations.ifEmpty {
                                                LoadCombinationEngine.defaultCombinations()
                                            }
                                            multiResult = LoadCombinationEngine.solveAll(
                                                nodes = snap.nodes,
                                                baseElements = snap.elements,
                                                topLeftNodeId = topLeftNodeId,
                                                cases = cases,
                                                combinations = combos,
                                                title = snap.title
                                            )

                                            statusMessage = "تم تحميل المشروع: ${file.name}"
                                            errorMessage = null
                                        } catch (ex: Exception) {
                                            errorMessage = ex.message ?: "تعذر تحميل المشروع."
                                        } finally {
                                            showLoadDialog = false
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(text = file.nameWithoutExtension)
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showLoadDialog = false }) {
                        Text("إغلاق")
                    }
                }
            )
        }
                if (frameNodes.isNotEmpty()) {
            val storiesInt = storiesText.toIntOrNull()?.coerceAtLeast(1) ?: 2
            val baysInt = baysText.toIntOrNull()?.coerceAtLeast(1) ?: 2
            val hStory = storyHeightText.toDoubleOrNull() ?: 3.2
            BuildingGridViewport(
                viewMode = viewMode,
                grid = BuildingGridConfig(
                    gridXLabels = (0..baysInt).map { "X${it + 1}" },
                    gridYLabels = (0..storiesInt).map { "Y${it + 1}" },
                    storyElevationsM = (0..storiesInt).map { it * hStory }
                ),
                nodes = frameNodes,
                elements = frameElements
            )
        }

        multiResult?.let { env ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Envelope Summary (Combos: ${env.comboReports.size})",
                        fontWeight = FontWeight.Bold
                    )
                    env.envelopeElements.take(6).forEach { e ->
                        Text(
                            text = "${e.elementId}: M=${String.format(Locale.US, "%.2f", e.envMomentKnM)} kN.m (${e.governingCombo})"
                        )
                    }
                }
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
        }
    }
}
