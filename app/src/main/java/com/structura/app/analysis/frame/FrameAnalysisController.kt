package com.structura.app.analysis.frame

import android.content.Context

data class FrameUiState(
    val project: FrameProjectData,
    val reports: Map<String, FrameAnalysisReport> = emptyMap(),
    val selectedCaseId: String = App1FramePreset.CASE_U1,
    val lastCsvPreview: String? = null,
    val errorMessage: String? = null
)

class FrameAnalysisController(context: Context) {

    private val repository = FrameStorageRepository(context)

    fun loadInitialState(): FrameUiState {
        val project = repository.loadOrSeedApp1()
        val lastCsv = repository.loadLastCsvExport()
        val initialState = FrameUiState(
            project = project,
            selectedCaseId = project.loadCases.firstOrNull { it.id == App1FramePreset.CASE_U1 }?.id
                ?: project.loadCases.firstOrNull()?.id.orEmpty(),
            lastCsvPreview = lastCsv
        )
        return runAnalysis(initialState)
    }

    fun resetToApp1(): FrameUiState {
        val seeded = repository.seedApp1()
        val state = FrameUiState(
            project = seeded,
            selectedCaseId = App1FramePreset.CASE_U1,
            lastCsvPreview = repository.loadLastCsvExport(),
            errorMessage = null
        )
        return runAnalysis(state)
    }

    fun selectCase(current: FrameUiState, caseId: String): FrameUiState {
        return current.copy(selectedCaseId = caseId, errorMessage = null)
    }

    fun updateDistributedLoad(
        current: FrameUiState,
        elementId: String,
        loadCaseId: String,
        uniformGravityKNm: Double
    ): FrameUiState {
        val updatedLoads = current.project.distributedLoads
            .filterNot { it.elementId == elementId && it.loadCaseId == loadCaseId }
            .toMutableList()
            .apply {
                add(FrameDistributedLoad(elementId, loadCaseId, uniformGravityKNm))
            }

        val updatedProject = current.project.copy(distributedLoads = updatedLoads)
        repository.saveProject(updatedProject)
        return runAnalysis(current.copy(project = updatedProject))
    }

    fun runAnalysis(current: FrameUiState): FrameUiState {
        return runCatching {
            val reports = FrameSolverEngine.solveAll(
                nodes = current.project.nodes,
                elements = current.project.elements,
                loadCases = current.project.loadCases,
                distributedLoads = current.project.distributedLoads
            )
            val validSelectedId = if (reports.containsKey(current.selectedCaseId)) {
                current.selectedCaseId
            } else {
                reports.keys.firstOrNull().orEmpty()
            }
            current.copy(
                reports = reports,
                selectedCaseId = validSelectedId,
                errorMessage = null
            )
        }.getOrElse { ex ->
            current.copy(errorMessage = ex.message ?: "خطأ غير متوقع أثناء التحليل")
        }
    }

    fun exportSelectedCaseCsv(current: FrameUiState): Pair<FrameUiState, String?> {
        val report = current.reports[current.selectedCaseId] ?: return current to null
        val csv = FrameCsvExporter.exportReportCsv(
            report = report,
            nodes = current.project.nodes,
            elements = current.project.elements
        )
        repository.saveLastCsvExport(csv)
        return current.copy(lastCsvPreview = csv, errorMessage = null) to csv
    }
}
