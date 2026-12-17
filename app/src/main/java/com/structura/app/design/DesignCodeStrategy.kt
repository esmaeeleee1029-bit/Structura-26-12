package com.structura.app.design

import com.structura.app.model.Material

interface DesignCodeStrategy {
    val code: DesignCode
    fun defaultCombinations(): List<LoadCombination>
    fun requiredFlexuralAreaMm2(
        momentKnM: Double,
        widthM: Double,
        effectiveDepthM: Double,
        material: Material
    ): Double
}

fun strategyFor(code: DesignCode): DesignCodeStrategy = when (code) {
    DesignCode.ACI -> AciCodeStrategy()
    DesignCode.EUROCODE -> EurocodeStrategy()
    DesignCode.BS -> BsCodeStrategy()
}
