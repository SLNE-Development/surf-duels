package dev.slne.surf.duels.core.common

import dev.slne.surf.duels.api.match.MatchType
import dev.slne.surf.duels.core.common.model.*
import java.util.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MatchBookingTest {
    private val winner = UUID.randomUUID()
    private val loser = UUID.randomUUID()

    private fun stats(uuid: UUID) = PlayerStats(uuid, "p", null, 0, 2, 2, 0, true, true)

    private fun input(type: MatchType, winnerRating: PlayerRating = PlayerRating.initial(winner, "sword")) =
        MatchBooking.Input(
            result = MatchResult(
                matchId = UUID.randomUUID(),
                type = type,
                modeId = "sword",
                customKitName = null,
                arenaId = "desert",
                startedAt = 0,
                endedAt = 1,
                teams = listOf(listOf(winner), listOf(loser)),
                winnerTeam = 0,
                roundWins = listOf(1, 0),
                forfeit = false,
            ),
            ratings = mapOf(winner to winnerRating, loser to PlayerRating.initial(loser, "sword")),
            stats = mapOf(winner to stats(winner), loser to stats(loser)),
            otherPlacedElos = mapOf(winner to listOf(1200)),
        )

    @Test
    fun `ranked moves elo, streaks and wins`() {
        val output = MatchBooking.book(input(MatchType.RANKED))
        val w = output.ratings.first { it.uuid == winner }
        val l = output.ratings.first { it.uuid == loser }

        assertEquals(1020, w.rankedElo)
        assertEquals(980, l.rankedElo)
        assertEquals(1, w.rankedWins)
        assertEquals(1, l.rankedLosses)
        assertEquals(1000, w.hiddenMmr)

        val ws = output.stats.first { it.uuid == winner }
        val ls = output.stats.first { it.uuid == loser }
        assertEquals(3, ws.winstreak)
        assertEquals(3, ws.bestWinstreak)
        assertEquals(0, ls.winstreak)
        assertEquals(2, ls.bestWinstreak)
        // Mode not placed yet, so only the other placed mode counts
        assertEquals(1200, ws.globalElo)
        assertNull(ls.globalElo)
        assertEquals(1020, output.participants.first { it.uuid == winner }.eloAfter)
    }

    @Test
    fun `placement completes after five ranked games`() {
        val almostPlaced = PlayerRating.initial(winner, "sword").copy(rankedGames = 4, rankedElo = 1100)
        val output = MatchBooking.book(input(MatchType.RANKED, almostPlaced))
        val w = output.ratings.first { it.uuid == winner }
        assertEquals(true, w.placed)
        assertEquals((1200 + w.rankedElo) / 2, output.stats.first { it.uuid == winner }.globalElo)
    }

    @Test
    fun `unranked only moves the hidden rating`() {
        val output = MatchBooking.book(input(MatchType.UNRANKED))
        val w = output.ratings.first { it.uuid == winner }
        assertEquals(1000, w.rankedElo)
        assertEquals(1012, w.hiddenMmr)
        assertEquals(2, output.stats.first { it.uuid == winner }.winstreak)
        assertEquals(1012, output.mmrAfter[winner])
    }

    @Test
    fun `challenges change nothing but the played count`() {
        val output = MatchBooking.book(input(MatchType.CHALLENGE))
        assertEquals(1000, output.ratings.first { it.uuid == winner }.hiddenMmr)
        assertEquals(1, output.stats.first { it.uuid == loser }.duelsPlayed)
        assertNull(output.participants.first().eloAfter)
    }
}
