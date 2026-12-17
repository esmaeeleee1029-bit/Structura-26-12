package com.structura.app.design

import com.structura.app.model.Material
import kotlin.math.abs

class BsCodeStrategy : DesignCodeStrategy {
    override val code = DesignCode.BS

    override fun defaultCombinations(): List<LoadCombination> = listOf(
        LoadCombination("1.4Gk + 1.6Qk (Ultimate)", 1.4, 1.6),
        LoadCombination("1.0Gk + 1.0Qk (Service)", 1.0, 1.0)
    )

    override fun requiredFlexuralAreaMm2(
        momentKnM: Double,
        widthM: Double,
        effectiveDepthM: Double,
        material: Material
    ): Double {
        val mNmm = abs(momentKnM) * 1_000_000.0
        val bMm = widthM * 1000.0
        val dMm = effectiveDepthM * 1000.0
        val fy = material.fy / 1.15
        if (mNmm <= 0.0 || bMm <= 0.0 || dMm <= 0.0 || fy <= 0.0) return 0.0

        val z = 0.85 * dMm
        return (mNmm / (fy * z)).coerceAtLeast(0.0)
    }
}
