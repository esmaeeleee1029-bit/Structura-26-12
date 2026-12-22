package com.structura.app.analysis.frame

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class FrameProjectData(
    val nodes: List<FrameNode2D>,
    val elements: List<FrameElement2D>,
    val loadCases: List<FrameLoadCase>,
    val distributedLoads: List<FrameDistributedLoad>
)

class FrameStorageRepository(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadOrSeedApp1(): FrameProjectData {
        val rawJson = prefs.getString(KEY_FRAME_PROJECT_JSON, null) ?: return seedApp1()
        return runCatching { decodeProjectJson(rawJson) }.getOrElse { seedApp1() }
    }

    fun seedApp1(): FrameProjectData {
        val (nodes, elements, casesAndLoads) = App1FramePreset.createModel()
        val project = FrameProjectData(
            nodes = nodes,
            elements = elements,
            loadCases = casesAndLoads.first,
            distributedLoads = casesAndLoads.second
        )
        saveProject(project)
        return project
    }

    fun saveProject(project: FrameProjectData) {
        prefs.edit()
            .putString(KEY_FRAME_PROJECT_JSON, encodeProjectJson(project))
            .apply()
    }

    fun saveLastCsvExport(csvContent: String) {
        prefs.edit()
            .putString(KEY_LAST_FRAME_CSV, csvContent)
            .apply()
    }

    fun loadLastCsvExport(): String? = prefs.getString(KEY_LAST_FRAME_CSV, null)

    private fun encodeProjectJson(project: FrameProjectData): String {
        val root = JSONObject()

        val nodesArr = JSONArray()
        project.nodes.forEach { n ->
            nodesArr.put(
                JSONObject().apply {
                    put("id", n.id)
                    put("label", n.label)
                    put("x", n.xMeters)
                    put("z", n.zMeters)
                    put("rx", n.restrainUx)
                    put("rz", n.restrainUz)
                    put("ry", n.restrainRy)
                }
            )
        }
        root.put("nodes", nodesArr)

        val elementsArr = JSONArray()
        project.elements.forEach { e ->
            elementsArr.put(
                JSONObject().apply {
                    put("id", e.id)
                    put("label", e.label)
                    put("startNodeId", e.startNodeId)
                    put("endNodeId", e.endNodeId)
                    put("stations", e.outputStations)
                    put(
                        "section",
                        JSONObject().apply {
                            put("name", e.section.name)
                            put("widthCm", e.section.widthCm)
                            put("depthCm", e.section.depthCm)
                            put("role", e.section.role.name)
                        }
                    )
                    put(
                        "material",
                        JSONObject().apply {
                            put("name", e.material.name)
                            put("fcPrimeMPa", e.material.fcPrimeMPa)
                            put("fyMPa", e.material.fyMPa)
                            put("fypMPa", e.material.fypMPa)
                            put("densityKNm3", e.material.densityKNm3)
                        }
                    )
                }
            )
        }
        root.put("elements", elementsArr)

        val casesArr = JSONArray()
        project.loadCases.forEach { lc ->
            val factorsObj = JSONObject()
            lc.factors.forEach { (k, v) -> factorsObj.put(k, v) }
            casesArr.put(
                JSONObject().apply {
                    put("id", lc.id)
                    put("name", lc.name)
                    put("type", lc.type.name)
                    put("sw", lc.selfWeightMultiplier)
                    put("factors", factorsObj)
                }
            )
        }
        root.put("loadCases", casesArr)

        val loadsArr = JSONArray()
        project.distributedLoads.forEach { dl ->
            loadsArr.put(
                JSONObject().apply {
                    put("elementId", dl.elementId)
                    put("loadCaseId", dl.loadCaseId)
                    put("q", dl.uniformGravityKNm)
                }
            )
        }
        root.put("distributedLoads", loadsArr)

        return root.toString()
    }

    private fun decodeProjectJson(rawJson: String): FrameProjectData {
        val root = JSONObject(rawJson)

        val nodesArr = root.getJSONArray("nodes")
        val nodes = (0 until nodesArr.length()).map { i ->
            val o = nodesArr.getJSONObject(i)
            FrameNode2D(
                id = o.getInt("id"),
                label = o.getString("label"),
                xMeters = o.getDouble("x"),
                zMeters = o.getDouble("z"),
                restrainUx = o.optBoolean("rx", false),
                restrainUz = o.optBoolean("rz", false),
                restrainRy = o.optBoolean("ry", false)
            )
        }

        val elementsArr = root.getJSONArray("elements")
        val elements = (0 until elementsArr.length()).map { i ->
            val o = elementsArr.getJSONObject(i)
            val sec = o.getJSONObject("section")
            val mat = o.getJSONObject("material")
            FrameElement2D(
                id = o.getString("id"),
                label = o.getString("label"),
                startNodeId = o.getInt("startNodeId"),
                endNodeId = o.getInt("endNodeId"),
                section = FrameSection2D(
                    name = sec.getString("name"),
                    widthCm = sec.getDouble("widthCm"),
                    depthCm = sec.getDouble("depthCm"),
                    role = FrameElementRole.valueOf(sec.getString("role"))
                ),
                material = FrameMaterial2D(
                    name = mat.getString("name"),
                    fcPrimeMPa = mat.getDouble("fcPrimeMPa"),
                    fyMPa = mat.getDouble("fyMPa"),
                    fypMPa = mat.getDouble("fypMPa"),
                    densityKNm3 = mat.getDouble("densityKNm3")
                ),
                outputStations = o.optInt("stations", 140)
            )
        }

        val casesArr = root.getJSONArray("loadCases")
        val loadCases = (0 until casesArr.length()).map { i ->
            val o = casesArr.getJSONObject(i)
            val factorsObj = o.optJSONObject("factors") ?: JSONObject()
            val factors = mutableMapOf<String, Double>()
            val keys = factorsObj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                factors[key] = factorsObj.getDouble(key)
            }
            FrameLoadCase(
                id = o.getString("id"),
                name = o.getString("name"),
                type = LoadCaseType.valueOf(o.getString("type")),
                selfWeightMultiplier = o.optDouble("sw", 0.0),
                factors = factors
            )
        }

        val loadsArr = root.getJSONArray("distributedLoads")
        val distLoads = (0 until loadsArr.length()).map { i ->
            val o = loadsArr.getJSONObject(i)
            FrameDistributedLoad(
                elementId = o.getString("elementId"),
                loadCaseId = o.getString("loadCaseId"),
                uniformGravityKNm = o.getDouble("q")
            )
        }

        return FrameProjectData(nodes, elements, loadCases, distLoads)
    }

    companion object {
        const val PREFS_NAME = "STRUCTURA_DATA"
        private const val KEY_FRAME_PROJECT_JSON = "frame_project_v1"
        private const val KEY_LAST_FRAME_CSV = "frame_last_csv_v1"
    }
}
