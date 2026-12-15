package com.nitclink.android.ui.diagnostics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nitclink.android.data.model.DiagnosticLog
import com.nitclink.android.data.model.LogLevel
import com.nitclink.android.data.repository.NitcLinkRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

class DiagnosticsViewModel(
    private val repository: NitcLinkRepository
) : ViewModel() {

    private val _filterLevel = MutableStateFlow<LogLevel?>(null)
    val filterLevel: StateFlow<LogLevel?> = _filterLevel.asStateFlow()

    val filteredLogs: StateFlow<List<DiagnosticLog>> = combine(
        repository.diagnosticLogs,
        _filterLevel
    ) { logs, filter ->
        if (filter == null) {
            logs
        } else {
            logs.filter { it.level == filter }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = emptyList()
    )

    fun setFilter(level: LogLevel?) {
        _filterLevel.value = level
    }

    fun clearLogs() {
        repository.clearLogs()
    }
}
