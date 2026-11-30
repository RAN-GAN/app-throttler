package com.rangandale.appthrottler.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rangandale.appthrottler.data.repository.SessionComparison
import com.rangandale.appthrottler.data.repository.SessionRepository
import com.rangandale.appthrottler.domain.model.SessionSummary
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HistoryUiState(
    val sessions: List<SessionSummary> = emptyList(),
    val selectedIds: List<Long> = emptyList(),
    val comparison: SessionComparison? = null,
)

@HiltViewModel
class HistoryViewModel @Inject constructor(
    private val sessionRepository: SessionRepository,
) : ViewModel() {

    private val selectedIds = MutableStateFlow<List<Long>>(emptyList())

    val uiState: StateFlow<HistoryUiState> = combine(
        sessionRepository.observeRecentSessions(),
        selectedIds,
    ) { sessions, selected ->
        val validIds = selected.filter { id -> sessions.any { it.id == id } }
        val comparison = if (validIds.size == 2) {
            val first = sessions.first { it.id == validIds[0] }
            val second = sessions.first { it.id == validIds[1] }
            // Always compare older (baseline) -> newer (current) so deltas reflect progression.
            val (baseline, current) = if (first.startTimeMs <= second.startTimeMs) {
                first to second
            } else {
                second to first
            }
            SessionRepository.compareSessions(baseline, current)
        } else {
            null
        }
        HistoryUiState(
            sessions = sessions,
            selectedIds = validIds,
            comparison = comparison,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(2_000), HistoryUiState())

    fun toggleSelection(id: Long) {
        selectedIds.update { current ->
            if (id in current) {
                current - id
            } else {
                (current + id).takeLast(2)
            }
        }
    }

    fun clearSelection() {
        selectedIds.value = emptyList()
    }

    fun deleteSession(id: Long) {
        selectedIds.update { it - id }
        viewModelScope.launch {
            sessionRepository.deleteSession(id)
        }
    }

    fun clearHistory() {
        selectedIds.value = emptyList()
        viewModelScope.launch {
            sessionRepository.clearAll()
        }
    }
}
