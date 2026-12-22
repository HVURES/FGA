package io.github.fate_grand_automata.host

import io.github.fate_grand_automata.macos.bridge.MirrorBridge
import io.github.fate_grand_automata.macos.bridge.MirrorSessionError
import io.github.fate_grand_automata.macos.bridge.MirrorWatchdog
import io.github.fate_grand_automata.macos.bridge.pngDimensions
import io.github.fate_grand_automata.macos.config.MirrorConfig
import io.github.fate_grand_automata.macos.imaging.MirrorScreenshotService
import io.github.fate_grand_automata.macos.prefs.SettingsStore
import io.github.fate_grand_automata.macos.prefs.withGesturePrefs
import io.github.fate_grand_automata.scripts.FgoGameAreaManager
import io.github.fate_grand_automata.scripts.entrypoints.AutoBattle
import io.github.fate_grand_automata.scripts.entrypoints.SupportImageMaker
import io.github.fate_grand_automata.scripts.enums.ScriptModeEnum
import io.github.lib_automata.ColorManager
import io.github.lib_automata.Location
import io.github.lib_automata.RealScale
import io.github.lib_automata.ScriptAbortException
import io.github.lib_automata.Size
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.logging.Level
import java.util.logging.Logger
import kotlin.system.exitProcess

/**
 * Headless CLI host for the Fate Grand Automata scripts, driving a real iPhone
 * through macOS iPhone Mirroring.
 *
 * Usage:
 *   host --config <path> [--mode Battle|FP|Lottery|PresentBox|CEBomb|ServantLevel|Skill]
 *        [--probe] [--debug]
 *
 *   <path>          config JSON (see host/host.example.json); default ./host.json
 *   --mode          script mode; default is the mode saved in preferences.json
 *   --probe         read-only bring-up check: window geometry, one capture,
 *                   verdict. Never issues taps or drags.
 *   --debug         FINE-level script logs.
 *
 * The phone must be reachable through iPhone Mirroring (window owner name in
 * the config); the phone itself stays locked — all input goes through the
 * Mirroring window on the Mac side.
 */
fun main(args: Array<String>) {
    val options = parseArgs(args)
    configureLogging(options.debug)

    val hostConfig = loadConfig(options.configPath)
    val config = hostConfig.withGesturePrefs(SettingsStore(hostConfig.preferencesFile))

    if (options.probe) {
        runProbe(config)
        return
    }

    // Gate the run on a usable mirroring session: never tap into a dropped or
    // auth-prompted session (the fork's ensure_ok — halts loudly, never blind).
    // Runs before the DI container resolves window geometry, so a dropped or
    // missing window is recovered (or halted on) before the window is required.
    try {
        MirrorWatchdog.create(config).ensureOk()
    } catch (e: MirrorSessionError) {
        System.err.println("mirroring session not usable: ${e.message}")
        exitProcess(1)
    }

    val component = DaggerHostComponent.builder()
        .config(config)
        .colorManager(ColorManager())
        .build()
    val exitManager = component.exitManager()

    val mode = options.modeOverride ?: component.prefs().scriptMode
    val entryPoint = when (mode) {
        ScriptModeEnum.Battle -> component.autoBattle()
        ScriptModeEnum.FP -> component.autoFriendGacha()
        ScriptModeEnum.Lottery -> component.autoLottery()
        ScriptModeEnum.PresentBox -> component.autoGiftBox()
        ScriptModeEnum.CEBomb -> component.autoCeBomb()
        ScriptModeEnum.ServantLevel -> component.autoServantLevel()
        ScriptModeEnum.Skill -> component.autoSkillUpgrade()
        ScriptModeEnum.SupportImageMaker -> component.supportImageMaker()
    }

    // Ctrl+C and host shutdown request a clean script exit
    Runtime.getRuntime().addShutdownHook(Thread { exitManager.exit() })

    var failure: Exception? = null
    val finished = CountDownLatch(1)
    entryPoint.scriptExitListener = { exception ->
        when (exception) {
            is AutoBattle.ExitException -> printBattleExit(exception)
            is SupportImageMaker.ExitException -> println(
                when (exception.reason) {
                    is SupportImageMaker.ExitReason.Success -> "support images extracted"
                    is SupportImageMaker.ExitReason.NotFound -> "no support entries found on screen"
                }
            )
            is ScriptAbortException -> println("aborted")
            else -> {
                failure = exception
                Logger.getLogger("host").severe("script failed: ${exception.message}")
            }
        }

        finished.countDown()
    }

    println("starting ${entryPoint.javaClass.simpleName} (mode=${mode.name})")
    entryPoint.run()
    finished.await()

    exitProcess(if (failure == null) 0 else 1)
}

private data class Options(
    val configPath: String,
    val modeOverride: ScriptModeEnum?,
    val debug: Boolean,
    val probe: Boolean,
)

private fun parseArgs(args: Array<String>): Options {
    var configPath: String? = null
    var modeName: String? = null
    var debug = false
    var probe = false

    var index = 0
    while (index < args.size) {
        val arg = args[index]
        when {
            arg == "--debug" -> debug = true
            arg == "--probe" -> probe = true
            arg == "--mode" -> {
                modeName = args.getOrNull(index + 1)
                index++
            }
            arg.startsWith("-") -> error("unknown option: $arg")
            else -> configPath = arg
        }
        index++
    }

    val mode = modeName?.let { name ->
        runCatching { ScriptModeEnum.valueOf(name) }.getOrNull()
            ?: error("unknown --mode '$name'; expected one of ${ScriptModeEnum.entries.joinToString()}")
    }

    return Options(
        configPath = configPath ?: DEFAULT_CONFIG_PATH,
        modeOverride = mode,
        debug = debug,
        probe = probe,
    )
}

private const val DEFAULT_CONFIG_PATH = "host.json"

private fun loadConfig(path: String): MirrorConfig {
    val file = File(path)
    if (!file.exists()) {
        error("config file not found: ${file.absolutePath} (copy host/host.example.json and edit it)")
    }

    return try {
        Json.decodeFromString<HostConfigDto>(file.readText()).toMirrorConfig()
    } catch (e: SerializationException) {
        error("config file is not valid JSON: ${e.message}")
    }
}

private fun configureLogging(debug: Boolean) {
    val root = Logger.getLogger("")
    root.level = if (debug) Level.FINE else Level.INFO

    // The default console handler filters at INFO; FINE logs need it lowered
    for (handler in root.handlers) {
        handler.level = Level.ALL
    }
}

/**
 * Read-only bring-up check: window geometry, one capture through the
 * production screenshot pipeline, verdict. Never issues taps or drags. The
 * brightness/frozen-session heuristic of the full session watchdog is not
 * applied here — a successful capture and a normalized canvas are the OK
 * condition.
 */
private fun runProbe(config: MirrorConfig) {
    if (!MirrorBridge.isMacOs) {
        println("OUTCOME=PLATFORM_UNSUPPORTED (${System.getProperty("os.name")})")
        return
    }

    val windows = MirrorBridge.findMirroringWindows(config.mirroringOwner)
    println("mirroring windows: ${windows.size}")
    for (w in windows) {
        println("  id=${w.windowId} owner='${w.owner}' ${w.bounds.width}x${w.bounds.height}pt@(${w.bounds.x},${w.bounds.y}) onscreen=${w.onscreen} ghost=${w.ghost}")
    }

    val window = MirrorBridge.mainMirroringWindow(config.mirroringOwner)
    if (window == null) {
        println("OUTCOME=NO_WINDOW")
        return
    }

    config.screensDir.mkdirs()
    val probeFile = File.createTempFile("fga-probe-", ".png", config.screensDir)
    try {
        val captured = MirrorBridge.captureWindowPng(window.windowId, probeFile)
        val dims = pngDimensions(probeFile)
        val implied = dims?.let { it.first.toDouble() / window.bounds.width }
        println("raw capture=$captured windowId=${window.windowId} dimensions=${dims?.let { "${it.first}x${it.second}" } ?: "none"} impliedScale=${implied ?: "n/a"}")
    } finally {
        probeFile.delete()
    }

    val geometry = MirrorBridge.freshGeometry(config.mirroringOwner, config.screensDir)
    if (geometry == null) {
        println("OUTCOME=NO_WINDOW")
        return
    }

    println("window=${geometry.windowId} owner='${geometry.owner}'")
    println("bounds=${geometry.bounds.x},${geometry.bounds.y} ${geometry.bounds.width}x${geometry.bounds.height}pt")
    println("backingScale=${geometry.backingScale}")

    val contentBox = geometry.contentBox
    println("content=${contentBox.width}x${contentBox.height}px at (${contentBox.x},${contentBox.y}) in capture")

    // Run the production screenshot pipeline (capture -> content crop -> canvas
    // normalization) once, read-only, so bring-up proves what script runs see.
    // Mirrors HostModule's gameAreaManager construction from the content box.
    val gameAreaManager = FgoGameAreaManager(
        gameSizeWithBorders = Size(contentBox.width, contentBox.height),
        offset = { Location() },
    )
    val canvasResult = runCatching {
        MirrorScreenshotService(config, ColorManager(), RealScale(gameAreaManager), gameAreaManager)
            .use { service -> service.takeScreenshot().use { "${it.width}x${it.height}" } }
    }
    val canvas = canvasResult.getOrNull()
    if (canvas == null) {
        println("canvas-check=FAILED: ${canvasResult.exceptionOrNull()?.message}")
        println("OUTCOME=CANVAS_FAILED")
        return
    }

    println("canvas=$canvas")
    println("OUTCOME=OK")
}

private fun printBattleExit(exit: AutoBattle.ExitException) {
    val state = exit.state
    println("battle finished: runs=${state.timesRan}, refills=${state.timesRefilled}, ceDrops=${state.ceDropCount}")
    println("exit reason: ${exit.reason}")
    println("turns per run: avg=${state.averageTurnsPerRun}, min=${state.minTurnsPerRun}, max=${state.maxTurnsPerRun}")
}