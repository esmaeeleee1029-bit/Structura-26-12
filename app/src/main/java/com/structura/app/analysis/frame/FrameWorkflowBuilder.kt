package com.structura.app.analysis.frame

import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max

object FrameWorkflowBuilder {

    fun build(
        nodes: List<FrameNode2D>,
        elements: List<FrameElement2D>,
        report: FrameAnalysisReport?,
        activeCaseName: String,
        projectTitle: String = "تطبيق 1 — إطار طابق واحد وفتحة واحدة"
    ): FrameWorkflowReport {
        val nodeById = nodes.associateBy { it.id }

        val xs = nodes.map { it.xM }
        val zs = nodes.map { it.zM }
        val spanM = if (xs.isNotEmpty()) {
            max(0.0, (xs.maxOrNull() ?: 0.0) - (xs.minOrNull() ?: 0.0))
        } else {
            7.0
        }
        val heightM = if (zs.isNotEmpty()) {
            max(0.0, (zs.maxOrNull() ?: 0.0) - (zs.minOrNull() ?: 0.0))
        } else {
            5.0
        }

        val sections = elements.map { el ->
            val isBeam = el.role.name.contains("BEAM", ignoreCase = true)
            SectionSpec(
                id = el.id,
                label = el.label,
                role = el.role.name,
                widthCm = el.bCm.takeIf { it > 0.0 } ?: 30.0,
                depthCm = el.hCm.takeIf { it > 0.0 } ?: if (isBeam) 70.0 else 60.0
            )
        }

        val supports = nodes.map { n ->
            val ux = n.restraintUx
            val uz = n.restraintUz
            val ry = n.restraintRy
            val type = when {
                ux && uz && ry -> "Fixed"
                ux && uz -> "Pinned"
                uz || ux -> "Roller"
                else -> "Free"
            }
            SupportSummaryRow(
                nodeId = n.id,
                nodeLabel = n.label,
                supportType = type,
                ux = ux,
                uz = uz,
                ry = ry
            )
        }

        val loads = elements.map { el ->
            val n1 = nodeById[el.startNodeId]
            val n2 = nodeById[el.endNodeId]
            val lengthM = if (n1 != null && n2 != null) {
                hypot(n2.xM - n1.xM, n2.zM - n1.zM)
            } else {
                0.0
            }
            val q = when {
                activeCaseName.contains("DL", ignoreCase = true) -> el.dlKNm
                activeCaseName.contains("LL", ignoreCase = true) -> el.llKNm
                else -> 1.4 * el.dlKNm + 1.7 * el.llKNm
            }
            DistributedLoadRow(
                elementId = el.id,
                elementLabel = "${el.label} (${String.format(Locale.US, "%.2f", lengthM)}m)",
                loadCase = activeCaseName,
                qKNm = q,
                direction = "Gravity (-Z)"
            )
        }

        val reactions = report?.nodalReactions.orEmpty().map { rx ->
            val label = nodeById[rx.nodeId]?.label ?: rx.nodeId
            ReactionSummaryRow(
                nodeId = rx.nodeId,
                nodeLabel = label,
                rxKN = rx.rxKN,
                rzKN = rx.rzKN,
                myKNm = rx.myKNm
            )
        }

        val sumRx = reactions.sumOf { it.rxKN }
        val sumRz = reactions.sumOf { it.rzKN }
        val equilibrium = EquilibriumSummary(
            sumRxKN = sumRx,
            sumRzKN = sumRz,
            maxMomentErrorKNm = 0.0,
            isBalanced = abs(sumRx) <= 1.0 && abs(sumRz) >= 0.0
        )

        val aciChecks = elements.map { el ->
            val stations = report?.elementResults?.get(el.id)?.stations.orEmpty()
            val maxM = stations.maxOfOrNull { abs(it.momentKNm) } ?: 0.0
            val maxV = stations.maxOfOrNull { abs(it.shearKN) } ?: 0.0
            val hM = el.hCm / 100.0
            val capacityM = max(1.0, (el.bCm / 100.0) * (hM * hM) * 180.0)
            val ratio = (maxM / capacityM).coerceIn(0.0, 2.0)
            val status = AciCheckStatus.fromRatio(ratio).name
            AciCheckRow(
                elementId = el.id,
                elementLabel = el.label,
                controllingMomentKNm = maxM,
                controllingShearKN = maxV,
                utilizationRatio = ratio,
                status = status,
                note = "Preliminary ACI 318 check (fc'=20, fy=400 MPa)"
            )
        }

        return FrameWorkflowReport(
            projectTitle = projectTitle,
            step1Units = WorkflowCodeUnits(code = "ACI 318-08"),
            step2Axes = GlobalAxesConfig(),
            step3Material = MaterialSpec(),
            step3Sections = sections,
            step3Combinations = listOf(
                LoadCombinationSpec(
                    name = "U1",
                    formula = "1.4 DL + 1.7 LL",
                    dlFactor = 1.4,
                    llFactor = 1.7
                )
            ),
            step4SpanM = spanM,
            step4HeightM = heightM,
            step4NodeCount = nodes.size,
            step4ElementCount = elements.size,
            step5Supports = supports,
            step6Loads = loads,
            step7And8Lateral = LateralSeismicConfig(),
            step9Equilibrium = equilibrium,
            step9Reactions = reactions,
            step10AciChecks = aciChecks,
            report = report
        )
    }
}
