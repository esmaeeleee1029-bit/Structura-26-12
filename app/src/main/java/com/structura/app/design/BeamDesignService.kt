package com.structura.app.design

import com.structura.app.analysis.BeamAnalysisEngine
import com.structura.app.model.BeamNode
import com.structura.app.model.BeamSegment
import com.structura.app.model.FrameSection
import kotlin.math.abs

class BeamDesignService(
    private val analysisEngine: BeamAnalysisEngine = BeamAnalysisEngine()
) {

    fun analyzeAndDesign(
        nodes: List<BeamNode>,
        segments: List<BeamSegment>,
        sectionsBySegmentId: Map<String, FrameSection>,
        designCode: DesignCode,
        combination: LoadCombination? = null,
        coverM: Double = 0.04
    ): BeamDesignReport {
        val strategy = strategyFor(designCode)
        val activeCombo = combination ?: strategy.defaultCombinations().first()
        val loadFactor = activeCombo.deadFactor + activeCombo.liveFactor

        val factoredSegments = segments.map { seg ->
            seg.copy(
                uniformLoadKnPerM = seg.uniformLoadKnPerM * loadFactor,
                pointLoads = seg.pointLoads.map { pt ->
                    pt.copy(loadKn = pt.loadKn * loadFactor)
                }
            )
        }

        val analysisResult = analysisEngine.analyze(nodes, factoredSegments)

        val segmentResults = analysisResult.segmentResults.map { segRes ->
            val originalSeg = segments.first { it.id == segRes.segmentId }
            val section = sectionsBySegmentId[segRes.segmentId]
                ?: error("لم يتم تعريف مقطع FrameSection للقطعة ${segRes.segmentId}")

            val maxMoment = segRes.stations.maxOfOrNull { abs(it.momentKnM) } ?: 0.0
            val maxShear = segRes.stations.maxOfOrNull { abs(it.shearKn) } ?: 0.0
            val maxDeflectionMm = (segRes.stations.maxOfOrNull { abs(it.deflectionM) } ?: 0.0) * 1000.0
            val allowableDeflectionMm = (originalSeg.lengthM / 250.0) * 1000.0

            val effectiveDepthM = (section.depth - coverM).coerceAtLeast(0.05)
            val requiredAs = strategy.requiredFlexuralAreaMm2(
                momentKnM = maxMoment,
                widthM = section.width,
                effectiveDepthM = effectiveDepthM,
                material = section.material
            )

            val status = when {
                section.width <= 0.0 || section.depth <= 0.0 || section.material.fy <= 0.0 -> DesignStatus.INVALID_INPUT
                maxDeflectionMm > allowableDeflectionMm -> DesignStatus.DEFLECTION_WARNING
                else -> DesignStatus.OK
            }

            SegmentDesignResult(
                segmentId = segRes.segmentId,
                designCode = designCode,
                combinationName = activeCombo.name,
                maxMomentKnM = maxMoment,
                maxShearKn = maxShear,
                maxDeflectionMm = maxDeflectionMm,
                allowableDeflectionMm = allowableDeflectionMm,
                requiredAsMm2 = requiredAs,
                status = status
            )
        }

        return BeamDesignReport(
            designCode = designCode,
            combination = activeCombo,
            segments = segmentResults
        )
    }
}
