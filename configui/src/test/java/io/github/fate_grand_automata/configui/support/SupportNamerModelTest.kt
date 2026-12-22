package io.github.fate_grand_automata.configui.support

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
}
