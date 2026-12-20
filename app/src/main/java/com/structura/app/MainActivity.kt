package com.structura.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.structura.app.analysis.BeamPresetFactory
import com.structura.app.analysis.FrameMatrixSolver
import com.structura.app.analysis.FramePresetFactory
import com.structura.app.design.BeamDesignReport
import com.structura.app.design.BeamDesignService
import com.structura.app.design.DesignCode
import com.structura.app.export.BeamCsvExporter
import com.structura.app.export.FrameCsvExporter
import com.structura.app.model.BeamNode
import com.structura.app.model.BeamSegment
import com.structura.app.model.FrameDesignReport
import com.structura.app.model.FrameElement
import com.structura.app.model.FrameNode
import com.structura.app.model.FrameSection
import com.structura.app.model.Material
import com.structura.app.model.NodalLoad
import com.structura.app.model.SegmentPointLoad
import com.structura.app.ui.FrameResultsDashboard
import java.util.Locale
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

    var analysisMode by remember { mutableStateOf("BEAMS") }

    var selectedPreset by remember {
        mutableStateOf(BeamSupportPreset.SIMPLY_SUPPORTED)
    }

    var selectedCode by remember {
        mutableStateOf(DesignCode.ACI)
    }

    var lengthInput by remember { mutableStateOf("6.0") }
    var span2Input by remember { mutableStateOf("5.0") }

    var uniformLoadInput by remember { mutableStateOf("15.0") }
    var pointLoadInput by remember { mutableStateOf("40.0") }
    var pointLoadPosInput by remember { mutableStateOf("3.0") }

    var widthCmInput by remember { mutableStateOf("30") }
    var depthCmInput by remember { mutableStateOf("50") }

    var fcInput by remember { mutableStateOf("30") }
    var fyInput by remember { mutableStateOf("420") }

    // مدخلات الإطارات متعددة الطوابق والأحمال الموزعة المكافئة
    var storiesInput by remember { mutableStateOf("2") }
    var baysInput by remember { mutableStateOf("1") }
    var bayWidthInput by remember { mutableStateOf("6.0") }
    var columnHeightInput by remember { mutableStateOf("3.5") }
    var beamLoadInput by remember { mutableStateOf("15.0") }
    var lateralLoadInput by remember { mutableStateOf("20.0") }
    var frameReport by remember { mutableStateOf<FrameDesignReport?>(null) }
    var frameNodes by remember { mutableStateOf<List<FrameNode>>(emptyList()) }
    var frameElements by remember { mutableStateOf<List<FrameElement>>(emptyList()) }

    var report by remember {
        mutableStateOf<BeamDesignReport?>(null)
    }

    var errorMessage by remember {
        mutableStateOf<String?>(null)
    }

    val designService = remember {
        BeamDesignService()
    }

    val context = LocalContext.current

    fun clearResults() {
        report = null
        frameReport = null
        frameNodes = emptyList()
        frameElements = emptyList()
        errorMessage = null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {

        Text(
            text = "STRUCTURA",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = analysisMode == "BEAMS",
                onClick = {
                    analysisMode = "BEAMS"
                    clearResults()
                },
                label = { Text("الكمرات") }
            )
            FilterChip(
                selected = analysisMode == "FRAMES",
                onClick = {
                    analysisMode = "FRAMES"
                    clearResults()
                },
                label = { Text("الإطارات") }
            )
        }

        HorizontalDivider()
                if (analysisMode == "BEAMS") {
            Text(
                text = "تحليل وتصميم الكمرات الخرسانية",
                style = MaterialTheme.typography.titleMedium
            )

            Text(text = "1- نظام الاستناد", fontWeight = FontWeight.Bold)

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                BeamSupportPreset.entries.forEach { preset ->
                    FilterChip(
                        selected = selectedPreset == preset,
                        onClick = {
                            selectedPreset = preset
                            clearResults()
                        },
                        label = { Text(preset.label) }
                    )
                }
            }

            HorizontalDivider()

            Text(text = "2- كود التصميم", fontWeight = FontWeight.Bold)

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DesignCode.entries.forEach { code ->
                    FilterChip(
                        selected = selectedCode == code,
                        onClick = {
                            selectedCode = code
                            clearResults()
                        },
                        label = { Text(code.name) }
                    )
                }
            }

            HorizontalDivider()

            Text(text = "3- أبعاد الكمرات", fontWeight = FontWeight.Bold)

            NumberInput(
                label = "عرض المقطع b (cm)",
                value = widthCmInput,
                onValueChange = { widthCmInput = it; clearResults() }
            )

            NumberInput(
                label = "عمق المقطع h (cm)",
                value = depthCmInput,
                onValueChange = { depthCmInput = it; clearResults() }
            )

            HorizontalDivider()

            Text(text = "4- أطوال البحور", fontWeight = FontWeight.Bold)

            NumberInput(
                label = "طول البحر الأول L1 (m)",
                value = lengthInput,
                onValueChange = { lengthInput = it; clearResults() }
            )

            NumberInput(
                label = "طول البحر الثاني أو البروز L2 (m)",
                value = span2Input,
                onValueChange = { span2Input = it; clearResults() }
            )

            HorizontalDivider()

            Text(text = "5- الأحمال", fontWeight = FontWeight.Bold)

            NumberInput(
                label = "الحمل الموزع w (kN/m)",
                value = uniformLoadInput,
                onValueChange = { uniformLoadInput = it; clearResults() }
            )

            NumberInput(
                label = "الحمل المركز P (kN)",
                value = pointLoadInput,
                onValueChange = { pointLoadInput = it; clearResults() }
            )

            NumberInput(
                label = "موقع الحمل المركز من بداية القطعة الأولى (m)",
                value = pointLoadPosInput,
                onValueChange = { pointLoadPosInput = it; clearResults() }
            )

            HorizontalDivider()

            Text(text = "6- خصائص المواد", fontWeight = FontWeight.Bold)

            NumberInput(
                label = "مقاومة الخرسانة fc (MPa)",
                value = fcInput,
                onValueChange = { fcInput = it; clearResults() }
            )

            NumberInput(
                label = "مقاومة الحديد fy (MPa)",
                value = fyInput,
                onValueChange = { fyInput = it; clearResults() }
            )

            Button(
                onClick = {
                    try {
                        val l1 = lengthInput.toDoubleOrNull()?.takeIf { it > 0.0 }
                            ?: error("أدخل طول البحر الأول بصورة صحيحة.")
                        val l2 = span2Input.toDoubleOrNull()?.takeIf { it > 0.0 }
                            ?: error("أدخل طول البحر الثاني أو البروز.")
                        val w = uniformLoadInput.toDoubleOrNull()?.takeIf { it >= 0.0 }
                            ?: error("قيمة الحمل الموزع غير صحيحة.")
                        val p = pointLoadInput.toDoubleOrNull()?.takeIf { it >= 0.0 }
                            ?: error("قيمة الحمل المركز غير صحيحة.")
                        val a = pointLoadPosInput.toDoubleOrNull()
                            ?: error("أدخل موقع الحمل المركز.")
                        val widthM = (widthCmInput.toDoubleOrNull()?.takeIf { it > 0.0 }
                            ?: error("عرض المقطع غير صحيح.")) / 100.0
                        val depthM = (depthCmInput.toDoubleOrNull()?.takeIf { it > 0.0 }
                            ?: error("عمق المقطع غير صحيح.")) / 100.0
                        val fc = fcInput.toDoubleOrNull()?.takeIf { it > 0.0 }
                            ?: error("مقاومة الخرسانة غير صحيحة.")
                        val fy = fyInput.toDoubleOrNull()?.takeIf { it > 0.0 }
                            ?: error("مقاومة الحديد غير صحيحة.")

                        val eKnM2 = 25_000_000.0
                        val iM4 = (widthM * depthM * depthM * depthM) / 12.0

                        val modelPair: Pair<List<BeamNode>, List<BeamSegment>> =
                            when (selectedPreset) {
                                BeamSupportPreset.SIMPLY_SUPPORTED ->
                                    BeamPresetFactory.simplySupported(l1, w, eKnM2, iM4)
                                BeamSupportPreset.CANTILEVER ->
                                    BeamPresetFactory.cantilever(l1, w, eKnM2, iM4)
                                BeamSupportPreset.OVERHANGING ->
                                    BeamPresetFactory.overhanging(l1, l2, w, eKnM2, iM4)
                                BeamSupportPreset.FIXED_FIXED ->
                                    BeamPresetFactory.fixedFixed(l1, w, eKnM2, iM4)
                                BeamSupportPreset.PROPPED_CANTILEVER ->
                                    BeamPresetFactory.proppedCantilever(l1, w, eKnM2, iM4)
                                BeamSupportPreset.CONTINUOUS_2_SPANS ->
                                    BeamPresetFactory.continuousTwoSpans(l1, l2, w, eKnM2, iM4)
                            }

                        val (nodes, baseSegments) = modelPair
                        require(baseSegments.isNotEmpty()) { "لم يتم إنشاء أي قطعة للكمرة." }

                        if (p > 0.0) {
                            require(a >= 0.0 && a <= baseSegments[0].lengthM) {
                                "موقع الحمل المركز يجب أن يكون داخل القطعة الأولى."
                            }
                        }

                        val segments = baseSegments.mapIndexed { index, seg ->
                            if (index == 0 && p > 0.0) {
                                seg.copy(
                                    pointLoads = listOf(
                                        SegmentPointLoad(loadKn = p, distanceFromStartM = a)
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
                        report = null
                        errorMessage = ex.message ?: "حدث خطأ أثناء التحليل والتصميم."
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("تحليل وتصميم الكمرة")
            }
            report?.let { currentReport ->
                HorizontalDivider()
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "تقرير STRUCTURA",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(text = "كود التصميم: ${currentReport.designCode.name}")
                        Text(text = "تركيبة الأحمال: ${currentReport.combination.name}")
                        HorizontalDivider()

                        currentReport.segments.forEach { seg ->
                            Text(text = "القطعة رقم ${seg.segmentId}", fontWeight = FontWeight.Bold)
                            Text(text = "أقصى عزم Mmax = ${String.format(Locale.US, "%.2f", seg.maxMomentKnM)} kN.m")
                            Text(text = "أقصى قص Vmax = ${String.format(Locale.US, "%.2f", seg.maxShearKn)} kN")
                            Text(text = "الترخيم = ${String.format(Locale.US, "%.2f", seg.maxDeflectionMm)} mm")
                            Text(text = "الترخيم المسموح = ${String.format(Locale.US, "%.2f", seg.allowableDeflectionMm)} mm")
                            Text(text = "مساحة حديد التسليح المطلوبة As = ${String.format(Locale.US, "%.1f", seg.requiredAsMm2)} mm²")
                            Text(text = "حالة التصميم: ${seg.status}", fontWeight = FontWeight.Bold)
                            HorizontalDivider()
                        }

                        Button(
                            onClick = {
                                try {
                                    BeamCsvExporter.exportAndShare(context, currentReport)
                                } catch (ex: Exception) {
                                    errorMessage = ex.message ?: "تعذر تصدير التقرير."
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("تصدير التقرير CSV")
                        }
                    }
                }
            }
        } else {
                                Text(
                text = "تحليل الإطارات المستوية متعددة الطوابق (أعمدة + كمرات)",
                style = MaterialTheme.typography.titleMedium
            )

            NumberInput(
                label = "عدد الطوابق",
                value = storiesInput,
                onValueChange = { storiesInput = it; clearResults() }
            )

            NumberInput(
                label = "عدد الباكيات",
                value = baysInput,
                onValueChange = { baysInput = it; clearResults() }
            )

            NumberInput(
                label = "عرض الباكية (m)",
                value = bayWidthInput,
                onValueChange = { bayWidthInput = it; clearResults() }
            )

            NumberInput(
                label = "ارتفاع الطابق (m)",
                value = columnHeightInput,
                onValueChange = { columnHeightInput = it; clearResults() }
            )

            NumberInput(
                label = "حمل موزع على الكمرات w (kN/m)",
                value = beamLoadInput,
                onValueChange = { beamLoadInput = it; clearResults() }
            )

            NumberInput(
                label = "حمل جانبي عند العقدة العلوية اليسرى Fx (kN)",
                value = lateralLoadInput,
                onValueChange = { lateralLoadInput = it; clearResults() }
            )

            NumberInput(
                label = "عرض المقطع b (cm)",
                value = widthCmInput,
                onValueChange = { widthCmInput = it; clearResults() }
            )

            NumberInput(
                label = "عمق المقطع h (cm)",
                value = depthCmInput,
                onValueChange = { depthCmInput = it; clearResults() }
            )

            NumberInput(
                label = "مقاومة الخرسانة fc (MPa)",
                value = fcInput,
                onValueChange = { fcInput = it; clearResults() }
            )

            NumberInput(
                label = "مقاومة الحديد fy (MPa)",
                value = fyInput,
                onValueChange = { fyInput = it; clearResults() }
            )

            Button(
                onClick = {
                    try {
                        val stories = storiesInput.toIntOrNull()?.takeIf { it > 0 }
                            ?: error("أدخل عدد الطوابق بصورة صحيحة.")
                        val bays = baysInput.toIntOrNull()?.takeIf { it > 0 }
                            ?: error("أدخل عدد الباكيات بصورة صحيحة.")
                        val bayW = bayWidthInput.toDoubleOrNull()?.takeIf { it > 0.0 }
                            ?: error("أدخل عرض الباكية بصورة صحيحة.")
                        val colH = columnHeightInput.toDoubleOrNull()?.takeIf { it > 0.0 }
                            ?: error("أدخل ارتفاع الطابق بصورة صحيحة.")
                        val wBeam = beamLoadInput.toDoubleOrNull()
                            ?: error("أدخل الحمل الموزع على الكمرات بصورة صحيحة.")
                        val fx = lateralLoadInput.toDoubleOrNull()
                            ?: error("أدخل الحمل الجانبي بصورة صحيحة.")
                        val widthM = (widthCmInput.toDoubleOrNull()?.takeIf { it > 0.0 }
                            ?: error("عرض المقطع غير صحيح.")) / 100.0
                        val depthM = (depthCmInput.toDoubleOrNull()?.takeIf { it > 0.0 }
                            ?: error("عمق المقطع غير صحيح.")) / 100.0
                        val fc = fcInput.toDoubleOrNull()?.takeIf { it > 0.0 }
                            ?: error("مقاومة الخرسانة غير صحيحة.")
                        val fy = fyInput.toDoubleOrNull()?.takeIf { it > 0.0 }
                            ?: error("مقاومة الحديد غير صحيحة.")

                        val material = Material(
                            name = "Concrete",
                            fckOrFc = fc,
                            fy = fy,
                            unitWeight = 25.0
                        )
                        val section = FrameSection(
                            name = "F_${widthCmInput}x${depthCmInput}",
                            width = widthM,
                            depth = depthM,
                            material = material
                        )

                        val (nodes, elements) = FramePresetFactory.multiStoryFrame(
                            stories = stories,
                            bays = bays,
                            bayWidthM = bayW,
                            storyHeightM = colH,
                            columnSection = section,
                            beamSection = section,
                            beamLoadKnM = wBeam
                        )

                        frameNodes = nodes
                        frameElements = elements

                        val topLeftNodeId = "N_${stories}_0"
                        frameReport = FrameMatrixSolver.solve(
                            nodes = nodes,
                            elements = elements,
                            nodalLoads = listOf(NodalLoad(nodeId = topLeftNodeId, fxKn = fx)),
                            title = "إطار $stories طابق × $bays باكيات"
                        )
                        errorMessage = null
                    } catch (ex: Exception) {
                        frameReport = null
                        frameNodes = emptyList()
                        frameElements = emptyList()
                        errorMessage = ex.message ?: "حدث خطأ أثناء تحليل الإطار."
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("تحليل الإطار")
            }

            frameReport?.let { currentFrame ->
                HorizontalDivider()
                FrameResultsDashboard(
                    frameReport = currentFrame,
                    nodes = frameNodes,
                    elements = frameElements,
                    onExportCsv = {
                        try {
                            FrameCsvExporter.exportAndShare(
                                context = context,
                                report = currentFrame,
                                nodes = frameNodes,
                                elements = frameElements
                            )
                        } catch (ex: Exception) {
                            errorMessage = ex.message ?: "تعذر تصدير تقرير الإطار CSV."
                        }
                    }
                )
            }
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
    }
}

@Composable
private fun NumberInput(
    label: String,
    value: String,
    onValueChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Decimal
        )
    )
}
