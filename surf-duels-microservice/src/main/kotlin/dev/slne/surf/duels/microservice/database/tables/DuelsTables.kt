package dev.slne.surf.duels.microservice.database.tables

import dev.slne.surf.database.columns.nativeUuid
import dev.slne.surf.database.table.AuditableLongIdTable

object DuelsPlayersTable : AuditableLongIdTable("duels_players") {
    val uuid = nativeUuid("uuid").uniqueIndex()
    val name = varchar("name", 16)
    val globalElo = integer("global_elo").nullable().index()
    val rankedWins = integer("ranked_wins").default(0).index()
    val winstreak = integer("winstreak").default(0).index()
    val bestWinstreak = integer("best_winstreak").default(0).index()
    val duelsPlayed = integer("duels_played").default(0)
    val challengesEnabled = bool("challenges_enabled").default(true)
    val spectateEnabled = bool("spectate_enabled").default(true)
}

object DuelsRatingsTable : AuditableLongIdTable("duels_ratings") {
    val uuid = nativeUuid("uuid").index()
    val modeId = varchar("mode_id", 32)
    val rankedElo = integer("ranked_elo")
    val rankedGames = integer("ranked_games").default(0)
    val rankedWins = integer("ranked_wins").default(0)
    val rankedLosses = integer("ranked_losses").default(0)
    val hiddenMmr = integer("hidden_mmr")
    val winstreak = integer("winstreak").default(0)
    val bestWinstreak = integer("best_winstreak").default(0)

    init {
        uniqueIndex(uuid, modeId)
        index(false, modeId, rankedElo)
    }
}

object DuelsCustomKitsTable : AuditableLongIdTable("duels_custom_kits") {
    val owner = nativeUuid("owner").index()
    val slot = integer("slot")
    val name = varchar("name", 32)
    val iconMaterial = varchar("icon_material", 64)
    val baseModeId = varchar("base_mode_id", 32)
    val items = binary("items")
    val kitUpdatedAt = long("kit_updated_at")

    init {
        uniqueIndex(owner, slot)
    }
}

object DuelsKitLayoutsTable : AuditableLongIdTable("duels_kit_layouts") {
    val uuid = nativeUuid("uuid").index()
    val modeId = varchar("mode_id", 32)
    val kitRevision = integer("kit_revision")

    /** Comma separated slot indices. */
    val slots = text("slots")

    init {
        uniqueIndex(uuid, modeId)
    }
}

object DuelsModesTable : AuditableLongIdTable("duels_modes") {
    val modeId = varchar("mode_id", 32).uniqueIndex()
    val displayName = varchar("display_name", 64)
    val iconMaterial = varchar("icon_material", 64)
    val kitItems = binary("kit_items").nullable()

    /** JSON list of kit effects. */
    val kitEffects = text("kit_effects")
    val kitRevision = integer("kit_revision")

    /** JSON of the mode rules. */
    val rules = text("rules")
    val rankedEnabled = bool("ranked_enabled")
    val unrankedEnabled = bool("unranked_enabled")
    val enabled = bool("enabled")
}

object DuelsArenasTable : AuditableLongIdTable("duels_arenas") {
    val arenaId = varchar("arena_id", 32).uniqueIndex()

    /** JSON of the whole arena definition. */
    val definition = text("definition")
}

object DuelsMatchesTable : AuditableLongIdTable("duels_matches") {
    val matchId = nativeUuid("match_id").uniqueIndex()
    val type = varchar("type", 16)
    val modeId = varchar("mode_id", 32)
    val customKitName = varchar("custom_kit_name", 32).nullable()
    val arenaId = varchar("arena_id", 32)
    val startedAt = long("started_at")
    val endedAt = long("ended_at")
    val winnerTeam = integer("winner_team")

    /** Comma separated rounds won per team. */
    val roundWins = text("round_wins")
    val forfeit = bool("forfeit")

    /** JSON of the booked outcome, returned again for a repeated submission. */
    val outcome = text("outcome")
}

object DuelsMatchParticipantsTable : AuditableLongIdTable("duels_match_participants") {
    val matchId = nativeUuid("match_id").index()
    val uuid = nativeUuid("uuid")
    val team = integer("team")
    val endedAt = long("ended_at")
    val eloBefore = integer("elo_before").nullable()
    val eloAfter = integer("elo_after").nullable()
    val mmrBefore = integer("mmr_before").nullable()
    val mmrAfter = integer("mmr_after").nullable()

    init {
        index(false, uuid, endedAt)
    }
}
