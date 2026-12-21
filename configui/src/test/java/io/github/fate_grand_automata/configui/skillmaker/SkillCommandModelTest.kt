package io.github.fate_grand_automata.configui.skillmaker

import io.github.fate_grand_automata.scripts.models.AutoSkillAction
import io.github.fate_grand_automata.scripts.models.CommandCard
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class SkillCommandModelTest {
    @Test fun roundTripIsStable() = assertEquals("a1,4e25,#,j", SkillCommandModel.from("a1,4e25,#,j").serialize())

    @Test fun parseLoadsExpectedTree() {
        val model = SkillCommandModel.from("a1,4")
        assertEquals(1, model.stages.size) // one wave
        assertEquals(2, model.stages[0].size) // two turns
    }

    @Test fun emptyCommandParsesToMinimalTree() {
        val model = SkillCommandModel.from("")
        assertEquals(1, model.stages.size)
        assertEquals(1, model.stages[0].size)
        assertEquals(0, model.stages[0][0].size) // zero actions
        assertEquals("", model.serialize())
    }

    @Test fun invalidCommandThrows() {
        assertFailsWith<Exception> { SkillCommandModel.from("!!!not-a-command!!!") }
    }

    @Test fun specialTargetSurvivesLoadSave() =
        assertEquals("a[Ch2A]", SkillCommandModel.from("a[Ch2A]").serialize())

    @Test fun deprecatedTargetSurvivesLoadSave() =
        assertEquals("aK", SkillCommandModel.from("aK").serialize())

    @Test fun nonAdjacentAtksInOneTurnSurvive() =
        assertEquals("4e25", SkillCommandModel.from("4e25").serialize())

    @Test fun adjacentAtksMergeOnAdd() {
        val model = SkillCommandModel.from("0") // one wave, one turn, no-op Atk
        model.addAction(0, 0, AutoSkillAction.Atk.np(CommandCard.NP.A))
        model.addAction(0, 0, AutoSkillAction.Atk.np(CommandCard.NP.B))
        assertEquals("45", model.serialize()) // merged into one Atk
    }

    @Test fun boundaryEditsDoNotThrow() {
        val model = SkillCommandModel.from("a1")
        model.moveWave(0, -1) // first wave, move up -> no-op
        model.moveAction(0, 0, 0, -1) // only action, move up -> no-op
        assertEquals("a1", model.serialize()) // unchanged, nothing thrown

        val emptied = SkillCommandModel.from("a1")
        emptied.removeAction(0, 0, 0) // remove the only action
        assertEquals("", emptied.serialize()) // empty turn, still stable
    }

    @Test fun multiNpAtkRoundTrip() = assertEquals("456", SkillCommandModel.from("456").serialize())

    @Test fun adjacentAtksCollapseOnReload() {
        val model = SkillCommandModel.from("")
        model.stages[0][0].add(AutoSkillAction.Atk.np(CommandCard.NP.A))
        model.stages[0][0].add(AutoSkillAction.Atk.noOp())
        assertEquals("40", model.serialize()) // a direct add does not merge adjacent Atks
        assertEquals("4", SkillCommandModel.from("40").serialize()) // the parser merges them on reload
    }
}
