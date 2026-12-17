package com.structura.app.analysis

import com.structura.app.model.BeamNode
import com.structura.app.model.BeamSegment
import com.structura.app.model.Restraints2D

object BeamPresetFactory {

    fun simplySupported(lengthM: Double, wKnPerM: Double, e: Double, i: Double) = Pair(
        listOf(
            BeamNode("N1", 0.0, restraints = Restraints2D.PINNED),
            BeamNode("N2", lengthM, restraints = Restraints2D.ROLLER_Z)
        ),
        listOf(BeamSegment("S1", "N1", "N2", lengthM, e, i, wKnPerM))
    )

    fun cantilever(lengthM: Double, wKnPerM: Double, e: Double, i: Double) = Pair(
        listOf(
            BeamNode("N1", 0.0, restraints = Restraints2D.FIXED),
            BeamNode("N2", lengthM, restraints = Restraints2D.FREE)
        ),
        listOf(BeamSegment("S1", "N1", "N2", lengthM, e, i, wKnPerM))
    )

    fun overhanging(spanM: Double, overhangM: Double, wKnPerM: Double, e: Double, i: Double) = Pair(
        listOf(
            BeamNode("N1", 0.0, restraints = Restraints2D.PINNED),
            BeamNode("N2", spanM, restraints = Restraints2D.ROLLER_Z),
            BeamNode("N3", spanM + overhangM, restraints = Restraints2D.FREE)
        ),
        listOf(
            BeamSegment("S1", "N1", "N2", spanM, e, i, wKnPerM),
            BeamSegment("S2", "N2", "N3", overhangM, e, i, wKnPerM)
        )
    )

    fun fixedFixed(lengthM: Double, wKnPerM: Double, e: Double, i: Double) = Pair(
        listOf(
            BeamNode("N1", 0.0, restraints = Restraints2D.FIXED),
            BeamNode("N2", lengthM, restraints = Restraints2D.FIXED)
        ),
        listOf(BeamSegment("S1", "N1", "N2", lengthM, e, i, wKnPerM))
    )

    fun proppedCantilever(lengthM: Double, wKnPerM: Double, e: Double, i: Double) = Pair(
        listOf(
            BeamNode("N1", 0.0, restraints = Restraints2D.FIXED),
            BeamNode("N2", lengthM, restraints = Restraints2D.ROLLER_Z)
        ),
        listOf(BeamSegment("S1", "N1", "N2", lengthM, e, i, wKnPerM))
    )

    fun continuousTwoSpans(l1M: Double, l2M: Double, wKnPerM: Double, e: Double, i: Double) = Pair(
        listOf(
            BeamNode("N1", 0.0, restraints = Restraints2D.PINNED),
            BeamNode("N2", l1M, restraints = Restraints2D.ROLLER_Z),
            BeamNode("N3", l1M + l2M, restraints = Restraints2D.ROLLER_Z)
        ),
        listOf(
            BeamSegment("S1", "N1", "N2", l1M, e, i, wKnPerM),
            BeamSegment("S2", "N2", "N3", l2M, e, i, wKnPerM)
        )
    )
}
