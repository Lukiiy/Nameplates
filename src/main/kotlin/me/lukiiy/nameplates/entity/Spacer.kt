package me.lukiiy.nameplates.entity

import me.lukiiy.nameplates.Utils.asNMS
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket
import net.minecraft.world.entity.EntityTypes
import net.minecraft.world.entity.Interaction
import org.bukkit.entity.Player

class Spacer(owner: Player) : PlatePart(owner) {
    override val entity = Interaction(EntityTypes.INTERACTION, owner.asNMS().level()).also { it.width = 0f }

    fun data(height: Float): ClientboundSetEntityDataPacket {
        entity.height = height

        return dataPacket()
    }
}