package com.structura.app.design

enum class DesignCode {
    ACI,
    EUROCODE,
    BS
}

data class LoadCombination(
    val name: String,
    val deadFactor: Double,
    val liveFactor: Double
)
