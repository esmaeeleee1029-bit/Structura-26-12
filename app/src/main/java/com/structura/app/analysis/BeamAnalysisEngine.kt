package com.structura.app.analysis

import com.structura.app.model.BeamAnalysisResult
import com.structura.app.model.BeamNode
import com.structura.app.model.BeamSegment
import com.structura.app.model.NodeReaction
import com.structura.app.model.SegmentResult
import com.structura.app.model.StationResult
import kotlin.math.abs

class BeamAnalysisEngine(
    private val stationsPerSegment: Int = 20
) {

    fun analyze(
        nodes: List<BeamNode>,
        segments: List<BeamSegment>
    ): BeamAnalysisResult {
        require(nodes.size >= 2) { "يجب إدخال عقدتين على الأقل." }
        require(segments.isNotEmpty()) { "يجب إدخال قطعة واحدة على الأقل." }
        require(stationsPerSegment >= 2) { "عدد المحطات في كل قطعة يجب أن يكون 2 أو أكثر." }

        val nodeIndexMap = nodes.mapIndexed { idx, node -> node.id to idx }.toMap()
        val numNodes = nodes.size
        val totalDof = numNodes * 2

        val kGlobal = Array(totalDof) { DoubleArray(totalDof) }
        val fEquivalentGlobal = DoubleArray(totalDof)

        data class LocalElemData(
            val segment: BeamSegment,
            val iIdx: Int,
            val jIdx: Int,
            val kLocal: Array<DoubleArray>,
            val fefLocal: DoubleArray
        )

        val elemDataList = mutableListOf<LocalElemData>()

        for (seg in segments) {
            val iIdx = nodeIndexMap[seg.startNodeId]
                ?: error("العقدة الابتدائية غير موجودة: ${seg.startNodeId}")
            val jIdx = nodeIndexMap[seg.endNodeId]
                ?: error("العقدة النهائية غير موجودة: ${seg.endNodeId}")

            val l = seg.lengthM
            require(l > 0.0) { "طول القطعة ${seg.id} يجب أن يكون أكبر من الصفر." }

            val ei = seg.eModulusKnM2 * seg.iMomentM4
            val w = seg.uniformLoadKnPerM

            val c1 = 12.0 * ei / (l * l * l)
            val c2 = 6.0 * ei / (l * l)
            val c3 = 4.0 * ei / l
            val c4 = 2.0 * ei / l

            val kLocal = arrayOf(
                doubleArrayOf(c1, c2, -c1, c2),
                doubleArrayOf(c2, c3, -c2, c4),
                doubleArrayOf(-c1, -c2, c1, -c2),
                doubleArrayOf(c2, c4, -c2, c3)
            )

            // ردود الأفعال الثابتة للحمل الموزع w للأسفل
            var vzFixed = w * l / 2.0
            var myFixedStart = w * l * l / 12.0
            var myFixedEnd = -w * l * l / 12.0

            // إضافة تأثير الأحمال المركزة داخل القطعة
            for (pt in seg.pointLoads) {
                val a = pt.distanceFromStartM
                require(a in 0.0..l) {
                    "موقع الحمل المركز (${a}m) خارج طول القطعة ${seg.id} (${l}m)."
                }
                val b = l - a
                val p = pt.loadKn
                vzFixed += p * b * b * (3.0 * a + b) / (l * l * l)
                myFixedStart += p * a * b * b / (l * l)
                myFixedEnd -= p * a * a * b / (l * l)
                val vzRight = p * a * a * (a + 3.0 * b) / (l * l * l)
                // نجمع الـ FEF كقوى طرفية [Vz_i, My_i, Vz_j, My_j]
                // ملاحظة: سنحسب Vz_j بدقة عبر (w*l + sum(P) - Vz_i) لاحقاً
                val unused = vzRight
                @Suppress("UNUSED_VARIABLE")
                val _check = unused
            }

            // Vz_j عند التثبيت التام = إجمالي الأحمال الرأسية - Vz_i
            val totalPointLoad = seg.pointLoads.sumOf { it.loadKn }
            val vzFixedEnd = (w * l + totalPointLoad) - vzFixed

            val fefLocal = doubleArrayOf(vzFixed, myFixedStart, vzFixedEnd, myFixedEnd)
            val equivalentNodalLoad = doubleArrayOf(-vzFixed, -myFixedStart, -vzFixedEnd, -myFixedEnd)

            val dofs = intArrayOf(2 * iIdx, 2 * iIdx + 1, 2 * jIdx, 2 * jIdx + 1)

            for (r in 0..3) {
                fEquivalentGlobal[dofs[r]] += equivalentNodalLoad[r]
                for (c in 0..3) {
                    kGlobal[dofs[r]][dofs[c]] += kLocal[r][c]
                }
            }

            elemDataList.add(LocalElemData(seg, iIdx, jIdx, kLocal, fefLocal))
        }

        val isFixed = BooleanArray(totalDof)
        for ((idx, node) in nodes.withIndex()) {
            if (node.restraints.uz) isFixed[2 * idx] = true
            if (node.restraints.ry) isFixed[2 * idx + 1] = true
        }

        val freeDofs = (0 until totalDof).filter { !isFixed[it] }
        val uGlobal = DoubleArray(totalDof)

        if (freeDofs.isNotEmpty()) {
            val nFree = freeDofs.size
            val kff = Array(nFree) { DoubleArray(nFree) }
            val ff = DoubleArray(nFree)

            for (r in 0 until nFree) {
                val gr = freeDofs[r]
                ff[r] = fEquivalentGlobal[gr]
                for (c in 0 until nFree) {
                    val gc = freeDofs[c]
                    kff[r][c] = kGlobal[gr][gc]
                }
            }

            val uFree = solveLinearSystem(kff, ff)
            for (i in 0 until nFree) {
                uGlobal[freeDofs[i]] = uFree[i]
            }
        }

        val rGlobal = DoubleArray(totalDof)
        for (r in 0 until totalDof) {
            var ku = 0.0
            for (c in 0 until totalDof) {
                ku += kGlobal[r][c] * uGlobal[c]
            }
            rGlobal[r] = ku - fEquivalentGlobal[r]
        }

        val dispMap = mutableMapOf<String, Double>()
        val rotMap = mutableMapOf<String, Double>()
        val reactions = mutableListOf<NodeReaction>()

        for ((idx, node) in nodes.withIndex()) {
            val uz = uGlobal[2 * idx]
            val ry = uGlobal[2 * idx + 1]
            dispMap[node.id] = uz
            rotMap[node.id] = ry

            if (node.restraints.uz || node.restraints.ry) {
                reactions.add(
                    NodeReaction(
                        nodeId = node.id,
                        forceZKn = if (node.restraints.uz) rGlobal[2 * idx] else 0.0,
                        momentYKnM = if (node.restraints.ry) rGlobal[2 * idx + 1] else 0.0
                    )
                )
            }
        }

        val segmentResults = elemDataList.map { elem ->
            val seg = elem.segment
            val l = seg.lengthM
            val ei = seg.eModulusKnM2 * seg.iMomentM4
            val w = seg.uniformLoadKnPerM
            val startNode = nodes[elem.iIdx]
            val endNode = nodes[elem.jIdx]

            val uElem = doubleArrayOf(
                uGlobal[2 * elem.iIdx],
                uGlobal[2 * elem.iIdx + 1],
                uGlobal[2 * elem.jIdx],
                uGlobal[2 * elem.jIdx + 1]
            )

            val fEnd = DoubleArray(4)
            for (r in 0..3) {
                var sum = elem.fefLocal[r]
                for (c in 0..3) {
                    sum += elem.kLocal[r][c] * uElem[c]
                }
                fEnd[r] = sum
            }

            val v0 = fEnd[0]
            val m0 = -fEnd[1]
            val w0 = uElem[0]
            val theta0 = uElem[1]

            val stations = (0..stationsPerSegment).map { step ->
                val ratio = step.toDouble() / stationsPerSegment.toDouble()
                val x = ratio * l
                val xGlobal = startNode.x + (endNode.x - startNode.x) * ratio

                var pointShearDrop = 0.0
                var pointMomentDrop = 0.0
                var pointDeflectionTerm = 0.0

                for (pt in seg.pointLoads) {
                    val a = pt.distanceFromStartM
                    if (x > a) {
                        val dx = x - a
                        pointShearDrop += pt.loadKn
                        pointMomentDrop += pt.loadKn * dx
                        pointDeflectionTerm += (pt.loadKn * dx * dx * dx) / (6.0 * ei)
                    }
                }

                val vX = v0 - w * x - pointShearDrop
                val mX = m0 + v0 * x - 0.5 * w * x * x - pointMomentDrop
                val wX = w0 +
                    theta0 * x +
                    (m0 * x * x) / (2.0 * ei) +
                    (v0 * x * x * x) / (6.0 * ei) -
                    (w * x * x * x * x) / (24.0 * ei) -
                    pointDeflectionTerm

                StationResult(
                    xGlobalM = xGlobal,
                    shearKn = vX,
                    momentKnM = mX,
                    deflectionM = wX
                )
            }

            SegmentResult(segmentId = seg.id, stations = stations)
        }

        return BeamAnalysisResult(
            displacementsUzM = dispMap,
            rotationsRyRad = rotMap,
            reactions = reactions,
            segmentResults = segmentResults
        )
    }

    private fun solveLinearSystem(a: Array<DoubleArray>, b: DoubleArray): DoubleArray {
        val n = b.size
        val aug = Array(n) { r -> DoubleArray(n + 1) { c -> if (c < n) a[r][c] else b[r] } }

        for (col in 0 until n) {
            var pivotRow = col
            var maxVal = abs(aug[col][col])
            for (row in col + 1 until n) {
                val v = abs(aug[row][col])
                if (v > maxVal) {
                    maxVal = v
                    pivotRow = row
                }
            }
            require(maxVal > 1e-12) { "مصفوفة الجساءة منفردة أو غير مستقرة (تحقق من المساند)." }

            if (pivotRow != col) {
                val tmp = aug[col]
                aug[col] = aug[pivotRow]
                aug[pivotRow] = tmp
            }

            val pivot = aug[col][col]
            for (row in col + 1 until n) {
                val factor = aug[row][col] / pivot
                for (c in col..n) {
                    aug[row][c] -= factor * aug[col][c]
                }
            }
        }

        val x = DoubleArray(n)
        for (i in n - 1 downTo 0) {
            var sum = aug[i][n]
            for (j in i + 1 until n) {
                sum -= aug[i][j] * x[j]
            }
            x[i] = sum / aug[i][i]
        }
        return x
    }
}
