package io.github.fate_grand_automata.configui.skillmaker

import io.github.fate_grand_automata.scripts.models.AutoSkillAction
import io.github.fate_grand_automata.scripts.models.ServantTarget
import io.github.fate_grand_automata.scripts.models.Skill
import io.github.fate_grand_automata.scripts.models.SpecialCommand

/**
 * Encodes a single [AutoSkillAction] back to its skillCommand characters.
 *
 * This is a port of the Android builder's SkillMakerEntry.Action.toString, which lives in
 * :app (not built and not a :configui dependency) so it cannot be imported. Every code is
 * resolved from the public :scripts tables, so the output parses with AutoSkillCommand.parse.
 */
object SkillCommandEncoder {
    fun encode(action: AutoSkillAction): String = when (action) {
        is AutoSkillAction.Atk -> encodeAtk(action)

        is AutoSkillAction.ServantSkill -> encodeSkill(action.skill, action.targets)

        is AutoSkillAction.MasterSkill -> encodeSkill(action.skill, listOfNotNull(action.target))

        is AutoSkillAction.CommandSpell -> encodeSkill(action.skill, listOfNotNull(action.target))

        is AutoSkillAction.TargetEnemy -> "${SpecialCommand.EnemyTarget.autoSkillCode}${action.enemy.autoSkillCode}"

        is AutoSkillAction.OrderChange ->
            "${SpecialCommand.OrderChange.autoSkillCode}${action.starting.autoSkillCode}${action.sub.autoSkillCode}"
    }

    private fun encodeAtk(action: AutoSkillAction.Atk): String {
        if (action == AutoSkillAction.Atk.noOp()) return "0"

        val cards = if (action.cardsBeforeNP > 0) {
            "${SpecialCommand.CardsBeforeNP.autoSkillCode}${action.cardsBeforeNP}"
        } else {
            ""
        }
        return cards + action.nps.joinToString("") { it.autoSkillCode.toString() }
    }

    private fun encodeSkill(skill: Skill, targets: List<ServantTarget>): String = when {
        targets.isEmpty() -> "${skill.autoSkillCode}"

        targets.size == 1 -> encodeTarget(skill.autoSkillCode.toString(), targets[0])

        else -> {
            val middle = targets.joinToString("") { encodeTarget("", it) }
            "${skill.autoSkillCode}${SpecialCommand.StartMultiTarget.autoSkillCode}$middle" +
                SpecialCommand.EndMultiTarget.autoSkillCode
        }
    }

    private fun encodeTarget(prefix: String, target: ServantTarget): String = if (target.specialTarget.isNotEmpty()) {
        "$prefix${target.autoSkillCode}${target.specialTarget}${SpecialCommand.EndSpecialTarget.autoSkillCode}"
    } else {
        "$prefix${target.autoSkillCode}"
    }
}
