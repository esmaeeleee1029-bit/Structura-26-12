package com.structura.app.analysis

import com.structura.app.model.FrameDesignReport
import com.structura.app.model.FrameElement
import com.structura.app.model.FrameElementResult
import com.structura.app.model.FrameElementType
import com.structura.app.model.FrameNode
import com.structura.app.model.NodalLoad
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

object FrameMatrixSolver {

    fun solve(
        nodes: List<FrameNode>,
        elements: List<FrameElement>,
        nodalLoads: List<NodalLoad>,
        title: String = "إطار مستوٍ"
    ): FrameDesignReport {
        val dofPerNode = 3
        val nDof = nodes.size * dofPerNode
        val nodeIndex = nodes.mapIndexed { idx, n -> n.id to idx }.toMap()

        val kGlobal = Array(nDof) { DoubleArray(nDof) }
        val fGlobal = DoubleArray(nDof)

        nodalLoads.forEach { load ->
            val idx = nodeIndex[load.nodeId] ?: return@forEach
            val base = idx * dofPerNode
            fGlobal[base] += load.fxKn
            fGlobal[base + 1] += load.fyKn
            fGlobal[base + 2] += load.mzKnM
        }

        data class CachedElement(
            val element: FrameElement,
            val map: IntArray,
            val fefLocal: DoubleArray,
            val kLocal: Array<DoubleArray>,
            val t: Array<DoubleArray>
        )

        val cached = mutableListOf<CachedElement>()

        elements.forEach { el ->
            val n1 = nodes[nodeIndex.getValue(el.startNodeId)]
            val n2 = nodes[nodeIndex.getValue(el.endNodeId)]
            val dx = n2.xM - n1.xM
            val dy = n2.yM - n1.yM
            val length = hypot(dx, dy).coerceAtLeast(1e-6)
            val angle = atan2(dy, dx)
            val c = cos(angle)
            val s = sin(angle)

            val eKnM2 = 25_000_000.0
            val area = el.section.width * el.section.depth
            val inertia = (el.section.width * el.section.depth * el.section.depth * el.section.depth) / 12.0

            val kLocal = localFrameStiffness(eKnM2, area, inertia, length)
            val t = transformationMatrix(c, s)
            val kElem = multiplyTriple(t, kLocal)

            val fefLocal = if (el.type == FrameElementType.BEAM && el.distributedLoadKnM != 0.0) {
                val w = el.distributedLoadKnM
                val v = 0.5 * w * length
                val m = (w * length * length) / 12.0
                doubleArrayOf(0.0, -v, -m, 0.0, -v, m)
            } else {
                DoubleArray(6)
            }

            val fefGlobal = applyTranspose(t, fefLocal)

            val i1 = nodeIndex.getValue(el.startNodeId) * dofPerNode
            val i2 = nodeIndex.getValue(el.endNodeId) * dofPerNode
            val map = intArrayOf(i1, i1 + 1, i1 + 2, i2, i2 + 1, i2 + 2)

            for (r in 0 until 6) {
                fGlobal[map[r]] -= fefGlobal[r]
                for (col in 0 until 6) {
                    kGlobal[map[r]][map[col]] += kElem[r][col]
                }
            }

            cached.add(CachedElement(el, map, fefLocal, kLocal, t))
        }

        val restrained = BooleanArray(nDof)
        nodes.forEachIndexed { idx, n ->
            val base = idx * dofPerNode
            restrained[base] = n.restraints.ux
            restrained[base + 1] = n.restraints.uy
            restrained[base + 2] = n.restraints.rz
        }

        val freeDofs = (0 until nDof).filter { !restrained[it] }
        val uGlobal = solveLinearSystem(kGlobal, fGlobal, freeDofs)

        val results = cached.map { item ->
            val uElem = DoubleArray(6) { i -> uGlobal[item.map[i]] }
            val uLocal = applyTranspose(item.t, uElem)
            val elasticLocal = multiplyVec(item.kLocal, uLocal)
            val fLocal = DoubleArray(6) { i -> elasticLocal[i] + item.fefLocal[i] }

            FrameElementResult(
                elementId = item.element.id,
                type = item.element.type,
                axialKn = abs(fLocal[3]),
                maxShearKn = maxOf(abs(fLocal[1]), abs(fLocal[4])),
                maxMomentKnM = maxOf(abs(fLocal[2]), abs(fLocal[5]))
            )
        }

        return FrameDesignReport(title = title, elements = results)
    }

    private fun localFrameStiffness(e: Double, a: Double, i: Double, l: Double): Array<DoubleArray> {
        val eaL = e * a / l
        val eiz = e * i
        val k12 = 12.0 * eiz / (l * l * l)
        val k6 = 6.0 * eiz / (l * l)
        val k4 = 4.0 * eiz / l
        val k2 = 2.0 * eiz / l

        return arrayOf(
            doubleArrayOf(eaL, 0.0, 0.0, -eaL, 0.0, 0.0),
            doubleArrayOf(0.0, k12, k6, 0.0, -k12, k6),
            doubleArrayOf(0.0, k6, k4, 0.0, -k6, k2),
            doubleArrayOf(-eaL, 0.0, 0.0, eaL, 0.0, 0.0),
            doubleArrayOf(0.0, -k12, -k6, 0.0, k12, -k6),
            doubleArrayOf(0.0, k6, k2, 0.0, -k6, k4)
        )
    }

    private fun transformationMatrix(c: Double, s: Double): Array<DoubleArray> = arrayOf(
        doubleArrayOf(c, s, 0.0, 0.0, 0.0, 0.0),
        doubleArrayOf(-s, c, 0.0, 0.0, 0.0, 0.0),
        doubleArrayOf(0.0, 0.0, 1.0, 0.0, 0.0, 0.0),
        doubleArrayOf(0.0, 0.0, 0.0, c, s, 0.0),
        doubleArrayOf(0.0, 0.0, 0.0, -s, c, 0.0),
        doubleArrayOf(0.0, 0.0, 0.0, 0.0, 0.0, 1.0)
    )

    private fun multiplyTriple(t: Array<DoubleArray>, k: Array<DoubleArray>): Array<DoubleArray> {
        val tk = Array(6) { DoubleArray(6) }
        val res = Array(6) { DoubleArray(6) }
        for (i in 0 until 6) for (j in 0 until 6) {
            var sum = 0.0
            for (m in 0 until 6) sum += t[m][i] * k[m][j]
            tk[i][j] = sum
        }
        for (i in 0 until 6) for (j in 0 until 6) {
            var sum = 0.0
            for (m in 0 until 6) sum += tk[i][m] * t[m][j]
            res[i][j] = sum
        }
        return res
    }

    private fun applyTranspose(t: Array<DoubleArray>, v: DoubleArray): DoubleArray {
        val out = DoubleArray(6)
        for (i in 0 until 6) {
            var sum = 0.0
            for (j in 0 until 6) sum += t[i][j] * v[j]
            out[i] = sum
        }
        return out
    }

    private fun multiplyVec(m: Array<DoubleArray>, v: DoubleArray): DoubleArray {
        val out = DoubleArray(6)
        for (i in 0 until 6) {
            var sum = 0.0
            for (j in 0 until 6) sum += m[i][j] * v[j]
            out[i] = sum
        }
        return out
    }

    private fun solveLinearSystem(
        kGlobal: Array<DoubleArray>,
        fGlobal: DoubleArray,
        freeDofs: List<Int>
    ): DoubleArray {
        val n = freeDofs.size
        val a = Array(n) { DoubleArray(n + 1) }
        for (r in 0 until n) {
            val gr = freeDofs[r]
            for (c in 0 until n) a[r][c] = kGlobal[gr][freeDofs[c]]
            a[r][n] = fGlobal[gr]
        }

        for (col in 0 until n) {
            var pivot = col
            for (row in col + 1 until n) {
                if (abs(a[row][col]) > abs(a[pivot][col])) pivot = row
            }
            val tmp = a[col]
            a[col] = a[pivot]
            a[pivot] = tmp
            val div = a[col][col]
            if (abs(div) < 1e-12) continue
            for (c in col..n) a[col][c] /= div
            for (row in 0 until n) {
                if (row == col) continue
                val factor = a[row][col]
                for (c in col..n) a[row][c] -= factor * a[col][c]
            }
        }

        val uGlobal = DoubleArray(fGlobal.size)
        for (i in 0 until n) uGlobal[freeDofs[i]] = a[i][n]
        return uGlobal
    }
}
