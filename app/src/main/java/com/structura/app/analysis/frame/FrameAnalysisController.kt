package com.structura.app.analysis.frame

import android.content.Context

data class FrameAnalysisUiState(
    val project: FrameProjectData,
    val selectedCaseId: String = App1FramePreset.CASE_U1,
    val reports: Map<String, FrameAnalysisReport> = emptyMap(),
    val lastDesignReport: FrameDesignReport? = null,
    val lastCsvPreview: String? = null,
    val errorMessage: String? = null
)

class FrameAnalysisController(
    context: Context
) {
    private val storage = FrameStorageRepository(context.applicationContext)

    fun loadInitialState(): FrameAnalysisUiState {
        val loadedProject = runCatching { storage.loadOrSeedApp1() }
            .getOrElse { createPresetProject() }

        val initialState = FrameAnalysisUiState(
            project = loadedProject,
            selectedCaseId = defaultCaseId(loadedProject),
            lastCsvPreview = storage.loadLastCsvExport()
        )
        return runAnalysis(initialState)
    }

    fun selectCase(state: FrameAnalysisUiState, caseId: String): FrameAnalysisUiState {
        val report = state.reports[caseId]
        val designReport = report?.let { buildDesignReport(it, state.project.elements) }
        return state.copy(
            selectedCaseId = caseId,
            lastDesignReport = designReport,
            errorMessage = null
        )
    }

    fun runAnalysis(state: FrameAnalysisUiState): FrameAnalysisUiState {
        return runCatching {
            val reports = FrameSolverEngine.solveAll(
                nodes = state.project.nodes,
                elements = state.project.elements,
                loadCases = state.project.loadCases,
                distributedLoads = state.project.distributedLoads
            )
            storage.saveProject(state.project)

            val selectedId = if (reports.containsKey(state.selectedCaseId)) {
                state.selectedCaseId
            } else {
                defaultCaseId(state.project, reports.keys.firstOrNull())
            }
            val activeReport = reports[selectedId]
            val designReport = activeReport?.let { buildDesignReport(it, state.project.elements) }

            state.copy(
                selectedCaseId = selectedId,
                reports = reports,
                lastDesignReport = designReport,
                errorMessage = null
            )
        }.getOrElse { err ->
            state.copy(
                errorMessage = "فشل التحليل: ${err.message ?: "خطأ غير معروف"}"
            )
        }
    }

    fun resetToApp1(): FrameAnalysisUiState {
        val preset = storage.seedApp1()
        return runAnalysis(
            FrameAnalysisUiState(
                project = preset,
                selectedCaseId = defaultCaseId(preset),
                lastCsvPreview = null,
                errorMessage = null
            )
        )
    }

    fun exportSelectedCaseCsv(state: FrameAnalysisUiState): Pair<FrameAnalysisUiState, String?> {
        val report = state.reports[state.selectedCaseId]
            ?: return state.copy(errorMessage = "لا توجد نتائج تحليل متاحة للتصدير") to null

        val designReport = state.lastDesignReport?.takeIf { it.loadCaseId == report.loadCaseId }
            ?: buildDesignReport(report, state.project.elements)

        val csv = FrameCsvExporter.exportReportCsv(
            report = report,
            nodes = state.project.nodes,
            elements = state.project.elements,
            designReport = designReport
        )
        storage.saveLastCsvExport(csv)

        val nextState = state.copy(
            lastDesignReport = designReport,
            lastCsvPreview = csv,
            errorMessage = null
        )
        return nextState to csv
    }

    private fun buildDesignReport(
        report: FrameAnalysisReport,
        elements: List<FrameElement2D>
    ): FrameDesignReport {
        val primaryConcrete = elements.firstOrNull()?.material
        return FrameDesignEngine.designReport(
            report = report,
            elements = elements,
            fcMPa = primaryConcrete?.fcPrimeMPa ?: 20.0,
            fyMPa = primaryConcrete?.fyMPa ?: 400.0,
            fytMPa = primaryConcrete?.fypMPa ?: 240.0
        )
    }

    private fun createPresetProject(): FrameProjectData {
        val (nodes, elements, casesAndLoads) = App1FramePreset.createModel()
        return FrameProjectData(
            nodes = nodes,
            elements = elements,
            loadCases = casesAndLoads.first,
            distributedLoads = casesAndLoads.second
        )
    }

    private fun defaultCaseId(project: FrameProjectData, fallback: String? = null): String {
        return when {
            project.loadCases.any { it.id == App1FramePreset.CASE_U1 } -> App1FramePreset.CASE_U1
            project.loadCases.isNotEmpty() -> project.loadCases.first().id
            fallback != null -> fallback
            else -> "FRAME"
        }
    }
}
