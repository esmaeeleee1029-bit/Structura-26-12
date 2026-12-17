package com.structura.app.export

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.structura.app.design.BeamDesignReport
import java.io.File

object BeamCsvExporter {

    /**
     * يحوّل تقرير التصميم إلى نص CSV جاهز للفتح في Excel أو Google Sheets.
     */
    fun toCsvString(report: BeamDesignReport): String = buildString {
        appendLine(
            "SegmentId,DesignCode,LoadCombination,MaxMoment_kNm,MaxShear_kN," +
                "MaxDeflection_mm,AllowableDeflection_mm,RequiredAs_mm2,Status"
        )
        for (seg in report.segments) {
            appendLine(
                "${seg.segmentId}," +
                    "${seg.designCode.name}," +
                    "\"${seg.combinationName}\"," +
                    "${"%.3f".format(seg.maxMomentKnM)}," +
                    "${"%.3f".format(seg.maxShearKn)}," +
                    "${"%.3f".format(seg.maxDeflectionMm)}," +
                    "${"%.3f".format(seg.allowableDeflectionMm)}," +
                    "${"%.2f".format(seg.requiredAsMm2)}," +
                    "${seg.status.name}"
            )
        }
    }

    /**
     * يحفظ ملف CSV في مجلد الكاش المؤقت للتطبيق ويفتح نافذة المشاركة.
     */
    fun exportAndShare(context: Context, report: BeamDesignReport) {
        val csvContent = toCsvString(report)
        val fileName = "structura_beam_${report.designCode.name.lowercase()}.csv"
        val file = File(context.cacheDir, fileName)
        file.writeText(csvContent, Charsets.UTF_8)

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )

        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_SUBJECT, "Structura Beam Design Report (${report.designCode.name})")
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        context.startActivity(
            Intent.createChooser(shareIntent, "مشاركة أو حفظ تقرير CSV")
        )
    }
}
