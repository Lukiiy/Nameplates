package me.lukiiy.nameplates

import net.kyori.adventure.text.Component
import org.bukkit.entity.Player

object Line {
    enum class Type {
        NAMETAG, // renders w/ nametag renderer
        DISPLAY  // stylable text display
    }

    data class Style(val type: Type = Type.NAMETAG, val scale: Float = 1f, val background: Int = 0x40000000, val shadow: Boolean = false, val seeThrough: Boolean = true)

    fun interface Provider {
        fun line(owner: Player, viewer: Player): Component?
    }
}