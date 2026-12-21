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
import com.structura.app.ui.FrameResultsDashboard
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

    var frameNodes by remember { mutableStateOf<List<FrameNode>>(emptyList()) }
    var frameElements by remember { mutableStateOf<List<FrameElement>>(emptyList()) }
    var frameReport by remember { mutableStateOf<FrameDesignReport?>(null) }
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

                    val concreteMaterial = MaterialSpec(fckOrFc = fcMpa)

                    val colSection = FrameSection(
                        width = colWidthM,
                        depth = colDepthM,
                        material = concreteMaterial
                    )
                    val beamSection = FrameSection(
                        width = beamWidthM,
                        depth = beamDepthM,
                        material = concreteMaterial
                    )

                    val (rawNodes, rawElements) = FramePresetFactory.multiStoryFrame(
                        stories = stories,
                        bays = bays,
                        storyHeightM = storyHeightM,
                        bayWidthM = bayWidthM,
                        columnSection = colSection,
                        beamSection = beamSection
                    )

                    val elements = rawElements.map { el ->
                        if (el.type == FrameElementType.BEAM) {
                            el.copy(distributedLoadKnM = distributedLoad)
                        } else {
                            el
                        }
                    }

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
                    frameReport = FrameMatrixSolver.solve(
                        nodes = configuredNodes,
                        elements = elements,
                        nodalLoads = listOf(NodalLoad(nodeId = topLeftNodeId, fxKn = fx)),
                        title = "إطار $stories طابق × $bays باكيات"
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
        }
    }
}
