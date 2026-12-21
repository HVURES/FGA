package io.github.fate_grand_automata.configui.skillmaker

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
}
