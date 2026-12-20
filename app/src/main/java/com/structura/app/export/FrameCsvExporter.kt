package com.structura.app.export

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.structura.app.model.FrameDesignReport
import com.structura.app.model.FrameElement
import com.structura.app.model.FrameElementType
import com.structura.app.model.FrameNode
import java.io.File
import java.util.Locale

object FrameCsvExporter {

    fun buildCsvContent(
        report: FrameDesignReport,
        nodes: List<FrameNode>,
        elements: List<FrameElement>
    ): String {
        val elementMap = elements.associateBy { it.id }
        val columns = report.elements.filter { it.type == FrameElementType.COLUMN }
        val beams = report.elements.filter { it.type == FrameElementType.BEAM }

        val maxColAxial = columns.maxOfOrNull { it.axialKn } ?: 0.0
        val maxColMoment = columns.maxOfOrNull { it.maxMomentKnM } ?: 0.0
        val maxBeamShear = beams.maxOfOrNull { it.maxShearKn } ?: 0.0
        val maxBeamMoment = beams.maxOfOrNull { it.maxMomentKnM } ?: 0.0

        val sb = StringBuilder()

        sb.appendLine("STRUCTURA Frame Analysis Report")
        sb.appendLine("Title,${escapeCsv(report.title)}")
        sb.appendLine("Columns Count,${columns.size}")
        sb.appendLine("Max Column Axial (kN),${fmt(maxColAxial)}")
        sb.appendLine("Max Column Moment (kN.m),${fmt(maxColMoment)}")
        sb.appendLine("Beams Count,${beams.size}")
        sb.appendLine("Max Beam Shear (kN),${fmt(maxBeamShear)}")
        sb.appendLine("Max Beam Moment (kN.m),${fmt(maxBeamMoment)}")
        sb.appendLine()

        sb.appendLine("Nodes")
        sb.appendLine("NodeId,X_m,Y_m,Restrained_UX,Restrained_UY,Restrained_RZ")
        nodes.forEach { n ->
            sb.appendLine(
                "${escapeCsv(n.id)},${fmt(n.xM)},${fmt(n.yM)},${n.restraints.ux},${n.restraints.uy},${n.restraints.rz}"
            )
        }
        sb.appendLine()

        sb.appendLine("Support Reactions")
        sb.appendLine("NodeId,Rx_kN,Ry_kN,Mz_kN_m")
        report.reactions.forEach { r ->
            sb.appendLine(
                "${escapeCsv(r.nodeId)},${fmt(r.rxKn)},${fmt(r.ryKn)},${fmt(r.mzKnM)}"
            )
        }
        sb.appendLine()

        sb.appendLine("Elements Results")
        sb.appendLine("ElementId,Type,StartNode,EndNode,DistributedLoad_kN_m,Axial_kN,MaxShear_kN,MaxMoment_kN_m,StartMoment_kN_m,EndMoment_kN_m")
        report.elements.forEach { res ->
            val src = elementMap[res.elementId]
            val loadVal = if (src?.type == FrameElementType.BEAM) fmt(src.distributedLoadKnM) else "0.00"
            sb.appendLine(
                "${escapeCsv(res.elementId)},${res.type.name},${escapeCsv(src?.startNodeId.orEmpty())},${escapeCsv(src?.endNodeId.orEmpty())},$loadVal,${fmt(res.axialKn)},${fmt(res.maxShearKn)},${fmt(res.maxMomentKnM)},${fmt(res.startMomentKnM)},${fmt(res.endMomentKnM)}"
            )
        }

        return sb.toString()
    }

    fun exportAndShare(
        context: Context,
        report: FrameDesignReport,
        nodes: List<FrameNode>,
        elements: List<FrameElement>
    ) {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = report.title
            .replace(Regex("[^A-Za-z0-9_-]+"), "_")
            .trim('_')
            .ifEmpty { "structura_frame" }
        val file = File(exportDir, "${safeName}_report.csv")

        val csv = buildCsvContent(report, nodes, elements)
        file.writeText(csv, Charsets.UTF_8)

        val authority = "${context.packageName}.fileprovider"
        val uri = FileProvider.getUriForFile(context, authority, file)

        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, report.title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        val chooser = Intent.createChooser(shareIntent, "مشاركة تقرير الإطار CSV").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    private fun fmt(value: Double): String = String.format(Locale.US, "%.2f", value)

    private fun escapeCsv(value: String): String {
        val needsQuotes = value.contains(',') || value.contains('"') || value.contains('\n')
        return if (needsQuotes) "\"${value.replace("\"", "\"\"")}\"" else value
    }
}
