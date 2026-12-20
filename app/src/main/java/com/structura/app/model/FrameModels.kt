package com.structura.app.model

enum class FrameElementType {
    COLUMN,
    BEAM
}

data class NodeRestraints(
    val ux: Boolean = false,
    val uy: Boolean = false,
    val rz: Boolean = false
)

data class FrameNode(
    val id: String,
    val xM: Double,
    val yM: Double,
    val restraints: NodeRestraints = NodeRestraints()
)

data class FrameSection(
    val name: String,
    val width: Double,
    val depth: Double,
    val material: Material
)

data class FrameElement(
    val id: String,
    val type: FrameElementType,
    val startNodeId: String,
    val endNodeId: String,
    val section: FrameSection,
    val distributedLoadKnM: Double = 0.0
)

data class NodalLoad(
    val nodeId: String,
    val fxKn: Double = 0.0,
    val fyKn: Double = 0.0,
    val mzKnM: Double = 0.0
)

data class FrameElementResult(
    val elementId: String,
    val type: FrameElementType,
    val axialKn: Double,
    val maxShearKn: Double,
    val maxMomentKnM: Double
)

data class FrameSupportReaction(
    val nodeId: String,
    val rxKn: Double,
    val ryKn: Double,
    val mzKnM: Double
)

data class FrameDesignReport(
    val title: String,
    val elements: List<FrameElementResult>,
    val reactions: List<FrameSupportReaction> = emptyList()
)
