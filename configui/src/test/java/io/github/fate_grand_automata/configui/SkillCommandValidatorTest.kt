package io.github.fate_grand_automata.configui

import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Live validation for the skill-command field. Runs the same parser AutoBattle
 * uses at run time, so the editor can flag a bad command before a run wastes an
 * AP refill.
 */
class SkillCommandValidatorTest {
    @Test
    fun wellFormedCommandIsValid() {
        assertTrue(SkillCommandValidator.validate("0") is SkillCommandValidation.Valid)
    }

    @Test
    fun garbageCommandIsInvalid() {
        assertTrue(SkillCommandValidator.validate("!!!not-a-command!!!") is SkillCommandValidation.Invalid)
    }

    @Test
    fun invalidResultCarriesAMessage() {
        val result = SkillCommandValidator.validate("!!!not-a-command!!!")
        assertTrue(result is SkillCommandValidation.Invalid)
        assertTrue((result as SkillCommandValidation.Invalid).message.isNotBlank())
    }
}
