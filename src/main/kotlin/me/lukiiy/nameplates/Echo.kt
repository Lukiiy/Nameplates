package me.lukiiy.nameplates

import com.destroystokyo.paper.event.player.PlayerPostRespawnEvent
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
    }

    @EventHandler
    fun worldChange(e: PlayerChangedWorldEvent) {
        plugin.manager.refresh(e.getPlayer())
    }

    @EventHandler
    fun respawn(e: PlayerPostRespawnEvent) = manager.forget(e.player, e.player) // self

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun sneak(e: PlayerToggleSneakEvent) = manager.update(e.player, e.isSneaking)
}