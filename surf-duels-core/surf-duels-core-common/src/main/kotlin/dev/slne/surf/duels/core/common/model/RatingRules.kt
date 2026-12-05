package dev.slne.surf.duels.core.common.model

import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Elo rules. The microservice is the only side that applies them; Paper only reads the results.
 */
object RatingRules {
    const val START_ELO = 1000
    const val PLACEMENT_MATCHES = 5
    const val PLACEMENT_K_FACTOR = 40
    const val K_FACTOR = 24
    const val MIN_ELO = 0

    /** Expected score of a player with [rating] against [opponent]. */
    fun expectedScore(rating: Int, opponent: Int): Double =
        1.0 / (1.0 + 10.0.pow((opponent - rating) / 400.0))

    /**
     * The new rating after a match. [gamesBefore] decides the K factor: placement matches move the rating faster.
     */
    fun newRating(rating: Int, opponent: Int, won: Boolean, gamesBefore: Int): Int {
        val k = if (gamesBefore < PLACEMENT_MATCHES) PLACEMENT_K_FACTOR else K_FACTOR
        val score = if (won) 1.0 else 0.0
        val delta = (k * (score - expectedScore(rating, opponent))).roundToInt()
        // A win never loses and a loss never gains, even when rounding hits zero
        val bounded = if (won) delta.coerceAtLeast(1) else delta.coerceAtMost(-1)
        return (rating + bounded).coerceAtLeast(MIN_ELO)
    }

    fun placed(rankedGames: Int) = rankedGames >= PLACEMENT_MATCHES

    /** The average of the placed ratings, null if none is placed. */
    fun globalElo(placedRatings: Collection<Int>): Int? =
        if (placedRatings.isEmpty()) null else placedRatings.average().roundToInt()
}
