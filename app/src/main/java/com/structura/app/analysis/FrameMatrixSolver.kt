package com.structura.app.analysis

import com.structura.app.model.FrameDesignReport
import com.structura.app.model.FrameElement
import com.structura.app.model.FrameElementResult
import com.structura.app.model.FrameElementType
import com.structura.app.model.FrameNode
import com.structura.app.model.FrameSupportReaction
import com.structura.app.model.NodalLoad
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sqrt

object FrameMatrixSolver {

    fun solve(
        nodes: List<FrameNode>,
        elements: List<FrameElement>,
        nodalLoads: List<NodalLoad> = emptyList(),
        title: String = "تحليل الإطار المستوي"
    ): FrameDesignReport {
        require(nodes.isNotEmpty()) { "قائمة العقد فارغة." }
        require(elements.isNotEmpty()) { "قائمة العناصر فارغة." }

        val nodeIndex = nodes.mapIndexed { idx, node -> node.id to idx }.toMap()
        val dofCount = nodes.size * 3

        val globalK = Array(dofCount) { DoubleArray(dofCount) }
        val globalF = DoubleArray(dofCount)
        val equivalentF = DoubleArray(dofCount)

        elements.forEach { el ->
            val startIdx = nodeIndex[el.startNodeId]
                ?: error("العقدة الابتدائية غير موجودة: ${el.startNodeId}")
            val endIdx = nodeIndex[el.endNodeId]
                ?: error("العقدة النهائية غير موجودة: ${el.endNodeId}")

            val startNode = nodes[startIdx]
            val endNode = nodes[endIdx]

            val dx = endNode.xM - startNode.xM
            val dy = endNode.yM - startNode.yM
            val lengthM = hypot(dx, dy)
            require(lengthM > 1e-9) { "طول العنصر ${el.id} غير صالح." }

            val cosA = dx / lengthM
            val sinA = dy / lengthM

            val areaM2 = el.section.width * el.section.depth
            val inertiaM4 = (el.section.width * el.section.depth * el.section.depth * el.section.depth) / 12.0
            val youngModulusKnM2 = concreteYoungModulusKnM2(el.section.material.fckOrFc)

            val localK = buildLocalFrameStiffness(
                e = youngModulusKnM2,
                a = areaM2,
                i = inertiaM4,
                l = lengthM
            )

            val transformT = buildTransformationMatrix(cosA, sinA)
            val globalElementK = transformGlobalStiffness(localK, transformT)

            val localFef = if (el.type == FrameElementType.BEAM && abs(el.distributedLoadKnM) > 0.0) {
                val w = el.distributedLoadKnM
                val vEnd = w * lengthM / 2.0
                val mEnd = w * lengthM * lengthM / 12.0
                doubleArrayOf(0.0, -vEnd, -mEnd, 0.0, -vEnd, mEnd)
            } else {
                DoubleArray(6)
            }

            val globalElementFef = transformVectorToGlobal(localFef, transformT)

            val mapDofs = intArrayOf(
                startIdx * 3, startIdx * 3 + 1, startIdx * 3 + 2,
                endIdx * 3, endIdx * 3 + 1, endIdx * 3 + 2
            )

            for (r in 0 until 6) {
                equivalentF[mapDofs[r]] += globalElementFef[r]
                for (c in 0 until 6) {
                    globalK[mapDofs[r]][mapDofs[c]] += globalElementK[r][c]
                }
            }
        }

        nodalLoads.forEach { load ->
            val idx = nodeIndex[load.nodeId] ?: return@forEach
            globalF[idx * 3] += load.fxKn
            globalF[idx * 3 + 1] += load.fyKn
            globalF[idx * 3 + 2] += load.mzKnM
        }

        val rhs = DoubleArray(dofCount) { i -> globalF[i] - equivalentF[i] }

        val restrainedDofs = BooleanArray(dofCount)
        nodes.forEachIndexed { idx, node ->
            restrainedDofs[idx * 3] = node.restraints.ux
            restrainedDofs[idx * 3 + 1] = node.restraints.uy
            restrainedDofs[idx * 3 + 2] = node.restraints.rz
        }

        val freeDofs = (0 until dofCount).filter { !restrainedDofs[it] }
        val displacements = DoubleArray(dofCount)

        if (freeDofs.isNotEmpty()) {
            val reducedK = Array(freeDofs.size) { r ->
                DoubleArray(freeDofs.size) { c ->
                    globalK[freeDofs[r]][freeDofs[c]]
                }
            }
            val reducedRhs = DoubleArray(freeDofs.size) { r -> rhs[freeDofs[r]] }
            val solvedFree = solveLinearSystem(reducedK, reducedRhs)
            freeDofs.forEachIndexed { i, dof -> displacements[dof] = solvedFree[i] }
        }

        // استخراج القوى الداخلية الفعلية من الإزاحات المحلية + FEF
        val elementResults = elements.map { el ->
            val startIdx = nodeIndex.getValue(el.startNodeId)
            val endIdx = nodeIndex.getValue(el.endNodeId)

            val startNode = nodes[startIdx]
            val endNode = nodes[endIdx]

            val dx = endNode.xM - startNode.xM
            val dy = endNode.yM - startNode.yM
            val lengthM = hypot(dx, dy)
            val cosA = dx / lengthM
            val sinA = dy / lengthM

            val areaM2 = el.section.width * el.section.depth
            val inertiaM4 = (el.section.width * el.section.depth * el.section.depth * el.section.depth) / 12.0
            val youngModulusKnM2 = concreteYoungModulusKnM2(el.section.material.fckOrFc)

            val localK = buildLocalFrameStiffness(
                e = youngModulusKnM2,
                a = areaM2,
                i = inertiaM4,
                l = lengthM
            )
            val transformT = buildTransformationMatrix(cosA, sinA)

            val uGlobal = doubleArrayOf(
                displacements[startIdx * 3],
                displacements[startIdx * 3 + 1],
                displacements[startIdx * 3 + 2],
                displacements[endIdx * 3],
                displacements[endIdx * 3 + 1],
                displacements[endIdx * 3 + 2]
            )
            val uLocal = transformVectorFromGlobal(uGlobal, transformT)

            val localFef = if (el.type == FrameElementType.BEAM && abs(el.distributedLoadKnM) > 0.0) {
                val w = el.distributedLoadKnM
                val vEnd = w * lengthM / 2.0
                val mEnd = w * lengthM * lengthM / 12.0
                doubleArrayOf(0.0, -vEnd, -mEnd, 0.0, -vEnd, mEnd)
            } else {
                DoubleArray(6)
            }

            val fLocal = DoubleArray(6) { r ->
                var sum = localFef[r]
                for (c in 0 until 6) sum += localK[r][c] * uLocal[c]
                sum
            }

            // fLocal: [N1, V1, M1, N2, V2, M2]
            val axialKn = max(abs(fLocal[0]), abs(fLocal[3]))
            val shearFromEnds = max(abs(fLocal[1]), abs(fLocal[4]))
            val spanShear = if (el.type == FrameElementType.BEAM) {
                abs(el.distributedLoadKnM) * lengthM / 2.0
            } else {
                0.0
            }
            val maxShearKn = max(shearFromEnds, spanShear)

            val endMomentMax = max(abs(fLocal[2]), abs(fLocal[5]))
            val midSpanApprox = if (el.type == FrameElementType.BEAM) {
                abs(abs(el.distributedLoadKnM) * lengthM * lengthM / 8.0 - 0.5 * (abs(fLocal[2]) + abs(fLocal[5])))
            } else {
                0.0
            }
            val maxMomentKnM = max(endMomentMax, midSpanApprox)

            FrameElementResult(
                elementId = el.id,
                type = el.type,
                axialKn = axialKn,
                maxShearKn = maxShearKn,
                maxMomentKnM = maxMomentKnM,
                startMomentKnM = fLocal[2],
                endMomentKnM = fLocal[5]
            )
        }

        // R = K * U + F_eq - F_ext
        val reactions = nodes.mapIndexedNotNull { idx, node ->
            val hasAnyRestraint = node.restraints.ux || node.restraints.uy || node.restraints.rz
            if (!hasAnyRestraint) return@mapIndexedNotNull null

            val d0 = idx * 3
            val d1 = d0 + 1
            val d2 = d0 + 2

            val ku0 = dotRow(globalK[d0], displacements)
            val ku1 = dotRow(globalK[d1], displacements)
            val ku2 = dotRow(globalK[d2], displacements)

            FrameSupportReaction(
                nodeId = node.id,
                rxKn = if (node.restraints.ux) ku0 + equivalentF[d0] - globalF[d0] else 0.0,
                ryKn = if (node.restraints.uy) ku1 + equivalentF[d1] - globalF[d1] else 0.0,
                mzKnM = if (node.restraints.rz) ku2 + equivalentF[d2] - globalF[d2] else 0.0
            )
        }

        return FrameDesignReport(
            title = title,
            elements = elementResults,
            reactions = reactions
        )
    }

    private fun concreteYoungModulusKnM2(fcMpa: Double): Double {
        val eMpa = 4700.0 * sqrt(max(fcMpa, 1.0))
        return eMpa * 1000.0
    }

    private fun buildLocalFrameStiffness(
        e: Double,
        a: Double,
        i: Double,
        l: Double
    ): Array<DoubleArray> {
        val eaL = e * a / l
        val eFactor = e * i / (l * l * l)

        return arrayOf(
            doubleArrayOf(eaL, 0.0, 0.0, -eaL, 0.0, 0.0),
            doubleArrayOf(0.0, 12.0 * eFactor, 6.0 * l * eFactor, 0.0, -12.0 * eFactor, 6.0 * l * eFactor),
            doubleArrayOf(0.0, 6.0 * l * eFactor, 4.0 * l * l * eFactor, 0.0, -6.0 * l * eFactor, 2.0 * l * l * eFactor),
            doubleArrayOf(-eaL, 0.0, 0.0, eaL, 0.0, 0.0),
            doubleArrayOf(0.0, -12.0 * eFactor, -6.0 * l * eFactor, 0.0, 12.0 * eFactor, -6.0 * l * eFactor),
            doubleArrayOf(0.0, 6.0 * l * eFactor, 2.0 * l * l * eFactor, 0.0, -6.0 * l * eFactor, 4.0 * l * l * eFactor)
        )
    }

    private fun buildTransformationMatrix(cosA: Double, sinA: Double): Array<DoubleArray> {
        val block = arrayOf(
            doubleArrayOf(cosA, sinA, 0.0),
            doubleArrayOf(-sinA, cosA, 0.0),
            doubleArrayOf(0.0, 0.0, 1.0)
        )
        return Array(6) { r ->
            DoubleArray(6) { c ->
                when {
                    r < 3 && c < 3 -> block[r][c]
                    r >= 3 && c >= 3 -> block[r - 3][c - 3]
                    else -> 0.0
                }
            }
        }
    }

    private fun transformGlobalStiffness(
        localK: Array<DoubleArray>,
        t: Array<DoubleArray>
    ): Array<DoubleArray> {
        val temp = Array(6) { r ->
            DoubleArray(6) { c ->
                var sum = 0.0
                for (k in 0 until 6) sum += t[k][r] * localK[k][c]
                sum
            }
        }
        return Array(6) { r ->
            DoubleArray(6) { c ->
                var sum = 0.0
                for (k in 0 until 6) sum += temp[r][k] * t[k][c]
                sum
            }
        }
    }

    private fun transformVectorToGlobal(
        localVec: DoubleArray,
        t: Array<DoubleArray>
    ): DoubleArray {
        return DoubleArray(6) { r ->
            var sum = 0.0
            for (c in 0 until 6) sum += t[c][r] * localVec[c]
            sum
        }
    }

    private fun transformVectorFromGlobal(
        globalVec: DoubleArray,
        t: Array<DoubleArray>
    ): DoubleArray {
        return DoubleArray(6) { r ->
            var sum = 0.0
            for (c in 0 until 6) sum += t[r][c] * globalVec[c]
            sum
        }
    }

    private fun dotRow(row: DoubleArray, vec: DoubleArray): Double {
        var sum = 0.0
        for (i in row.indices) sum += row[i] * vec[i]
        return sum
    }

    private fun solveLinearSystem(matrix: Array<DoubleArray>, rhs: DoubleArray): DoubleArray {
        val n = rhs.size
        val aug = Array(n) { r ->
            DoubleArray(n + 1) { c ->
                if (c < n) matrix[r][c] else rhs[r]
            }
        }

        for (col in 0 until n) {
            var pivotRow = col
            for (row in col + 1 until n) {
                if (abs(aug[row][col]) > abs(aug[pivotRow][col])) {
                    pivotRow = row
                }
            }
            val pivotVal = aug[pivotRow][col]
            require(abs(pivotVal) > 1e-12) { "مصفوفة الصلابة مفردة أو المساند غير كافية للاتزان." }

            if (pivotRow != col) {
                val tmp = aug[col]
                aug[col] = aug[pivotRow]
                aug[pivotRow] = tmp
            }

            for (row in col + 1 until n) {
                val factor = aug[row][col] / pivotVal
                for (c in col..n) {
                    aug[row][c] -= factor * aug[col][c]
                }
            }
        }

        val x = DoubleArray(n)
        for (row in n - 1 downTo 0) {
            var sum = aug[row][n]
            for (c in row + 1 until n) {
                sum -= aug[row][c] * x[c]
            }
            x[row] = sum / aug[row][row]
        }
        return x
    }
}
