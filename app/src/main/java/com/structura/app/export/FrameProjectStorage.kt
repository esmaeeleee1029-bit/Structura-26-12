package com.structura.app.export

import android.content.Context
import com.structura.app.model.BuildingGridConfig
import com.structura.app.model.ElementEnvelopeResult
import com.structura.app.model.FrameElement
import com.structura.app.model.FrameElementType
import com.structura.app.model.FrameNode
import com.structura.app.model.FrameProjectSnapshot
import com.structura.app.model.FrameSection
import com.structura.app.model.LoadCaseDefinition
import com.structura.app.model.LoadCaseType
import com.structura.app.model.LoadCombination
import com.structura.app.model.LoadCombinationFactor
import com.structura.app.model.Material
import com.structura.app.model.NodeRestraints
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

object FrameProjectStorage {

    private fun projectDir(context: Context): File =
        File(context.filesDir, "projects").apply { mkdirs() }

    fun saveJson(context: Context, snapshot: FrameProjectSnapshot): File {
        val root = JSONObject().apply {
            put("title", snapshot.title)
            put("stories", snapshot.stories)
            put("bays", snapshot.bays)
            put("storyHeightM", snapshot.storyHeightM)
            put("bayWidthM", snapshot.bayWidthM)

            put("nodes", JSONArray().apply {
                snapshot.nodes.forEach { n ->
                    put(JSONObject().apply {
                        put("id", n.id)
                        put("xM", n.xM)
                        put("yM", n.yM)
                        put("ux", n.restraints.ux)
                        put("uy", n.restraints.uy)
                        put("rz", n.restraints.rz)
                    })
                }
            })

            put("elements", JSONArray().apply {
                snapshot.elements.forEach { el ->
                    put(JSONObject().apply {
                        put("id", el.id)
                        put("type", el.type.name)
                        put("startNodeId", el.startNodeId)
                        put("endNodeId", el.endNodeId)
                        put("distributedLoadKnM", el.distributedLoadKnM)
                        put("sectionName", el.section.name)
                        put("width", el.section.width)
                        put("depth", el.section.depth)
                        put("matName", el.section.material.name)
                        put("fc", el.section.material.fckOrFc)
                        put("fy", el.section.material.fy)
                        put("unitWeight", el.section.material.unitWeight)
                    })
                }
            })

            put("loadCases", JSONArray().apply {
                snapshot.loadCases.forEach { c ->
                    put(JSONObject().apply {
                        put("id", c.id)
                        put("name", c.name)
                        put("type", c.type.name)
                        put("distributedLoadKnM", c.distributedLoadKnM)
                        put("topLateralFxKn", c.topLateralFxKn)
                    })
                }
            })

            put("combinations", JSONArray().apply {
                snapshot.combinations.forEach { combo ->
                    put(JSONObject().apply {
                        put("id", combo.id)
                        put("name", combo.name)
                        put("factors", JSONArray().apply {
                            combo.factors.forEach { f ->
                                put(JSONObject().apply {
                                    put("caseId", f.caseId)
                                    put("factor", f.factor)
                                })
                            }
                        })
                    })
                }
            })
        }

        val safeName = snapshot.title.replace(Regex("[^A-Za-z0-9_-]+"), "_").ifEmpty { "project" }
        val file = File(projectDir(context), "$safeName.json")
        file.writeText(root.toString(2), Charsets.UTF_8)
        return file
    }

    fun listSavedProjects(context: Context): List<File> =
        projectDir(context).listFiles { f -> f.extension == "json" }?.sortedByDescending { it.lastModified() }
            ?: emptyList()

    fun loadJson(file: File): FrameProjectSnapshot {
        val root = JSONObject(file.readText(Charsets.UTF_8))
        val nodesArr = root.optJSONArray("nodes") ?: JSONArray()
        val nodes = (0 until nodesArr.length()).map { i ->
            val o = nodesArr.getJSONObject(i)
            FrameNode(
                id = o.getString("id"),
                xM = o.getDouble("xM"),
                yM = o.getDouble("yM"),
                restraints = NodeRestraints(
                    ux = o.optBoolean("ux"),
                    uy = o.optBoolean("uy"),
                    rz = o.optBoolean("rz")
                )
            )
        }

        val elsArr = root.optJSONArray("elements") ?: JSONArray()
        val elements = (0 until elsArr.length()).map { i ->
            val o = elsArr.getJSONObject(i)
            val mat = Material(
                name = o.optString("matName", "Concrete"),
                fckOrFc = o.optDouble("fc", 25.0),
                fy = o.optDouble("fy", 420.0),
                unitWeight = o.optDouble("unitWeight", 25.0)
            )
            val sec = FrameSection(
                name = o.optString("sectionName", "SEC"),
                width = o.optDouble("width", 0.3),
                depth = o.optDouble("depth", 0.4),
                material = mat
            )
            FrameElement(
                id = o.getString("id"),
                type = FrameElementType.valueOf(o.optString("type", "COLUMN")),
                startNodeId = o.getString("startNodeId"),
                endNodeId = o.getString("endNodeId"),
                section = sec,
                distributedLoadKnM = o.optDouble("distributedLoadKnM", 0.0)
            )
        }

        val casesArr = root.optJSONArray("loadCases") ?: JSONArray()
        val cases = (0 until casesArr.length()).map { i ->
            val o = casesArr.getJSONObject(i)
            LoadCaseDefinition(
                id = o.getString("id"),
                name = o.getString("name"),
                type = LoadCaseType.valueOf(o.optString("type", "DEAD")),
                distributedLoadKnM = o.optDouble("distributedLoadKnM", 0.0),
                topLateralFxKn = o.optDouble("topLateralFxKn", 0.0)
            )
        }

        val combosArr = root.optJSONArray("combinations") ?: JSONArray()
        val combos = (0 until combosArr.length()).map { i ->
            val o = combosArr.getJSONObject(i)
            val fArr = o.optJSONArray("factors") ?: JSONArray()
            val factors = (0 until fArr.length()).map { j ->
                val fo = fArr.getJSONObject(j)
                LoadCombinationFactor(fo.getString("caseId"), fo.getDouble("factor"))
            }
            LoadCombination(o.getString("id"), o.getString("name"), factors)
        }

        return FrameProjectSnapshot(
            title = root.optString("title", file.nameWithoutExtension),
            stories = root.optInt("stories", 1),
            bays = root.optInt("bays", 1),
            storyHeightM = root.optDouble("storyHeightM", 3.2),
            bayWidthM = root.optDouble("bayWidthM", 4.5),
            nodes = nodes,
            elements = elements,
            loadCases = cases,
            combinations = combos
        )
    }

    fun buildEnvelopeCsv(grid: BuildingGridConfig, envelope: List<ElementEnvelopeResult>): String {
        val sb = StringBuilder()
        sb.appendLine("Grid X,${grid.gridXLabels.joinToString(" | ")}")
        sb.appendLine("Grid Y,${grid.gridYLabels.joinToString(" | ")}")
        sb.appendLine("Stories Elevations (m),${grid.storyElevationsM.joinToString(" | ")}")
        sb.appendLine()
        sb.appendLine("ElementId,Type,EnvAxial_kN,EnvShear_kN,EnvMoment_kN_m,GoverningCombo")
        envelope.forEach { e ->
            sb.appendLine(
                "${e.elementId},${e.type.name},${fmt(e.envAxialKn)},${fmt(e.envShearKn)},${fmt(e.envMomentKnM)},${e.governingCombo}"
            )
        }
        return sb.toString()
    }

    private fun fmt(v: Double): String = String.format(Locale.US, "%.2f", v)
}
