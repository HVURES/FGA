package io.github.fate_grand_automata.host

import dagger.Binds
import dagger.Module
import dagger.Provides
import io.github.fate_grand_automata.IStorageProvider
import io.github.fate_grand_automata.macos.bridge.MirrorBridge
import io.github.fate_grand_automata.macos.bridge.MirrorWindowException
import io.github.fate_grand_automata.macos.bridge.WindowGeometry
import io.github.fate_grand_automata.macos.config.MirrorConfig
import io.github.fate_grand_automata.macos.imaging.DirStorageProvider
import io.github.fate_grand_automata.macos.imaging.FileImageLoader
import io.github.fate_grand_automata.macos.imaging.MirrorScreenshotService
import io.github.fate_grand_automata.macos.imaging.TesseractOcrService
import io.github.fate_grand_automata.macos.input.MirrorGestureService
import io.github.fate_grand_automata.macos.messages.LoggingScriptMessages
import io.github.fate_grand_automata.macos.platform.MacPlatformImpl
import io.github.fate_grand_automata.macos.prefs.JsonPrefs
import io.github.fate_grand_automata.scripts.FgoAutomataApi
import io.github.fate_grand_automata.scripts.FgoGameAreaManager
import io.github.fate_grand_automata.scripts.IFgoAutomataApi
import io.github.fate_grand_automata.scripts.IImageLoader
import io.github.fate_grand_automata.scripts.IScriptMessages
import io.github.fate_grand_automata.scripts.locations.IScriptAreaTransforms
import io.github.fate_grand_automata.scripts.locations.ScriptAreaTransforms
import io.github.fate_grand_automata.scripts.models.AutoSkillCommand
import io.github.fate_grand_automata.scripts.models.CardPriorityPerWave
import io.github.fate_grand_automata.scripts.models.ServantPriorityPerWave
import io.github.fate_grand_automata.scripts.models.SpamConfigPerTeamSlot
import io.github.fate_grand_automata.scripts.modules.RealSupportScreen
import io.github.fate_grand_automata.scripts.modules.SupportScreen
import io.github.fate_grand_automata.scripts.prefs.IBattleConfig
import io.github.fate_grand_automata.scripts.prefs.IPreferences
import io.github.fate_grand_automata.scripts.prefs.ISupportPreferences
import io.github.fate_grand_automata.scripts.prefs.ISupportPreferencesCommon
import io.github.lib_automata.AutomataApi
import io.github.lib_automata.Clicker
import io.github.lib_automata.ExitManager
import io.github.lib_automata.GameAreaManager
import io.github.lib_automata.GestureService
import io.github.lib_automata.Highlighter
import io.github.lib_automata.ImageMatcher
import io.github.lib_automata.OcrService
import io.github.lib_automata.PlatformImpl
import io.github.lib_automata.RealClicker
import io.github.lib_automata.RealHighlighter
import io.github.lib_automata.RealImageMatcher
import io.github.lib_automata.RealScale
import io.github.lib_automata.RealSwiper
import io.github.lib_automata.RealTransformer
import io.github.lib_automata.RealWaiter
import io.github.lib_automata.ScreenshotService
import io.github.lib_automata.Scale
import io.github.lib_automata.StandardAutomataApi
import io.github.lib_automata.Swiper
import io.github.lib_automata.Transformer
import io.github.lib_automata.Waiter
import io.github.lib_automata.dagger.ScriptScope
import javax.inject.Singleton

/**
 * Plain-Dagger wiring for the headless host, mirroring the Android app's
 * di/script modules minus everything Android-specific. The component is
 * [ScriptScope]: one instance per script run, like the app's ScriptComponent.
 *
 * Platform bindings point at the macOS implementations: [MacPlatformImpl],
 * [MirrorGestureService], [MirrorScreenshotService], [TesseractOcrService],
 * [JsonPrefs], [FileImageLoader], [DirStorageProvider], [LoggingScriptMessages].
 */
@Module
abstract class HostModule {
    companion object {
        @ScriptScope
        @Provides
        fun exitManager(): ExitManager = ExitManager()

        /**
         * Fresh window geometry at startup. Window id, bounds and zoom change
         * between runs, so this is read once per host launch; resizing the
         * Mirroring window mid-run requires a restart (the gesture and capture
         * paths re-read geometry per command regardless).
         */
        @ScriptScope
        @Provides
        fun windowGeometry(config: MirrorConfig): WindowGeometry = MirrorBridge.freshGeometry(
            config.mirroringOwner,
            config.screensDir,
        ) ?: throw MirrorWindowException(
            "iPhone Mirroring window not found (owner '${config.mirroringOwner}'): " +
                "start iPhone Mirroring on the Mac before launching the host",
        )

        @ScriptScope
        @Provides
        fun gameAreaManager(platformImpl: PlatformImpl): GameAreaManager = FgoGameAreaManager(
            gameSizeWithBorders = platformImpl.windowRegion.size,
            offset = { platformImpl.windowRegion.location },
        )

        @ScriptScope
        @Provides
        fun battleConfig(prefs: IPreferences): IBattleConfig = prefs.selectedBattleConfig

        @ScriptScope
        @Provides
        fun supportPrefs(battleConfig: IBattleConfig): ISupportPreferences = battleConfig.support

        @ScriptScope
        @Provides
        fun commonSupportPrefs(prefs: IPreferences): ISupportPreferencesCommon = prefs.support

        @ScriptScope
        @Provides
        fun spamConfig(battleConfig: IBattleConfig): SpamConfigPerTeamSlot = SpamConfigPerTeamSlot(battleConfig.spam)

        @ScriptScope
        @Provides
        fun skillCommand(battleConfig: IBattleConfig): AutoSkillCommand =
            AutoSkillCommand.parse(battleConfig.skillCommand)

        @ScriptScope
        @Provides
        fun cardPriority(battleConfig: IBattleConfig): CardPriorityPerWave = battleConfig.cardPriority

        @ScriptScope
        @Provides
        fun servantPriority(battleConfig: IBattleConfig): ServantPriorityPerWave = battleConfig.servantPriority
    }

    @ScriptScope
    @Binds
    abstract fun platformImpl(impl: MacPlatformImpl): PlatformImpl

    @ScriptScope
    @Binds
    abstract fun gestureService(service: MirrorGestureService): GestureService

    @ScriptScope
    @Binds
    abstract fun screenshotService(service: MirrorScreenshotService): ScreenshotService

    @ScriptScope
    @Binds
    abstract fun ocrService(ocrService: TesseractOcrService): OcrService

    @ScriptScope
    @Binds
    abstract fun scriptMessages(messages: LoggingScriptMessages): IScriptMessages

    @ScriptScope
    @Binds
    abstract fun automataApi(api: StandardAutomataApi): AutomataApi

    @ScriptScope
    @Binds
    abstract fun fgoAutomataApi(api: FgoAutomataApi): IFgoAutomataApi

    @ScriptScope
    @Binds
    abstract fun scriptAreaTransforms(transforms: ScriptAreaTransforms): IScriptAreaTransforms

    @ScriptScope
    @Binds
    abstract fun supportScreen(screen: RealSupportScreen): SupportScreen

    @ScriptScope
    @Binds
    abstract fun swiper(swiper: RealSwiper): Swiper

    @ScriptScope
    @Binds
    abstract fun waiter(waiter: RealWaiter): Waiter

    @ScriptScope
    @Binds
    abstract fun highlighter(highlighter: RealHighlighter): Highlighter

    @ScriptScope
    @Binds
    abstract fun clicker(clicker: RealClicker): Clicker

    @ScriptScope
    @Binds
    abstract fun scale(scale: RealScale): Scale

    @ScriptScope
    @Binds
    abstract fun transformer(transformer: RealTransformer): Transformer

    @ScriptScope
    @Binds
    abstract fun imageMatcher(imageMatcher: RealImageMatcher): ImageMatcher

    // Stateful singletons: one preferences file, one template cache, one storage root
    @ScriptScope
    @Binds
    abstract fun prefs(prefs: JsonPrefs): IPreferences

    @ScriptScope
    @Binds
    abstract fun imageLoader(loader: FileImageLoader): IImageLoader

    @ScriptScope
    @Binds
    abstract fun storageProvider(provider: DirStorageProvider): IStorageProvider
}