package dev.slne.surf.duels.paper.util

import com.github.shynixn.mccoroutine.folia.globalRegionDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import com.github.shynixn.mccoroutine.folia.launch as mcLaunch
import org.bukkit.plugin.Plugin

/**
 * Launches [block] on the global region thread, which on Paper is the server main thread, and resumes there after
 * every suspension (RabbitMQ requests, surf-polar-paper world operations).
 *
 * MCCoroutine for Folia's own `launch` defaults to its plugin thread instead, where Bukkit refuses world changes such
 * as game rules ("may only be triggered synchronously"). Import this `launch`, not MCCoroutine's, in plugin code.
 */
fun Plugin.launch(block: suspend CoroutineScope.() -> Unit): Job = mcLaunch(globalRegionDispatcher, block = block)
