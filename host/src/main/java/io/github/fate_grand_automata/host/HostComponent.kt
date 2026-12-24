package io.github.fate_grand_automata.host

import dagger.BindsInstance
import dagger.Component
import io.github.fate_grand_automata.macos.config.MirrorConfig
import io.github.fate_grand_automata.scripts.entrypoints.AutoBattle
import io.github.fate_grand_automata.scripts.entrypoints.AutoCEBomb
import io.github.fate_grand_automata.scripts.entrypoints.AutoFriendGacha
import io.github.fate_grand_automata.scripts.entrypoints.AutoGiftBox
import io.github.fate_grand_automata.scripts.entrypoints.AutoLottery
import io.github.fate_grand_automata.scripts.entrypoints.AutoServantLevel
import io.github.fate_grand_automata.scripts.entrypoints.AutoSkillUpgrade
import io.github.fate_grand_automata.scripts.entrypoints.SupportImageMaker
import io.github.fate_grand_automata.scripts.models.battle.BattleState
import io.github.fate_grand_automata.scripts.prefs.IPreferences
import io.github.lib_automata.ColorManager
import io.github.lib_automata.ExitManager
import io.github.lib_automata.dagger.ScriptScope

/**
 * Dependency container for one host run. [ScriptScope] matches the Android
 * app's ScriptComponent: entry points and their script-scoped dependencies are
 * created fresh per component, so a repeated run rebuilds the component.
 *
 * Upstream ColorManager is @Singleton; the host supplies one instance through
 * the builder instead, keeping the graph scope-consistent without touching the
 * shared Android graph.
 */
@ScriptScope
@Component(modules = [HostModule::class])
interface HostComponent {
    @Component.Builder
    interface Builder {
        @BindsInstance
        fun config(config: MirrorConfig): Builder

        @BindsInstance
        fun colorManager(colorManager: ColorManager): Builder

        fun build(): HostComponent
    }

    fun prefs(): IPreferences

    fun exitManager(): ExitManager

    fun autoBattle(): AutoBattle

    fun autoFriendGacha(): AutoFriendGacha

    fun autoGiftBox(): AutoGiftBox

    fun autoLottery(): AutoLottery

    fun autoCeBomb(): AutoCEBomb

    fun autoServantLevel(): AutoServantLevel

    fun autoSkillUpgrade(): AutoSkillUpgrade

    fun supportImageMaker(): SupportImageMaker

    fun battleState(): BattleState
}