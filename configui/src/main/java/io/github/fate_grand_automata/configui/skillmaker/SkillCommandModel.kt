package io.github.fate_grand_automata.configui.skillmaker

import io.github.fate_grand_automata.scripts.models.AutoSkillAction
import io.github.fate_grand_automata.scripts.models.AutoSkillCommand
import io.github.fate_grand_automata.scripts.models.WaveTurn

/**
 * A mutable tree of a skill command: waves -> turns -> actions. It mirrors the shape of
 * AutoSkillCommand.stages and serializes back to the same grammar AutoSkillCommand.parse
 * reads (waves joined by ",#,", turns joined by ","). Edit operations are forgiving:
 * out-of-range indices are no-ops, so the UI can call them without guarding.
 */
class SkillCommandModel(val stages: MutableList<MutableList<MutableList<AutoSkillAction>>>) {

    fun serialize(): String = stages.joinToString(WaveTurn.Wave.code) { wave ->
        wave.joinToString(WaveTurn.Turn.code) { turn ->
            turn.joinToString("") { SkillCommandEncoder.encode(it) }
        }
    }

    fun addWave() {
        stages.add(mutableListOf(mutableListOf()))
    }

    fun removeWave(index: Int) {
        if (index in stages.indices) stages.removeAt(index)
    }

    fun moveWave(index: Int, delta: Int) {
        val target = index + delta
        if (index in stages.indices && target in stages.indices) {
            stages.add(target, stages.removeAt(index))
        }
    }

    fun addTurn(wave: Int) {
        if (wave in stages.indices) stages[wave].add(mutableListOf())
    }

    fun removeTurn(wave: Int, index: Int) {
        if (wave in stages.indices && index in stages[wave].indices) stages[wave].removeAt(index)
    }

    fun moveTurn(wave: Int, index: Int, delta: Int) {
        if (wave in stages.indices) {
            val turns = stages[wave]
            val target = index + delta
            if (index in turns.indices && target in turns.indices) {
                turns.add(target, turns.removeAt(index))
            }
        }
    }

    fun addAction(wave: Int, turn: Int, action: AutoSkillAction) {
        if (wave in stages.indices && turn in stages[wave].indices) {
            val actions = stages[wave][turn]
            if (action is AutoSkillAction.Atk) {
                val last = actions.lastOrNull()
                if (last is AutoSkillAction.Atk) {
                    actions[actions.lastIndex] = last + action
                    return
                }
            }
            actions.add(action)
        }
    }

    fun removeAction(wave: Int, turn: Int, index: Int) {
        if (wave in stages.indices && turn in stages[wave].indices && index in stages[wave][turn].indices) {
            stages[wave][turn].removeAt(index)
        }
    }

    fun moveAction(wave: Int, turn: Int, index: Int, delta: Int) {
        if (wave in stages.indices && turn in stages[wave].indices) {
            val actions = stages[wave][turn]
            val target = index + delta
            if (index in actions.indices && target in actions.indices) {
                actions.add(target, actions.removeAt(index))
            }
        }
    }

    companion object {
        fun from(command: String): SkillCommandModel {
            val stages = AutoSkillCommand.parse(command).stages.map { turns ->
                turns.map { it.toMutableList() }.toMutableList()
            }.toMutableList()
            return SkillCommandModel(stages)
        }
    }
}
