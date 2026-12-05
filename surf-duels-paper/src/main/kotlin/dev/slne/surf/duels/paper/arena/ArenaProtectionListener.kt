package dev.slne.surf.duels.paper.arena

import dev.slne.surf.duels.core.common.model.ArenaBounds
import dev.slne.surf.duels.paper.match.Match
import dev.slne.surf.duels.paper.match.MatchService
import dev.slne.surf.duels.paper.match.MatchState
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.*
import org.bukkit.event.entity.EntityChangeBlockEvent
import org.bukkit.event.entity.EntityExplodeEvent
import org.bukkit.event.hanging.HangingBreakEvent
import org.bukkit.event.player.PlayerBucketEmptyEvent
import org.bukkit.event.player.PlayerBucketFillEvent
import org.bukkit.event.world.StructureGrowEvent

/**
 * Keeps every change of an arena copy inside its bounds and within the rules of the match. Each copy is its own
 * world, but nothing outside the bounds (the decoration around the arena) may change either.
 */
object ArenaProtectionListener : Listener {
    private fun matchOf(world: World): Match? = MatchService.matchByWorld(world)

    private fun ArenaBounds?.has(block: Block) = this != null && contains(block.x, block.y, block.z)

    private fun Match.bounds() = instance?.definition?.bounds

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onPlace(event: BlockPlaceEvent) {
        val match = matchOf(event.block.world) ?: return
        val allowed = match.state == MatchState.FIGHTING && event.player.uniqueId in match.alive &&
                match.settings.rules.allowBuild && match.bounds().has(event.block)
        if (!allowed) {
            event.isCancelled = true
            return
        }
        match.placedBlocks.add(event.block.blockKey)
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onBreak(event: BlockBreakEvent) {
        val match = matchOf(event.block.world) ?: return
        val rules = match.settings.rules
        val allowed = match.state == MatchState.FIGHTING && event.player.uniqueId in match.alive &&
                match.bounds().has(event.block) &&
                (rules.allowBreak || event.block.blockKey in match.placedBlocks) &&
                (!rules.breakOnlyPlaced || event.block.blockKey in match.placedBlocks)
        if (!allowed) {
            event.isCancelled = true
            return
        }
        match.placedBlocks.remove(event.block.blockKey)
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onBucketEmpty(event: PlayerBucketEmptyEvent) {
        val match = matchOf(event.block.world) ?: return
        val allowed = match.state == MatchState.FIGHTING && match.settings.rules.allowBuild &&
                match.bounds().has(event.block)
        if (!allowed) event.isCancelled = true else match.placedBlocks.add(event.block.blockKey)
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onBucketFill(event: PlayerBucketFillEvent) {
        val match = matchOf(event.block.world) ?: return
        val allowed = match.state == MatchState.FIGHTING && match.settings.rules.allowBuild &&
                match.bounds().has(event.block)
        if (!allowed) event.isCancelled = true
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onEntityExplode(event: EntityExplodeEvent) {
        val match = matchOf(event.entity.world) ?: return
        filterExplosion(match, event.blockList())
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onBlockExplode(event: BlockExplodeEvent) {
        val match = matchOf(event.block.world) ?: return
        filterExplosion(match, event.blockList())
    }

    private fun filterExplosion(match: Match, blocks: MutableList<Block>) {
        if (!match.settings.rules.allowExplosions || match.state != MatchState.FIGHTING) {
            blocks.clear()
            return
        }
        val bounds = match.bounds()
        val onlyPlaced = match.settings.rules.breakOnlyPlaced && !match.settings.rules.allowBreak
        blocks.removeIf { !bounds.has(it) || (onlyPlaced && it.blockKey !in match.placedBlocks) }
        blocks.forEach { match.placedBlocks.remove(it.blockKey) }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onFlow(event: BlockFromToEvent) {
        val match = matchOf(event.block.world) ?: return
        if (!match.bounds().has(event.toBlock)) event.isCancelled = true
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onPistonExtend(event: BlockPistonExtendEvent) {
        val match = matchOf(event.block.world) ?: return
        val bounds = match.bounds()
        val moved = event.blocks.map { it.getRelative(event.direction) } + event.block.getRelative(event.direction)
        if ((event.blocks + moved).any { !bounds.has(it) }) event.isCancelled = true
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onPistonRetract(event: BlockPistonRetractEvent) {
        val match = matchOf(event.block.world) ?: return
        val bounds = match.bounds()
        if (event.blocks.any { !bounds.has(it) || !bounds.has(it.getRelative(event.direction)) }) {
            event.isCancelled = true
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onSpread(event: BlockSpreadEvent) {
        val match = matchOf(event.block.world) ?: return
        if (!match.bounds().has(event.block)) event.isCancelled = true
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onBurn(event: BlockBurnEvent) {
        val match = matchOf(event.block.world) ?: return
        if (!match.bounds().has(event.block)) event.isCancelled = true
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onIgnite(event: BlockIgniteEvent) {
        val match = matchOf(event.block.world) ?: return
        if (!match.bounds().has(event.block)) event.isCancelled = true
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onFade(event: BlockFadeEvent) {
        val match = matchOf(event.block.world) ?: return
        if (!match.bounds().has(event.block)) event.isCancelled = true
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onForm(event: BlockFormEvent) {
        val match = matchOf(event.block.world) ?: return
        if (!match.bounds().has(event.block)) event.isCancelled = true
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onPhysicsChange(event: EntityChangeBlockEvent) {
        val match = matchOf(event.block.world) ?: return
        if (!match.bounds().has(event.block)) event.isCancelled = true
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onGrow(event: StructureGrowEvent) {
        val match = matchOf(event.world) ?: return
        val bounds = match.bounds()
        event.blocks.removeIf { !bounds.has(it.block) }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onHangingBreak(event: HangingBreakEvent) {
        val match = matchOf(event.entity.world) ?: return
        if (!match.bounds().has(event.entity.location.block)) event.isCancelled = true
    }
}
