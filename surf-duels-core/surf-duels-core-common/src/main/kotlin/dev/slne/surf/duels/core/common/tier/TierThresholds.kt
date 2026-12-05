package dev.slne.surf.duels.core.common.tier

import dev.slne.surf.duels.api.tier.Tier

/**
 * Minimum elo per placed tier; elo below the [Tier.LT2] threshold is [Tier.LT3].
 */
data class TierThresholds(val minimumElo: Map<Tier, Int>) {
    init {
        val ordered = Tier.ranked.drop(1).map { requireNotNull(minimumElo[it]) { "Missing threshold for $it" } }
        require(ordered.zipWithNext().all { (a, b) -> a < b }) { "Tier thresholds must grow with the tier" }
    }

    fun tierOf(elo: Int?, placed: Boolean): Tier {
        if (!placed || elo == null) return Tier.UNPLACED
        return Tier.ranked.drop(1).lastOrNull { elo >= minimumElo.getValue(it) } ?: Tier.LT3
    }

    companion object {
        val DEFAULT = TierThresholds(
            mapOf(
                Tier.LT2 to 900,
                Tier.LT1 to 1000,
                Tier.MT3 to 1100,
                Tier.MT2 to 1250,
                Tier.MT1 to 1400,
                Tier.HT3 to 1550,
                Tier.HT2 to 1750,
                Tier.HT1 to 2000,
            )
        )
    }
}
