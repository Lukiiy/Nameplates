package me.lukiiy.nameplates

import io.netty.channel.ChannelHandlerContext
import io.netty.channel.ChannelOutboundHandlerAdapter
import io.netty.channel.ChannelPromise
import io.papermc.paper.network.ChannelInitializeListenerHolder
import net.kyori.adventure.key.Key
import net.minecraft.network.protocol.Packet
import net.minecraft.network.protocol.game.ClientGamePacketListener
import net.minecraft.network.protocol.game.ClientboundBundlePacket
import net.minecraft.network.protocol.game.ClientboundSetPlayerTeamPacket
import net.minecraft.world.scores.Team
import java.util.Optional

object HideNametagPacket : ChannelOutboundHandlerAdapter() {
    private val key = Key.key("nameplates", "hide")
    private val constructor = ClientboundSetPlayerTeamPacket::class.java.getDeclaredConstructor(String::class.java, Int::class.javaPrimitiveType, Optional::class.java, Collection::class.java).apply { isAccessible = true }

    fun hook() = ChannelInitializeListenerHolder.addListener(key) {
        it.pipeline().addBefore("packet_handler", "nameplates_hide", HideNametagPacket)
    }

    fun unhook() {
        ChannelInitializeListenerHolder.removeListener(key)
    }

    override fun isSharable() = true

    override fun write(ctx: ChannelHandlerContext?, msg: Any?, promise: ChannelPromise?) {
        if (msg == null) return

        val out = if (msg is ClientboundBundlePacket) ClientboundBundlePacket(msg.subPackets().map { rewrite(it) as Packet<in ClientGamePacketListener> }) else rewrite(msg) // crazy

        ctx?.write(out, promise)
    }

    private fun rewrite(msg: Any): Any {
        if (msg !is ClientboundSetPlayerTeamPacket) return msg
        val old = msg.parameters.orElse(null) ?: return msg

        val params = ClientboundSetPlayerTeamPacket.Parameters(old.displayName(), old.playerPrefix(), old.playerSuffix(), Team.Visibility.NEVER, old.collisionRule(), old.color(), old.options())

        return constructor.newInstance(msg.name, if (msg.teamAction == ClientboundSetPlayerTeamPacket.Action.ADD) 0 else 2, Optional.of(params), msg.players)
    }
}