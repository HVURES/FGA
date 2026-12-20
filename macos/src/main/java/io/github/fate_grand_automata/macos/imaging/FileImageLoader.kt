package io.github.fate_grand_automata.macos.imaging

import io.github.fate_grand_automata.IStorageProvider
import io.github.fate_grand_automata.SupportImageKind
import io.github.fate_grand_automata.macos.config.MirrorConfig
import io.github.fate_grand_automata.scripts.IImageLoader
import io.github.fate_grand_automata.scripts.Images
import io.github.fate_grand_automata.scripts.enums.GameServer
import io.github.fate_grand_automata.scripts.enums.GameServers
import io.github.fate_grand_automata.scripts.enums.MaterialEnum
import io.github.fate_grand_automata.scripts.prefs.IPreferences
import io.github.lib_automata.ColorManager
import io.github.lib_automata.Pattern
import java.io.File
import javax.inject.Inject

/** A template or material image is missing from the data directory. */
class TemplateNotFoundException(fileName: String, gameServer: GameServer?) : Exception(
    buildString {
        append("Template image not found: $fileName")
        if (gameServer != null) {
            append(" (server: ${gameServer.simple})")
        }
        append(" - copy the template set into the data directory first")
    },
)

/** A support image is missing from the data directory. */
class SupportImageNotFoundException(kind: SupportImageKind, name: String) : Exception(
    "Support image not found for kind: $kind, name: $name",
)

/**
 * File-backed [IImageLoader] for the headless host, replacing the Android
 * assets-backed ImageLoader with the same semantics:
 *
 *   templatesDir/<serverSimple>/<fileName>  per-server templates (En is the fallback)
 *   materialsDir/<mat_*.png>                material images, always grayscale
 *   support images                          via [IStorageProvider]
 *
 * Templates decode with [ColorManager.isColor] so screenshots and templates
 * share a color space for matchTemplate; caching reloads on server change, as
 * on Android.
 */
class FileImageLoader @Inject constructor(
    private val config: MirrorConfig,
    private val storageProvider: IStorageProvider,
    private val prefs: IPreferences,
    private val colorManager: ColorManager,
) : IImageLoader {
    private data class CacheKey(
        val name: String,
        val gameServer: GameServer?,
        val isColor: Boolean,
    )

    private fun key(name: String, gameServer: GameServer? = null) = CacheKey(name, gameServer, colorManager.isColor)

    private var currentGameServer: GameServer = GameServers.default
    private var cachedPatterns = mutableMapOf<CacheKey, Pattern>()

    private fun templateFile(fileName: String, gameServer: GameServer): File? {
        val candidate = File(config.templatesDir, "${gameServer.simple}/$fileName")
        return if (candidate.exists()) candidate else null
    }

    private fun createPattern(fileName: String, gameServer: GameServer): Pattern {
        // load from the current server's directory, or fall back to En (Android: assets list check)
        val file = templateFile(fileName, gameServer)
            ?: templateFile(fileName, GameServers.default)
            ?: throw TemplateNotFoundException(fileName, gameServer)

        return DesktopCvPattern.fromFile(file, isColor = colorManager.isColor, tag = "${gameServer.simple}/$fileName")
    }

    override operator fun get(img: Images, gameServer: GameServer?): Pattern = synchronized(cachedPatterns) {
        val server = prefs.gameServer

        // Reload Patterns on server change
        if (currentGameServer != server) {
            clearImageCache()
            currentGameServer = server
        }

        return cachedPatterns.getOrPut(key(img.path, gameServer)) {
            createPattern(img.path, gameServer ?: server)
        }
    }

    override fun clearImageCache() = synchronized(cachedPatterns) {
        for (pattern in cachedPatterns.values) {
            pattern.close()
        }

        cachedPatterns.clear()
        clearSupportCache()
    }

    private var supportCachedPatterns = mutableMapOf<CacheKey, List<Pattern>>()

    override fun clearSupportCache() = synchronized(supportCachedPatterns) {
        for (patterns in supportCachedPatterns.values) {
            patterns.forEach { it.close() }
        }

        supportCachedPatterns.clear()
    }

    override fun loadSupportPattern(kind: SupportImageKind, name: String): List<Pattern> =
        synchronized(supportCachedPatterns) {
            val streams = storageProvider.readSupportImage(kind, name)
            if (streams.isEmpty()) {
                throw SupportImageNotFoundException(kind, name)
            }

            streams.withIndex().map { (index, stream) ->
                stream.use {
                    DesktopCvPattern.fromStream(it, isColor = colorManager.isColor, tag = "$name:$index")
                }
            }
        }

    override fun loadMaterial(material: MaterialEnum): Pattern {
        val file = File(config.materialsDir, materialFileName(material))
        if (!file.exists()) {
            throw TemplateNotFoundException(materialFileName(material), null)
        }

        // Material images are always grayscale, as on Android (IMREAD_GRAYSCALE)
        return DesktopCvPattern.fromFile(file, isColor = false, tag = "MAT:$material")
    }
}