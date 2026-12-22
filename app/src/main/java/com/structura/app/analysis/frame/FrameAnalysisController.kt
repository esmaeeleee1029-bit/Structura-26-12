package com.structura.app.analysis.frame

import android.content.Context

data class FrameAnalysisUiState(
    val project: FrameProject2D = App1FramePreset.createProject(),
    val selectedCaseId: String = "U1",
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
        val loadedProject = runCatching { storage.loadProject() }
            .getOrElse { App1FramePreset.createProject() }

        val initialState = FrameAnalysisUiState(
            project = loadedProject,
            selectedCaseId = defaultCaseId(loadedProject)
        )
        return runAnalysis(initialState)
    }

    fun selectCase(state: FrameAnalysisUiState, caseId: String): FrameAnalysisUiState {
        val report = state.reports[caseId]
        val designReport = report?.let {
            FrameDesignEngine.designReport(
                report = it,
                elements = state.project.elements
            )
        }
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
            val designReport = activeReport?.let {
                FrameDesignEngine.designReport(
                    report = it,
                    elements = state.project.elements
                )
            }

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
        val preset = App1FramePreset.createProject()
        storage.saveProject(preset)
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
            ?: FrameDesignEngine.designReport(
                report = report,
                elements = state.project.elements
            )

        val csv = FrameCsvExporter.exportReportCsv(
            report = report,
            nodes = state.project.nodes,
            elements = state.project.elements,
            designReport = designReport
        )

        val nextState = state.copy(
            lastDesignReport = designReport,
            lastCsvPreview = csv,
            errorMessage = null
        )
        return nextState to csv
    }

    private fun defaultCaseId(project: FrameProject2D, fallback: String? = null): String {
        return when {
            project.loadCases.any { it.id == "U1" } -> "U1"
            project.loadCases.isNotEmpty() -> project.loadCases.first().id
            fallback != null -> fallback
            else -> "FRAME"
        }
    }
}
