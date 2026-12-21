package io.github.fate_grand_automata.configui.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.fate_grand_automata.configui.SkillCommandValidation
import io.github.fate_grand_automata.configui.SkillCommandValidator
import io.github.fate_grand_automata.configui.skillmaker.SkillCommandModel
import io.github.fate_grand_automata.scripts.models.AutoSkillAction
import io.github.fate_grand_automata.scripts.models.CommandCard
import io.github.fate_grand_automata.scripts.models.EnemyTarget
import io.github.fate_grand_automata.scripts.models.OrderChangeMember
import io.github.fate_grand_automata.scripts.models.ServantTarget
import io.github.fate_grand_automata.scripts.models.Skill

/**
 * Visual skill-command builder (the desktop port of the Android Skill Maker's core builder).
 *
 * Edits a [SkillCommandModel] as an outline of waves -> turns -> actions. The model mutates plain
 * lists, so a [revision] counter is bumped after every edit and read during composition (via the
 * serialized preview's remember key) so the outline redraws. Done returns the same serialized
 * string the preview shows; nothing is persisted until the editor's Save.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SkillMakerScreen(initialCommand: String, onDone: (String) -> Unit, onCancel: () -> Unit) {
    val load = remember(initialCommand) { runCatching { SkillCommandModel.from(initialCommand) } }
    val model = load.getOrNull()

    if (model == null) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Could not load this skill command.", style = MaterialTheme.typography.titleMedium)
            Text(initialCommand, style = MaterialTheme.typography.bodySmall)
            Text(
                load.exceptionOrNull()?.message ?: "Unknown error",
                color = MaterialTheme.colorScheme.error,
            )
            Button(onClick = onCancel) { Text("Cancel") }
        }
        return
    }

    var revision by remember { mutableStateOf(0) }
    val edit: (() -> Unit) -> Unit = { block ->
        block()
        revision++
    }

    val serialized = remember(revision) { model.serialize() }
    val validation = remember(serialized) { SkillCommandValidator.validate(serialized) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Skill maker") },
                navigationIcon = { TextButton(onClick = onCancel) { Text("Cancel") } },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    when (validation) {
                        is SkillCommandValidation.Valid -> {
                            Text("Valid", color = MaterialTheme.colorScheme.primary)
                        }

                        is SkillCommandValidation.Invalid -> {
                            Text(validation.message, color = MaterialTheme.colorScheme.error)
                        }
                    }
                    Text(serialized, style = MaterialTheme.typography.bodySmall)
                }
            }

            model.stages.forEachIndexed { waveIndex, _ ->
                WaveEditor(waveIndex, model, edit, revision)
            }

            Button(onClick = { edit { model.addWave() } }) { Text("Add wave") }

            Button(onClick = { onDone(serialized) }) { Text("Done") }
        }
    }
}

@Composable
private fun WaveEditor(wave: Int, model: SkillCommandModel, edit: (() -> Unit) -> Unit, revision: Int) {
    val turns = remember(revision) { model.stages[wave] }
    var collapsed by remember { mutableStateOf(false) }
    val actionCount = turns.sumOf { it.size }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Wave ${wave + 1}", style = MaterialTheme.typography.labelLarge)
                Text(
                    if (actionCount ==
                        1
                    ) {
                        "1 action"
                    } else {
                        "$actionCount actions"
                    },
                    style = MaterialTheme.typography.bodySmall,
                )
                TextButton(onClick = { collapsed = !collapsed }) { Text(if (collapsed) "Expand" else "Collapse") }
            }
            if (!collapsed) {
                turns.forEachIndexed { turnIndex, _ ->
                    TurnEditor(wave, turnIndex, model, edit, revision)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { edit { model.addTurn(wave) } }) { Text("Add turn") }
                    TextButton(onClick = { edit { model.removeWave(wave) } }) { Text("Remove wave") }
                    TextButton(onClick = { edit { model.moveWave(wave, -1) } }) { Text("Wave up") }
                    TextButton(onClick = { edit { model.moveWave(wave, 1) } }) { Text("Wave down") }
                }
            }
        }
    }
}

@Composable
private fun TurnEditor(wave: Int, turn: Int, model: SkillCommandModel, edit: (() -> Unit) -> Unit, revision: Int) {
    val actions = remember(revision) { model.stages[wave][turn] }
    Column(
        modifier = Modifier.padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        actions.forEachIndexed { index, _ ->
            ActionEditor(wave, turn, index, model, edit, revision)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = { edit { model.addAction(wave, turn, defaultAction(ActionType.ServantSkill)) } }) {
                Text("Add action")
            }
            TextButton(onClick = { edit { model.removeTurn(wave, turn) } }) { Text("Remove turn") }
            TextButton(onClick = { edit { model.moveTurn(wave, turn, -1) } }) { Text("Turn up") }
            TextButton(onClick = { edit { model.moveTurn(wave, turn, 1) } }) { Text("Turn down") }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActionEditor(
    wave: Int,
    turn: Int,
    index: Int,
    model: SkillCommandModel,
    edit: (() -> Unit) -> Unit,
    revision: Int,
) {
    val action = remember(revision) { model.stages[wave][turn][index] }
    val replace: (AutoSkillAction) -> Unit = { updated ->
        edit { model.stages[wave][turn][index] = updated }
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        FlowRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OptionDropdown(
                label = "Action",
                options = ActionType.entries.toList(),
                selected = actionTypeOf(action),
                optionLabel = ::actionTypeLabel,
                onSelect = { type -> replace(defaultAction(type)) },
            )
            when (action) {
                is AutoSkillAction.ServantSkill -> ServantSkillParams(action, replace)
                is AutoSkillAction.MasterSkill -> MasterSkillParams(action, replace)
                is AutoSkillAction.CommandSpell -> CommandSpellParams(action, replace)
                is AutoSkillAction.Atk -> AtkParams(action, replace)
                is AutoSkillAction.TargetEnemy -> TargetEnemyParams(action, replace)
                is AutoSkillAction.OrderChange -> OrderChangeParams(action, replace)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(0.dp)) {
            IconButton(onClick = { edit { model.moveAction(wave, turn, index, -1) } }) {
                Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Move action up")
            }
            IconButton(onClick = { edit { model.moveAction(wave, turn, index, 1) } }) {
                Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Move action down")
            }
            IconButton(onClick = { edit { model.removeAction(wave, turn, index) } }) {
                Icon(Icons.Default.Delete, contentDescription = "Remove action")
            }
        }
    }
}

@Composable
private fun <T> OptionDropdown(
    label: String,
    options: List<T>,
    selected: T?,
    optionLabel: (T) -> String,
    onSelect: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Box {
            OutlinedButton(onClick = { expanded = true }) {
                Text(selected?.let(optionLabel) ?: "—")
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                options.forEach { option ->
                    DropdownMenuItem(
                        onClick = {
                            onSelect(option)
                            expanded = false
                        },
                        text = { Text(optionLabel(option)) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ServantSkillParams(action: AutoSkillAction.ServantSkill, replace: (AutoSkillAction) -> Unit) {
    OptionDropdown(
        label = "Skill",
        options = Skill.Servant.list,
        selected = action.skill,
        optionLabel = ::servantSkillLabel,
        onSelect = { skill -> replace(AutoSkillAction.ServantSkill(skill, action.targets)) },
    )
    LabeledField("Targets") {
        ServantTargetPicker(
            targets = action.targets,
            onChange = { targets -> replace(AutoSkillAction.ServantSkill(action.skill, targets)) },
        )
    }
}

@Composable
private fun MasterSkillParams(action: AutoSkillAction.MasterSkill, replace: (AutoSkillAction) -> Unit) {
    OptionDropdown(
        label = "Skill",
        options = Skill.Master.list,
        selected = action.skill,
        optionLabel = ::masterSkillLabel,
        onSelect = { skill -> replace(AutoSkillAction.MasterSkill(skill, action.target)) },
    )
    LabeledField("Target") {
        SingleTargetPicker(
            selected = action.target,
            onChange = { target -> replace(AutoSkillAction.MasterSkill(action.skill, target)) },
        )
    }
}

@Composable
private fun CommandSpellParams(action: AutoSkillAction.CommandSpell, replace: (AutoSkillAction) -> Unit) {
    Text("NP charge (the only command spell)", style = MaterialTheme.typography.bodySmall)
    LabeledField("Target") {
        SingleTargetPicker(
            selected = action.target,
            onChange = { target -> replace(AutoSkillAction.CommandSpell(action.skill, target)) },
        )
    }
}

@Composable
private fun AtkParams(action: AutoSkillAction.Atk, replace: (AutoSkillAction) -> Unit) {
    LabeledField("NP cards") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CommandCard.NP.list.forEach { np ->
                FilterChip(
                    selected = action.nps.contains(np),
                    onClick = {
                        val nps = if (action.nps.contains(np)) action.nps - np else action.nps + np
                        replace(AutoSkillAction.Atk(nps, action.cardsBeforeNP))
                    },
                    label = { Text(npLabel(np)) },
                )
            }
        }
    }
    LabeledField("Cards before NP") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            (0..2).forEach { count ->
                FilterChip(
                    selected = action.cardsBeforeNP == count,
                    onClick = { replace(AutoSkillAction.Atk(action.nps, count)) },
                    label = { Text(count.toString()) },
                )
            }
        }
    }
}

@Composable
private fun TargetEnemyParams(action: AutoSkillAction.TargetEnemy, replace: (AutoSkillAction) -> Unit) {
    OptionDropdown(
        label = "Enemy",
        options = EnemyTarget.list,
        selected = action.enemy,
        optionLabel = ::enemyLabel,
        onSelect = { enemy -> replace(AutoSkillAction.TargetEnemy(enemy)) },
    )
}

@Composable
private fun OrderChangeParams(action: AutoSkillAction.OrderChange, replace: (AutoSkillAction) -> Unit) {
    OptionDropdown(
        label = "Front",
        options = OrderChangeMember.Starting.list,
        selected = action.starting,
        optionLabel = ::orderMemberLabel,
        onSelect = { starting -> replace(AutoSkillAction.OrderChange(starting, action.sub)) },
    )
    OptionDropdown(
        label = "Back",
        options = OrderChangeMember.Sub.list,
        selected = action.sub,
        optionLabel = ::orderMemberLabel,
        onSelect = { sub -> replace(AutoSkillAction.OrderChange(action.starting, sub)) },
    )
}

@Composable
private fun SingleTargetPicker(selected: ServantTarget?, onChange: (ServantTarget?) -> Unit) {
    val standard = listOf(ServantTarget.A, ServantTarget.B, ServantTarget.C)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = selected == null, onClick = { onChange(null) }, label = { Text("None") })
        standard.forEach { target ->
            FilterChip(
                selected = selected == target,
                onClick = { onChange(target) },
                label = { Text(targetLabel(target)) },
            )
        }
        selected?.let { sel ->
            if (sel !in standard) {
                FilterChip(
                    selected = true,
                    onClick = { onChange(null) },
                    label = { Text("${targetLabel(sel)} (loaded)") },
                )
            }
        }
    }
}

@Composable
private fun ServantTargetPicker(targets: List<ServantTarget>, onChange: (List<ServantTarget>) -> Unit) {
    val standard = listOf(ServantTarget.A, ServantTarget.B, ServantTarget.C)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        standard.forEach { target ->
            FilterChip(
                selected = targets.contains(target),
                onClick = {
                    val newTargets = if (targets.contains(target)) targets - target else targets + target
                    onChange(newTargets)
                },
                label = { Text(targetLabel(target)) },
            )
        }
        targets.filter { it !in standard }.forEach { target ->
            FilterChip(
                selected = true,
                onClick = { onChange(targets - target) },
                label = { Text("${targetLabel(target)} (loaded)") },
            )
        }
    }
}

@Composable
private fun LabeledField(label: String, control: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        control()
    }
}

private enum class ActionType {
    ServantSkill,
    MasterSkill,
    CommandSpell,
    Attack,
    TargetEnemy,
    OrderChange,
}

private fun actionTypeOf(action: AutoSkillAction): ActionType = when (action) {
    is AutoSkillAction.Atk -> ActionType.Attack
    is AutoSkillAction.ServantSkill -> ActionType.ServantSkill
    is AutoSkillAction.MasterSkill -> ActionType.MasterSkill
    is AutoSkillAction.CommandSpell -> ActionType.CommandSpell
    is AutoSkillAction.TargetEnemy -> ActionType.TargetEnemy
    is AutoSkillAction.OrderChange -> ActionType.OrderChange
}

private fun defaultAction(type: ActionType): AutoSkillAction = when (type) {
    ActionType.ServantSkill -> AutoSkillAction.ServantSkill(Skill.Servant.A1, emptyList())
    ActionType.MasterSkill -> AutoSkillAction.MasterSkill(Skill.Master.A, null)
    ActionType.CommandSpell -> AutoSkillAction.CommandSpell(Skill.CommandSpell.NpCharge, null)
    ActionType.Attack -> AutoSkillAction.Atk.noOp()
    ActionType.TargetEnemy -> AutoSkillAction.TargetEnemy(EnemyTarget.A)
    ActionType.OrderChange -> AutoSkillAction.OrderChange(OrderChangeMember.Starting.A, OrderChangeMember.Sub.A)
}

private fun actionTypeLabel(type: ActionType): String = when (type) {
    ActionType.ServantSkill -> "Servant skill"
    ActionType.MasterSkill -> "Master skill"
    ActionType.CommandSpell -> "Command spell"
    ActionType.Attack -> "Attack"
    ActionType.TargetEnemy -> "Target enemy"
    ActionType.OrderChange -> "Order change"
}

private fun servantSkillLabel(skill: Skill.Servant): String = when (skill) {
    is Skill.Servant.A1 -> "Servant A skill 1"
    is Skill.Servant.A2 -> "Servant A skill 2"
    is Skill.Servant.A3 -> "Servant A skill 3"
    is Skill.Servant.B1 -> "Servant B skill 1"
    is Skill.Servant.B2 -> "Servant B skill 2"
    is Skill.Servant.B3 -> "Servant B skill 3"
    is Skill.Servant.C1 -> "Servant C skill 1"
    is Skill.Servant.C2 -> "Servant C skill 2"
    is Skill.Servant.C3 -> "Servant C skill 3"
}

private fun masterSkillLabel(skill: Skill.Master): String = when (skill) {
    is Skill.Master.A -> "Master skill A"
    is Skill.Master.B -> "Master skill B"
    is Skill.Master.C -> "Master skill C"
}

private fun npLabel(np: CommandCard.NP): String = when (np) {
    is CommandCard.NP.A -> "NP A"
    is CommandCard.NP.B -> "NP B"
    is CommandCard.NP.C -> "NP C"
}

private fun enemyLabel(enemy: EnemyTarget): String = when (enemy) {
    is EnemyTarget.A -> "Enemy 1"
    is EnemyTarget.B -> "Enemy 2"
    is EnemyTarget.C -> "Enemy 3"
}

private fun orderMemberLabel(member: OrderChangeMember): String = member.autoSkillCode.toString()

private fun targetLabel(target: ServantTarget): String =
    target.specialTarget.ifEmpty { target.autoSkillCode.toString() }
