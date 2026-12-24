package com.structura.app.analysis.frame

import com.structura.app.model.BeamAnalysisResult
import com.structura.app.model.FrameElement
import com.structura.app.model.FrameElementType
import com.structura.app.model.FrameNode
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max

data class WorkflowStepSummary(
    val stepNumber: Int,
    val title: String,
    val details: String,
    val status: String = "OK"
)

data class FrameWorkflowMetrics(
    val nodeCount: Int,
    val columnCount: Int,
    val beamCount: Int,
    val restrainedNodeCount: Int,
    val spanXM: Double,
    val heightYM: Double,
    val totalDistributedLoadKnM: Double,
    val totalReactionRzKn: Double,
    val maxAbsReactionRzKn: Double,
    val maxAbsReactionMyKnM: Double,
    val maxAbsShearKn: Double,
    val maxAbsMomentKnM: Double,
    val maxAbsDeflectionMm: Double,
    val governingElementId: String?
)

data class FrameWorkflowReport(
    val activeCaseName: String,
    val steps: List<WorkflowStepSummary>,
    val metrics: FrameWorkflowMetrics
)

object FrameWorkflowBuilder {

    fun build(
        nodes: List<FrameNode>,
        elements: List<FrameElement>,
        report: BeamAnalysisResult?,
        activeCaseName: String
    ): FrameWorkflowReport {
        val nodeById = nodes.associateBy { it.id }

        val columns = elements.filter { it.type == FrameElementType.COLUMN }
        val beams = elements.filter { it.type == FrameElementType.BEAM }

        val restrainedNodes = nodes.filter { n ->
            n.restraints.ux || n.restraints.uy || n.restraints.rz
        }

        val minX = nodes.minOfOrNull { it.xM } ?: 0.0
        val maxX = nodes.maxOfOrNull { it.xM } ?: 0.0
        val minY = nodes.minOfOrNull { it.yM } ?: 0.0
        val maxY = nodes.maxOfOrNull { it.yM } ?: 0.0
        val spanXM = max(0.0, maxX - minX)
        val heightYM = max(0.0, maxY - minY)

        val totalDistributedLoadKnM = elements.sumOf { it.distributedLoadKnM }

        val sectionSummaries = elements.map { el ->
            val roleAr = when (el.type) {
                FrameElementType.COLUMN -> "عمود"
                FrameElementType.BEAM -> "كمرة"
            }
            val bCm = el.section.width * 100.0
            val hCm = el.section.depth * 100.0
            val n1 = nodeById[el.startNodeId]
            val n2 = nodeById[el.endNodeId]
            val lengthM = if (n1 != null && n2 != null) {
                hypot(n2.xM - n1.xM, n2.yM - n1.yM)
            } else {
                0.0
            }
            "${el.id}[$roleAr L=${fmt(lengthM)}m ${fmtInt(bCm)}x${fmtInt(hCm)}cm w=${fmt(el.section.material.unitWeight)}]"
        }

        val restraintSummaries = restrainedNodes.map { node ->
            val flags = buildList {
                if (node.restraints.ux) add("Ux")
                if (node.restraints.uy) add("Uy")
                if (node.restraints.rz) add("Rz")
            }.joinToString("+")
            "${node.id}($flags @ ${fmt(node.xM)},${fmt(node.yM)})"
        }

        val reactions = report?.reactions.orEmpty()
        val totalReactionRzKn = reactions.sumOf { it.forceZKn }
        val maxAbsReactionRzKn = reactions.maxOfOrNull { abs(it.forceZKn) } ?: 0.0
        val maxAbsReactionMyKnM = reactions.maxOfOrNull { abs(it.momentYKnM) } ?: 0.0

        val reactionSummaries = if (reactions.isEmpty()) {
            "لا توجد ردود أفعال بعد"
        } else {
            reactions.joinToString(" | ") { r ->
                "${r.nodeId}: Rz=${fmt(r.forceZKn)} kN, My=${fmt(r.momentYKnM)} kN·m"
            }
        }

        val segmentResults = report?.segmentResults.orEmpty()
        var maxAbsShearKn = 0.0
        var maxAbsMomentKnM = 0.0
        var maxAbsDeflectionM = 0.0
        var governingElementId: String? = null

        val elementById = elements.associateBy { it.id }

        for (seg in segmentResults) {
            val segMaxShear = seg.stations.maxOfOrNull { abs(it.shearKn) } ?: 0.0
            val segMaxMoment = seg.stations.maxOfOrNull { abs(it.momentKnM) } ?: 0.0
            val segMaxDefl = seg.stations.maxOfOrNull { abs(it.deflectionM) } ?: 0.0

            if (segMaxMoment > maxAbsMomentKnM) {
                maxAbsMomentKnM = segMaxMoment
                governingElementId = elementById[seg.segmentId]?.id ?: seg.segmentId
            }
            if (segMaxShear > maxAbsShearKn) {
                maxAbsShearKn = segMaxShear
                if (governingElementId == null) {
                    governingElementId = elementById[seg.segmentId]?.id ?: seg.segmentId
                }
            }
            if (segMaxDefl > maxAbsDeflectionM) {
                maxAbsDeflectionM = segMaxDefl
            }
        }

        val maxDisplacementUzMm = report?.displacementsUzM?.values
            ?.maxOfOrNull { abs(it) * 1000.0 }
            ?: 0.0
        val maxAbsDeflectionMm = max(maxAbsDeflectionM * 1000.0, maxDisplacementUzMm)

        val maxRotationRyMrad = report?.rotationsRyRad?.values
            ?.maxOfOrNull { abs(it) * 1000.0 }
            ?: 0.0

        val equilibriumDiffKn = abs(totalReactionRzKn - totalDistributedLoadKnM * spanXM)
        val equilibriumStatus = when {
            report == null -> "PENDING"
            equilibriumDiffKn <= 0.5 -> "OK"
            else -> "CHECK"
        }

        val metrics = FrameWorkflowMetrics(
            nodeCount = nodes.size,
            columnCount = columns.size,
            beamCount = beams.size,
            restrainedNodeCount = restrainedNodes.size,
            spanXM = spanXM,
            heightYM = heightYM,
            totalDistributedLoadKnM = totalDistributedLoadKnM,
            totalReactionRzKn = totalReactionRzKn,
            maxAbsReactionRzKn = maxAbsReactionRzKn,
            maxAbsReactionMyKnM = maxAbsReactionMyKnM,
            maxAbsShearKn = maxAbsShearKn,
            maxAbsMomentKnM = maxAbsMomentKnM,
            maxAbsDeflectionMm = maxAbsDeflectionMm,
            governingElementId = governingElementId
        )

        val steps = listOf(
            WorkflowStepSummary(
                stepNumber = 1,
                title = "حالة التحميل النشطة",
                details = "الحالة: $activeCaseName | اصطلاح الإشارات: Rz للأعلى موجب",
                status = "OK"
            ),
            WorkflowStepSummary(
                stepNumber = 2,
                title = "العقد والإحداثيات",
                details = "العدد=${nodes.size} | النطاق X: ${fmt(minX)}..${fmt(maxX)} m (امتداد ${fmt(spanXM)} m) | النطاق Y: ${fmt(minY)}..${fmt(maxY)} m (ارتفاع ${fmt(heightYM)} m)",
                status = if (nodes.isEmpty()) "WARN" else "OK"
            ),
            WorkflowStepSummary(
                stepNumber = 3,
                title = "الركائز والقيود",
                details = if (restraintSummaries.isEmpty()) {
                    "لا توجد قيود معرفة"
                } else {
                    "مقيدة=${restrainedNodes.size}: ${restraintSummaries.joinToString(" | ")}"
                },
                status = if (restrainedNodes.isEmpty()) "WARN" else "OK"
            ),
            WorkflowStepSummary(
                stepNumber = 4,
                title = "العناصر والقطاعات",
                details = "أعمدة=${columns.size}, كمرات=${beams.size} | ${
                    if (sectionSummaries.isEmpty()) "لا توجد عناصر" else sectionSummaries.joinToString(" | ")
                }",
                status = if (elements.isEmpty()) "WARN" else "OK"
            ),
            WorkflowStepSummary(
                stepNumber = 5,
                title = "الأحمال الموزعة",
                details = "مجموع الأحمال الموزعة=${fmt(totalDistributedLoadKnM)} kN/m",
                status = "OK"
            ),
            WorkflowStepSummary(
                stepNumber = 6,
                title = "ردود الأفعال",
                details = "$reactionSummaries | أقصى Rz=${fmt(maxAbsReactionRzKn)} kN | أقصى My=${fmt(maxAbsReactionMyKnM)} kN·m",
                status = if (report == null) "PENDING" else "OK"
            ),
            WorkflowStepSummary(
                stepNumber = 7,
                title = "القص الأقصى (V)",
                details = "|V|max = ${fmt(maxAbsShearKn)} kN",
                status = if (report == null) "PENDING" else "OK"
            ),
            WorkflowStepSummary(
                stepNumber = 8,
                title = "العزم الأقصى (M)",
                details = "|M|max = ${fmt(maxAbsMomentKnM)} kN·m | العنصر الحاكم=${governingElementId ?: "-"}",
                status = if (report == null) "PENDING" else "OK"
            ),
            WorkflowStepSummary(
                stepNumber = 9,
                title = "الانتقالات والدورانات",
                details = "أقصى ترخيم=|uz|=${fmt(maxAbsDeflectionMm)} mm | أقصى دوران=|ry|=${fmt(maxRotationRyMrad)} mrad",
                status = if (report == null) "PENDING" else "OK"
            ),
            WorkflowStepSummary(
                stepNumber = 10,
                title = "التحقق من الاتزان والتقرير",
                details = if (report == null) {
                    "بانتظار تشغيل التحليل"
                } else {
                    "مجموع Rz=${fmt(totalReactionRzKn)} kN | فرق تقديري=${fmt(equilibriumDiffKn)} kN"
                },
                status = equilibriumStatus
            )
        )

        return FrameWorkflowReport(
            activeCaseName = activeCaseName,
            steps = steps,
            metrics = metrics
        )
    }

    private fun fmt(value: Double): String =
        String.format(Locale.US, "%.2f", value)

    private fun fmtInt(value: Double): String =
        String.format(Locale.US, "%.0f", value)
}
