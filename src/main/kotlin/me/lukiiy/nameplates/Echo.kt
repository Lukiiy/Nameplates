package me.lukiiy.nameplates

import com.destroystokyo.paper.event.player.PlayerPostRespawnEvent
import io.papermc.paper.event.player.PlayerUntrackEntityEvent
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.*

class Echo : Listener {
    private val manager
        get() = Nameplates.instance.manager

    @EventHandler
    fun join(e: PlayerJoinEvent) = manager.register(e.player)

    @EventHandler
    fun quit(e: PlayerQuitEvent) = manager.unregister(e.player)

    @EventHandler
    fun untrack(e: PlayerUntrackEntityEvent) {
        val holder = e.entity as? Player ?: return

        manager.stateReset(holder, e.player)
    }

    @EventHandler
    fun world(e: PlayerChangedWorldEvent) = manager.stateReset(e.player, e.player) // self

    @EventHandler
    fun respawn(e: PlayerPostRespawnEvent) = manager.stateReset(e.player, e.player) // self

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun sneak(e: PlayerToggleSneakEvent) = manager.update(e.player, e.isSneaking)
}