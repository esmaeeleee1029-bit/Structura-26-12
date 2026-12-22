package com.structura.app.analysis.frame

import android.content.Context

data class FrameAnalysisUiState(
    val project: FrameProject2D,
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
        val loadedProject = runCatching { storage.load(contextFallbackProject()) }
            .getOrElse { contextFallbackProject() }

        val initialState = FrameAnalysisUiState(
            project = loadedProject,
            selectedCaseId = defaultCaseId(loadedProject)
        )
        return runAnalysis(initialState)
    }

    fun selectCase(state: FrameAnalysisUiState, caseId: String): FrameAnalysisUiState {
        val report = state.reports[caseId]
        val elementsList = state.project.elementsList()
        val designReport = report?.let {
            FrameDesignEngine.designReport(
                report = it,
                elements = elementsList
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
            val nodesList = state.project.nodesList()
            val elementsList = state.project.elementsList()
            val casesList = state.project.loadCasesList()

            val reports = FrameSolverEngine.solveAll(
                nodes = nodesList,
                elements = elementsList,
                loadCases = casesList,
                distributedLoads = state.project.distributedLoads
            )
            storage.save(state.project)

            val selectedId = if (reports.containsKey(state.selectedCaseId)) {
                state.selectedCaseId
            } else {
                defaultCaseId(state.project, reports.keys.firstOrNull())
            }
            val activeReport = reports[selectedId]
            val designReport = activeReport?.let {
                FrameDesignEngine.designReport(
                    report = it,
                    elements = elementsList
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
        val preset = contextFallbackProject()
        storage.save(preset)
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

        val nodesList = state.project.nodesList()
        val elementsList = state.project.elementsList()

        val designReport = state.lastDesignReport?.takeIf { it.loadCaseId == report.loadCaseId }
            ?: FrameDesignEngine.designReport(
                report = report,
                elements = elementsList
            )

        val csv = FrameCsvExporter.exportReportCsv(
            report = report,
            nodes = nodesList,
            elements = elementsList,
            designReport = designReport
        )

        val nextState = state.copy(
            lastDesignReport = designReport,
            lastCsvPreview = csv,
            errorMessage = null
        )
        return nextState to csv
    }

    private fun contextFallbackProject(): FrameProject2D = App1FramePreset.project

    private fun defaultCaseId(project: FrameProject2D, fallback: String? = null): String {
        val cases = project.loadCasesList()
        return when {
            cases.any { it.id == "U1" } -> "U1"
            cases.isNotEmpty() -> cases.first().id
            fallback != null -> fallback
            else -> "FRAME"
        }
    }
}

private fun FrameProject2D.nodesList(): List<FrameNode2D> =
    (nodes as? Map<*, *>)?.values?.filterIsInstance<FrameNode2D>() ?: nodes.toList()

private fun FrameProject2D.elementsList(): List<FrameElement2D> =
    (elements as? Map<*, *>)?.values?.filterIsInstance<FrameElement2D>() ?: elements.toList()

private fun FrameProject2D.loadCasesList(): List<FrameLoadCase> =
    (loadCases as? Map<*, *>)?.values?.filterIsInstance<FrameLoadCase>() ?: loadCases.toList()
    
