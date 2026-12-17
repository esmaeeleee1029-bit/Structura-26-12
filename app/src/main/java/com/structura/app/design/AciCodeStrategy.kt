package com.structura.app.design

import com.structura.app.model.Material
import kotlin.math.abs

class AciCodeStrategy : DesignCodeStrategy {
    override val code = DesignCode.ACI

    override fun defaultCombinations(): List<LoadCombination> = listOf(
        LoadCombination("1.4D", 1.4, 0.0),
        LoadCombination("1.2D + 1.6L", 1.2, 1.6)
    )

    override fun requiredFlexuralAreaMm2(
        momentKnM: Double,
        widthM: Double,
        effectiveDepthM: Double,
        material: Material
    ): Double {
        val muNmm = abs(momentKnM) * 1_000_000.0
        val bMm = widthM * 1000.0
        val dMm = effectiveDepthM * 1000.0
        val phi = 0.9
        val fc = material.fckOrFc
        val fy = material.fy
        if (muNmm <= 0.0 || bMm <= 0.0 || dMm <= 0.0 || fc <= 0.0 || fy <= 0.0) return 0.0

        val jd = 0.9 * dMm
        return (muNmm / (phi * fy * jd)).coerceAtLeast(0.0)
    }
}
