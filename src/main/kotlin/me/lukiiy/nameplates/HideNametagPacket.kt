package me.lukiiy.nameplates

import io.netty.channel.Channel
import io.netty.channel.ChannelHandlerContext
import io.netty.channel.ChannelOutboundHandlerAdapter
import io.netty.channel.ChannelPromise
import io.netty.util.AttributeKey
import io.papermc.paper.network.ChannelInitializeListenerHolder
import net.kyori.adventure.key.Key
import net.minecraft.network.protocol.Packet
import net.minecraft.network.protocol.game.ClientGamePacketListener
import net.minecraft.network.protocol.game.ClientboundBundlePacket
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket
import net.minecraft.network.protocol.game.ClientboundSetPlayerTeamPacket
import net.minecraft.world.scores.Team
import java.util.Optional
import java.util.concurrent.ConcurrentHashMap

object HideNametagPacket : ChannelOutboundHandlerAdapter() {
    private val key = Key.key("nameplates", "hide")
    private val constructor = ClientboundSetPlayerTeamPacket::class.java.getDeclaredConstructor(String::class.java, Int::class.javaPrimitiveType, Optional::class.java, Collection::class.java).apply { isAccessible = true }
    private val RIDERS = AttributeKey.valueOf<MutableMap<Int, IntArray>>("nameplates_ride")

    fun hook() = ChannelInitializeListenerHolder.addListener(key) {
        it.pipeline().addBefore("packet_handler", "nameplates_hide", HideNametagPacket)
    }

    fun unhook() {
        ChannelInitializeListenerHolder.removeListener(key)
    }

    override fun isSharable() = true

    override fun write(ctx: ChannelHandlerContext?, msg: Any?, promise: ChannelPromise?) {
        if (msg == null || ctx?.channel() == null) return

        val out = if (msg is ClientboundBundlePacket) ClientboundBundlePacket(msg.subPackets().map { rewrite(it, ctx.channel()) as Packet<in ClientGamePacketListener> }) else rewrite(msg, ctx.channel()) // crazy

        ctx.write(out, promise)
    }

    fun riders(channel: Channel): MutableMap<Int, IntArray> {
        channel.attr(RIDERS).setIfAbsent(ConcurrentHashMap())

        return channel.attr(RIDERS).get()
    }

    private fun rewrite(msg: Any, channel: Channel): Any { // todo
        if (msg is ClientboundSetPassengersPacket) {
            val ours = riders(channel)[msg.vehicle] ?: return msg
            val everything = msg.passengers.filter { it !in ours } + ours.toList()

            return PassengerPacketAccessor.build(msg.vehicle, everything.toIntArray())
        }

        if (msg !is ClientboundSetPlayerTeamPacket) return msg
        val old = msg.parameters.orElse(null) ?: return msg

        val params = ClientboundSetPlayerTeamPacket.Parameters(old.displayName(), old.playerPrefix(), old.playerSuffix(), Team.Visibility.NEVER, old.collisionRule(), old.color(), old.options())

        return constructor.newInstance(msg.name, if (msg.teamAction == ClientboundSetPlayerTeamPacket.Action.ADD) 0 else 2, Optional.of(params), msg.players)
    }
}