package dev.slne.surf.duels.core.common.model

import dev.slne.surf.api.core.serializer.java.uuid.SerializableUUID
import kotlinx.serialization.Serializable

@Serializable
enum class LeaderboardCategory(val key: String, val perMode: Boolean, val displayName: String) {
    ELO_GLOBAL("elo_global", false, "Globale Elo"),
    ELO_MODE("elo", true, "Elo"),
    WINS("wins", false, "Siege"),
    WINS_MODE("wins", true, "Siege"),
    WINSTREAK("winstreak", false, "Winstreak"),
    BEST_WINSTREAK("best_winstreak", false, "Beste Winstreak");
}

/** A leaderboard: a category and, for per-mode categories, the mode. */
@Serializable
data class LeaderboardKey(
    val category: LeaderboardCategory,
    val modeId: String? = null,
) {
    /** The key used in placeholders, e.g. `elo_global`, `elo_sword`, `wins`, `wins_sword`. */
    val placeholderKey get() = if (modeId == null) category.key else "${category.key}_$modeId"

    companion object {
        fun all(modeIds: Collection<String>) = buildList {
            LeaderboardCategory.entries.forEach { category ->
                if (category.perMode) modeIds.forEach { add(LeaderboardKey(category, it)) }
                else add(LeaderboardKey(category))
            }
        }
    }
}

@Serializable
data class LeaderboardEntry(
    val uuid: SerializableUUID,
    val name: String,
    val value: Int,
)

@Serializable
data class Leaderboard(
    val key: LeaderboardKey,
    val entries: List<LeaderboardEntry>,
)
