package com.structura.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.structura.app.analysis.BeamPresetFactory
import com.structura.app.design.BeamDesignReport
import com.structura.app.design.BeamDesignService
import com.structura.app.design.DesignCode
import com.structura.app.model.BeamNode
import com.structura.app.model.BeamSegment
import com.structura.app.model.FrameSection
import com.structura.app.model.Material
import com.structura.app.model.SegmentPointLoad

private enum class BeamSupportPreset(val label: String) {
    SIMPLY_SUPPORTED("بسيط"),
    CANTILEVER("كابولي"),
    OVERHANGING("متدلي"),
    FIXED_FIXED("مثبت الطرفين"),
    PROPPED_CANTILEVER("مثبت مفصلي"),
    CONTINUOUS_2_SPANS("مستمر (بحرين)")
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
                    StructuraBeamScreen()
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StructuraBeamScreen() {
    var selectedPreset by remember { mutableStateOf(BeamSupportPreset.SIMPLY_SUPPORTED) }
    var selectedCode by remember { mutableStateOf(DesignCode.ACI) }

    var lengthInput by remember { mutableStateOf("6.0") }
    var span2Input by remember { mutableStateOf("5.0") }
    var uniformLoadInput by remember { mutableStateOf("15.0") }
    var pointLoadInput by remember { mutableStateOf("40.0") }
    var pointLoadPosInput by remember { mutableStateOf("3.0") }

    var widthCmInput by remember { mutableStateOf("30") }
    var depthCmInput by remember { mutableStateOf("50") }
    var fcInput by remember { mutableStateOf("30") }
    var fyInput by remember { mutableStateOf("420") }

    var report by remember { mutableStateOf<BeamDesignReport?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val designService = remember { BeamDesignService() }

    fun calculate() {
        try {
            val l1 = lengthInput.toDoubleOrNull()?.takeIf { it > 0.0 }
                ?: error("أدخل طول بحر صحيحاً أكبر من الصفر.")
            val l2 = span2Input.toDoubleOrNull()?.takeIf { it > 0.0 }
                ?: error("أدخل طول البحر الثاني / البروز بشكل صحيح.")
            val w = uniformLoadInput.toDoubleOrNull()
                ?: error("أدخل الحمل الموزع بشكل صحيح.")
            val p = pointLoadInput.toDoubleOrNull() ?: 0.0
            val a = pointLoadPosInput.toDoubleOrNull() ?: 0.0

            val widthM = (widthCmInput.toDoubleOrNull()?.takeIf { it > 0.0 }
                ?: error("أدخل عرض المقطع بالسنتيمتر.")) / 100.0
            val depthM = (depthCmInput.toDoubleOrNull()?.takeIf { it > 0.0 }
                ?: error("أدخل عمق المقطع بالسنتيمتر.")) / 100.0
            val fc = fcInput.toDoubleOrNull()?.takeIf { it > 0.0 }
                ?: error("أدخل مقاومة الخرسانة fc/fck.")
            val fy = fyInput.toDoubleOrNull()?.takeIf { it > 0.0 }
                ?: error("أدخل مقاومة حديد التسليح fy.")

            val eKnM2 = 25_000_000.0
            val iM4 = (widthM * depthM * depthM * depthM) / 12.0

            val modelPair: Pair<List<BeamNode>, List<BeamSegment>> = when (selectedPreset) {
                BeamSupportPreset.SIMPLY_SUPPORTED ->
                    BeamPresetFactory.simplySupported(l1, w, eKnM2, iM4)
                BeamSupportPresetFactory.CANTILEVER ->
                    BeamPresetFactory.cantilever(l1, w, eKnM2, iM4)
                BeamSupportPresetFactory.OVERHANGING ->
                    BeamPresetFactory.overhanging(l1, l2, w, eKnM2, iM4)
                BeamSupportPresetFactory.FIXED_FIXED ->
                    BeamPresetFactory.fixedFixed(l1, w, eKnM2, iM4)
                BeamSupportPresetFactory.PROPPED_CANTILEVER ->
                    BeamPresetFactory.proppedCantilever(l1, w, eKnM2, iM4)
                BeamSupportPresetFactory.CONTINUOUS_2_SPANS ->
                    BeamPresetFactory.continuousTwoSpans(l1, l2, w, eKnM2, iM4)
            }

            val (nodes, baseSegments) = modelPair
            val segments = baseSegments.mapIndexed { index, seg ->
                if (index == 0 && p != 0.0) {
                    val clampedPos = a.coerceIn(0.0, seg.lengthM)
                    seg.copy(
                        pointLoads = listOf(
                            SegmentPointLoad(loadKn = p, distanceFromStartM = clampedPos)
                        )
                    )
                } else {
                    seg
                }
            }

            val material = Material(
                name = "Concrete",
                fckOrFc = fc,
                fy = fy,
                unitWeight = 25.0
            )
            val section = FrameSection(
                name = "B_${widthCmInput}x${depthCmInput}",
                width = widthM,
                depth = depthM,
                material = material
            )
            val sectionsMap = segments.associate { it.id to section }

            report = designService.analyzeAndDesign(
                nodes = nodes,
                segments = segments,
                sectionsBySegmentId = sectionsMap,
                designCode = selectedCode
            )
            errorMessage = null
        } catch (ex: Exception) {
            errorMessage = ex.message ?: "حدث خطأ أثناء التحليل والتصميم."
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Structura — تحليل وتصميم الأبيام",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )

        Text(text = "نظام الاستناد", fontWeight = FontWeight.SemiBold)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            BeamSupportPreset.entries.forEach { preset ->
                FilterChip(
                    selected = selectedPreset == preset,
                    onClick = { selectedPreset = preset },
                    label = { Text(preset.label) }
                )
            }
        }

        Text(text = "كود التصميم", fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DesignCode.entries.forEach { code ->
                FilterChip(
                    selected = selectedCode == code,
                    onClick = { selectedCode = code },
                    label = { Text(code.name) }
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = lengthInput,
                onValueChange = { lengthInput = it },
                label = { Text("طول البحر L1 (m)") },
                modifier = Modifier.weight(1f),
                singleLine = true
            )
            if (selectedPreset == BeamSupportPreset.OVERHANGING ||
                selectedPreset == BeamSupportPreset.CONTINUOUS_2_SPANS
            ) {
                OutlinedTextField(
                    value = span2Input,
                    onValueChange = { span2Input = it },
                    label = { Text("بحر 2 / بروز (m)") },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = uniformLoadInput,
                onValueChange = { uniformLoadInput = it },
                label = { Text("حمل موزع (kN/m)") },
                modifier = Modifier.weight(1f),
                singleLine = true
            )
            OutlinedTextField(
                value = pointLoadInput,
                onValueChange = { pointLoadInput = it },
                label = { Text("حمل مركز P (kN)") },
                modifier = Modifier.weight(1f),
                singleLine = true
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = pointLoadPosInput,
                onValueChange = { pointLoadPosInput = it },
                label = { Text("موقع الحمل a (m)") },
                modifier = Modifier.weight(1f),
                singleLine = true
            )
            OutlinedTextField(
                value = widthCmInput,
                onValueChange = { widthCmInput = it },
                label = { Text("العرض b (cm)") },
                modifier = Modifier.weight(1f),
                singleLine = true
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = depthCmInput,
                onValueChange = { depthCmInput = it },
                label = { Text("العمق h (cm)") },
                modifier = Modifier.weight(1f),
                singleLine = true
            )
            OutlinedTextField(
                value = fcInput,
                onValueChange = { fcInput = it },
                label = { Text("fc / fck (MPa)") },
                modifier = Modifier.weight(1f),
                singleLine = true
            )
            OutlinedTextField(
                value = fyInput,
                onValueChange = { fyInput = it },
                label = { Text("fy (MPa)") },
                modifier = Modifier.weight(1f),
                singleLine = true
            )
        }

        Button(
            onClick = { calculate() },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("تحليل وتصميم")
        }

        errorMessage?.let { err ->
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = err,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        report?.let { currentReport ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "التقرير — ${currentReport.designCode.name} (${currentReport.combination.name})",
                        fontWeight = FontWeight.Bold
                    )
                    currentReport.segments.forEach { seg ->
                        Text(
                            text = "القطعة ${seg.segmentId}: " +
                                "Mmax = ${"%.2f".format(seg.maxMomentKnM)} kN.m | " +
                                "Vmax = ${"%.2f".format(seg.maxShearKn)} kN",
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "الترخيم = ${"%.2f".format(seg.maxDeflectionMm)} mm " +
                                "(المسموح ${"%.2f".format(seg.allowableDeflectionMm)} mm) | " +
                                "As = ${"%.1f".format(seg.requiredAsMm2)} mm² | " +
                                "الحالة: ${seg.status}"
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                }
            }
        }
    }
}
