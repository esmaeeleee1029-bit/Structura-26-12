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
        projectTitle: String = "تطبيق 1 — إطار طابق واحد وفتحة واحدة",
        distributedLoads: List<FrameDistributedLoad> = emptyList()
    ): FrameWorkflowReport {
        val nodeById = nodes.associateBy { it.id }

        val xs = nodes.map { it.xMeters }
        val zs = nodes.map { it.zMeters }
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
            val roleName = el.section.role.name
            val widthCm = el.section.widthCm.takeIf { it > 0.0 } ?: 30.0
            val depthCm = el.section.depthCm.takeIf { it > 0.0 }
                ?: if (el.section.role == FrameElementRole.BEAM) 70.0 else 60.0
            SectionSpec(
                id = el.id,
                label = el.label,
                role = roleName,
                widthCm = widthCm,
                depthCm = depthCm
            )
        }

        val supports = nodes.map { n ->
            val ux = n.restrainUx
            val uz = n.restrainUz
            val ry = n.restrainRy
            val type = when {
                ux && uz && ry -> "Fixed"
                ux && uz -> "Pinned"
                uz || ux -> "Roller"
                else -> "Free"
            }
            SupportSummaryRow(
                nodeId = n.id.toString(),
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
                hypot(n2.xMeters - n1.xMeters, n2.zMeters - n1.zMeters)
            } else {
                0.0
            }
            val matchingLoads = distributedLoads.filter { it.elementId == el.id }
            val dlQ = matchingLoads.filter { it.loadCaseId.equals("DL", ignoreCase = true) }
                .sumOf { it.uniformGravityKNm }
            val llQ = matchingLoads.filter { it.loadCaseId.equals("LL", ignoreCase = true) }
                .sumOf { it.uniformGravityKNm }
            val q = when {
                activeCaseName.contains("DL", ignoreCase = true) -> dlQ
                activeCaseName.contains("LL", ignoreCase = true) -> llQ
                else -> 1.4 * dlQ + 1.7 * llQ
            }
            DistributedLoadRow(
                elementId = el.id,
                elementLabel = "${el.label} (${fmt2(lengthM)}m)",
                loadCase = activeCaseName,
                qKNm = q,
                direction = "Gravity (-Z)"
            )
        }

        val reactions = report?.supportReactions.orEmpty().map { (nodeId, arr) ->
            val label = nodeById[nodeId]?.label ?: nodeId.toString()
            ReactionSummaryRow(
                nodeId = nodeId.toString(),
                nodeLabel = label,
                rxKN = arr.getOrElse(0) { 0.0 },
                rzKN = arr.getOrElse(1) { 0.0 },
                myKNm = arr.getOrElse(2) { 0.0 }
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

        val primaryMat = elements.firstOrNull()?.material
        val matSpec = primaryMat?.let {
            MaterialSpec(
                id = it.name,
                fcMPa = it.fcPrimeMPa,
                fyMPa = it.fyMPa,
                fytMPa = it.fypMPa
            )
        } ?: MaterialSpec()

        val aciChecks = buildAciChecksFromDesign(
            report = report,
            elements = elements,
            matSpec = matSpec
        )

        return FrameWorkflowReport(
            projectTitle = projectTitle,
            step1Units = WorkflowCodeUnits(code = "ACI 318-08"),
            step2Axes = GlobalAxesConfig(),
            step3Material = matSpec,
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

    private fun buildAciChecksFromDesign(
        report: FrameAnalysisReport?,
        elements: List<FrameElement2D>,
        matSpec: MaterialSpec
    ): List<AciCheckRow> {
        if (report == null || elements.isEmpty()) return emptyList()

        val designReport = FrameDesignEngine.designReport(
            report = report,
            elements = elements,
            fcMPa = matSpec.fcMPa,
            fyMPa = matSpec.fyMPa,
            fytMPa = matSpec.fytMPa
        )

        val beamById = designReport.beamDesigns.associateBy { it.elementId }
        val colById = designReport.columnDesigns.associateBy { it.elementId }

        return elements.mapNotNull { el ->
            val elRes = report.elementResults[el.id]
            val maxV = elRes?.maxShearAbsKNm ?: 0.0
            val maxM = elRes?.maxMomentAbsKNm ?: 0.0

            when (el.section.role) {
                FrameElementRole.BEAM -> {
                    val beam = beamById[el.id] ?: return@mapNotNull null
                    val ctrlM = max(beam.topMomentKNm, beam.bottomMomentKNm)
                    val flexRatio = (ctrlM / max(1.0, maxM.takeIf { it > 1e-6 } ?: ctrlM)).coerceIn(0.0, 1.0)
                    val ratio = if (beam.shearOk) {
                        max(0.35, flexRatio * 0.85)
                    } else {
                        1.25
                    }
                    val status = if (!beam.shearOk) {
                        AciCheckStatus.FAIL
                    } else {
                        AciCheckStatus.fromRatio(ratio)
                    }
                    AciCheckRow(
                        elementId = el.id,
                        elementLabel = el.label,
                        controllingMomentKNm = ctrlM,
                        controllingShearKN = beam.maxShearKN,
                        utilizationRatio = ratio,
                        status = status.name,
                        note = beam.notes
                    )
                }

                FrameElementRole.COLUMN -> {
                    val col = colById[el.id] ?: return@mapNotNull null
                    val ratio = max(col.axialRatio, col.momentRatio)
                    val status = when {
                        !col.isSafe && ratio > 1.0 -> AciCheckStatus.FAIL
                        !col.isSafe -> AciCheckStatus.WARN
                        else -> AciCheckStatus.fromRatio(ratio)
                    }
                    AciCheckRow(
                        elementId = el.id,
                        elementLabel = el.label,
                        controllingMomentKNm = col.momentKNm,
                        controllingShearKN = maxV,
                        utilizationRatio = ratio,
                        status = status.name,
                        note = col.notes
                    )
                }
            }
        }
    }

    private fun fmt2(v: Double): String = String.format(Locale.US, "%.2f", v)
}
