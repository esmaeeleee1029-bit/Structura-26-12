package com.structura.app.design

import com.structura.app.model.Material
import kotlin.math.abs

class EurocodeStrategy : DesignCodeStrategy {
    override val code = DesignCode.EUROCODE

    override fun defaultCombinations(): List<LoadCombination> = listOf(
        LoadCombination("1.35G + 1.5Q (ULS)", 1.35, 1.5),
        LoadCombination("1.0G + 1.0Q (SLS)", 1.0, 1.0)
    )

    override fun requiredFlexuralAreaMm2(
        momentKnM: Double,
        widthM: Double,
        effectiveDepthM: Double,
        material: Material
    ): Double {
        val medNmm = abs(momentKnM) * 1_000_000.0
        val bMm = widthM * 1000.0
        val dMm = effectiveDepthM * 1000.0
        val fyd = material.fy / 1.15
        if (medNmm <= 0.0 || bMm <= 0.0 || dMm <= 0.0 || fyd <= 0.0) return 0.0

        val z = 0.87 * dMm
        return (medNmm / (fyd * z)).coerceAtLeast(0.0)
    }
}
