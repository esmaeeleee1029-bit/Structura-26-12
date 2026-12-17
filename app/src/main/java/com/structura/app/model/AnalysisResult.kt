package com.structura.app.model

data class StationResult(
    val xGlobalM: Double,
    val shearKn: Double,
    val momentKnM: Double,
    val deflectionM: Double
)

data class NodeReaction(
    val nodeId: String,
    val forceZKn: Double,
    val momentYKnM: Double
)

data class SegmentResult(
    val segmentId: String,
    val stations: List<StationResult>
)

data class BeamAnalysisResult(
    val displacementsUzM: Map<String, Double>,
    val rotationsRyRad: Map<String, Double>,
    val reactions: List<NodeReaction>,
    val segmentResults: List<SegmentResult>
)
