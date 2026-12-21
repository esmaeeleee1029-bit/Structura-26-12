package com.structura.app.analysis

import com.structura.app.model.ElementEnvelopeResult
import com.structura.app.model.FrameDesignReport
import com.structura.app.model.FrameElement
import com.structura.app.model.FrameNode
import com.structura.app.model.FrameSupportReaction
import com.structura.app.model.LoadCaseDefinition
import com.structura.app.model.LoadCombination
import com.structura.app.model.NodalLoad
import kotlin.math.abs
import kotlin.math.max

data class MultiComboAnalysisResult(
    val caseReports: Map<String, FrameDesignReport>,
    val comboReports: Map<String, FrameDesignReport>,
    val envelopeElements: List<ElementEnvelopeResult>,
    val envelopeReactions: List<FrameSupportReaction>
)

object LoadCombinationEngine {

    fun defaultCases(
        distributedLoadKnM: Double,
        topLateralFxKn: Double
    ): List<LoadCaseDefinition> = listOf(
        LoadCaseDefinition(
            id = "DL",
            name = "Dead Load",
            type = com.structura.app.model.LoadCaseType.DEAD,
            distributedLoadKnM = distributedLoadKnM * 0.7,
            topLateralFxKn = 0.0
        ),
        LoadCaseDefinition(
            id = "LL",
            name = "Live Load",
            type = com.structura.app.model.LoadCaseType.LIVE,
            distributedLoadKnM = distributedLoadKnM * 0.3,
            topLateralFxKn = 0.0
        ),
        LoadCaseDefinition(
            id = "EQX",
            name = "Lateral X",
            type = com.structura.app.model.LoadCaseType.LATERAL,
            distributedLoadKnM = 0.0,
            topLateralFxKn = topLateralFxKn
        )
    )

    fun defaultCombinations(): List<LoadCombination> = listOf(
        LoadCombination(
            id = "COMB1",
            name = "1.2D + 1.6L",
            factors = listOf(
                com.structura.app.model.LoadCombinationFactor("DL", 1.2),
                com.structura.app.model.LoadCombinationFactor("LL", 1.6)
            )
        ),
        LoadCombination(
            id = "COMB2",
            name = "1.2D + 1.0L + 1.0E",
            factors = listOf(
                com.structura.app.model.LoadCombinationFactor("DL", 1.2),
                com.structura.app.model.LoadCombinationFactor("LL", 1.0),
                com.structura.app.model.LoadCombinationFactor("EQX", 1.0)
            )
        )
    )

    fun solveAll(
        nodes: List<FrameNode>,
        baseElements: List<FrameElement>,
        topLeftNodeId: String,
        cases: List<LoadCaseDefinition>,
        combinations: List<LoadCombination>,
        title: String
    ): MultiComboAnalysisResult {
        val caseReports = cases.associate { loadCase ->
            val scaledElements = baseElements.map { el ->
                if (el.type == com.structura.app.model.FrameElementType.BEAM) {
                    el.copy(distributedLoadKnM = loadCase.distributedLoadKnM)
                } else {
                    el
                }
            }
            val loads = if (abs(loadCase.topLateralFxKn) > 1e-9) {
                listOf(NodalLoad(nodeId = topLeftNodeId, fxKn = loadCase.topLateralFxKn))
            } else {
                emptyList()
            }
            loadCase.id to FrameMatrixSolver.solve(
                nodes = nodes,
                elements = scaledElements,
                nodalLoads = loads,
                title = "$title - ${loadCase.id}"
            )
        }

        val comboReports = combinations.associate { combo ->
            val combinedElements = baseElements.map { baseEl ->
                var axial = 0.0
                var shear = 0.0
                var moment = 0.0
                var startM = 0.0
                var endM = 0.0

                combo.factors.forEach { factor ->
                    val rep = caseReports[factor.caseId] ?: return@forEach
                    val res = rep.elements.firstOrNull { it.elementId == baseEl.id } ?: return@forEach
                    axial += factor.factor * res.axialKn
                    shear += factor.factor * res.maxShearKn
                    moment += factor.factor * res.maxMomentKnM
                    startM += factor.factor * res.startMomentKnM
                    endM += factor.factor * res.endMomentKnM
                }

                com.structura.app.model.FrameElementResult(
                    elementId = baseEl.id,
                    type = baseEl.type,
                    axialKn = abs(axial),
                    maxShearKn = abs(shear),
                    maxMomentKnM = abs(moment),
                    startMomentKnM = startM,
                    endMomentKnM = endM
                )
            }

            val reactionMap = mutableMapOf<String, DoubleArray>()
            combo.factors.forEach { factor ->
                val rep = caseReports[factor.caseId] ?: return@forEach
                rep.reactions.forEach { r ->
                    val acc = reactionMap.getOrPut(r.nodeId) { DoubleArray(3) }
                    acc[0] += factor.factor * r.rxKn
                    acc[1] += factor.factor * r.ryKn
                    acc[2] += factor.factor * r.mzKnM
                }
            }

            val combinedReactions = reactionMap.map { (nodeId, v) ->
                FrameSupportReaction(nodeId = nodeId, rxKn = v[0], ryKn = v[1], mzKnM = v[2])
            }

            combo.id to FrameDesignReport(
                title = "$title (${combo.name})",
                elements = combinedElements,
                reactions = combinedReactions
            )
        }

        val envelopeElements = baseElements.map { baseEl ->
            var bestAxial = 0.0
            var bestShear = 0.0
            var bestMoment = 0.0
            var governing = combinations.firstOrNull()?.name ?: "ENV"

            combinations.forEach { combo ->
                val res = comboReports[combo.id]?.elements?.firstOrNull { it.elementId == baseEl.id }
                    ?: return@forEach
                if (res.maxMomentKnM > bestMoment) {
                    bestMoment = res.maxMomentKnM
                    governing = combo.name
                }
                bestAxial = max(bestAxial, res.axialKn)
                bestShear = max(bestShear, res.maxShearKn)
            }

            ElementEnvelopeResult(
                elementId = baseEl.id,
                type = baseEl.type,
                envAxialKn = bestAxial,
                envShearKn = bestShear,
                envMomentKnM = bestMoment,
                governingCombo = governing
            )
        }

        val envReactionMap = mutableMapOf<String, FrameSupportReaction>()
        comboReports.values.forEach { rep ->
            rep.reactions.forEach { r ->
                val prev = envReactionMap[r.nodeId]
                if (prev == null) {
                    envReactionMap[r.nodeId] = r
                } else {
                    envReactionMap[r.nodeId] = FrameSupportReaction(
                        nodeId = r.nodeId,
                        rxKn = if (abs(r.rxKn) > abs(prev.rxKn)) r.rxKn else prev.rxKn,
                        ryKn = if (abs(r.ryKn) > abs(prev.ryKn)) r.ryKn else prev.ryKn,
                        mzKnM = if (abs(r.mzKnM) > abs(prev.mzKnM)) r.mzKnM else prev.mzKnM
                    )
                }
            }
        }

        return MultiComboAnalysisResult(
            caseReports = caseReports,
            comboReports = comboReports,
            envelopeElements = envelopeElements,
            envelopeReactions = envReactionMap.values.toList()
        )
    }
}
