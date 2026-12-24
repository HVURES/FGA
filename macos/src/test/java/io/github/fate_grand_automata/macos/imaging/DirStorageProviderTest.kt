package io.github.fate_grand_automata.macos.imaging

import io.github.fate_grand_automata.SupportImageKind
import io.github.fate_grand_automata.macos.config.MirrorConfig
import java.io.File
import java.nio.file.Files
import kotlin.test.assertEquals
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Storage behaviour for support images. Write path: folder-qualified names create
 * their parent folder, and a colliding name never truncates the existing template —
 * it gets a `name (1)` variant instead. Read path: a folder-qualified name expands
 * to every image file inside it, excluding sub-directories and non-image files
 * such as `.nomedia` and macOS `.DS_Store`. Runs on any OS (plain file IO, no
 * macOS APIs).
 */
class DirStorageProviderTest {
    @Test
    fun folderQualifiedNameCreatesParentFolder() {
        val dir = Files.createTempDirectory("fga").toFile()
        val provider = DirStorageProvider(MirrorConfig(dataDir = dir))
        val out = provider.writeSupportImage(SupportImageKind.Servant, "MyFolder/artur.png")
        out.use { it.write(ByteArray(0)) }
        val kindDir = File(dir, "support/servant")
        assertTrue(File(kindDir, "MyFolder/artur.png").exists())
    }

    @Test
    fun collidingNameCreatesVariantAndNeverClobbers() {
        val dir = Files.createTempDirectory("fga").toFile()
        val provider = DirStorageProvider(MirrorConfig(dataDir = dir))
        provider.writeSupportImage(SupportImageKind.Servant, "artur.png").use { it.write(ByteArray(0)) }
        val second = provider.writeSupportImage(SupportImageKind.Servant, "artur.png")
        second.use { it.write(ByteArray(0)) }
        val kindDir = File(dir, "support/servant")
        assertTrue(File(kindDir, "artur.png").exists())
        assertTrue(File(kindDir, "artur (1).png").exists())
    }

    @Test
    fun thirdCollisionUsesNextVariantNumber() {
        val dir = Files.createTempDirectory("fga").toFile()
        val provider = DirStorageProvider(MirrorConfig(dataDir = dir))
        repeat(3) { provider.writeSupportImage(SupportImageKind.CE, "x.png").use { it.write(ByteArray(0)) } }
        val kindDir = File(dir, "support/ce")
        assertTrue(File(kindDir, "x.png").exists())
        assertTrue(File(kindDir, "x (1).png").exists())
        assertTrue(File(kindDir, "x (2).png").exists())
    }

    @Test
    fun folderQualifiedNameExpandsToEveryImageInside() {
        val dir = Files.createTempDirectory("fga").toFile()
        val provider = DirStorageProvider(MirrorConfig(dataDir = dir))
        provider.writeSupportImage(SupportImageKind.Servant, "castoria/a.png").use { it.write(ByteArray(0)) }
        provider.writeSupportImage(SupportImageKind.Servant, "castoria/b.png").use { it.write(ByteArray(0)) }
        val streams = provider.readSupportImage(SupportImageKind.Servant, "castoria")
        assertEquals(2, streams.size)
        streams.forEach { it.close() }
    }

    @Test
    fun nomediaFileIsExcludedFromFolderExpansion() {
        val dir = Files.createTempDirectory("fga").toFile()
        val provider = DirStorageProvider(MirrorConfig(dataDir = dir))
        provider.writeSupportImage(SupportImageKind.Servant, "castoria/a.png").use { it.write(ByteArray(0)) }
        provider.writeSupportImage(SupportImageKind.Servant, "castoria/b.png").use { it.write(ByteArray(0)) }
        File(dir, "support/servant/castoria/.nomedia").outputStream().use { }
        val streams = provider.readSupportImage(SupportImageKind.Servant, "castoria")
        assertEquals(2, streams.size)
        streams.forEach { it.close() }
    }

    @Test
    fun dsStoreIsExcludedFromFolderExpansion() {
        val dir = Files.createTempDirectory("fga").toFile()
        val provider = DirStorageProvider(MirrorConfig(dataDir = dir))
        provider.writeSupportImage(SupportImageKind.Servant, "castoria/a.png").use { it.write(ByteArray(0)) }
        provider.writeSupportImage(SupportImageKind.Servant, "castoria/b.png").use { it.write(ByteArray(0)) }
        File(dir, "support/servant/castoria/.DS_Store").outputStream().use { }
        val streams = provider.readSupportImage(SupportImageKind.Servant, "castoria")
        assertEquals(2, streams.size)
        streams.forEach { it.close() }
    }

    @Test
    fun nestedSubdirectoryIsExcludedFromFolderExpansion() {
        val dir = Files.createTempDirectory("fga").toFile()
        val provider = DirStorageProvider(MirrorConfig(dataDir = dir))
        provider.writeSupportImage(SupportImageKind.Servant, "castoria/a.png").use { it.write(ByteArray(0)) }
        provider.writeSupportImage(SupportImageKind.Servant, "castoria/b.png").use { it.write(ByteArray(0)) }
        val nested = File(dir, "support/servant/castoria/nested")
        nested.mkdirs()
        File(nested, "c.png").outputStream().use { }
        val streams = provider.readSupportImage(SupportImageKind.Servant, "castoria")
        assertEquals(2, streams.size)
        streams.forEach { it.close() }
    }

    @Test
    fun singleFileMatchingIsUnchanged() {
        val dir = Files.createTempDirectory("fga").toFile()
        val provider = DirStorageProvider(MirrorConfig(dataDir = dir))
        provider.writeSupportImage(SupportImageKind.Servant, "castoria.png").use { it.write(ByteArray(0)) }
        val streams = provider.readSupportImage(SupportImageKind.Servant, "castoria")
        assertEquals(1, streams.size)
        streams.forEach { it.close() }
    }
}
