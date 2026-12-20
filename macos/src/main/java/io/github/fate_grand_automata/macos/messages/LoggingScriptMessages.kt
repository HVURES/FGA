package io.github.fate_grand_automata.macos.messages

import io.github.fate_grand_automata.scripts.IScriptMessages
import io.github.fate_grand_automata.scripts.ScriptLog
import io.github.fate_grand_automata.scripts.ScriptNotify
import java.util.logging.Logger
import javax.inject.Inject

/**
 * Headless script messaging: notifications at INFO, detailed logs at FINE.
 * The Android app routes these to toasts and a log view; a CLI host only has
 * a log, so notify() is INFO and log() is FINE (enable FINE to see the detail).
 */
class LoggingScriptMessages @Inject constructor() : IScriptMessages {
    private companion object {
        val log = Logger.getLogger("ScriptMessages")
    }

    override fun notify(action: ScriptNotify) {
        val message = when (action) {
            ScriptNotify.CEGet -> "Craft Essence obtained"
            ScriptNotify.CEDropped -> "Craft Essence dropped"
            is ScriptNotify.WaitForAPRegen -> "Waiting for AP regen (${action.minutes} min)"
            is ScriptNotify.FailedToDetermineCards ->
                "Failed to determine cards (unknownTypes=${action.unknownCardTypes}, " +
                    "unknownServants=${action.unknownServants})"
            is ScriptNotify.SupportListUpdatingIn -> "Support list updating in ${action.time}"
            is ScriptNotify.BetweenRuns ->
                "Between runs: refills=${action.refills}, runs=${action.runs}, ceDrops=${action.ceDrops}"
            ScriptNotify.BondLevelUp -> "Bond level up"
        }

        log.info(message)
    }

    override fun log(item: ScriptLog) {
        val message = when (item) {
            ScriptLog.DefaultSupportBounds -> "Using default support bounds"
            ScriptLog.DefaultMasterOffset -> "Using default master offset"
            is ScriptLog.CurrentParty -> "Current party: ${item.party}"
            is ScriptLog.MaxSkills -> "Max skills: need=${item.needMaxedSkills}, maxed=${item.isSkillMaxed}"
            is ScriptLog.ClickingNPs -> "Clicking NPs: ${item.nps.joinToString()}"
            is ScriptLog.ClickingCards -> "Clicking cards: ${item.cards.joinToString()}"
            is ScriptLog.NPsGroupedByFaceCards -> "NPs grouped by face cards: ${item.groups}"
            is ScriptLog.SupportFaceCardGroup -> "Support face card group: ${item.group.joinToString()}"
            is ScriptLog.FaceCardGroups -> "Face card groups: ${item.groups}"
            is ScriptLog.ServantEnteredSlot -> "Servant ${item.servant} entered slot ${item.slot}"
            is ScriptLog.CardsBelongToServant ->
                "Cards ${item.cards.joinToString()} belong to ${item.servant} " +
                    "(support=${item.isSupport})"
            is ScriptLog.NpCardTypeNotDetected ->
                "NP card type not detected for ${item.servant}: scores=${item.scores}, minSimilarity=${item.minSimilarity}"
        }

        log.fine(message)
    }
}