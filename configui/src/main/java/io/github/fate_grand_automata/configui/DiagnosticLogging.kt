package io.github.fate_grand_automata.configui

import java.io.File
import java.io.FileOutputStream
import java.io.PrintWriter
import java.util.logging.Formatter
import java.util.logging.Handler
import java.util.logging.Level
import java.util.logging.LogRecord
import java.util.logging.Logger

/**
 * Diagnostic logging for reproducing the 2-NP card-selection bug.
 *
 * The app is launched via `open -a` (so TCC attributes it to the bundle), which captures no
 * stderr. This attaches a flushing file handler to the root logger so the script log
 * (ScriptLog.ClickingNPs / ClickingCards at FINE) and the gesture tap trace (INFO) land in
 * <dataDir>/fga-diagnostic.log with epoch-millisecond timestamps. Kept for future debugging.
 */
internal object DiagnosticLogging {
    private const val LOG_FILE_NAME = "fga-diagnostic.log"
    private const val SCRIPT_MESSAGES_LOGGER = "ScriptMessages"

    fun enable(dataDir: File) {
        val logFile = File(dataDir, LOG_FILE_NAME)
        val formatter = DiagFormatter()
        val handler = FlushingFileHandler(PrintWriter(FileOutputStream(logFile, true)), formatter)
        handler.level = Level.ALL
        Logger.getLogger("").addHandler(handler)
        // ClickingNPs / ClickingCards are logged at FINE; the default INFO level hides them.
        Logger.getLogger(SCRIPT_MESSAGES_LOGGER).level = Level.FINE
    }

    /**
     * Records the ScriptMessages logger's set and effective level at battle start so the diagnostic
     * file shows whether FINE was still in force when the run began. Kept for future debugging.
     */
    fun reportScriptMessagesLevel() {
        val sm = Logger.getLogger(SCRIPT_MESSAGES_LOGGER)
        val rootLevel = Logger.getLogger("").level
        val effective = sm.level ?: rootLevel ?: Level.INFO
        val probe = Logger.getLogger("DiagnosticProbe")
        probe.log(Level.INFO, "battle-start: ScriptMessages set=${sm.level} root=$rootLevel effective=$effective")
    }

    /** Epoch millis, level, logger and message — the millis give tap-to-tap timing. */
    internal class DiagFormatter : Formatter() {
        override fun format(record: LogRecord): String = buildString {
            append(record.millis).append(" [").append(record.level).append("] ")
                .append(record.loggerName).append(": ").append(record.message)
            record.thrown?.let { append('\n').append(it) }
            append('\n')
        }
    }

    private class FlushingFileHandler(
        private val writer: PrintWriter,
        private val formatter: Formatter,
    ) : Handler() {
        override fun publish(record: LogRecord) {
            synchronized(this) {
                writer.print(formatter.format(record))
                writer.flush()
            }
        }

        override fun flush() {
            writer.flush()
        }

        override fun close() {
            writer.close()
        }
    }
}