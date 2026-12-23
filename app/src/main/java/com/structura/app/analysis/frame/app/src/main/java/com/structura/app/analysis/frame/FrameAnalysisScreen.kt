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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FrameAnalysisScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val controller = remember { FrameAnalysisController(context) }
    var uiState by remember { mutableStateOf(controller.loadInitialState()) }
    var showAddNode by remember { mutableStateOf(false) }
    var showAddElement by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val (next, csv) = controller.exportSelectedCaseCsv(uiState)
        uiState = next
        if (csv != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray(Charsets.UTF_8)) }
            }.onSuccess {
                scope.launch { snackbar.showSnackbar("تم حفظ ملف CSV") }
            }.onFailure {
                scope.launch { snackbar.showSnackbar("تعذر الحفظ: ${it.message}") }
            }
        }
    }

    val activeReport = uiState.reports[uiState.selectedCaseId]
    val nodes = uiState.project.nodes
    val elements = uiState.project.elements
    val loadCases = uiState.project.loadCases
    val mat = elements.firstOrNull()?.material
    val nodeLabels = remember(nodes) { nodes.associate { it.id to it.label } }
    val designReport = uiState.lastDesignReport ?: activeReport?.let {
        FrameDesignEngine.designReport(
            it,
            elements,
            mat?.fcPrimeMPa ?: 20.0,
            mat?.fyMPa ?: 400.0,
            mat?.fypMPa ?: 240.0
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = { TopAppBar(title = { Text("تحليل الإطار المستوي — Structura") }) },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { pad ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(pad)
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
                    loadCases.forEach { lc ->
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
                            csvLauncher.launch("structura_frame_${caseId}.csv")
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("تصدير CSV")
                    }
                }
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { showAddNode = true },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("+ عقدة جديدة")
                    }
                    OutlinedButton(
                        onClick = { showAddElement = true },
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
                        scope.launch { snackbar.showSnackbar("تمت استعادة القالب") }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("استعادة قالب التطبيق الأول (C20 / B1 / C1)")
                }
            }
            item {
                Text(
                    text = "اصطلاح الإشارات: Rz للأعلى موجب. ACI 318 (fc'=${fmt1(mat?.fcPrimeMPa ?: 20.0)}, fy=${fmt1(mat?.fyMPa ?: 400.0)}, fyt=${fmt1(mat?.fypMPa ?: 240.0)} MPa)",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            uiState.errorMessage?.let { err ->
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                        Text(
                            text = err,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
            if (activeReport != null) {
                item {
                    FrameGeometryCard(
                        nodes = nodes,
                        elements = elements,
                        selectedElementId = elements.firstOrNull { it.id == "B1-AB" || it.id == "BEAM_AB" }?.id
                    )
                }
                item { SummaryCard(activeReport) }
                item { FrameDiagramsCard(elements = elements, report = activeReport) }
                item {
                    Text(
                        text = "ردود أفعال المساند",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                items(activeReport.supportReactions.entries.toList(), key = { it.key }) { (id, rxn) ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("${nodeLabels[id] ?: "Node $id"} (#$id)", fontWeight = FontWeight.Medium)
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    text = "Rx=${fmt2(rxn[0])} | Rz=${fmt2(rxn[1])} | My=${fmt2(rxn[2])} kN·m",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                }
                item { EquilibriumCheckCard(reactions = activeReport.supportReactions) }
                                item {
                    Text(
                        text = "ملخص العناصر الداخلية",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                items(elements, key = { it.id }) { el ->
                    activeReport.elementResults[el.id]?.let { res ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "${el.label} (${el.section.name} ${el.section.widthCm.toInt()}×${el.section.depthCm.toInt()} cm)",
                                    fontWeight = FontWeight.Medium
                                )
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text(
                                        text = "Max |M|=${fmt2(res.maxMomentAbsKNm)} kN·m | Max |V|=${fmt2(res.maxShearAbsKNm)} kN",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                            }
                        }
                    }
                }
                if (designReport != null) {
                    item {
                        Text(
                            text = "التصميم والتدقيق (${designReport.loadCaseId})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    items(designReport.beamDesigns, key = { "b_${it.elementId}" }) { b ->
                        val containerColor = if (b.shearOk) {
                            MaterialTheme.colorScheme.surfaceVariant
                        } else {
                            MaterialTheme.colorScheme.errorContainer
                        }
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = containerColor)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("جائز ${b.label}", fontWeight = FontWeight.Bold)
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text(
                                        text = "M_top=${fmt2(b.topMomentKNm)} | M_bot=${fmt2(b.bottomMomentKNm)} kN·m | V=${fmt2(b.maxShearKN)} kN",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                                Text(b.notes, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                    items(designReport.columnDesigns, key = { "c_${it.elementId}" }) { c ->
                        val containerColor = if (c.isSafe) {
                            MaterialTheme.colorScheme.surfaceVariant
                        } else {
                            MaterialTheme.colorScheme.errorContainer
                        }
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = containerColor)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("عمود ${c.label} — ${if (c.isSafe) "آمن" else "تنبيه"}", fontWeight = FontWeight.Bold)
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text(
                                        text = "N=${fmt2(c.axialKN)} kN | M=${fmt2(c.momentKNm)} kN·m | e=${fmt1(c.eccentricityMm)} mm",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                                Text(c.notes, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
            uiState.lastCsvPreview?.takeIf { it.isNotBlank() }?.let { csv ->
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("معاينة آخر CSV", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                OutlinedButton(
                                    onClick = {
                                        val intent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/csv"
                                            putExtra(Intent.EXTRA_TEXT, csv)
                                        }
                                        context.startActivity(Intent.createChooser(intent, "مشاركة CSV"))
                                    }
                                ) {
                                    Text("مشاركة")
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = csv.take(900),
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddNode) {
        AddNodeDialog(onDismiss = { showAddNode = false }) { label, x, z, ux, uz, ry ->
            uiState = controller.addNode(uiState, label, x, z, ux, uz, ry)
            showAddNode = false
            scope.launch { snackbar.showSnackbar("تمت إضافة العقدة") }
        }
    }
    if (showAddElement) {
        AddElementDialog(nodes = nodes, onDismiss = { showAddElement = false }) { label, sId, eId, role, w, h ->
            uiState = controller.addElement(uiState, label, sId, eId, role, w, h)
            showAddElement = false
            scope.launch { snackbar.showSnackbar("تمت إضافة العنصر") }
        }
    }
}
@Composable
private fun AddNodeDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, Double, Double, Boolean, Boolean, Boolean) -> Unit
) {
    var label by remember { mutableStateOf("") }
    var x by remember { mutableStateOf("0.0") }
    var z by remember { mutableStateOf("5.0") }
    var rx by remember { mutableStateOf(false) }
    var rz by remember { mutableStateOf(false) }
    var ry by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("إضافة عقدة جديدة") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text("الاسم") }, singleLine = true)
                OutlinedTextField(value = x, onValueChange = { x = it }, label = { Text("X (m)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                OutlinedTextField(value = z, onValueChange = { z = it }, label = { Text("Z (m)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = rx, onCheckedChange = { rx = it }); Text("Ux")
                    Checkbox(checked = rz, onCheckedChange = { rz = it }); Text("Uz")
                    Checkbox(checked = ry, onCheckedChange = { ry = it }); Text("Ry")
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(label, x.toDoubleOrNull() ?: 0.0, z.toDoubleOrNull() ?: 0.0, rx, rz, ry) }) {
                Text("إضافة")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@Composable
private fun AddElementDialog(
    nodes: List<FrameNode2D>,
    onDismiss: () -> Unit,
    onConfirm: (String, Int, Int, FrameElementRole, Double, Double) -> Unit
) {
    var label by remember { mutableStateOf("") }
    var role by remember { mutableStateOf(FrameElementRole.BEAM) }
    var w by remember { mutableStateOf("30") }
    var h by remember { mutableStateOf("60") }
    var startId by remember(nodes) { mutableIntStateOf(nodes.firstOrNull()?.id ?: 1) }
    var endId by remember(nodes) { mutableIntStateOf(nodes.getOrNull(1)?.id ?: nodes.firstOrNull()?.id ?: 2) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("إضافة عنصر جديد") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text("الاسم") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = role == FrameElementRole.BEAM, onClick = { role = FrameElementRole.BEAM }, label = { Text("BEAM") })
                    FilterChip(selected = role == FrameElementRole.COLUMN, onClick = { role = FrameElementRole.COLUMN }, label = { Text("COLUMN") })
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    nodes.forEach { n -> FilterChip(selected = startId == n.id, onClick = { startId = n.id }, label = { Text("S:${n.label}") }) }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    nodes.forEach { n -> FilterChip(selected = endId == n.id, onClick = { endId = n.id }, label = { Text("E:${n.label}") }) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = w, onValueChange = { w = it }, label = { Text("b (cm)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = h, onValueChange = { h = it }, label = { Text("h (cm)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        label,
                        startId,
                        endId,
                        role,
                        w.toDoubleOrNull()?.coerceAtLeast(10.0) ?: 30.0,
                        h.toDoubleOrNull()?.coerceAtLeast(10.0) ?: 60.0
                    )
                }
            ) {
                Text("إضافة")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@Composable
private fun SummaryCard(report: FrameAnalysisReport) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = "حالة التحميل: ${report.loadCaseName} (${report.loadCaseId})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "أقصى عزم في الجائز:",
                style = MaterialTheme.typography.bodyMedium
            )
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                    text = "M_max = ${fmt2(report.maxBeamMomentKNm)} kN·m   @   x = ${fmt2(report.maxBeamMomentStationM)} m",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun EquilibriumCheckCard(
    reactions: Map<Int, DoubleArray>,
    modifier: Modifier = Modifier
) {
    val sumRx = reactions.values.sumOf { it.getOrElse(0) { 0.0 } }
    val sumRz = reactions.values.sumOf { it.getOrElse(1) { 0.0 } }
    val isBalancedX = abs(sumRx) < 1e-2

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (isBalancedX) Color(0xFFE8F5E9) else Color(0xFFFFEBEE)
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = if (isBalancedX) "فحص الاتزان الأفقي: متزن ✓" else "فحص الاتزان الأفقي: راجع الأحمال/المساند",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = if (isBalancedX) Color(0xFF2E7D32) else Color(0xFFC62828)
            )
            Spacer(modifier = Modifier.height(4.dp))
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                    text = "ΣRx = ${fmt2(sumRx)} kN   |   ΣRz = ${fmt2(sumRz)} kN",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.DarkGray
                )
            }
        }
    }
}

private fun fmt1(v: Double): String = String.format(Locale.US, "%.1f", v)
private fun fmt2(v: Double): String = String.format(Locale.US, "%.2f", v)
