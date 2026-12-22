package com.structura.app.analysis.frame

import java.util.Locale

object FrameCsvExporter {

    fun exportReportCsv(
        report: FrameAnalysisReport,
        nodes: List<FrameNode2D>,
        elements: List<FrameElement2D>,
        designReport: FrameDesignReport? = null
    ): String {
        val sb = StringBuilder()
        val nodeLabels = nodes.associate { it.id to it.label }
        val elementLabels = elements.associate { it.id to it.label }

        // 1. قسم الملخص وردود الأفعال
        sb.appendLine("SECTION,ID,LABEL,PARAM_1,PARAM_2,PARAM_3,PARAM_4")
        sb.appendLine(
            csvRow(
                "SUMMARY",
                report.loadCaseId,
                report.loadCaseName,
                fmt4(report.maxBeamMomentKNm),
                fmt4(report.maxBeamMomentStationM),
                "",
                ""
            )
        )

        for ((nodeId, rxn) in report.supportReactions) {
            sb.appendLine(
                csvRow(
                    "REACTION",
                    nodeId.toString(),
                    nodeLabels[nodeId] ?: "N$nodeId",
                    fmt4(rxn.getOrElse(0) { 0.0 }),
                    fmt4(rxn.getOrElse(1) { 0.0 }),
                    fmt4(rxn.getOrElse(2) { 0.0 }),
                    ""
                )
            )
        }

        // 2. قسم الانتقالات العقدية
        for ((nodeId, disp) in report.nodeDisplacements) {
            sb.appendLine(
                csvRow(
                    "DISPLACEMENT",
                    nodeId.toString(),
                    nodeLabels[nodeId] ?: "N$nodeId",
                    fmt6(disp.getOrElse(0) { 0.0 }),
                    fmt6(disp.getOrElse(1) { 0.0 }),
                    fmt6(disp.getOrElse(2) { 0.0 }),
                    ""
                )
            )
        }

        // 3. قسم القوى الداخلية على محطات العناصر
        sb.appendLine()
        sb.appendLine("ELEMENT_ID,ELEMENT_LABEL,STATION_IDX,X_M,AXIAL_KN,SHEAR_KN,MOMENT_KNM,DEFLECTION_M")

        for ((elId, elResult) in report.elementResults) {
            val label = elementLabels[elId] ?: elId
            for (st in elResult.stations) {
                sb.appendLine(
                    csvRow(
                        elId,
                        label,
                        st.stationIndex.toString(),
                        fmt4(st.distanceMeters),
                        fmt4(st.axialKN),
                        fmt4(st.shearKN),
                        fmt4(st.momentKNm),
                        fmt6(st.deflectionLocalM)
                    )
                )
            }
        }

        // 4. قسم ملخص التصميم والتدقيق الإنشائي
        if (designReport != null) {
            sb.appendLine()
            sb.appendLine("DESIGN_TYPE,ELEMENT_ID,LABEL,METRIC_1,METRIC_2,METRIC_3,STATUS_OR_NOTES")

            for (beam in designReport.beamDesigns) {
                sb.appendLine(
                    csvRow(
                        "BEAM",
                        beam.elementId,
                        beam.label,
                        fmt2(beam.topAsReqMm2),
                        fmt2(beam.bottomAsReqMm2),
                        beam.stirrupSpacingMm.toString(),
                        if (beam.shearOk) beam.notes else "FAIL: ${beam.notes}"
                    )
                )
            }

            for (col in designReport.columnDesigns) {
                sb.appendLine(
                    csvRow(
                        "COLUMN",
                        col.elementId,
                        col.label,
                        fmt2(col.axialKN),
                        fmt2(col.momentKNm),
                        fmt2(col.momentRatio),
                        if (col.isSafe) "OK - ${col.notes}" else "CHECK - ${col.notes}"
                    )
                )
            }
        }

        return sb.toString()
    }

    private fun fmt2(value: Double): String = String.format(Locale.US, "%.2f", value)

    private fun fmt4(value: Double): String = String.format(Locale.US, "%.4f", value)

    private fun fmt6(value: Double): String = String.format(Locale.US, "%.6f", value)

    private fun csvRow(vararg cols: String): String =
        cols.joinToString(",") { col ->
            val escaped = col.replace("\"", "\"\"")
            "\"$escaped\""
        }
}
