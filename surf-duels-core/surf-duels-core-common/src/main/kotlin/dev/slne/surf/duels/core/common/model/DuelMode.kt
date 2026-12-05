package dev.slne.surf.duels.core.common.model

import kotlinx.serialization.Serializable

/**
 * A server kit together with the rules it is played with. Queues only play modes.
 *
 * [kitItems] are the 41 player inventory slots (0-35 storage, 36-39 armor from boots to helmet, 40 offhand) as
 * serialized with Paper's `ItemStack.serializeItemsAsBytes`. [kitRevision] grows on every kit change, so stored
 * layouts of an older revision are ignored.
 */
@Serializable
data class DuelMode(
    val id: String,
    val displayName: String,
    val iconMaterial: String,
    val kitItems: ByteArray?,
    val kitEffects: List<KitEffect>,
    val kitRevision: Int,
    val rules: ModeRules,
    val rankedEnabled: Boolean,
    val unrankedEnabled: Boolean,
    val enabled: Boolean,
) {
    val playable get() = enabled && kitItems != null

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DuelMode) return false
        return id == other.id && displayName == other.displayName && iconMaterial == other.iconMaterial &&
                kitItems.contentEqualsNullable(other.kitItems) && kitEffects == other.kitEffects &&
                kitRevision == other.kitRevision && rules == other.rules && rankedEnabled == other.rankedEnabled &&
                unrankedEnabled == other.unrankedEnabled && enabled == other.enabled
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + kitRevision
        result = 31 * result + rules.hashCode()
        return result
    }

    companion object {
        val ID_PATTERN = Regex("[a-z0-9_]{1,32}")

        fun create(id: String) = DuelMode(
            id = id,
            displayName = id.replaceFirstChar { it.uppercase() },
            iconMaterial = "IRON_SWORD",
            kitItems = null,
            kitEffects = emptyList(),
            kitRevision = 0,
            rules = ModeRules(),
            rankedEnabled = true,
            unrankedEnabled = true,
            enabled = false,
        )
    }
}

@Serializable
data class KitEffect(
    val effectKey: String,
    val amplifier: Int,
    val durationTicks: Int,
)

/**
 * The rules a match is played with. Custom kits take the rules of their base mode.
 */
@Serializable
data class ModeRules(
    val allowBuild: Boolean = false,
    val allowBreak: Boolean = false,
    /** Only blocks placed during the round may be broken. */
    val breakOnlyPlaced: Boolean = true,
    val allowExplosions: Boolean = false,
    val naturalRegeneration: Boolean = true,
    val hunger: Boolean = true,
    /** Arenas need at least one of these tags; empty means every arena. */
    val arenaTags: Set<String> = emptySet(),
    val roundsToWin: Int = 1,
    val roundTimeSeconds: Int = 600,
) {
    /** Rule names for the admin command, mapped to a copy with the new value. */
    fun with(rule: String, value: String): ModeRules? = when (rule) {
        "allowBuild" -> value.toBooleanStrictOrNull()?.let { copy(allowBuild = it) }
        "allowBreak" -> value.toBooleanStrictOrNull()?.let { copy(allowBreak = it) }
        "breakOnlyPlaced" -> value.toBooleanStrictOrNull()?.let { copy(breakOnlyPlaced = it) }
        "allowExplosions" -> value.toBooleanStrictOrNull()?.let { copy(allowExplosions = it) }
        "naturalRegeneration" -> value.toBooleanStrictOrNull()?.let { copy(naturalRegeneration = it) }
        "hunger" -> value.toBooleanStrictOrNull()?.let { copy(hunger = it) }
        "arenaTags" -> copy(arenaTags = value.split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() }
            .toSet())

        "roundsToWin" -> value.toIntOrNull()?.takeIf { it in 1..10 }?.let { copy(roundsToWin = it) }
        "roundTimeSeconds" -> value.toIntOrNull()?.takeIf { it in 30..3600 }?.let { copy(roundTimeSeconds = it) }
        else -> null
    }

    companion object {
        val RULE_NAMES = listOf(
            "allowBuild", "allowBreak", "breakOnlyPlaced", "allowExplosions", "naturalRegeneration", "hunger",
            "arenaTags", "roundsToWin", "roundTimeSeconds"
        )
    }
}

internal fun ByteArray?.contentEqualsNullable(other: ByteArray?) =
    if (this == null) other == null else other != null && contentEquals(other)
