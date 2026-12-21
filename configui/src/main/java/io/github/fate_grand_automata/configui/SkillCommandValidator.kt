package io.github.fate_grand_automata.configui

import io.github.fate_grand_automata.scripts.models.AutoSkillCommand

/** Outcome of validating a skill-command string. */
sealed interface SkillCommandValidation {
    data object Valid : SkillCommandValidation
    data class Invalid(val message: String) : SkillCommandValidation
}

/**
 * Live validation for the skill-command field. Runs the same parser AutoBattle
 * uses at run time, so the editor can flag a bad command before a run wastes an
 * AP refill. AutoBattle.BattleExitException is internal to :scripts, so the
 * validator catches the Exception supertype instead of naming it.
 */
object SkillCommandValidator {
    fun validate(command: String): SkillCommandValidation = try {
        AutoSkillCommand.parse(command)
        SkillCommandValidation.Valid
    } catch (e: Exception) {
        SkillCommandValidation.Invalid(e.message ?: "invalid skill command")
    }
}
