package com.structura.app

import android.os.Bundle
import android.util.Log
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.structura.app.analysis.BeamPresetFactory
import com.structura.app.design.BeamDesignService
import com.structura.app.design.DesignCode
import com.structura.app.model.FrameSection
import com.structura.app.model.Material
import com.structura.app.model.SegmentPointLoad

class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val summaryText = runBeamSmokeTest()
        Log.d("StructuraBuildTest", summaryText)

        val textView = TextView(this).apply {
            text = summaryText
            setPadding(32, 32, 32, 32)
            textSize = 15f
        }
        setContentView(textView)
    }

    private fun runBeamSmokeTest(): String {
        val concrete = Material(
            name = "C30/37",
            fckOrFc = 30.0,
            fy = 420.0,
            unitWeight = 25.0
        )

        val beamSection = FrameSection(
            name = "B_300x500",
            width = 0.30,
            depth = 0.50,
            material = concrete
        )

        // نموذج جائز بسيط بطول 6m مع حمل موزع وحمل مركز في المنتصف
        val (nodes, baseSegments) = BeamPresetFactory.simplySupported(
            lengthM = 6.0,
            wKnPerM = 15.0,
            e = 25_000_000.0, // kN/m2
            i = 0.003125     // m4
        )

        val segments = baseSegments.map { seg ->
            seg.copy(
                pointLoads = listOf(
                    SegmentPointLoad(loadKn = 40.0, distanceFromStartM = 3.0)
                )
            )
        }

        val sectionsMap = segments.associate { it.id to beamSection }
        val designService = BeamDesignService()

        return buildString {
            appendLine("Structura Beam Build Test")
            appendLine("-------------------------")
            for (code in DesignCode.entries) {
                val report = designService.analyzeAndDesign(
                    nodes = nodes,
                    segments = segments,
                    sectionsBySegmentId = sectionsMap,
                    designCode = code
                )
                for (seg in report.segments) {
                    appendLine(
                        "[${code.name}] ${seg.segmentId} (${seg.combinationName}): " +
                            "Mmax=${"%.2f".format(seg.maxMomentKnM)} kN.m, " +
                            "Vmax=${"%.2f".format(seg.maxShearKn)} kN, " +
                            "As=${"%.1f".format(seg.requiredAsMm2)} mm², " +
                            "Status=${seg.status}"
                    )
                }
            }
        }.trim()
    }
}
