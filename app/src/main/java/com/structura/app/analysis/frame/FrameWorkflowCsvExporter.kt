package com.structura.app.analysis.frame

import java.util.Locale

object FrameWorkflowCsvExporter {

    fun buildCsv(
        workflow: FrameWorkflowReport,
        elements: List<FrameElement2D>,
        activeCaseName: String
    ): String {
        val sb = StringBuilder()
        // UTF-8 BOM لضمان قراءة العربية بشكل سليم في Excel
        sb.append('\uFEFF')

        fun row(vararg cols: Any?) {
            sb.append(cols.joinToString(",") { escapeCsv(it?.toString().orEmpty()) })
            sb.append('\n')
        }

        row("STRUCTURA 10-STEP WORKFLOW EXPORT")
        row("Project", workflow.projectTitle)
        row("Active Load Case", activeCaseName)
        row("Overall ACI Status", workflow.overallAciStatus().name)
        sb.append('\n')

        // 1. ضبط الكود والواحدات
        row("STEP 1 - CODE & UNITS")
        row("Code", "Length Unit", "Force Unit", "Stress Unit")
        row(
            workflow.step1Units.code,
            workflow.step1Units.lengthUnit,
            workflow.step1Units.forceUnit,
            workflow.step1Units.stressUnit
        )
        sb.append('\n')

        // 2. المحاور العامة
        row("STEP 2 - GLOBAL AXES")
        row("Axes System", "Sign Convention")
        row(workflow.step2Axes.axesSystem, workflow.step2Axes.signConvention)
        sb.append('\n')

        // 3. المواد والمقاطع والتراكيب
        row("STEP 3 - MATERIALS, SECTIONS & COMBINATIONS")
        row("Material ID", "fc' (MPa)", "fy (MPa)", "fyt (MPa)")
        row(
            workflow.step3Material.id,
            fmt2(workflow.step3Material.fcMPa),
            fmt2(workflow.step3Material.fyMPa),
            fmt2(workflow.step3Material.fytMPa)
        )
        row("Section ID", "Label", "Role", "Dimensions (cm)")
        workflow.step3Sections.forEach { s ->
            row(s.id, s.label, s.role, s.formattedDimensions())
        }
        row("Combination", "Formula", "DL Factor", "LL Factor")
        workflow.step3Combinations.forEach { c ->
            row(c.name, c.formula, fmt2(c.dlFactor), fmt2(c.llFactor))
        }
        sb.append('\n')

        // 4. أبعاد المنشأ
        row("STEP 4 - GEOMETRY")
        row("Span L (m)", "Height H (m)", "Nodes", "Elements")
        row(
            fmt2(workflow.step4SpanM),
            fmt2(workflow.step4HeightM),
            workflow.step4NodeCount,
            workflow.step4ElementCount
        )
        sb.append('\n')

        // 5. المساند
        row("STEP 5 - SUPPORTS")
        row("Node ID", "Label", "Type", "Restraints", "Ux", "Uz", "Ry")
        workflow.step5Supports.forEach { sp ->
            row(sp.nodeId, sp.nodeLabel, sp.supportType, sp.restraintCode(), sp.ux, sp.uz, sp.ry)
        }
        sb.append('\n')

        // 6. الحمولات الموزعة
        row("STEP 6 - LOADS")
        row("Element ID", "Label", "Case", "Direction", "q (kN/m)")
        workflow.step6Loads.forEach { ld ->
            row(ld.elementId, ld.elementLabel, ld.loadCase, ld.direction, fmt2(ld.qKNm))
        }
        sb.append('\n')

        // 7-8. الأحمال الجانبية والزلازل
        row("STEP 7-8 - LATERAL & SEISMIC")
        row("Wind Enabled", "Seismic Enabled", "Base Shear Coeff", "Notes")
        row(
            workflow.step7And8Lateral.windEnabled,
            workflow.step7And8Lateral.seismicEnabled,
            fmt2(workflow.step7And8Lateral.baseShearCoeff),
            workflow.step7And8Lateral.notes
        )
        sb.append('\n')

        // 9. الاتزان وردود الأفعال والقوى الداخلية (i / mid / j)
        row("STEP 9 - EQUILIBRIUM & INTERNAL FORCES")
        row("Sum Rx (kN)", "Sum Rz (kN)", "Max Moment Error (kN*m)", "Status")
        row(
            fmt2(workflow.step9Equilibrium.sumRxKN),
            fmt2(workflow.step9Equilibrium.sumRzKN),
            fmt2(workflow.step9Equilibrium.maxMomentErrorKNm),
            workflow.step9Equilibrium.statusLabel()
        )
        row("Node ID", "Label", "Rx (kN)", "Rz (kN)", "My (kN*m)")
        workflow.step9Reactions.forEach { r ->
            row(r.nodeId, r.nodeLabel, fmt2(r.rxKN), fmt2(r.rzKN), fmt2(r.myKNm))
        }
        row(
            "Element ID",
            "Label",
            "V_i (kN)",
            "V_mid (kN)",
            "V_j (kN)",
            "M_i (kN*m)",
            "M_mid (kN*m)",
            "M_j (kN*m)"
        )
        val elementResults = workflow.report?.elementResults.orEmpty()
        elements.forEach { el ->
            val stations = elementResults[el.id]?.stations.orEmpty()
            if (stations.isNotEmpty()) {
                val iSt = stations.first()
                val midSt = stations[stations.size / 2]
                val jSt = stations.last()
                row(
                    el.id,
                    el.label,
                    fmt2(iSt.shearKN),
                    fmt2(midSt.shearKN),
                    fmt2(jSt.shearKN),
                    fmt2(iSt.momentKNm),
                    fmt2(midSt.momentKNm),
                    fmt2(jSt.momentKNm)
                )
            }
        }
        sb.append('\n')

        // 10. تدقيق ACI 318
        row("STEP 10 - ACI 318 CHECK SUMMARY")
        row("Element ID", "Label", "|M|ctrl (kN*m)", "|V|ctrl (kN)", "Ratio", "Status", "Note")
        workflow.step10AciChecks.forEach { chk ->
            row(
                chk.elementId,
                chk.elementLabel,
                fmt2(chk.controllingMomentKNm),
                fmt2(chk.controllingShearKN),
                fmt2(chk.utilizationRatio),
                chk.checkStatus.name,
                chk.note
            )
        }

        return sb.toString()
    }

    private fun escapeCsv(raw: String): String {
        val needsQuotes =
            raw.contains(',') || raw.contains('"') || raw.contains('\n') || raw.contains('\r')
        val escaped = raw.replace("\"", "\"\"")
        return if (needsQuotes) "\"$escaped\"" else escaped
    }

    private fun fmt2(v: Double): String = String.format(Locale.US, "%.2f", v)
}
