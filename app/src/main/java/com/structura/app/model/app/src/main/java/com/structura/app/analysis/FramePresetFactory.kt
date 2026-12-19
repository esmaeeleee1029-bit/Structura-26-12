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
        beamSection: FrameSection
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
            FrameElement("B1", FrameElementType.BEAM, "N2", "N3", beamSection),
            FrameElement("C2", FrameElementType.COLUMN, "N4", "N3", columnSection)
        )

        return nodes to elements
    }
}
