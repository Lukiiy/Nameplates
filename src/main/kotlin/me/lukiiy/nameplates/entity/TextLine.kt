package me.lukiiy.nameplates.entity

import com.mojang.math.Transformation
import io.papermc.paper.adventure.PaperAdventure
import me.lukiiy.nameplates.Utils.asNMS
import net.kyori.adventure.text.Component
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket
import net.minecraft.world.entity.Display
import net.minecraft.world.entity.EntityTypes
import org.bukkit.entity.Player
import org.joml.Quaternionf
import org.joml.Vector3f

class TextLine(owner: Player) : PlatePart(owner) {
    override val entity = Display.TextDisplay(EntityTypes.TEXT_DISPLAY, owner.asNMS().level()).also {
        it.billboardConstraints = Display.BillboardConstraints.CENTER
        it.shadowStrength = 0f
        it.entityData.set(Display.TextDisplay.DATA_LINE_WIDTH_ID, 10_000)
    }

    fun data(text: Component, style: LineStyle, sneaking: Boolean): ClientboundSetEntityDataPacket {
        var flags = 0

        if (style.shadow) flags = flags or 1
        if (style.seeThrough && !sneaking) flags = flags or 2

        entity.apply {
            this.text = PaperAdventure.asVanilla(text)
            textOpacity = if (sneaking) 0x59 else -1
            this.flags = flags.toByte()
            entityData.set(Display.TextDisplay.DATA_BACKGROUND_COLOR_ID, style.background)
            setTransformation(Transformation(Vector3f(), Quaternionf(), Vector3f(style.scale, style.scale, style.scale), Quaternionf()))
        }

        return dataPacket()
    }
}