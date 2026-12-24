package com.structura.app.analysis.frame

import java.util.Locale

data class WorkflowCodeUnits(
    val code: String = "ACI 318",
    val lengthUnit: String = "m",
    val forceUnit: String = "kN",
    val stressUnit: String = "MPa"
)

data class GlobalAxesConfig(
    val axesSystem: String = "X-Z (Z up positive)",
    val signConvention: String = "Rz up +, M sagging +, V shear i->j"
)

data class MaterialSpec(
    val id: String = "MAT_CONC",
    val fcMPa: Double = 20.0,
    val fyMPa: Double = 400.0,
    val fytMPa: Double = 240.0
)

data class SectionSpec(
    val id: String,
    val label: String,
    val role: String, // BEAM or COLUMN
    val widthCm: Double,
    val depthCm: Double
) {
    fun formattedDimensions(): String =
        "${fmt2(widthCm)} x ${fmt2(depthCm)} cm"
}

data class LoadCombinationSpec(
    val name: String = "U1",
    val formula: String = "1.4 DL + 1.7 LL",
    val dlFactor: Double = 1.4,
    val llFactor: Double = 1.7,
    val factors: Map<String, Double> = mapOf("DL" to dlFactor, "LL" to llFactor)
)

data class SupportSummaryRow(
    val nodeId: String,
    val nodeLabel: String,
    val supportType: String, // Fixed, Pinned, Roller, Free
    val ux: Boolean,
    val uz: Boolean,
    val ry: Boolean
) {
    fun restraintCode(): String = buildString {
        if (ux) append("Ux ")
        if (uz) append("Uz ")
        if (ry) append("Ry")
    }.trim().ifEmpty { "Free" }
}

data class DistributedLoadRow(
    val elementId: String,
    val elementLabel: String,
    val loadCase: String,
    val qKNm: Double,
    val direction: String = "Gravity (-Z)"
)

data class LateralSeismicConfig(
    val windEnabled: Boolean = false,
    val seismicEnabled: Boolean = false,
    val baseShearCoeff: Double = 0.0,
    val notes: String = "Gravity-only baseline (Steps 7-8 ready)"
)

data class EquilibriumSummary(
    val sumRxKN: Double = 0.0,
    val sumRzKN: Double = 0.0,
    val maxMomentErrorKNm: Double = 0.0,
    val toleranceKN: Double = 0.5,
    val isBalanced: Boolean = true
) {
    fun statusLabel(): String = if (isBalanced) "BALANCED" else "CHECK_ERROR"
}

data class ReactionSummaryRow(
    val nodeId: String,
    val nodeLabel: String,
    val rxKN: Double,
    val rzKN: Double,
    val myKNm: Double
)

enum class AciCheckStatus {
    PASS,
    WARN,
    FAIL;

    companion object {
        fun fromRatio(ratio: Double): AciCheckStatus = when {
            !ratio.isFinite() -> FAIL
            ratio > 1.0 -> FAIL
            ratio >= 0.85 -> WARN
            else -> PASS
        }
    }
}

data class AciCheckRow(
    val elementId: String,
    val elementLabel: String,
    val controllingMomentKNm: Double,
    val controllingShearKN: Double,
    val utilizationRatio: Double,
    val status: String, // PASS, WARN, FAIL
    val note: String
) {
    val checkStatus: AciCheckStatus
        get() = runCatching { AciCheckStatus.valueOf(status.uppercase(Locale.US)) }
            .getOrElse { AciCheckStatus.fromRatio(utilizationRatio) }
}

data class FrameWorkflowReport(
    val projectTitle: String = "Structura Planar Frame",
    val step1Units: WorkflowCodeUnits = WorkflowCodeUnits(),
    val step2Axes: GlobalAxesConfig = GlobalAxesConfig(),
    val step3Material: MaterialSpec = MaterialSpec(),
    val step3Sections: List<SectionSpec> = emptyList(),
    val step3Combinations: List<LoadCombinationSpec> = listOf(LoadCombinationSpec()),
    val step4SpanM: Double = 7.0,
    val step4HeightM: Double = 5.0,
    val step4NodeCount: Int = 0,
    val step4ElementCount: Int = 0,
    val step5Supports: List<SupportSummaryRow> = emptyList(),
    val step6Loads: List<DistributedLoadRow> = emptyList(),
    val step7And8Lateral: LateralSeismicConfig = LateralSeismicConfig(),
    val step9Equilibrium: EquilibriumSummary = EquilibriumSummary(),
    val step9Reactions: List<ReactionSummaryRow> = emptyList(),
    val step10AciChecks: List<AciCheckRow> = emptyList(),
    val report: FrameAnalysisReport? = null
) {
    fun overallAciStatus(): AciCheckStatus = when {
        step10AciChecks.any { it.checkStatus == AciCheckStatus.FAIL } -> AciCheckStatus.FAIL
        step10AciChecks.any { it.checkStatus == AciCheckStatus.WARN } -> AciCheckStatus.WARN
        else -> AciCheckStatus.PASS
    }
}

private fun fmt2(v: Double): String = String.format(Locale.US, "%.2f", v)
