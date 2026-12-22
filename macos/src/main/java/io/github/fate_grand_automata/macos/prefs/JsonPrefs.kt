package io.github.fate_grand_automata.macos.prefs

import io.github.fate_grand_automata.macos.config.MirrorConfig
import io.github.fate_grand_automata.scripts.enums.BondCEEffectEnum
import io.github.fate_grand_automata.scripts.enums.BraveChainEnum
import io.github.fate_grand_automata.scripts.enums.GameServer
import io.github.fate_grand_automata.scripts.enums.GameServers
import io.github.fate_grand_automata.scripts.enums.MaterialEnum
import io.github.fate_grand_automata.scripts.enums.RefillResourceEnum
import io.github.fate_grand_automata.scripts.enums.ScriptModeEnum
import io.github.fate_grand_automata.scripts.enums.ShuffleCardsEnum
import io.github.fate_grand_automata.scripts.enums.SupportClass
import io.github.fate_grand_automata.scripts.enums.SupportSelectionModeEnum
import io.github.fate_grand_automata.scripts.models.CardPriorityPerWave
import io.github.fate_grand_automata.scripts.models.ServantPriorityPerWave
import io.github.fate_grand_automata.scripts.models.ServantSpamConfig
import io.github.fate_grand_automata.scripts.models.battle.ChainPriorityPerWave
import io.github.fate_grand_automata.scripts.prefs.IBattleConfig
import io.github.fate_grand_automata.scripts.prefs.IGesturesPreferences
import io.github.fate_grand_automata.scripts.prefs.IPerServerConfigPrefs
import io.github.fate_grand_automata.scripts.prefs.IPreferences
import io.github.fate_grand_automata.scripts.prefs.IServantEnhancementPreferences
import io.github.fate_grand_automata.scripts.prefs.ISupportPreferences
import io.github.fate_grand_automata.scripts.prefs.ISupportPreferencesCommon
import io.github.lib_automata.PlatformPrefs
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import java.io.File
import javax.inject.Inject
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/**
 * File-backed JSON document for the headless preferences store.
 *
 * Values are Strings, Ints, Booleans, Doubles, Lists and Maps. Reads coerce
 * types (a hand-edited "80" reads as 80, "true" as true), so files written by
 * hand or by the Android export keep working. Every mutation persists
 * immediately; a corrupt file starts fresh instead of crashing the host.
 */
internal class JsonDocument(private val file: File) {
    private val json = Json { prettyPrint = true }
    private val root: MutableMap<String, Any?> = load()

    // --- Root-level reads ---

    fun getString(key: String, default: String = ""): String = getStringIn(root, key, default)

    fun getInt(key: String, default: Int = 0): Int = getIntIn(root, key, default)

    fun getBool(key: String, default: Boolean = false): Boolean = getBoolIn(root, key, default)

    fun getStringList(key: String): List<String> = getStringListIn(root, key)

    // --- Root-level writes ---

    fun setString(key: String, value: String) = setIn(root, key, value)

    fun setInt(key: String, value: Int) = setIn(root, key, value)

    fun setBool(key: String, value: Boolean) = setIn(root, key, value)

    fun setStringList(key: String, values: List<String>) = setIn(root, key, values)

    // --- Scoped reads/writes (nested objects: battle configs, per-server prefs, support prefs) ---

    fun getStringIn(parent: MutableMap<String, Any?>, key: String, default: String = ""): String =
        coerceString(parent[key], default)

    fun getIntIn(parent: MutableMap<String, Any?>, key: String, default: Int = 0): Int =
        coerceInt(parent[key], default)

    fun getBoolIn(parent: MutableMap<String, Any?>, key: String, default: Boolean = false): Boolean =
        coerceBool(parent[key], default)

    fun getStringListIn(parent: MutableMap<String, Any?>, key: String): List<String> =
        (parent[key] as? List<*>)?.map { it.toString() } ?: emptyList()

    fun getBooleanListIn(parent: MutableMap<String, Any?>, key: String): List<Boolean> =
        (parent[key] as? List<*>)?.map { coerceBool(it, false) } ?: emptyList()

    fun setIn(parent: MutableMap<String, Any?>, key: String, value: Any?) {
        parent[key] = value
        persist()
    }

    fun setStringListIn(parent: MutableMap<String, Any?>, key: String, values: List<String>) =
        setIn(parent, key, values)

    /** Get-or-create a nested object; persists when it is created. */
    fun nestedObject(parent: MutableMap<String, Any?>, name: String): MutableMap<String, Any?> {
        val existing = parent[name]
        if (existing is MutableMap<*, *>) {
            @Suppress("UNCHECKED_CAST")
            return existing as MutableMap<String, Any?>
        }

        val created = mutableMapOf<String, Any?>()
        parent[name] = created
        persist()
        return created
    }

    /** Convenience for a top-level nested object. */
    fun objectNode(name: String): MutableMap<String, Any?> = nestedObject(root, name)

    /** The battle config array (a list of objects); created on first access. */
    fun configArray(name: String): MutableList<MutableMap<String, Any?>> {
        val existing = root[name]
        if (existing is MutableList<*>) {
            @Suppress("UNCHECKED_CAST")
            return existing as MutableList<MutableMap<String, Any?>>
        }

        val created = mutableListOf<MutableMap<String, Any?>>()
        root[name] = created
        persist()
        return created
    }

    fun removeFromConfigArray(item: MutableMap<String, Any?>) {
        configArray("battleConfigs").remove(item)
        persist()
    }

    fun removeKey(key: String) {
        root.remove(key)
        persist()
    }

    // --- Persistence ---

    private fun load(): MutableMap<String, Any?> {
        if (!file.exists()) return mutableMapOf()

        return try {
            val converted = toMutable(json.parseToJsonElement(file.readText()))
            if (converted is MutableMap<*, *>) {
                @Suppress("UNCHECKED_CAST")
                converted as MutableMap<String, Any?>
            } else {
                mutableMapOf()
            }
        } catch (e: Exception) {
            // Corrupt or hand-mangled file: start fresh rather than crash the host
            mutableMapOf()
        }
    }

    private fun persist() {
        file.parentFile?.mkdirs()
        file.writeText(json.encodeToString(JsonElement.serializer(), toJsonElement(root)))
    }

    private fun coerceString(value: Any?, default: String): String = when (value) {
        is String -> value
        null -> default
        else -> value.toString()
    }

    private fun coerceInt(value: Any?, default: Int): Int = when (value) {
        is Number -> value.toInt()
        is String -> value.toIntOrNull() ?: default
        else -> default
    }

    private fun coerceBool(value: Any?, default: Boolean): Boolean = when (value) {
        is Boolean -> value
        is String -> value.toBooleanStrictOrNull() ?: default
        else -> default
    }

    private fun toMutable(element: JsonElement): Any? = when (element) {
        is JsonNull -> null
        is JsonPrimitive -> when {
            element.isString -> element.content
            else -> element.booleanOrNull ?: element.intOrNull ?: element.doubleOrNull ?: element.content
        }
        is JsonArray -> element.map(::toMutable)
        is JsonObject -> element.entries.associate { (key, value) -> key to toMutable(value) }.toMutableMap()
    }

    private fun toJsonElement(value: Any?): JsonElement = when (value) {
        null -> JsonNull
        is Boolean -> JsonPrimitive(value)
        is Int -> JsonPrimitive(value)
        is Double -> JsonPrimitive(value)
        is String -> JsonPrimitive(value)
        is List<*> -> JsonArray(value.map { toJsonElement(it) })
        is Map<*, *> -> JsonObject(value.entries.associate { (key, item) -> key.toString() to toJsonElement(item) })
        else -> JsonPrimitive(value.toString())
    }

    companion object {
        private val instances = mutableMapOf<File, JsonDocument>()

        /**
         * One document per file per process. JsonPrefs (battle configs) and SettingsStore
         * (gesture/settings keys) both write preferences.json; sharing a single in-memory root
         * means one writer's persist() can never clobber the other's keys.
         */
        fun shared(file: File): JsonDocument = instances.getOrPut(file.absoluteFile) { JsonDocument(file) }
    }
}

/**
 * JSON-backed [IPreferences] for the headless macOS host, replacing the
 * Android SharedPreferences-backed PreferencesImpl/PrefsCore. Defaults match
 * the Android core defaults so battle behavior is unchanged: similarities are
 * stored as int percentages and read back as fractions, durations as int
 * milliseconds.
 *
 * Headless deviations: onboarding is always complete (there is no onboarding
 * UI), the game server comes from this file instead of package auto-detection,
 * and completed runs are in-memory only (as on Android).
 */
class JsonPrefs @Inject constructor(config: MirrorConfig) : IPreferences {
    private val doc = JsonDocument.shared(config.preferencesFile)

    override var scriptMode: ScriptModeEnum
        get() = enumFrom("scriptMode", ScriptModeEnum.Battle)
        set(value) = doc.setString("scriptMode", value.name)

    override var gameServer: GameServer
        get() = GameServers.deserialize(doc.getString("gameServer", GameServers.default.serialize()))
            ?: GameServers.default
        set(value) = doc.setString("gameServer", value.serialize())

    override val battleConfigs: List<IBattleConfig>
        get() = doc.configArray("battleConfigs")
            .map { JsonBattleConfig(it) }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })

    override var showGameServers: List<GameServer>
        get() {
            val parsed = doc.getStringList("showGameServers").mapNotNull { GameServers.deserialize(it) }
            return parsed.ifEmpty { listOf(GameServers.default) }
        }
        set(value) = doc.setStringList("showGameServers", value.map { it.serialize() })

    private var lastPerServerConfigPref: IPerServerConfigPrefs? = null

    override var selectedServerConfigPref: IPerServerConfigPrefs
        get() {
            val serverPrefConfig = lastPerServerConfigPref
                ?.takeIf { it.server.simple == gameServer.simple }
                ?: getPerServerConfigPref(gameServer)
            lastPerServerConfigPref = serverPrefConfig
            return serverPrefConfig
        }
        set(value) {
            lastPerServerConfigPref = value
        }

    private var lastConfig: IBattleConfig? = null

    override var selectedBattleConfig: IBattleConfig
        get() {
            val currentSelectedKey = selectedServerConfigPref.selectedAutoSkillKey
            val config = lastConfig
                ?.takeIf { it.id == currentSelectedKey }
                ?: forBattleConfig(currentSelectedKey)
            lastConfig = config
            return config
        }
        set(value) {
            lastConfig = value
            selectedServerConfigPref.selectedAutoSkillKey = value.id
        }

    override val storySkip: Boolean get() = doc.getBool("storySkip")
    override val withdrawEnabled: Boolean get() = doc.getBool("withdrawEnabled")
    override val stopOnCEGet: Boolean get() = doc.getBool("stopOnCEGet")
    override val stopOnFirstClearRewards: Boolean get() = doc.getBool("stopOnFirstClearRewards")

    // Android-only capture paths; false on the headless host.
    override val useRootForScreenshots: Boolean get() = doc.getBool("useRootForScreenshots")
    override val useShizuku: Boolean get() = doc.getBool("useShizuku")
    override val recordScreen: Boolean get() = doc.getBool("recordScreen")

    override val skillDelay: Duration get() = doc.getInt("skillDelay", 500).milliseconds

    override val screenshotDrops: Boolean get() = doc.getBool("screenshotDrops")
    override val screenshotDropsUnmodified: Boolean get() = doc.getBool("screenshotDropsUnmodified")
    override val screenshotBond: Boolean get() = doc.getBool("screenshotBond")

    override var hidePlayButton: Boolean
        get() = doc.getBool("hidePlayButton")
        set(value) = doc.setBool("hidePlayButton", value)

    override val hideSQInAPResources: Boolean get() = doc.getBool("hideSQInAPResources", true)

    override var maxGoldEmberStackSize: Int
        get() = doc.getInt("maxGoldEmberStackSize", 1)
        set(value) = doc.setInt("maxGoldEmberStackSize", value)

    override var maxGoldEmberTotalCount: Int
        get() = doc.getInt("maxGoldEmberTotalCount", 100)
        set(value) = doc.setInt("maxGoldEmberTotalCount", value)

    override var stopAfterThisRun: Boolean
        get() = doc.getBool("stopAfterThisRun")
        set(value) = doc.setBool("stopAfterThisRun", value)

    override val skipServantFaceCardCheck: Boolean get() = doc.getBool("skipServantFaceCardCheck")
    override val treatSupportLikeOwnServant: Boolean get() = doc.getBool("treatSupportLikeOwnServant")

    override var shouldLimitFP: Boolean
        get() = doc.getBool("shouldLimitFP")
        set(value) = doc.setBool("shouldLimitFP", value)

    override var limitFP: Int
        get() = doc.getInt("limitFP", 1)
        set(value) = doc.setInt("limitFP", value)

    override var receiveEmbersWhenGiftBoxFull: Boolean
        get() = doc.getBool("receiveEmbersWhenGiftBoxFull")
        set(value) = doc.setBool("receiveEmbersWhenGiftBoxFull", value)

    override val stageCounterSimilarity: Double get() = doc.getInt("stageCounterSimilarity", 85) / 100.0
    override val stageCounterNew: Boolean get() = doc.getBool("stageCounterNew")

    override val waitBeforeTurn: Duration get() = doc.getInt("waitBeforeTurn", 500).milliseconds
    override val waitBeforeCards: Duration get() = doc.getInt("waitBeforeCards", 2000).milliseconds
    override val waitAfterOrderChange: Duration get() = doc.getInt("waitAfterOrderChange", 1000).milliseconds
    override val servantDetailsWait: Duration get() = doc.getInt("servantDetailsWait", 250).milliseconds

    override val npCardDetectionSimilarity: Double get() = doc.getInt("npCardDetectionSimilarity", 80) / 100.0
    override val npCardTypeSimilarity: Double get() = doc.getInt("npCardTypeSimilarity", 50) / 100.0

    override val support: ISupportPreferencesCommon = object : ISupportPreferencesCommon {
        override val mlbSimilarity: Double get() = doc.getInt("mlbSimilarity", 70) / 100.0
        override val swipesPerUpdate: Int get() = doc.getInt("supportSwipesPerUpdate", 10)
        override val maxUpdates: Int get() = doc.getInt("supportMaxUpdates", 20)
    }

    override val platformPrefs: PlatformPrefs = object : PlatformPrefs {
        override val debugMode: Boolean get() = doc.getBool("debugMode")
        override val minSimilarity: Double get() = doc.getInt("minSimilarity", 80) / 100.0
        override val waitMultiplier: Double get() = doc.getInt("waitMultiplier", 100) / 100.0
        override val swipeMultiplier: Double get() = doc.getInt("swipeMultiplier", 100) / 100.0
    }

    override val gestures: IGesturesPreferences = object : IGesturesPreferences {
        override val clickWaitTime: Duration get() = doc.getInt("clickWaitTime", 300).milliseconds
        override val clickDuration: Duration get() = doc.getInt("clickDuration", 50).milliseconds
        override val clickDelay: Duration get() = doc.getInt("clickDelay", 10).milliseconds
        override val swipeWaitTime: Duration get() = doc.getInt("swipeWaitTime", 700).milliseconds
        override val swipeDuration: Duration get() = doc.getInt("swipeDuration", 300).milliseconds
    }

    override var ceBombTargetRarity: Int
        get() = doc.getInt("ceBombTargetRarity", 1)
        set(value) = doc.setInt("ceBombTargetRarity", value)

    override val servant: IServantEnhancementPreferences =
        JsonServantEnhancementPreferences(doc.objectNode("servant"))

    override fun getPerServerConfigPref(server: GameServer): IPerServerConfigPrefs {
        val node = doc.nestedObject(doc.objectNode("perServer"), server.simple)
        return JsonPerServerConfigPrefs(node, server)
    }

    override fun addPerServerConfigPref(server: GameServer): IPerServerConfigPrefs =
        getPerServerConfigPref(server)

    override fun forBattleConfig(id: String): IBattleConfig = JsonBattleConfig(battleConfigNode(id))

    /** Find-or-create a battle config's JSON node; the write accessors below reuse it. */
    private fun battleConfigNode(id: String): MutableMap<String, Any?> {
        val configs = doc.configArray("battleConfigs")
        return configs.firstOrNull { it["id"] == id }
            ?: mutableMapOf<String, Any?>("id" to id).also { configs.add(it) }
    }

    /** Write the party slot; -1 means "use the in-game party". */
    fun setBattleConfigParty(id: String, party: Int) = doc.setIn(battleConfigNode(id), "party", party)

    /** Write the support selection: mode (stored as the enum name), preferred servants and CEs. */
    fun setBattleConfigSupport(
        id: String,
        selectionMode: SupportSelectionModeEnum,
        preferredServants: List<String>,
        preferredCEs: List<String>,
    ) {
        val support = doc.nestedObject(battleConfigNode(id), "support")
        doc.setIn(support, "selectionMode", selectionMode.name)
        doc.setStringListIn(support, "preferredServants", preferredServants)
        doc.setStringListIn(support, "preferredCEs", preferredCEs)
    }

    override fun addBattleConfig(id: String): IBattleConfig = forBattleConfig(id)

    override fun removeBattleConfig(id: String) {
        val configs = doc.configArray("battleConfigs")
        val target = configs.firstOrNull { it["id"] == id } ?: return
        doc.removeFromConfigArray(target)

        // Clear selections that pointed at the removed config
        val perServer = doc.objectNode("perServer")
        for (node in perServer.values) {
            @Suppress("UNCHECKED_CAST")
            val prefs = node as? MutableMap<String, Any?> ?: continue
            if (doc.getStringIn(prefs, "selectedAutoSkillKey") == id) {
                doc.setIn(prefs, "selectedAutoSkillKey", "")
            }
        }
    }

    // Headless: there is no onboarding UI flow.
    override fun isOnboardingRequired(): Boolean = false

    override fun completedOnboarding() {}

    // In-memory only, as on Android: meaningful while a script runs, reset next launch.
    private var completedRuns = 0

    override fun updateCompletedRuns(runs: Int) {
        completedRuns = runs
    }

    override fun resetCompletedRuns() {
        completedRuns = 0
    }

    private inline fun <reified T : Enum<T>> enumFrom(key: String, default: T): T {
        val name = doc.getString(key, default.name)
        return runCatching { enumValueOf<T>(name) }.getOrDefault(default)
    }

    private inline fun <reified T : Enum<T>> enumIn(parent: MutableMap<String, Any?>, key: String, default: T): T {
        val name = doc.getStringIn(parent, key, default.name)
        return runCatching { enumValueOf<T>(name) }.getOrDefault(default)
    }

    private companion object {
        val spamJson = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

        val defaultSpamConfig = (1..6).map { ServantSpamConfig() }
    }

    private inner class JsonBattleConfig(private val node: MutableMap<String, Any?>) : IBattleConfig {
        override val id: String get() = doc.getStringIn(node, "id")

        override var name: String
            get() = doc.getStringIn(node, "name", "--")
            set(value) = doc.setIn(node, "name", value)

        override var skillCommand: String
            get() = doc.getStringIn(node, "skillCommand")
            set(value) = doc.setIn(node, "skillCommand", value)

        override var cardPriority: CardPriorityPerWave
            get() = CardPriorityPerWave.of(doc.getStringIn(node, "cardPriority"))
            set(value) = doc.setIn(node, "cardPriority", value.toString())

        /** One value per wave; configs without per-wave values use [allWaves] for every wave. */
        override val useServantPriority: List<Boolean>
            get() {
                val perWave = doc.getBooleanListIn(node, "useServantPriorityPerWave")
                return perWave.ifEmpty { listOf(doc.getBoolIn(node, "useServantPriority")) }
            }

        override val servantPriority: ServantPriorityPerWave
            get() = runCatching { ServantPriorityPerWave.of(doc.getStringIn(node, "servantPriority")) }
                .getOrDefault(ServantPriorityPerWave.default)

        override val useChainPriority: List<Boolean>
            get() {
                val perWave = doc.getBooleanListIn(node, "useChainPriorityPerWave")
                return perWave.ifEmpty { listOf(doc.getBoolIn(node, "useChainPriority")) }
            }

        override val chainPriority: ChainPriorityPerWave
            get() = runCatching { ChainPriorityPerWave.of(doc.getStringIn(node, "chainPriority")) }
                .getOrDefault(ChainPriorityPerWave.default)

        override val rearrangeCards: List<Boolean> get() = doc.getBooleanListIn(node, "rearrangeCards")

        override val braveChains: List<BraveChainEnum>
            get() = doc.getStringListIn(node, "braveChains").map { entry ->
                runCatching { enumValueOf<BraveChainEnum>(entry) }.getOrDefault(BraveChainEnum.None)
            }

        override val party: Int get() = doc.getIntIn(node, "party", -1)

        override val materials: Set<MaterialEnum>
            get() = doc.getStringListIn(node, "materials").mapNotNull { entry ->
                runCatching { enumValueOf<MaterialEnum>(entry) }.getOrNull()
            }.toSet()

        override val support: ISupportPreferences = JsonSupportPreferences(doc.nestedObject(node, "support"))

        override val shuffleCards: ShuffleCardsEnum get() = enumIn(node, "shuffleCards", ShuffleCardsEnum.None)

        override val shuffleCardsWave: Int get() = doc.getIntIn(node, "shuffleCardsWave", 3)

        override var spam: List<ServantSpamConfig>
            get() = try {
                spamJson.decodeFromString<List<ServantSpamConfig>>(doc.getStringIn(node, "spam"))
            } catch (e: SerializationException) {
                defaultSpamConfig
            }
            set(value) {
                val encoded = spamJson.encodeToString(ListSerializer(ServantSpamConfig.serializer()), value)
                doc.setIn(node, "spam", encoded)
            }

        override val autoChooseTarget: Boolean get() = doc.getBoolIn(node, "autoChooseTarget")

        override val server: GameServer?
            get() = GameServers.deserialize(doc.getStringIn(node, "server"))

        override val addRaidTurnDelay: Boolean get() = doc.getBoolIn(node, "addRaidTurnDelay")

        override val raidTurnDelaySeconds: Int get() = doc.getIntIn(node, "raidTurnDelaySeconds", 3)

        override fun export(): Map<String, *> = mapOf(
            "name" to name,
            "skillCommand" to skillCommand,
            "cardPriority" to cardPriority.toString(),
            "servantPriority" to servantPriority.toString(),
            "chainPriority" to chainPriority.toString(),
            "party" to party,
            "materials" to materials.map { it.name },
            "shuffleCards" to shuffleCards.name,
            "shuffleCardsWave" to shuffleCardsWave,
            "server" to server?.serialize().orEmpty(),
            "addRaidTurnDelay" to addRaidTurnDelay,
            "raidTurnDelaySeconds" to raidTurnDelaySeconds,
            "spam" to doc.getStringIn(node, "spam"),
            "autoChooseTarget" to autoChooseTarget,
            "useServantPriority" to useServantPriority,
            "useChainPriority" to useChainPriority,
            "rearrangeCards" to rearrangeCards,
            "braveChains" to braveChains.map { it.name },
        )

        /** Applies known keys; unknown keys are skipped, corrupt values fall back to defaults. */
        override fun import(map: Map<String, *>) {
            for ((key, value) in map) {
                when {
                    key == "name" && value is String -> name = value
                    key == "skillCommand" && value is String -> skillCommand = value
                    key == "cardPriority" && value is String -> cardPriority = CardPriorityPerWave.of(value)
                    key == "party" -> partyOrNull(value)?.let { doc.setIn(node, "party", it) }
                    key == "materials" && value is Collection<*> -> doc.setIn(
                        node,
                        "materials",
                        value.map { it.toString() },
                    )
                    key == "server" && value is String -> doc.setIn(node, "server", value)
                    key == "shuffleCards" && value is String -> doc.setIn(node, "shuffleCards", value)
                    key == "shuffleCardsWave" -> doc.getIntIn(node, "shuffleCardsWave").let {
                        value.toString().toIntOrNull()?.let { parsed -> doc.setIn(node, "shuffleCardsWave", parsed) }
                    }
                    key == "raidTurnDelaySeconds" -> value.toString().toIntOrNull()
                        ?.let { doc.setIn(node, "raidTurnDelaySeconds", it) }
                    key == "addRaidTurnDelay" && value is Boolean -> doc.setIn(node, "addRaidTurnDelay", value)
                    key == "autoChooseTarget" && value is Boolean -> doc.setIn(node, "autoChooseTarget", value)
                    key == "spam" && value is String -> doc.setIn(node, "spam", value)
                }
            }
        }

        private fun partyOrNull(value: Any?): Int? = when (value) {
            is Int -> value
            is String -> value.toIntOrNull()
            else -> null
        }

        override fun equals(other: Any?): Boolean {
            if (other is IBattleConfig) {
                return other.id == id
            }
            return super.equals(other)
        }

        override fun hashCode() = id.hashCode()
    }

    private inner class JsonPerServerConfigPrefs(
        private val node: MutableMap<String, Any?>,
        override val server: GameServer,
    ) : IPerServerConfigPrefs {
        override var selectedAutoSkillKey: String
            get() = doc.getStringIn(node, "selectedAutoSkillKey")
            set(value) = doc.setIn(node, "selectedAutoSkillKey", value)

        override var rainbowApple: Int
            get() = doc.getIntIn(node, "rainbowApple")
            set(value) = doc.setIn(node, "rainbowApple", value)

        override var goldApple: Int
            get() = doc.getIntIn(node, "goldApple")
            set(value) = doc.setIn(node, "goldApple", value)

        override var silverApple: Int
            get() = doc.getIntIn(node, "silverApple")
            set(value) = doc.setIn(node, "silverApple", value)

        override var blueApple: Int
            get() = doc.getIntIn(node, "blueApple")
            set(value) = doc.setIn(node, "blueApple", value)

        override var copperApple: Int
            get() = doc.getIntIn(node, "copperApple")
            set(value) = doc.setIn(node, "copperApple", value)

        override var waitForAPRegen: Boolean
            get() = doc.getBoolIn(node, "waitForAPRegen")
            set(value) = doc.setIn(node, "waitForAPRegen", value)

        override var selectedApple: RefillResourceEnum
            get() = runCatching { RefillResourceEnum.valueOf(doc.getStringIn(node, "selectedApple")) }
                .getOrDefault(RefillResourceEnum.Copper)
            set(value) = doc.setIn(node, "selectedApple", value.name)

        override var currentAppleCount: Int
            get() = when (selectedApple) {
                RefillResourceEnum.Copper -> copperApple
                RefillResourceEnum.Bronze -> blueApple
                RefillResourceEnum.Silver -> silverApple
                RefillResourceEnum.Gold -> goldApple
                RefillResourceEnum.SQ -> rainbowApple
            }
            set(value) = when (selectedApple) {
                RefillResourceEnum.Copper -> copperApple = value
                RefillResourceEnum.Bronze -> blueApple = value
                RefillResourceEnum.Silver -> silverApple = value
                RefillResourceEnum.Gold -> goldApple = value
                RefillResourceEnum.SQ -> rainbowApple = value
            }

        override val resources: List<RefillResourceEnum>
            get() = doc.getStringListIn(node, "refillResources").mapNotNull { entry ->
                runCatching { RefillResourceEnum.valueOf(entry) }.getOrNull()
            }.sortedBy { it.ordinal }

        override fun updateResources(resources: Set<RefillResourceEnum>) =
            doc.setStringListIn(node, "refillResources", resources.map { it.name })

        override var shouldLimitRuns: Boolean
            get() = doc.getBoolIn(node, "shouldLimitRuns")
            set(value) = doc.setIn(node, "shouldLimitRuns", value)

        override var limitRuns: Int
            get() = doc.getIntIn(node, "limitRuns", 1)
            set(value) = doc.setIn(node, "limitRuns", value)

        override var shouldLimitMats: Boolean
            get() = doc.getBoolIn(node, "shouldLimitMats")
            set(value) = doc.setIn(node, "shouldLimitMats", value)

        override var limitMats: Int
            get() = doc.getIntIn(node, "limitMats", 1)
            set(value) = doc.setIn(node, "limitMats", value)

        override var shouldLimitCEs: Boolean
            get() = doc.getBoolIn(node, "shouldLimitCEs")
            set(value) = doc.setIn(node, "shouldLimitCEs", value)

        override var limitCEs: Int
            get() = doc.getIntIn(node, "limitCEs", 1)
            set(value) = doc.setIn(node, "limitCEs", value)
    }

    private inner class JsonSupportPreferences(private val node: MutableMap<String, Any?>) : ISupportPreferences {
        override val friendNames: List<String> get() = doc.getStringListIn(node, "friendNames")
        override val preferredServants: List<String> get() = doc.getStringListIn(node, "preferredServants")
        override val mlb: Boolean get() = doc.getBoolIn(node, "mlb")
        override val preferredCEs: List<String> get() = doc.getStringListIn(node, "preferredCEs")
        override val friendsOnly: Boolean get() = doc.getBoolIn(node, "friendsOnly")

        override val selectionMode: SupportSelectionModeEnum
            get() = enumIn(node, "selectionMode", SupportSelectionModeEnum.Preferred)

        override val fallbackTo: SupportSelectionModeEnum
            get() = enumIn(node, "fallbackTo", SupportSelectionModeEnum.Manual)

        override val supportClass: SupportClass get() = enumIn(node, "supportClass", SupportClass.None)
        override val alsoCheckAll: Boolean get() = doc.getBoolIn(node, "alsoCheckAll")
        override val maxAscended: Boolean get() = doc.getBoolIn(node, "maxAscended")

        override val skill1Max: Boolean get() = doc.getBoolIn(node, "skill1Max")
        override val skill2Max: Boolean get() = doc.getBoolIn(node, "skill2Max")
        override val skill3Max: Boolean get() = doc.getBoolIn(node, "skill3Max")

        override val grandServant: Boolean get() = doc.getBoolIn(node, "grandServant")

        override val bondCEEffect: BondCEEffectEnum get() = enumIn(node, "bondCEEffect", BondCEEffectEnum.Ignore)

        override val requireBothNormalAndRewardMatch: Boolean
            get() = doc.getBoolIn(node, "requireBothNormalAndRewardMatch")
    }

    private inner class JsonServantEnhancementPreferences(private val node: MutableMap<String, Any?>) :
        IServantEnhancementPreferences {
        override var shouldRedirectAscension: Boolean
            get() = doc.getBoolIn(node, "shouldRedirectAscension")
            set(value) = doc.setIn(node, "shouldRedirectAscension", value)

        override val shouldPerformAscension: Boolean get() = doc.getBoolIn(node, "shouldPerformAscension")

        override var shouldRedirectGrail: Boolean
            get() = doc.getBoolIn(node, "shouldRedirectGrail")
            set(value) = doc.setIn(node, "shouldRedirectGrail", value)
    }
}