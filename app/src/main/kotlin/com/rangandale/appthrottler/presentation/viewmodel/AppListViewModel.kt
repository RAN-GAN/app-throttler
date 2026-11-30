package com.rangandale.appthrottler.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import com.rangandale.appthrottler.data.repository.AppRepository
import com.rangandale.appthrottler.domain.model.AppInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class AppSortOrder(val label: String) {
    NAME("Name"),
    SELECTED_FIRST("Selected first"),
}

data class AppListUiState(
    val apps: List<AppInfo> = emptyList(),
    val isLoading: Boolean = true,
    val query: String = "",
    val sortOrder: AppSortOrder = AppSortOrder.NAME,
    val selectedOnly: Boolean = false,
) {
    fun visibleApps(selectedPackages: Set<String>): List<AppInfo> {
        val needle = query.trim()
        val filtered = apps.filter { app ->
            val matchesQuery = needle.isEmpty() ||
                app.appName.contains(needle, ignoreCase = true) ||
                app.packageName.contains(needle, ignoreCase = true)
            val matchesSelected = !selectedOnly || app.packageName in selectedPackages
            matchesQuery && matchesSelected
        }
        return when (sortOrder) {
            AppSortOrder.NAME -> filtered.sortedWith(
                compareBy<AppInfo> { it.appName.lowercase() }.thenBy { it.packageName.lowercase() },
            )
            AppSortOrder.SELECTED_FIRST -> filtered.sortedWith(
                compareByDescending<AppInfo> { it.packageName in selectedPackages }
                    .thenBy { it.appName.lowercase() }
                    .thenBy { it.packageName.lowercase() },
            )
        }
    }
}

@HiltViewModel
class AppListViewModel @Inject constructor(
    private val appRepository: AppRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AppListUiState())
    val uiState: StateFlow<AppListUiState> = _uiState.asStateFlow()

    /** Reloads the installed apps; called whenever the Apps tab is opened. */
    fun refresh() {
        viewModelScope.launch {
            appRepository.getInstalledApps().collect { apps ->
                _uiState.update { it.copy(apps = apps, isLoading = false) }
            }
        }
    }

    fun setQuery(query: String) {
        _uiState.update { it.copy(query = query) }
    }

    fun setSortOrder(sortOrder: AppSortOrder) {
        _uiState.update { it.copy(sortOrder = sortOrder) }
    }

    fun setSelectedOnly(selectedOnly: Boolean) {
        _uiState.update { it.copy(selectedOnly = selectedOnly) }
    }
}
