package me.lukiiy.nameplates.entity

data class LineStyle(val type: LineType = LineType.NAMETAG, val scale: Float = 1f, val background: Int = 0x40000000, val shadow: Boolean = false, val seeThrough: Boolean = true)