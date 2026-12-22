package com.structura.app.analysis.frame

import kotlin.math.sqrt

enum class LoadCaseType {
    DEAD,
    LIVE,
    COMBO
}

enum class FrameElementRole {
    COLUMN,
    BEAM
}

data class FrameNode2D(
    val id: Int,
    val label: String,
    val xMeters: Double,
    val zMeters: Double,
    val restrainUx: Boolean = false,
    val restrainUz: Boolean = false,
    val restrainRy: Boolean = false
) {
    val restraints: BooleanArray
        get() = booleanArrayOf(restrainUx, restrainUz, restrainRy)
}

data class FrameMaterial2D(
    val name: String,
    val fcPrimeMPa: Double,
    val fyMPa: Double,
    val fypMPa: Double,
    val densityKNm3: Double
) {
    /**
     * معامل المرونة بالـ kN/m^2 وفق الصيغة المعتمدة في التطبيق الأول:
     * Ec = 5700 * sqrt(fc') [MPa] -> * 1000 لتحويلها إلى kN/m^2
     */
    val modulusKPa: Double
        get() = 5700.0 * sqrt(fcPrimeMPa) * 1000.0
}

data class FrameSection2D(
    val name: String,
    val widthCm: Double,
    val depthCm: Double,
    val role: FrameElementRole
) {
    val areaM2: Double
        get() = (widthCm / 100.0) * (depthCm / 100.0)

    /**
     * عزم القصور الذاتي في مستوي الإطار XZ (حول المحور العمودي على المستوي)
     */
    val inertiaM4: Double
        get() {
            val b = widthCm / 100.0
            val h = depthCm / 100.0
            return (b * h * h * h) / 12.0
        }
}

data class FrameDistributedLoad(
    val elementId: String,
    val loadCaseId: String,
    val uniformGravityKNm: Double // موجب للأسفل باتجاه الجاذبية
)

data class FrameLoadCase(
    val id: String,
    val name: String,
    val type: LoadCaseType,
    val selfWeightMultiplier: Double = 0.0,
    val factors: Map<String, Double> = emptyMap() // يُستخدم في COMBO مثل U1 = 1.4*DL + 1.7*LL
)

data class FrameElement2D(
    val id: String,
    val label: String,
    val startNodeId: Int,
    val endNodeId: Int,
    val section: FrameSection2D,
    val material: FrameMaterial2D,
    val outputStations: Int = 140
)

data class ElementStationForce(
    val stationIndex: Int,
    val distanceMeters: Double,
    val axialKN: Double,
    val shearKN: Double,
    val momentKNm: Double,
    val deflectionLocalM: Double
)

data class FrameElementResult(
    val elementId: String,
    val startForcesLocal: DoubleArray, // [N, V, M] عند البداية
    val endForcesLocal: DoubleArray,   // [N, V, M] عند النهاية
    val stations: List<ElementStationForce>,
    val maxMomentAbsKNm: Double,
    val maxShearAbsKNm: Double
)

data class FrameAnalysisReport(
    val loadCaseId: String,
    val loadCaseName: String,
    val nodeDisplacements: Map<Int, DoubleArray>, // [ux(m), uz(m), ry(rad)]
    val supportReactions: Map<Int, DoubleArray>,    // [Rx(kN), Rz(kN), My(kN*m)]
    val elementResults: Map<String, FrameElementResult>,
    val maxBeamMomentKNm: Double,
    val maxBeamMomentStationM: Double
)

object App1FramePreset {
    const val CASE_DEAD = "DL"
    const val CASE_LIVE = "LL"
    const val CASE_U1 = "U1"

    fun createModel(): Triple<
        List<FrameNode2D>,
        List<FrameElement2D>,
        Pair<List<FrameLoadCase>, List<FrameDistributedLoad>>
        > {
        val concrete = FrameMaterial2D(
            name = "C20",
            fcPrimeMPa = 20.0,
            fyMPa = 400.0,
            fypMPa = 240.0,
            densityKNm3 = 25.0
        )

        val colSection = FrameSection2D(
            name = "C1",
            widthCm = 30.0,
            depthCm = 60.0,
            role = FrameElementRole.COLUMN
        )

        val beamSection = FrameSection2D(
            name = "B1",
            widthCm = 30.0,
            depthCm = 70.0,
            role = FrameElementRole.BEAM
        )

        val nodes = listOf(
            FrameNode2D(1, "A_Bot", 0.0, 0.0, restrainUx = true, restrainUz = true, restrainRy = true),
            FrameNode2D(2, "A_Top", 0.0, 5.0),
            FrameNode2D(3, "B_Top", 7.0, 5.0),
            FrameNode2D(4, "B_Bot", 7.0, 0.0, restrainUx = true, restrainUz = true, restrainRy = true)
        )

        val elements = listOf(
            FrameElement2D("COL_A", "C1-A", 1, 2, colSection, concrete, outputStations = 50),
            FrameElement2D("BEAM_AB", "B1-AB", 2, 3, beamSection, concrete, outputStations = 140),
            FrameElement2D("COL_B", "C1-B", 4, 3, colSection, concrete, outputStations = 50)
        )

        val loadCases = listOf(
            FrameLoadCase(CASE_DEAD, "Dead", LoadCaseType.DEAD, selfWeightMultiplier = 1.0),
            FrameLoadCase(CASE_LIVE, "Live", LoadCaseType.LIVE, selfWeightMultiplier = 0.0),
            FrameLoadCase(
                id = CASE_U1,
                name = "U1",
                type = LoadCaseType.COMBO,
                factors = mapOf(CASE_DEAD to 1.4, CASE_LIVE to 1.7)
            )
        )

        val distLoads = listOf(
            FrameDistributedLoad("BEAM_AB", CASE_DEAD, uniformGravityKNm = 30.0),
            FrameDistributedLoad("BEAM_AB", CASE_LIVE, uniformGravityKNm = 25.0)
        )

        return Triple(nodes, elements, loadCases to distLoads)
    }
}
