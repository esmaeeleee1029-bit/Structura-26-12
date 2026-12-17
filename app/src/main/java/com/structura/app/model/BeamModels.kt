package com.structura.app.model

data class Restraints2D(
    val ux: Boolean = false,
    val uz: Boolean = false,
    val ry: Boolean = false
) {
    companion object {
        val FREE = Restraints2D(ux = false, uz = false, ry = false)
        val PINNED = Restraints2D(ux = true, uz = true, ry = false)
        val ROLLER_Z = Restraints2D(ux = false, uz = true, ry = false)
        val FIXED = Restraints2D(ux = true, uz = true, ry = true)
    }
}

data class BeamNode(
    val id: String,
    val x: Double,
    val z: Double = 0.0,
    val restraints: Restraints2D = Restraints2D.FREE
)

data class Material(
    val name: String,
    val fckOrFc: Double, // MPa
    val fy: Double,      // MPa
    val unitWeight: Double // kN/m3
)

data class FrameSection(
    val name: String,
    val width: Double,  // m
    val depth: Double,  // m
    val material: Material,
    val stiffnessModifierM33: Double = 1.0,
    val stiffnessModifierV2: Double = 1.0
)

data class SegmentPointLoad(
    val loadKn: Double,     // موجب للأسفل (kN)
    val distanceFromStartM: Double // المسافة من بداية القطعة (m)
)

data class BeamSegment(
    val id: String,
    val startNodeId: String,
    val endNodeId: String,
    val lengthM: Double,
    val eModulusKnM2: Double,
    val iMomentM4: Double,
    val uniformLoadKnPerM: Double = 0.0,
    val pointLoads: List<SegmentPointLoad> = emptyList(),
    val releaseStartMoment: Boolean = false,
    val releaseEndMoment: Boolean = false
)
