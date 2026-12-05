package dev.slne.surf.duels.api.tier

import kotlinx.serialization.Serializable

/**
 * The ranked tiers, lowest first. [UNPLACED] is used while a player has not finished the placement matches.
 */
@Serializable
enum class Tier(val shortName: String, val displayName: String) {
    UNPLACED("-", "Unplatziert"),
    LT3("LT3", "Low Tier 3"),
    LT2("LT2", "Low Tier 2"),
    LT1("LT1", "Low Tier 1"),
    MT3("MT3", "Medium Tier 3"),
    MT2("MT2", "Medium Tier 2"),
    MT1("MT1", "Medium Tier 1"),
    HT3("HT3", "High Tier 3"),
    HT2("HT2", "High Tier 2"),
    HT1("HT1", "High Tier 1");

    val placed get() = this != UNPLACED

    companion object {
        /** The placed tiers, lowest first. */
        val ranked = entries.filter { it.placed }
    }
}
