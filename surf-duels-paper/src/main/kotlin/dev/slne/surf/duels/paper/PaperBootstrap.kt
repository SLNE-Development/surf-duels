package dev.slne.surf.duels.paper

import dev.slne.surf.duels.core.client.ClientDuelsInstance
import dev.slne.surf.duels.paper.config.DuelsConfigHolder
import io.papermc.paper.plugin.bootstrap.BootstrapContext
import io.papermc.paper.plugin.bootstrap.PluginBootstrap
import kotlinx.coroutines.runBlocking

@Suppress("UnstableApiUsage")
class PaperBootstrap : PluginBootstrap {
    override fun bootstrap(context: BootstrapContext) {
        PaperBootstrap.context = context
        configHolder = DuelsConfigHolder(context.dataDirectory)

        runBlocking {
            ClientDuelsInstance.clientLoader.onLoad()
        }
    }

    companion object {
        lateinit var context: BootstrapContext
        lateinit var configHolder: DuelsConfigHolder
    }
}

val duelsConfig get() = PaperBootstrap.configHolder.config
