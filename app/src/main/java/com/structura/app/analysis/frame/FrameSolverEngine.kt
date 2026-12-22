package com.structura.app.analysis.frame

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

object FrameSolverEngine {

    fun solveAll(
        nodes: List<FrameNode2D>,
        elements: List<FrameElement2D>,
        loadCases: List<FrameLoadCase>,
        distributedLoads: List<FrameDistributedLoad>
    ): Map<String, FrameAnalysisReport> {
        val reports = linkedMapOf<String, FrameAnalysisReport>()

        // 1. حل الحالات الأساسية أولاً (DEAD, LIVE)
        for (lc in loadCases.filter { it.type != LoadCaseType.COMBO }) {
            reports[lc.id] = solveBasicCase(nodes, elements, lc, distributedLoads)
        }

        // 2. تركيب الحالات المركبة (COMBO) خطياً
        for (combo in loadCases.filter { it.type == LoadCaseType.COMBO }) {
            val baseReports = combo.factors.mapNotNull { (caseId, factor) ->
                reports[caseId]?.let { it to factor }
            }
            if (baseReports.isNotEmpty()) {
                reports[combo.id] = combineReports(combo, baseReports)
            }
        }

        return reports
    }

    private fun solveBasicCase(
        nodes: List<FrameNode2D>,
        elements: List<FrameElement2D>,
        loadCase: FrameLoadCase,
        distributedLoads: List<FrameDistributedLoad>
    ): FrameAnalysisReport {
        val nodeIndexMap = nodes.mapIndexed { idx, n -> n.id to idx }.toMap()
        val dofCount = nodes.size * 3

        val globalK = Array(dofCount) { DoubleArray(dofCount) }
        val globalEquivalentLoad = DoubleArray(dofCount)

        val elementGeometry = mutableMapOf<String, ElementGeom>()
        val elementFixedEndLocal = mutableMapOf<String, DoubleArray>()

        for (el in elements) {
            val startNode = nodes[nodeIndexMap.getValue(el.startNodeId)]
            val endNode = nodes[nodeIndexMap.getValue(el.endNodeId)]

            val dx = endNode.xMeters - startNode.xMeters
            val dz = endNode.zMeters - startNode.zMeters
            val length = hypot(dx, dz)
            require(length > 1e-9) { "Element ${el.id} has zero length" }

            val cosA = dx / length
            val sinA = dz / length
            elementGeometry[el.id] = ElementGeom(length, cosA, sinA)

            val kLocal = localFrameStiffness(el, length)
            val tMat = transformationMatrix(cosA, sinA)
            val kGlobal = multiplyAtKA(tMat, kLocal)

            val elDofs = intArrayOf(
                nodeIndexMap.getValue(el.startNodeId) * 3,
                nodeIndexMap.getValue(el.startNodeId) * 3 + 1,
                nodeIndexMap.getValue(el.startNodeId) * 3 + 2,
                nodeIndexMap.getValue(el.endNodeId) * 3,
                nodeIndexMap.getValue(el.endNodeId) * 3 + 1,
                nodeIndexMap.getValue(el.endNodeId) * 3 + 2
            )

            for (r in 0 until 6) {
                for (c in 0 until 6) {
                    globalK[elDofs[r]][elDofs[c]] += kGlobal[r][c]
                }
            }

            // الأحمال الموزعة على العنصر + الوزن الذاتي
            val userGravity = distributedLoads
                .filter { it.elementId == el.id && it.loadCaseId == loadCase.id }
                .sumOf { it.uniformGravityKNm }

            val selfWeightGravity = el.section.areaM2 * el.material.densityKNm3 * loadCase.selfWeightMultiplier
            val totalGravityKNm = userGravity + selfWeightGravity

            // qGlobalZ = -totalGravityKNm (لأن Z موجب للأعلى)
            val qGlobalZ = -totalGravityKNm
            val qLocalAxial = qGlobalZ * sinA
            val qLocalTransverse = qGlobalZ * cosA

            val feLocal = fixedEndForcesLocal(length, qLocalAxial, qLocalTransverse)
            elementFixedEndLocal[el.id] = feLocal

            // F_eq_global = T^T * feLocal (إشارة معاكسة للقوى الثابتة عند التجميع في K*u = F_ext - F_eq)
            val feGlobal = multiplyTransposeV(tMat, feLocal)
            for (r in 0 until 6) {
                globalEquivalentLoad[elDofs[r]] -= feGlobal[r]
            }
        }

        // تحديد درجات الحرية المقيدة والحرة
        val restrainedDofs = mutableSetOf<Int>()
        nodes.forEachIndexed { idx, node ->
            val base = idx * 3
            if (node.restrainUx) restrainedDofs.add(base)
            if (node.restrainUz) restrainedDofs.add(base + 1)
            if (node.restrainRy) restrainedDofs.add(base + 2)
        }

        val freeDofs = (0 until dofCount).filter { it !in restrainedDofs }
        val kFree = Array(freeDofs.size) { DoubleArray(freeDofs.size) }
        val fFree = DoubleArray(freeDofs.size)

        for (i in freeDofs.indices) {
            fFree[i] = globalEquivalentLoad[freeDofs[i]]
            for (j in freeDofs.indices) {
                kFree[i][j] = globalK[freeDofs[i]][freeDofs[j]]
            }
        }

        val uFree = solveLinearSystem(kFree, fFree)
        val dispGlobal = DoubleArray(dofCount)
        for (i in freeDofs.indices) {
            dispGlobal[freeDofs[i]] = uFree[i]
        }

        // ردود الأفعال: R = K * u + F_eq_global
        val reactionsGlobal = DoubleArray(dofCount)
        for (r in 0 until dofCount) {
            var ku = 0.0
            for (c in 0 until dofCount) {
                ku += globalK[r][c] * dispGlobal[c]
            }
            val feGlobalFromEl = sumElementFixedEndGlobal(elements, elementGeometry, elementFixedEndLocal, nodeIndexMap, r)
            reactionsGlobal[r] = ku + feGlobalFromEl
        }

        val nodeDispMap = linkedMapOf<Int, DoubleArray>()
        val reactionMap = linkedMapOf<Int, DoubleArray>()
        nodes.forEachIndexed { idx, node ->
            val b = idx * 3
            nodeDispMap[node.id] = doubleArrayOf(dispGlobal[b], dispGlobal[b + 1], dispGlobal[b + 2])
            if (node.restrainUx || node.restrainUz || node.restrainRy) {
                reactionMap[node.id] = doubleArrayOf(
                    if (node.restrainUx) reactionsGlobal[b] else 0.0,
                    if (node.restrainUz) reactionsGlobal[b + 1] else 0.0,
                    if (node.restrainRy) reactionsGlobal[b + 2] else 0.0
                )
            }
        }

        val elementResults = linkedMapOf<String, FrameElementResult>()
        var maxBeamMoment = 0.0
        var maxBeamMomentStation = 0.0

        for (el in elements) {
            val geom = elementGeometry.getValue(el.id)
            val tMat = transformationMatrix(geom.cosA, geom.sinA)
            val b = nodeIndexMap.getValue(el.startNodeId) * 3
            val e = nodeIndexMap.getValue(el.endNodeId) * 3

            val uGlobalEl = doubleArrayOf(
                dispGlobal[b], dispGlobal[b + 1], dispGlobal[b + 2],
                dispGlobal[e], dispGlobal[e + 1], dispGlobal[e + 2]
            )
            val uLocalEl = multiplyMV(tMat, uGlobalEl)
            val kLocal = localFrameStiffness(el, geom.length)
            val feLocal = elementFixedEndLocal.getValue(el.id)

            val forcesLocal = DoubleArray(6) { i ->
                var sum = feLocal[i]
                for (j in 0 until 6) sum += kLocal[i][j] * uLocalEl[j]
                sum
            }

            val userGravity = distributedLoads
                .filter { it.elementId == el.id && it.loadCaseId == loadCase.id }
                .sumOf { it.uniformGravityKNm }
            val selfWeightGravity = el.section.areaM2 * el.material.densityKNm3 * loadCase.selfWeightMultiplier
            val qTransverse = (-userGravity - selfWeightGravity) * geom.cosA
            val qAxial = (-userGravity - selfWeightGravity) * geom.sinA

            val stations = buildStations(el, geom.length, uLocalEl, forcesLocal, qAxial, qTransverse)
            val maxM = stations.maxOfOrNull { abs(it.momentKNm) } ?: 0.0
            val maxV = stations.maxOfOrNull { abs(it.shearKN) } ?: 0.0

            if (el.section.role == FrameElementRole.BEAM) {
                val peakStation = stations.maxByOrNull { abs(it.momentKNm) }
                if (peakStation != null && abs(peakStation.momentKNm) > maxBeamMoment) {
                    maxBeamMoment = abs(peakStation.momentKNm)
                    maxBeamMomentStation = peakStation.distanceMeters
                }
            }

            elementResults[el.id] = FrameElementResult(
                elementId = el.id,
                startForcesLocal = doubleArrayOf(forcesLocal[0], forcesLocal[1], forcesLocal[2]),
                endForcesLocal = doubleArrayOf(forcesLocal[3], forcesLocal[4], forcesLocal[5]),
                stations = stations,
                maxMomentAbsKNm = maxM,
                maxShearAbsKNm = maxV
            )
        }

        return FrameAnalysisReport(
            loadCaseId = loadCase.id,
            loadCaseName = loadCase.name,
            nodeDisplacements = nodeDispMap,
            supportReactions = reactionMap,
            elementResults = elementResults,
            maxBeamMomentKNm = maxBeamMoment,
            maxBeamMomentStationM = maxBeamMomentStation
        )
    }

    private fun combineReports(
        combo: FrameLoadCase,
        reportsWithFactors: List<Pair<FrameAnalysisReport, Double>>
    ): FrameAnalysisReport {
        val first = reportsWithFactors.first().first
        val disp = linkedMapOf<Int, DoubleArray>()
        for (nodeId in first.nodeDisplacements.keys) {
            val arr = DoubleArray(3)
            for ((rep, f) in reportsWithFactors) {
                val d = rep.nodeDisplacements[nodeId] ?: continue
                for (i in 0 until 3) arr[i] += d[i] * f
            }
            disp[nodeId] = arr
        }

        val react = linkedMapOf<Int, DoubleArray>()
        for (nodeId in first.supportReactions.keys) {
            val arr = DoubleArray(3)
            for ((rep, f) in reportsWithFactors) {
                val r = rep.supportReactions[nodeId] ?: continue
                for (i in 0 until 3) arr[i] += r[i] * f
            }
            react[nodeId] = arr
        }

        val elResults = linkedMapOf<String, FrameElementResult>()
        var maxBeamM = 0.0
        var maxBeamStation = 0.0

        for ((elId, baseEl) in first.elementResults) {
            val startF = DoubleArray(3)
            val endF = DoubleArray(3)
            val stationCount = baseEl.stations.size
            val stations = (0 until stationCount).map { idx ->
                var axial = 0.0
                var shear = 0.0
                var moment = 0.0
                var defl = 0.0
                var x = baseEl.stations[idx].distanceMeters
                for ((rep, f) in reportsWithFactors) {
                    val st = rep.elementResults[elId]?.stations?.getOrNull(idx) ?: continue
                    x = st.distanceMeters
                    axial += st.axialKN * f
                    shear += st.shearKN * f
                    moment += st.momentKNm * f
                    defl += st.deflectionLocalM * f
                }
                ElementStationForce(idx, x, axial, shear, moment, defl)
            }

            for ((rep, f) in reportsWithFactors) {
                val er = rep.elementResults[elId] ?: continue
                for (i in 0 until 3) {
                    startF[i] += er.startForcesLocal[i] * f
                    endF[i] += er.endForcesLocal[i] * f
                }
            }

            val peak = stations.maxByOrNull { abs(it.momentKNm) }
            if (peak != null && abs(peak.momentKNm) > maxBeamM) {
                maxBeamM = abs(peak.momentKNm)
                maxBeamStation = peak.distanceMeters
            }

            elResults[elId] = FrameElementResult(
                elementId = elId,
                startForcesLocal = startF,
                endForcesLocal = endF,
                stations = stations,
                maxMomentAbsKNm = stations.maxOfOrNull { abs(it.momentKNm) } ?: 0.0,
                maxShearAbsKNm = stations.maxOfOrNull { abs(it.shearKN) } ?: 0.0
            )
        }

        return FrameAnalysisReport(
            loadCaseId = combo.id,
            loadCaseName = combo.name,
            nodeDisplacements = disp,
            supportReactions = react,
            elementResults = elResults,
            maxBeamMomentKNm = maxBeamM,
            maxBeamMomentStationM = maxBeamStation
        )
    }

    private fun buildStations(
        el: FrameElement2D,
        length: Double,
        uLocal: DoubleArray,
        forcesLocal: DoubleArray,
        qAxial: Double,
        qTransverse: Double
    ): List<ElementStationForce> {
        val count = el.outputStations.coerceAtLeast(2)
        val n1 = forcesLocal[0]
        val v1 = forcesLocal[1]
        val m1 = forcesLocal[2]
        val theta1 = uLocal[2]
        val theta2 = uLocal[5]

        return (0 until count).map { idx ->
            val ratio = idx.toDouble() / (count - 1)
            val x = ratio * length
            val axial = -n1 - qAxial * x
            val shear = v1 + qTransverse * x
            val moment = -m1 + v1 * x + 0.5 * qTransverse * x * x

            // شكل هيرميت التقريبي للانحناء المحلي
            val xi = x / length
            val h1 = 1 - 3 * xi * xi + 2 * xi * xi * xi
            val h2 = x * (1 - xi) * (1 - xi)
            val h3 = 3 * xi * xi - 2 * xi * xi * xi
            val h4 = x * (xi * xi - xi)
            val defl = h1 * uLocal[1] + h2 * theta1 + h3 * uLocal[4] + h4 * theta2

            ElementStationForce(idx, x, axial, shear, moment, defl)
        }
    }

    private fun localFrameStiffness(el: FrameElement2D, l: Double): Array<DoubleArray> {
        val eaL = el.material.modulusKPa * el.section.areaM2 / l
        val ei = el.material.modulusKPa * el.section.inertiaM4
        val eiL3 = ei / (l * l * l)
        val eiL2 = ei / (l * l)
        val eiL = ei / l

        return arrayOf(
            doubleArrayOf(eaL, 0.0, 0.0, -eaL, 0.0, 0.0),
            doubleArrayOf(0.0, 12 * eiL3, 6 * eiL2, 0.0, -12 * eiL3, 6 * eiL2),
            doubleArrayOf(0.0, 6 * eiL2, 4 * eiL, 0.0, -6 * eiL2, 2 * eiL),
            doubleArrayOf(-eaL, 0.0, 0.0, eaL, 0.0, 0.0),
            doubleArrayOf(0.0, -12 * eiL3, -6 * eiL2, 0.0, 12 * eiL3, -6 * eiL2),
            doubleArrayOf(0.0, 6 * eiL2, 2 * eiL, 0.0, -6 * eiL2, 4 * eiL)
        )
    }

    private fun fixedEndForcesLocal(l: Double, qAxial: Double, qTransverse: Double): DoubleArray {
        val fa = qAxial * l / 2.0
        val fv = qTransverse * l / 2.0
        val fm = qTransverse * l * l / 12.0
        return doubleArrayOf(fa, fv, fm, fa, fv, -fm)
    }

    private fun transformationMatrix(c: Double, s: Double): Array<DoubleArray> = arrayOf(
        doubleArrayOf(c, s, 0.0, 0.0, 0.0, 0.0),
        doubleArrayOf(-s, c, 0.0, 0.0, 0.0, 0.0),
        doubleArrayOf(0.0, 0.0, 1.0, 0.0, 0.0, 0.0),
        doubleArrayOf(0.0, 0.0, 0.0, c, s, 0.0),
        doubleArrayOf(0.0, 0.0, 0.0, -s, c, 0.0),
        doubleArrayOf(0.0, 0.0, 0.0, 0.0, 0.0, 1.0)
    )

    private fun multiplyAtKA(t: Array<DoubleArray>, k: Array<DoubleArray>): Array<DoubleArray> {
        val kt = Array(6) { DoubleArray(6) }
        for (i in 0 until 6) {
            for (j in 0 until 6) {
                var s = 0.0
                for (m in 0 until 6) s += k[i][m] * t[m][j]
                kt[i][j] = s
            }
        }
        val res = Array(6) { DoubleArray(6) }
        for (i in 0 until 6) {
            for (j in 0 until 6) {
                var s = 0.0
                for (m in 0 until 6) s += t[m][i] * kt[m][j]
                res[i][j] = s
            }
        }
        return res
    }

    private fun multiplyTransposeV(t: Array<DoubleArray>, v: DoubleArray): DoubleArray {
        val res = DoubleArray(6)
        for (i in 0 until 6) {
            var s = 0.0
            for (j in 0 until 6) s += t[j][i] * v[j]
            res[i] = s
        }
        return res
    }

    private fun multiplyMV(m: Array<DoubleArray>, v: DoubleArray): DoubleArray {
        val res = DoubleArray(6)
        for (i in 0 until 6) {
            var s = 0.0
            for (j in 0 until 6) s += m[i][j] * v[j]
            res[i] = s
        }
        return res
    }

    private fun sumElementFixedEndGlobal(
        elements: List<FrameElement2D>,
        geomMap: Map<String, ElementGeom>,
        feLocalMap: Map<String, DoubleArray>,
        nodeIndexMap: Map<Int, Int>,
        globalDof: Int
    ): Double {
        var total = 0.0
        for (el in elements) {
            val geom = geomMap.getValue(el.id)
            val tMat = transformationMatrix(geom.cosA, geom.sinA)
            val feGlobal = multiplyTransposeV(tMat, feLocalMap.getValue(el.id))
            val dofs = intArrayOf(
                nodeIndexMap.getValue(el.startNodeId) * 3,
                nodeIndexMap.getValue(el.startNodeId) * 3 + 1,
                nodeIndexMap.getValue(el.startNodeId) * 3 + 2,
                nodeIndexMap.getValue(el.endNodeId) * 3,
                nodeIndexMap.getValue(el.endNodeId) * 3 + 1,
                nodeIndexMap.getValue(el.endNodeId) * 3 + 2
            )
            for (i in 0 until 6) {
                if (dofs[i] == globalDof) total += feGlobal[i]
            }
        }
        return total
    }

    private fun solveLinearSystem(aIn: Array<DoubleArray>, bIn: DoubleArray): DoubleArray {
        val n = bIn.size
        val a = Array(n) { i -> aIn[i].copyOf() }
        val b = bIn.copyOf()

        for (col in 0 until n) {
            var pivotRow = col
            var maxVal = abs(a[col][col])
            for (row in col + 1 until n) {
                val v = abs(a[row][col])
                if (v > maxVal) {
                    maxVal = v
                    pivotRow = row
                }
            }
            require(maxVal > 1e-12) { "Singular global stiffness matrix" }

            if (pivotRow != col) {
                val tmpRow = a[col]
                a[col] = a[pivotRow]
                a[pivotRow] = tmpRow
                val tmpB = b[col]
                b[col] = b[pivotRow]
                b[pivotRow] = tmpB
            }

            val pivot = a[col][col]
            for (row in col + 1 until n) {
                val factor = a[row][col] / pivot
                for (k in col until n) a[row][k] -= factor * a[col][k]
                b[row] -= factor * b[col]
            }
        }

        val x = DoubleArray(n)
        for (i in n - 1 downTo 0) {
            var sum = b[i]
            for (j in i + 1 until n) sum -= a[i][j] * x[j]
            x[i] = sum / a[i][i]
        }
        return x
    }

    private data class ElementGeom(
        val length: Double,
        val cosA: Double,
        val sinA: Double
    )
}
