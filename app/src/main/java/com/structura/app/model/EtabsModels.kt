package com.structura.app.model

enum class LoadCaseType {
    DEAD,
    LIVE,
    LATERAL
}

enum class ViewMode {
    ELEVATION,
    PLAN
}

data class LoadCaseDefinition(
    val id: String,
    val name: String,
    val type: LoadCaseType,
    val distributedLoadKnM: Double = 0.0,
    val topLateralFxKn: Double = 0.0
)

data class LoadCombinationFactor(
    val caseId: String,
    val factor: Double
)

data class LoadCombination(
    val id: String,
    val name: String,
    val factors: List<LoadCombinationFactor>
)

data class BuildingGridConfig(
    val gridXLabels: List<String>,
    val gridYLabels: List<String>,
    val storyElevationsM: List<Double>
)

data class ElementEnvelopeResult(
    val elementId: String,
    val type: FrameElementType,
    val envAxialKn: Double,
    val envShearKn: Double,
    val envMomentKnM: Double,
    val governingCombo: String
)

data class FrameProjectSnapshot(
    val title: String,
    val stories: Int,
    val bays: Int,
    val storyHeightM: Double,
    val bayWidthM: Double,
    val nodes: List<FrameNode>,
    val elements: List<FrameElement>,
    val loadCases: List<LoadCaseDefinition>,
    val combinations: List<LoadCombination>
)
