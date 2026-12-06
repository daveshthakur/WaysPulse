package com.example.ui.diagnostics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.DiagnosticCheckItem
import com.example.data.model.DiagnosticStatus
import com.example.data.network.ApiKeys
import com.example.data.repository.DiagnosticsRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DiagnosticsUiState(
    val checks: List<DiagnosticCheckItem> = emptyList(),
    val isRunning: Boolean = false,
    val allPassed: Boolean = false,
    val hasMissingSecrets: Boolean = false
)

class DiagnosticsViewModel(
    private val repository: DiagnosticsRepository = DiagnosticsRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        DiagnosticsUiState(
            checks = repository.initialChecks(),
            hasMissingSecrets = !ApiKeys.isMapboxConfigured() || !ApiKeys.isTomTomConfigured()
        )
    )
    val uiState: StateFlow<DiagnosticsUiState> = _uiState.asStateFlow()

    init {
        runAllChecks()
    }

    fun runAllChecks() {
        viewModelScope.launch {
            val runningChecks = repository.initialChecks().map {
                it.copy(status = DiagnosticStatus.RUNNING, detail = "Probing live endpoint…")
            }
            _uiState.value = DiagnosticsUiState(
                checks = runningChecks,
                isRunning = true,
                allPassed = false,
                hasMissingSecrets = !ApiKeys.isMapboxConfigured() || !ApiKeys.isTomTomConfigured()
            )

            val mapboxDeferred = async {
                val result = repository.verifyMapboxToken()
                updateSingleCheck(result)
                result
            }
            val routingDeferred = async {
                val result = repository.verifyTomTomRouting()
                updateSingleCheck(result)
                result
            }
            val tileDeferred = async {
                val result = repository.verifyTomTomTrafficTile()
                updateSingleCheck(result)
                result
            }

            val results = listOf(
                mapboxDeferred.await(),
                routingDeferred.await(),
                tileDeferred.await()
            )
            _uiState.update { state ->
                state.copy(
                    isRunning = false,
                    allPassed = results.all { it.status == DiagnosticStatus.PASSED }
                )
            }
        }
    }

    private fun updateSingleCheck(updated: DiagnosticCheckItem) {
        _uiState.update { state ->
            val nextList = state.checks.map { if (it.id == updated.id) updated else it }
            state.copy(
                checks = nextList,
                allPassed = nextList.all { it.status == DiagnosticStatus.PASSED }
            )
        }
    }
}
