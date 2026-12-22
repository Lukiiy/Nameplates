package me.lukiiy.nameplates

import net.kyori.adventure.text.Component
import org.bukkit.entity.Player

fun interface LineProvider {
    fun line(owner: Player, viewer: Player): Component?
}