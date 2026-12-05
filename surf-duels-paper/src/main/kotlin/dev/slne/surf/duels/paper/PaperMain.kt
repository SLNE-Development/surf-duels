package dev.slne.surf.duels.paper

import com.github.shynixn.mccoroutine.folia.SuspendingJavaPlugin
import dev.slne.surf.api.paper.event.register
import dev.slne.surf.duels.core.client.ClientDuelsInstance
import dev.slne.surf.duels.paper.arena.ArenaProtectionListener
import dev.slne.surf.duels.paper.arena.ArenaWorldService
import dev.slne.surf.duels.paper.command.*
import dev.slne.surf.duels.paper.data.DefinitionCache
import dev.slne.surf.duels.paper.data.LeaderboardCache
import dev.slne.surf.duels.paper.kit.KitZoneListener
import dev.slne.surf.duels.paper.lobby.LeaderboardDisplayService
import dev.slne.surf.duels.paper.lobby.LobbyListener
import dev.slne.surf.duels.paper.lobby.LobbyNpcService
import dev.slne.surf.duels.paper.lobby.LobbyService
import dev.slne.surf.duels.paper.match.MatchListener
import dev.slne.surf.duels.paper.match.MatchService
import dev.slne.surf.duels.paper.match.ResultOutbox
import dev.slne.surf.duels.paper.menu.MenuListener
import dev.slne.surf.duels.paper.placeholder.DuelsPlaceholders
import dev.slne.surf.duels.paper.queue.QueueService
import dev.slne.surf.duels.paper.util.registerDuelsTranslations
import org.bukkit.plugin.java.JavaPlugin

val plugin get() = JavaPlugin.getPlugin(PaperMain::class.java)

class PaperMain : SuspendingJavaPlugin() {
    override suspend fun onLoadAsync() {
        registerDuelsTranslations(javaClass.classLoader, logger)
    }

    override suspend fun onEnableAsync() {
        runCatching { DefinitionCache.load() }
            .onFailure { logger.severe("Could not load modes and arenas, is the microservice running? ${it.message}") }

        ArenaWorldService.init()
        LobbyService.prepareWorld(LobbyService.ensureWorld())

        MenuListener.register()
        LobbyListener.register()
        KitZoneListener.register()
        MatchListener.register()
        ArenaProtectionListener.register()
        LobbyNpcService.register()

        duelCommand()
        queueCommand()
        leaveCommand()
        kitCommand()
        spectateCommand()
        duelsCommand()
        adminCommand()

        ResultOutbox.onBooked = { outcome, retried -> if (retried) MatchService.onLateBooking(outcome) }
        ResultOutbox.start()
        QueueService.start()
        LeaderboardDisplayService.spawnAll()
        LeaderboardCache.start()
        LobbyNpcService.spawnAll()
        DuelsPlaceholders.register()
    }

    override suspend fun onDisableAsync() {
        MatchService.shutdown()
        QueueService.stop()
        LeaderboardCache.stop()
        ResultOutbox.stop()
        LobbyNpcService.despawnAll()
        LeaderboardDisplayService.despawnAll()
        ArenaWorldService.shutdown()
        ClientDuelsInstance.clientLoader.onDisable()
    }
}
