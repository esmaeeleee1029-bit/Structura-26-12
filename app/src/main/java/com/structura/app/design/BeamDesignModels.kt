package com.structura.app.design

enum class DesignStatus {
    OK,
    DEFLECTION_WARNING,
    INVALID_INPUT
}

data class SegmentDesignResult(
    val segmentId: String,
    val designCode: DesignCode,
    val combinationName: String,
    val maxMomentKnM: Double,
    val maxShearKn: Double,
    val maxDeflectionMm: Double,
    val allowableDeflectionMm: Double,
    val requiredAsMm2: Double,
    val status: DesignStatus
)

data class BeamDesignReport(
    val designCode: DesignCode,
    val combination: LoadCombination,
    val segments: List<SegmentDesignResult>
)
