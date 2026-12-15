package com.nitclink.android

import com.nitclink.android.data.model.LogLevel
import com.nitclink.android.data.preferences.DiagnosticLogRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DiagnosticLogRepositoryTest {

    private lateinit var repository: DiagnosticLogRepository

    @Before
    fun setUp() {
        repository = DiagnosticLogRepository(maxCapacity = 5)
    }

    @Test
    fun `log sanitizes sensitive password fields from event details`() {
        repository.log(
            LogLevel.INFO,
            "Form Submission",
            "auth_user=B210000CS&auth_pass=SuperSecretPassword123&redir=true"
        )

        val latest = repository.logsFlow.value.first()
        assertTrue("Password should be redacted", latest.details.contains("auth_pass=[REDACTED]"))
        assertFalse("Raw password must never be present in logs", latest.details.contains("SuperSecretPassword123"))
    }

    @Test
    fun `log enforces maximum capacity by dropping oldest entries`() {
        for (i in 1..10) {
            repository.log(LogLevel.INFO, "Event $i")
        }

        val logs = repository.logsFlow.value
        assertEquals("Log capacity must be capped at 5", 5, logs.size)
        // Most recent should be Event 10
        assertEquals("Event 10", logs[0].event)
        assertEquals("Event 6", logs[4].event)
    }

    @Test
    fun `clear empties the log repository`() {
        repository.log(LogLevel.INFO, "Event 1")
        repository.clear()
        assertTrue(repository.logsFlow.value.isEmpty())
    }
}
