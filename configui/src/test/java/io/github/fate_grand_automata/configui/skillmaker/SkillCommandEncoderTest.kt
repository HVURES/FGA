package io.github.fate_grand_automata.configui.skillmaker

import io.github.fate_grand_automata.scripts.models.AutoSkillAction
import io.github.fate_grand_automata.scripts.models.CommandCard
import io.github.fate_grand_automata.scripts.models.EnemyTarget
import io.github.fate_grand_automata.scripts.models.OrderChangeMember
import io.github.fate_grand_automata.scripts.models.ServantTarget
import io.github.fate_grand_automata.scripts.models.Skill
import kotlin.test.Test
import kotlin.test.assertEquals

class SkillCommandEncoderTest {
    @Test fun noOpAtkEncodesToZero() = assertEquals("0", SkillCommandEncoder.encode(AutoSkillAction.Atk.noOp()))

    @Test fun npAtkEncodesToNpCode() = assertEquals(
        "4",
        SkillCommandEncoder.encode(AutoSkillAction.Atk.np(CommandCard.NP.A)),
    )

    @Test fun cardsBeforeNPPrefixesNpCards() =
        assertEquals("n14", SkillCommandEncoder.encode(AutoSkillAction.Atk(setOf(CommandCard.NP.A), 1)))

    @Test fun servantSkillWithoutTargetEncodesToSkillCode() =
        assertEquals("a", SkillCommandEncoder.encode(AutoSkillAction.ServantSkill(Skill.Servant.A1, emptyList())))

    @Test fun servantSkillSingleTargetEncodesSkillAndTarget() = assertEquals(
        "a1",
        SkillCommandEncoder.encode(AutoSkillAction.ServantSkill(Skill.Servant.A1, listOf(ServantTarget.A))),
    )

    @Test fun servantSkillMultiTargetEncodesInParens() = assertEquals(
        "a(12)",
        SkillCommandEncoder.encode(
            AutoSkillAction.ServantSkill(Skill.Servant.A1, listOf(ServantTarget.A, ServantTarget.B)),
        ),
    )

    @Test fun specialTargetEncodesInBrackets() = assertEquals(
        "a[Ch2A]",
        SkillCommandEncoder.encode(
            AutoSkillAction.ServantSkill(Skill.Servant.A1, listOf(ServantTarget.SpecialTarget.Choice2OptionA)),
        ),
    )

    @Test fun masterSkillWithoutTargetEncodesToSkillCode() =
        assertEquals("j", SkillCommandEncoder.encode(AutoSkillAction.MasterSkill(Skill.Master.A, null)))

    @Test fun masterSkillWithTargetEncodesSkillAndTarget() =
        assertEquals("j2", SkillCommandEncoder.encode(AutoSkillAction.MasterSkill(Skill.Master.A, ServantTarget.B)))

    @Test fun commandSpellEncodesSkillAndTarget() = assertEquals(
        "o1",
        SkillCommandEncoder.encode(AutoSkillAction.CommandSpell(Skill.CommandSpell.NpCharge, ServantTarget.A)),
    )

    @Test fun targetEnemyEncodesTAndEnemy() =
        assertEquals("t1", SkillCommandEncoder.encode(AutoSkillAction.TargetEnemy(EnemyTarget.A)))

    @Test fun orderChangeEncodesXAndMembers() = assertEquals(
        "x12",
        SkillCommandEncoder.encode(
            AutoSkillAction.OrderChange(OrderChangeMember.Starting.A, OrderChangeMember.Sub.B),
        ),
    )
}
