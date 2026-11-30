package com.rangandale.appthrottler.presentation.viewmodel

import com.rangandale.appthrottler.domain.model.AppInfo
import org.junit.Assert.assertEquals
import org.junit.Test

class AppListUiStateTest {

    private val sampleApps = listOf(
        AppInfo(packageName = "com.example.zeta", appName = "Zeta Mail"),
        AppInfo(packageName = "org.mozilla.firefox", appName = "Firefox"),
        AppInfo(packageName = "com.android.chrome", appName = "Chrome"),
        AppInfo(packageName = "com.example.alpha", appName = "Alpha Notes"),
        AppInfo(packageName = "io.github.browser", appName = "Web Viewer"),
    )

    @Test
    fun `search filters by label and package name case-insensitively`() {
        val state = AppListUiState(apps = sampleApps, isLoading = false, query = "CHROME")
        assertEquals(listOf("com.android.chrome"), state.visibleApps(emptySet()).map { it.packageName })

        val byPackage = state.copy(query = "  mozilla ")
        assertEquals(listOf("org.mozilla.firefox"), byPackage.visibleApps(emptySet()).map { it.packageName })
    }

    @Test
    fun `sort by name orders alphabetically ignoring case`() {
        val state = AppListUiState(apps = sampleApps, isLoading = false, sortOrder = AppSortOrder.NAME)
        assertEquals(
            listOf("Alpha Notes", "Chrome", "Firefox", "Web Viewer", "Zeta Mail"),
            state.visibleApps(emptySet()).map { it.appName },
        )
    }

    @Test
    fun `sort by selected first places selected apps first then alphabetical`() {
        val selected = setOf("com.example.zeta", "org.mozilla.firefox")
        val state = AppListUiState(apps = sampleApps, isLoading = false, sortOrder = AppSortOrder.SELECTED_FIRST)
        assertEquals(
            listOf("Firefox", "Zeta Mail", "Alpha Notes", "Chrome", "Web Viewer"),
            state.visibleApps(selected).map { it.appName },
        )
    }

    @Test
    fun `selected only filters to selected apps and combines with query and sort`() {
        val selected = setOf("com.example.zeta", "com.android.chrome", "org.mozilla.firefox")
        val onlySelected = AppListUiState(
            apps = sampleApps,
            isLoading = false,
            selectedOnly = true,
            sortOrder = AppSortOrder.NAME,
        )
        assertEquals(
            listOf("Chrome", "Firefox", "Zeta Mail"),
            onlySelected.visibleApps(selected).map { it.appName },
        )

        val filteredSelected = onlySelected.copy(query = "example")
        assertEquals(
            listOf("Zeta Mail"),
            filteredSelected.visibleApps(selected).map { it.appName },
        )
    }
}
