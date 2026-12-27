package me.lukiiy.nameplates

import com.mojang.math.Transformation
import io.papermc.paper.adventure.PaperAdventure
import me.lukiiy.nameplates.Utils.asNMS
import net.kyori.adventure.text.Component
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket
import net.minecraft.world.entity.Display
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.EntityTypes
import net.minecraft.world.entity.Interaction
import net.minecraft.world.phys.Vec3
import org.bukkit.entity.Player
import org.joml.Quaternionf
import org.joml.Vector3f

class PlateEntity(private val holder: Player, private val type: Line.Type, bare: Boolean = false) {
    private val level = holder.asNMS().level()
    private val base = Interaction(EntityTypes.INTERACTION, level).apply {
        width = 0f
        height = 0f
        isInvisible = true
    }

    private val display = if (bare) null else Display.TextDisplay(EntityTypes.TEXT_DISPLAY, level).apply {
        billboardConstraints = Display.BillboardConstraints.CENTER
        entityData.set(Display.TextDisplay.DATA_LINE_WIDTH_ID, 10_000)
    }

    val root
        get() = base.id

    val ids
        get() = listOfNotNull(base.id, display?.id)

    fun spawn(height: Float): List<ClientboundAddEntityPacket> {
        val seat = holder.asNMS().getPassengerRidingPosition(base)

        return listOfNotNull(base, display).map {
            val y = if (it === display) seat.y + height else seat.y

            ClientboundAddEntityPacket(it.id, it.uuid, seat.x, y, seat.z, 0f, 0f, it.type, 0, Vec3.ZERO, 0.0)
        }
    }

    fun mount() = display?.let { PassengerPacketAccessor.build(base.id, intArrayOf(it.id)) }
    fun blank() = listOf(data(base))

    fun data(text: Component, style: Line.Style, height: Float, sneaking: Boolean): List<ClientboundSetEntityDataPacket> {
        val vanilla = PaperAdventure.asVanilla(text)
        val tag = type == Line.Type.NAMETAG
        val flags = (if (style.shadow) 1 else 0) or (if (style.seeThrough && !sneaking) 2 else 0)

        base.height = height

        display!!.apply {
            customName = if (tag) vanilla else null
            isCustomNameVisible = tag
            isShiftKeyDown = tag && sneaking
            this.text = if (tag) net.minecraft.network.chat.Component.empty() else vanilla
            this.textOpacity = if (sneaking) 0x59 else -1
            this.flags = flags.toByte()
            entityData.set(Display.TextDisplay.DATA_BACKGROUND_COLOR_ID, if (tag) 0 else style.background)
            setTransformation(Transformation(Vector3f(), Quaternionf(), Vector3f(style.scale, style.scale, style.scale), Quaternionf()))
        }

        return listOf(data(base), data(display))
    }

    private fun data(e: Entity) = ClientboundSetEntityDataPacket(e.id, e.entityData.packAll())
}