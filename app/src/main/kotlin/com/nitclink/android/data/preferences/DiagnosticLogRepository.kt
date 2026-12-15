package com.nitclink.android.data.preferences

import android.util.Log
import com.nitclink.android.data.model.DiagnosticLog
import com.nitclink.android.data.model.LogLevel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.CopyOnWriteArrayList

class DiagnosticLogRepository(
    private val maxCapacity: Int = 150
) {
    companion object {
        private const val TAG = "NitcLink"
    }

    private val memoryLogs = CopyOnWriteArrayList<DiagnosticLog>()
    private val _logsFlow = MutableStateFlow<List<DiagnosticLog>>(emptyList())
    val logsFlow: StateFlow<List<DiagnosticLog>> = _logsFlow.asStateFlow()

    init {
        log(LogLevel.INFO, "System initialized", "CampusPulse v1.0.0 started")
    }

    fun log(level: LogLevel, event: String, details: String = "") {
        // Sanitize to ensure credentials or secrets are never logged
        val sanitizedDetails = sanitize(details)
        try {
            when (level) {
                LogLevel.ERROR -> Log.e(TAG, "[$event] $sanitizedDetails")
                LogLevel.WARNING -> Log.w(TAG, "[$event] $sanitizedDetails")
                LogLevel.SUCCESS -> Log.i(TAG, "[$event] $sanitizedDetails")
                LogLevel.INFO -> Log.d(TAG, "[$event] $sanitizedDetails")
            }
        } catch (_: Throwable) {
            // Android Log not mocked in local JVM unit tests
        }
        val entry = DiagnosticLog(
            timestamp = System.currentTimeMillis(),
            level = level,
            event = event,
            details = sanitizedDetails
        )
        memoryLogs.add(0, entry)
        while (memoryLogs.size > maxCapacity) {
            memoryLogs.removeAt(memoryLogs.lastIndex)
        }
        _logsFlow.value = memoryLogs.toList()
    }

    fun clear() {
        memoryLogs.clear()
        _logsFlow.value = emptyList()
    }

    private fun sanitize(input: String): String {
        return input.replace(Regex("password=[^&\\s]+", RegexOption.IGNORE_CASE), "password=[REDACTED]")
            .replace(Regex("auth_pass=[^&\\s]+", RegexOption.IGNORE_CASE), "auth_pass=[REDACTED]")
    }
}
