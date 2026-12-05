package dev.slne.surf.duels.paper.permission

import dev.slne.surf.api.paper.permission.PermissionRegistry

object PermissionRegistry : PermissionRegistry() {
    const val BASE = "surf.duels"
    const val BASE_COMMAND = "$BASE.command"

    /** Prefix of the kit slot permission, `surf.duels.kits.slots.<n>`. */
    const val KIT_SLOTS_PREFIX = "$BASE.kits.slots."

    val COMMAND_DUEL = create("$BASE_COMMAND.duel")
    val COMMAND_QUEUE = create("$BASE_COMMAND.queue")
    val COMMAND_LEAVE = create("$BASE_COMMAND.leave")
    val COMMAND_KIT = create("$BASE_COMMAND.kit")
    val COMMAND_SPECTATE = create("$BASE_COMMAND.spectate")
    val COMMAND_STATS = create("$BASE_COMMAND.stats")

    val ADMIN = create("$BASE.admin")
    val ADMIN_MODE = create("$BASE.admin.mode")
    val ADMIN_ARENA = create("$BASE.admin.arena")
    val ADMIN_RELOAD = create("$BASE.admin.reload")
    val ADMIN_RATING = create("$BASE.admin.rating")
    val ADMIN_MATCH = create("$BASE.admin.match")
    val ADMIN_LOBBY = create("$BASE.admin.lobby")
}
