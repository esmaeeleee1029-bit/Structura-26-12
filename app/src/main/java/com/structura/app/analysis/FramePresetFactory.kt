package com.structura.app.analysis

import com.structura.app.model.FrameElement
import com.structura.app.model.FrameElementType
import com.structura.app.model.FrameNode
import com.structura.app.model.FrameRestraints
import com.structura.app.model.FrameSection

object FramePresetFactory {

    fun singleBayPortal(
        bayWidthM: Double,
        columnHeightM: Double,
        columnSection: FrameSection,
        beamSection: FrameSection,
        beamLoadKnM: Double = 0.0
    ): Pair<List<FrameNode>, List<FrameElement>> {
        val fixed = FrameRestraints(ux = true, uy = true, rz = true)
        val free = FrameRestraints()

        val nodes = listOf(
            FrameNode("N1", 0.0, 0.0, fixed),
            FrameNode("N2", 0.0, columnHeightM, free),
            FrameNode("N3", bayWidthM, columnHeightM, free),
            FrameNode("N4", bayWidthM, 0.0, fixed)
        )

        val elements = listOf(
            FrameElement("C1", FrameElementType.COLUMN, "N1", "N2", columnSection),
            FrameElement("B1", FrameElementType.BEAM, "N2", "N3", beamSection, beamLoadKnM),
            FrameElement("C2", FrameElementType.COLUMN, "N4", "N3", columnSection)
        )

        return nodes to elements
    }

    fun multiStoryFrame(
        stories: Int,
        bays: Int,
        bayWidthM: Double,
        storyHeightM: Double,
        columnSection: FrameSection,
        beamSection: FrameSection,
        beamLoadKnM: Double = 0.0
    ): Pair<List<FrameNode>, List<FrameElement>> {
        val safeStories = stories.coerceAtLeast(1)
        val safeBays = bays.coerceAtLeast(1)
        val fixed = FrameRestraints(ux = true, uy = true, rz = true)
        val free = FrameRestraints()

        val nodes = mutableListOf<FrameNode>()
        for (s in 0..safeStories) {
            val y = s * storyHeightM
            for (b in 0..safeBays) {
                val x = b * bayWidthM
                val restraints = if (s == 0) fixed else free
                nodes.add(FrameNode("N_${s}_${b}", x, y, restraints))
            }
        }

        val elements = mutableListOf<FrameElement>()
        var colIdx = 1
        var beamIdx = 1

        for (s in 0 until safeStories) {
            for (b in 0..safeBays) {
                elements.add(
                    FrameElement(
                        id = "C${colIdx++}",
                        type = FrameElementType.COLUMN,
                        startNodeId = "N_${s}_${b}",
                        endNodeId = "N_${s + 1}_${b}",
                        section = columnSection
                    )
                )
            }
        }

        for (s in 1..safeStories) {
            for (b in 0 until safeBays) {
                elements.add(
                    FrameElement(
                        id = "B${beamIdx++}",
                        type = FrameElementType.BEAM,
                        startNodeId = "N_${s}_${b}",
                        endNodeId = "N_${s}_${b + 1}",
                        section = beamSection,
                        distributedLoadKnM = beamLoadKnM
                    )
                )
            }
        }

        return nodes to elements
    }
}
