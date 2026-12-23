package io.github.fate_grand_automata.configui.support

import io.github.fate_grand_automata.macos.config.MirrorConfig
import io.github.fate_grand_automata.macos.imaging.DirStorageProvider
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Namer model: the 10 Android slots in order, the ported validation regex, and the
 * validate-all-then-save draft ordering. Runs on any OS (plain file IO, no macOS APIs).
 */
class SupportNamerModelTest {
    @Test
    fun slotsAreTheTenAndroidSlotsInOrder() {
        val tempDir = Files.createTempDirectory("fga").toFile()
        val slots = supportSlots(tempDir)
        assertEquals(10, slots.size)
        assertEquals("servant_0.png", slots[0].file.name)
        assertEquals("servant_1.png", slots[1].file.name)
        assertEquals("ce_0.png", slots[2].file.name)
        assertEquals("ce_5.png", slots[7].file.name)
        assertEquals("friend_0.png", slots[8].file.name)
        assertEquals("friend_1.png", slots[9].file.name)
    }

    @Test
    fun regexAcceptsPlainAndFolderQualifiedNames() {
        assertTrue(isValidName("artur"))
        assertTrue(isValidName("MyServant/artur"))
        assertTrue(isValidName("Artur Pendragon"))
    }

    @Test
    fun regexRejectsAndroidRejectedNames() {
        assertFalse(isValidName(""))
        assertFalse(isValidName(".hidden"))
        assertFalse(isValidName(" leading"))
        assertFalse(isValidName("bad<name"))
        assertFalse(isValidName("bad|name"))
        assertFalse(isValidName("bad:name"))
        assertFalse(isValidName("bad*name"))
        assertFalse(isValidName("bad?name"))
        assertFalse(isValidName("a/b/c"))
        assertFalse(isValidName(".folder/name"))
    }

    @Test
    fun validateAllReturnsInvalidSlotsOnlyForCheckedEntries() {
        val tempDir = Files.createTempDirectory("fga").toFile()
        val slots = supportSlots(tempDir)
        val draft = NamerDraft()
        draft.check(slots[0], "good")
        draft.check(slots[1], "bad<name")
        val invalid = draft.validateAll()
        assertEquals(listOf(slots[1]), invalid)
    }

    @Test
    fun saveSavesNothingWhenAnyCheckedNameIsInvalid() {
        val dataDir = Files.createTempDirectory("fga").toFile()
        val tempDir = File(dataDir, "support/temp").also { it.mkdirs() }
        val slots = supportSlots(tempDir)
        slots[0].file.writeBytes(byteArrayOf(1))
        slots[2].file.writeBytes(byteArrayOf(2))

        val draft = NamerDraft()
        draft.check(slots[0], "Valid")
        draft.check(slots[2], "")

        val storage = DirStorageProvider(MirrorConfig(dataDir = dataDir))
        val invalid = saveCheckedSlots(draft, slots, storage)

        assertEquals(listOf(slots[2]), invalid)
        assertFalse(File(File(dataDir, "support/servant"), "Valid.png").exists())
        assertTrue(slots[0].file.exists())
        assertTrue(slots[2].file.exists())
    }

    @Test
    fun saveSavesCheckedSlotsAndDeletesTempFiles() {
        val dataDir = Files.createTempDirectory("fga").toFile()
        val tempDir = File(dataDir, "support/temp").also { it.mkdirs() }
        val slots = supportSlots(tempDir)
        slots[0].file.writeBytes(byteArrayOf(1))
        slots[2].file.writeBytes(byteArrayOf(2))

        val draft = NamerDraft()
        draft.check(slots[0], "MyServant")
        draft.check(slots[2], "MyCE")

        val storage = DirStorageProvider(MirrorConfig(dataDir = dataDir))
        val invalid = saveCheckedSlots(draft, slots, storage)

        assertTrue(invalid.isEmpty())
        assertTrue(File(File(dataDir, "support/servant"), "MyServant.png").exists())
        assertTrue(File(File(dataDir, "support/ce"), "MyCE.png").exists())
        assertFalse(slots[0].file.exists())
        assertFalse(slots[2].file.exists())
    }

    @Test
    fun clearTempCapturesRemovesAllTempFiles() {
        val dataDir = Files.createTempDirectory("fga").toFile()
        val tempDir = File(dataDir, "support/temp").also { it.mkdirs() }
        val slots = supportSlots(tempDir)
        slots[0].file.writeBytes(byteArrayOf(1))
        slots[2].file.writeBytes(byteArrayOf(2))
        slots[8].file.writeBytes(byteArrayOf(3))

        clearTempCaptures(tempDir)

        assertFalse(slots[0].file.exists())
        assertFalse(slots[2].file.exists())
        assertFalse(slots[8].file.exists())
    }
}
