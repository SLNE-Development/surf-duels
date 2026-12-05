package dev.slne.surf.duels.paper

import com.google.auto.service.AutoService
import dev.slne.surf.duels.core.client.ClientDuelsInstance
import dev.slne.surf.duels.core.client.ClientDuelsLoader
import dev.slne.surf.duels.core.common.DuelsInstance

@AutoService(DuelsInstance::class)
class PaperDuelsInstance : ClientDuelsInstance {
    override val clientLoader by lazy { ClientDuelsLoader(PaperBootstrap.context.dataDirectory) }
}
