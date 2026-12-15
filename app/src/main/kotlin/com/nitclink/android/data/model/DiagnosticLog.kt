package com.nitclink.android.data.model

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

enum class LogLevel {
    INFO,
    SUCCESS,
    WARNING,
    ERROR
}

data class DiagnosticLog(
    val id: Long = idSequence.incrementAndGet(),
    val timestamp: Long = System.currentTimeMillis(),
    val level: LogLevel = LogLevel.INFO,
    val event: String,
    val details: String = ""
) {
    companion object {
        private val idSequence = AtomicLong(0)
    }

    val formattedTime: String
        get() {
            val sdf = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
            return sdf.format(Date(timestamp))
        }
}
