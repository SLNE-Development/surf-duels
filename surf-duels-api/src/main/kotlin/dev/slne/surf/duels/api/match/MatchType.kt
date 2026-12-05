package dev.slne.surf.duels.api.match

import kotlinx.serialization.Serializable

@Serializable
enum class MatchType(val displayName: String) {
    /** Queue match that changes the visible ranked elo. */
    RANKED("Ranked"),

    /** Queue match that only changes the hidden matchmaking rating. */
    UNRANKED("Unranked"),

    /** Challenge between two players, never rated. */
    CHALLENGE("Herausforderung");

    val queued get() = this != CHALLENGE
}
