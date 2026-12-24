package com.structura.app.analysis.frame

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

data class BeamDesignResult(
    val elementId: String,
    val label: String,
    val topMomentKNm: Double,
    val bottomMomentKNm: Double,
    val maxShearKN: Double,
    val topAsReqMm2: Double,
    val bottomAsReqMm2: Double,
    val stirrupSpacingMm: Int,
    val shearOk: Boolean,
    val notes: String
)

data class ColumnDesignResult(
    val elementId: String,
    val label: String,
    val axialKN: Double,
    val momentKNm: Double,
    val eccentricityMm: Double,
    val phiPnMaxKN: Double,
    val approxPhiMnKNm: Double,
    val axialRatio: Double,
    val momentRatio: Double,
    val isSafe: Boolean,
    val notes: String
)

data class FrameDesignReport(
    val loadCaseId: String,
    val beamDesigns: List<BeamDesignResult>,
    val columnDesigns: List<ColumnDesignResult>
)

object FrameDesignEngine {

    fun designReport(
        report: FrameAnalysisReport,
        elements: List<FrameElement2D>,
        fcMPa: Double = 20.0,
        fyMPa: Double = 420.0,
        fytMPa: Double = 420.0,
        coverMm: Double = 40.0,
        stirrupDiaMm: Double = 10.0,
        barDiaMm: Double = 20.0,
        columnRho: Double = 0.015
    ): FrameDesignReport {
        val beamDesigns = mutableListOf<BeamDesignResult>()
        val columnDesigns = mutableListOf<ColumnDesignResult>()

        for (el in elements) {
            val res = report.elementResults[el.id] ?: continue
            val bMm = el.section.widthCm * 10.0
            val hMm = el.section.depthCm * 10.0
            val dMm = max(100.0, hMm - coverMm - stirrupDiaMm - barDiaMm / 2.0)

            when (el.section.role) {
                FrameElementRole.BEAM -> {
                    val topM = max(abs(res.startForcesLocal[2]), abs(res.endForcesLocal[2]))
                    val botM = res.stations.maxOfOrNull { it.momentKNm }?.let { max(0.0, it) } ?: 0.0
                    val maxV = res.maxShearAbsKNm

                    val topAs = requiredFlexureAsMm2(topM, bMm, dMm, fcMPa, fyMPa)
                    val botAs = requiredFlexureAsMm2(botM, bMm, dMm, fcMPa, fyMPa)
                    val (spacing, shearOk, vNote) = designStirrups(maxV, bMm, dMm, fcMPa, fytMPa, stirrupDiaMm)

                    val note = if (shearOk) {
                        "As_top=${fmt(topAs)} mm², As_bot=${fmt(botAs)} mm², φ${stirrupDiaMm.toInt()}@${spacing}mm"
                    } else {
                        vNote
                    }

                    beamDesigns.add(
                        BeamDesignResult(
                            elementId = el.id,
                            label = el.label,
                            topMomentKNm = topM,
                            bottomMomentKNm = botM,
                            maxShearKN = maxV,
                            topAsReqMm2 = topAs,
                            bottomAsReqMm2 = botAs,
                            stirrupSpacingMm = spacing,
                            shearOk = shearOk,
                            notes = note
                        )
                    )
                }
                                FrameElementRole.COLUMN -> {
                    val peakIdx = res.stations.indices.maxByOrNull { i ->
                        val st = res.stations[i]
                        abs(st.momentKNm) / 250.0 + abs(st.axialKN) / 1000.0
                    } ?: 0
                    val st = res.stations.getOrNull(peakIdx)
                    val pu = abs(st?.axialKN ?: res.startForcesLocal[0])
                    val mu = abs(st?.momentKNm ?: res.maxMomentAbsKNm)
                    val eccMm = if (pu > 1e-6) (mu * 1e6) / (pu * 1000.0) else 0.0

                    val ag = bMm * hMm
                    val phiC = 0.65
                    val poKN = (0.85 * fcMPa * (ag - columnRho * ag) + columnRho * ag * fyMPa) / 1000.0
                    val phiPnMax = 0.80 * phiC * poKN

                    val asFace = 0.5 * columnRho * ag
                    val dPrime = min(hMm * 0.25, coverMm + stirrupDiaMm + barDiaMm / 2.0)
                    val leverArmM = max(50.0, hMm - 2.0 * dPrime) / 1000.0
                    val basePhiMn = phiC * (asFace * fyMPa * leverArmM) / 1e6
                    val axialBoost = if (phiPnMax > 1e-6) {
                        val pRatio = (pu / phiPnMax).coerceIn(0.0, 0.7)
                        1.0 + 0.65 * pRatio
                    } else {
                        1.0
                    }
                    val approxPhiMn = max(1e-3, basePhiMn * axialBoost)

                    val axialRatio = if (phiPnMax > 1e-6) pu / phiPnMax else 0.0
                    val momentRatio = if (approxPhiMn > 1e-6) mu / approxPhiMn else 0.0
                    val isSafe = axialRatio <= 1.0 && momentRatio <= 1.0

                    val note = if (isSafe) {
                        "مقبول مبدئياً (e=${fmt(eccMm)} mm, D/C_M=${fmt(momentRatio)})"
                    } else {
                        "يحتاج تكبير مقطع/تسليح (e=${fmt(eccMm)} mm، D/C_M=${fmt(momentRatio)})"
                    }

                    columnDesigns.add(
                        ColumnDesignResult(
                            elementId = el.id,
                            label = el.label,
                            axialKN = pu,
                            momentKNm = mu,
                            eccentricityMm = eccMm,
                            phiPnMaxKN = phiPnMax,
                            approxPhiMnKNm = approxPhiMn,
                            axialRatio = axialRatio,
                            momentRatio = momentRatio,
                            isSafe = isSafe,
                            notes = note
                        )
                    )
                }
            }
        }

        return FrameDesignReport(
            loadCaseId = report.loadCaseId,
            beamDesigns = beamDesigns,
            columnDesigns = columnDesigns
        )
    }

    private fun requiredFlexureAsMm2(
        muKNm: Double,
        bMm: Double,
        dMm: Double,
        fcMPa: Double,
        fyMPa: Double
    ): Double {
        val phi = 0.90
        val rhoMin = max(1.4 / fyMPa, 0.25 * sqrt(fcMPa) / fyMPa)
        val asMin = rhoMin * bMm * dMm
        if (muKNm <= 1e-6) return asMin

        val rn = (muKNm * 1e6) / (phi * bMm * dMm * dMm)
        val disc = 1.0 - (2.0 * rn) / (0.85 * fcMPa)
        if (disc <= 0.0) return asMin * 2.0

        val rho = (0.85 * fcMPa / fyMPa) * (1.0 - sqrt(disc))
        return max(asMin, rho * bMm * dMm)
    }

    private fun designStirrups(
        vuKN: Double,
        bMm: Double,
        dMm: Double,
        fcMPa: Double,
        fytMPa: Double,
        stirrupDiaMm: Double
    ): Triple<Int, Boolean, String> {
        val phiV = 0.75
        val vuN = vuKN * 1000.0
        val vcN = 0.17 * sqrt(fcMPa) * bMm * dMm
        val phiVcN = phiV * vcN
        val av2Legs = 2.0 * (PI * stirrupDiaMm * stirrupDiaMm / 4.0)

        val maxVsN = 0.66 * sqrt(fcMPa) * bMm * dMm
        val reqVsN = max(0.0, vuN / phiV - vcN)
        if (reqVsN > maxVsN) {
            return Triple(100, false, "تجاوز حد القص الأقصى — يلزم تكبير المقطع")
        }

        val sFromReq = if (reqVsN > 1e-6) (av2Legs * fytMPa * dMm) / reqVsN else 600.0
        val sMaxCode = min(
            dMm / 2.0,
            min(600.0, (av2Legs * fytMPa) / (0.062 * sqrt(fcMPa) * bMm))
        )
        val sUse = (floor(min(sFromReq, sMaxCode) / 25.0) * 25.0).toInt().coerceIn(75, 300)
        val ok = vuN <= phiV * (vcN + reqVsN) && phiVcN >= 0.0
        return Triple(sUse, ok, "")
    }

    private fun fmt(v: Double): String = String.format(java.util.Locale.US, "%.1f", v)
}
