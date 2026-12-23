package me.lukiiy.nameplates.entity

import net.minecraft.network.protocol.game.ClientboundAddEntityPacket
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket
import net.minecraft.world.entity.Entity
import org.bukkit.entity.Player

abstract class PlatePart(private val owner: Player) {
    protected abstract val entity: Entity
    val id
        get() = entity.id

    fun spawnPacket(): ClientboundAddEntityPacket {
        entity.setPos(owner.x, owner.y, owner.z)

        return ClientboundAddEntityPacket(entity, 0, entity.blockPosition())
    }

    fun dataPacket() = ClientboundSetEntityDataPacket(id, entity.entityData.packAll())
}