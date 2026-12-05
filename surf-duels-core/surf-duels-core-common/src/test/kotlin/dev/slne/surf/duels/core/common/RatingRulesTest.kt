package dev.slne.surf.duels.core.common

import dev.slne.surf.duels.api.tier.Tier
import dev.slne.surf.duels.core.common.model.LeaderboardCategory
import dev.slne.surf.duels.core.common.model.LeaderboardKey
import dev.slne.surf.duels.core.common.model.ModeRules
import dev.slne.surf.duels.core.common.model.RatingRules
import dev.slne.surf.duels.core.common.tier.TierThresholds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RatingRulesTest {
    @Test
    fun `equal players move by half the k factor`() {
        assertEquals(1020, RatingRules.newRating(1000, 1000, won = true, gamesBefore = 0))
        assertEquals(980, RatingRules.newRating(1000, 1000, won = false, gamesBefore = 0))
        assertEquals(1012, RatingRules.newRating(1000, 1000, won = true, gamesBefore = RatingRules.PLACEMENT_MATCHES))
    }

    @Test
    fun `a win against a much weaker player still gains at least one point`() {
        assertEquals(2001, RatingRules.newRating(2000, 200, won = true, gamesBefore = 50))
        assertEquals(199, RatingRules.newRating(200, 2000, won = false, gamesBefore = 50))
    }

    @Test
    fun `rating never drops below the minimum`() {
        assertEquals(RatingRules.MIN_ELO, RatingRules.newRating(10, 10, won = false, gamesBefore = 0))
    }

    @Test
    fun `global elo is the average of placed ratings`() {
        assertNull(RatingRules.globalElo(emptyList()))
        assertEquals(1100, RatingRules.globalElo(listOf(1000, 1200)))
    }

    @Test
    fun `tiers follow the thresholds`() {
        val thresholds = TierThresholds.DEFAULT
        assertEquals(Tier.UNPLACED, thresholds.tierOf(1500, placed = false))
        assertEquals(Tier.LT3, thresholds.tierOf(0, placed = true))
        assertEquals(Tier.LT3, thresholds.tierOf(899, placed = true))
        assertEquals(Tier.LT2, thresholds.tierOf(900, placed = true))
        assertEquals(Tier.MT2, thresholds.tierOf(1300, placed = true))
        assertEquals(Tier.HT1, thresholds.tierOf(5000, placed = true))
    }

    @Test
    fun `thresholds must grow`() {
        assertFailsWith<IllegalArgumentException> {
            TierThresholds(TierThresholds.DEFAULT.minimumElo + (Tier.HT1 to 100))
        }
    }

    @Test
    fun `rules parse admin values`() {
        val rules = ModeRules()
        assertEquals(true, rules.with("allowExplosions", "true")?.allowExplosions)
        assertEquals(setOf("crystal", "build"), rules.with("arenaTags", "Crystal, build")?.arenaTags)
        assertNull(rules.with("roundsToWin", "0"))
        assertNull(rules.with("unknown", "1"))
    }

    @Test
    fun `leaderboard keys cover every mode`() {
        val keys = LeaderboardKey.all(listOf("sword", "crystal"))
        assertTrue(LeaderboardKey(LeaderboardCategory.ELO_MODE, "crystal") in keys)
        assertEquals("wins_sword", LeaderboardKey(LeaderboardCategory.WINS_MODE, "sword").placeholderKey)
        assertEquals(4 + 2 * 2, keys.size)
    }
}
