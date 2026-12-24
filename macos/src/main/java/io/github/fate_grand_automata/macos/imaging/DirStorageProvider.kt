package io.github.fate_grand_automata.macos.imaging

import io.github.fate_grand_automata.IStorageProvider
import io.github.fate_grand_automata.SupportImageKind
import io.github.fate_grand_automata.macos.config.MirrorConfig
import io.github.fate_grand_automata.scripts.enums.GameServer
import io.github.lib_automata.Pattern
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import javax.inject.Inject

/**
 * File-backed storage for the headless host, replacing the Android
 * MediaStore/SharedPreferences-backed StorageProvider:
 *
 *   dataDir/
 *     support/servant/  support images per servant (PNG, one or more per name)
 *     support/ce/        support images per craft essence
 *     support/friend/    friend list images
 *     drops/battle/      battle drop screenshots
 *     drops/bond/<server>/  bond screenshots
 *     drops/debug/       dump() images
 */
class DirStorageProvider @Inject constructor(private val config: MirrorConfig) : IStorageProvider {
    override val supportImageTempDir: File get() = File(config.supportDir, "temp").also { it.mkdirs() }

    private fun kindDir(kind: SupportImageKind): File =
        File(config.supportDir, kind.name.lowercase()).also { it.mkdirs() }

    /**
     * Writes a support image. Folder-qualified names (`Folder/name`) create their parent
     * folder; a colliding name never clobbers the existing file — it gets a `name (N)`
     * variant instead, matching Android's SAF writer.
     */
    override fun writeSupportImage(kind: SupportImageKind, name: String): OutputStream {
        val dir = kindDir(kind)
        val file = File(dir, name)
        file.parentFile?.mkdirs()

        if (!file.exists()) {
            return file.outputStream()
        }

        // Collision: never clobber; find "name (N)" before the extension.
        val dotIndex = name.lastIndexOf('.')
        val slashIndex = name.lastIndexOf('/')
        val hasExtension = dotIndex > slashIndex
        val baseName = if (hasExtension) name.substring(0, dotIndex) else name
        val extension = if (hasExtension) name.substring(dotIndex) else ""

        var counter = 1
        var variant = File(dir, "$baseName ($counter)$extension")
        while (variant.exists()) {
            counter++
            variant = File(dir, "$baseName ($counter)$extension")
        }
        return variant.outputStream()
    }

    /**
     * All images stored under [name]: if it is a folder, every image file inside
     * it (mirroring Android's StorageProvider — non-image files such as
     * `.nomedia` and macOS `.DS_Store` are skipped); otherwise the exact match
     * plus any `name.N` variants (the Android provider allows multiple captures
     * per support image).
     */
    override fun readSupportImage(kind: SupportImageKind, name: String): List<InputStream> {
        val dir = kindDir(kind)

        val folder = File(dir, name)
        if (folder.isDirectory) {
            val images = folder.listFiles { file ->
                !file.isDirectory && IMAGE_EXTENSIONS.any { file.name.lowercase().endsWith(it) }
            }?.toList() ?: emptyList()
            return images.sortedBy { it.name }.map { it.inputStream() }
        }

        val matches = dir.listFiles { file ->
            file.name == name || file.name.startsWith("$name.")
        } ?: return emptyList()

        return matches.sortedBy { it.name }.map { it.inputStream() }
    }

    override fun list(kind: SupportImageKind): List<String> =
        (kindDir(kind).listFiles()?.map { it.name } ?: emptyList()).sorted()

    override fun dropScreenshot(patterns: List<Pattern>) {
        val dir = File(config.dropsDir, "battle").also { it.mkdirs() }
        val timestamp = System.currentTimeMillis()

        patterns.forEachIndexed { index, pattern ->
            writePng(File(dir, "drop-$timestamp-$index.png"), pattern)
            pattern.close()
        }
    }

    override fun dropBondScreenShot(pattern: Pattern, server: GameServer) {
        val dir = File(config.dropsDir, "bond/${server.simple}").also { it.mkdirs() }

        writePng(File(dir, "bond-${System.currentTimeMillis()}.png"), pattern)
        pattern.close()
    }

    override fun dump(name: String, image: Pattern) {
        val dir = File(config.dropsDir, "debug").also { it.mkdirs() }

        writePng(File(dir, "$name.png"), image)
        image.close()
    }

    /** Marker file; harmless on a desktop host, kept for interface parity. */
    override fun createNoMediaFile() {
        val dir = config.dropsDir.also { it.mkdirs() }
        File(dir, ".nomedia").outputStream().use { }
    }

    private fun writePng(target: File, pattern: Pattern) {
        target.outputStream().use(pattern::save)
    }

    private companion object {
        val IMAGE_EXTENSIONS = listOf(".png", ".jpg", ".jpeg", ".bmp")
    }
}
