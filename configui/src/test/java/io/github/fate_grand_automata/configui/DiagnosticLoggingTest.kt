package io.github.fate_grand_automata.configui

import java.util.logging.Handler
import java.util.logging.Level
import java.util.logging.LogRecord
import java.util.logging.Logger
import kotlin.test.Test
import kotlin.test.assertTrue

class DiagnosticLoggingTest {
    @Test
    fun formatterPrintsEpochMillisLevelLoggerAndMessage() {
        val record = LogRecord(Level.FINE, "Clicking NPs: NP.A, NP.B")
        record.loggerName = "ScriptMessages"

        val formatted = DiagnosticLogging.DiagFormatter().format(record)

        assertTrue(formatted.matches(Regex("\\d+ \\[FINE\\] ScriptMessages: Clicking NPs: NP\\.A, NP\\.B\n")))
    }

    @Test
    fun reportScriptMessagesLevelLogsSetAndEffectiveAtInfo() {
        val probeLogger = Logger.getLogger("DiagnosticProbe")
        val published = mutableListOf<LogRecord>()
        val handler = object : Handler() {
            override fun publish(record: LogRecord) {
                published.add(record)
            }

            override fun flush() {}

            override fun close() {}
        }
        handler.level = Level.ALL
        probeLogger.addHandler(handler)
        try {
            DiagnosticLogging.reportScriptMessagesLevel()
        } finally {
            probeLogger.removeHandler(handler)
        }

        assertTrue(published.any { it.level == Level.INFO && it.message.orEmpty().contains("battle-start") })
    }
}