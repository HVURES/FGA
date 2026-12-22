package io.github.fate_grand_automata.macos.imaging

import io.github.fate_grand_automata.SupportImageKind
import io.github.fate_grand_automata.macos.config.MirrorConfig
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Save-path behaviour for support images: folder-qualified names create their parent
 * folder, and a colliding name never truncates the existing template — it gets a
 * `name (1)` variant instead. Runs on any OS (plain file IO, no macOS APIs).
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
}
