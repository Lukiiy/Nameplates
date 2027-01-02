package me.lukiiy.nameplates

import io.papermc.paper.adventure.PaperAdventure
import me.lukiiy.nameplates.Utils.asNMS
import net.kyori.adventure.text.Component
import net.minecraft.network.chat.numbers.StyledFormat
import net.minecraft.network.protocol.Packet
import net.minecraft.network.protocol.game.ClientGamePacketListener
import net.minecraft.network.protocol.game.ClientboundBundlePacket
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket
import net.minecraft.world.effect.MobEffects
import net.minecraft.world.scores.DisplaySlot
import org.bukkit.GameMode
import org.bukkit.NamespacedKey
import org.bukkit.attribute.Attribute
import org.bukkit.craftbukkit.scoreboard.CraftScoreboard
import org.bukkit.entity.Player
import org.bukkit.scoreboard.Team
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.pow

class NametagManager {
    private data class BakedLine(val priority: Int, val style: Line.Style, val provider: Line.Provider)
    private data class Sent(val text: Component, val style: Line.Style, val height: Float = 0f)
    private data class View(val lines: Map<NamespacedKey, Sent>, val sneaking: Boolean, val riders: List<Int>)

    private class Group(val holder: Player) {
        val anchor = PlateEntity(holder, Line.Type.NAMETAG, true)
        private val entities = HashMap<Pair<NamespacedKey, Line.Type>, PlateEntity>()
        val viewers = HashMap<Player, View>()
        var runs = 0

        fun entity(key: NamespacedKey, type: Line.Type) = entities.getOrPut(key to type) { PlateEntity(holder, type) }
    }

    private val groups = ConcurrentHashMap<Player, Group>()
    private val global = ConcurrentHashMap<NamespacedKey, BakedLine>()
    private val exclusive = ConcurrentHashMap<Player, ConcurrentHashMap<NamespacedKey, BakedLine>>()
    private val overrides = ConcurrentHashMap<Player, List<Component>>()
    private val hidden: MutableSet<Player> = ConcurrentHashMap.newKeySet()
    private val self: MutableSet<Player> = ConcurrentHashMap.newKeySet()

    init {
        val plugin = Nameplates.instance

        global[NamespacedKey(Nameplates.instance, "name")] = BakedLine(0, Line.Style(Line.Type.NAMETAG)) { holder, _ -> holder.teamDisplayName() }
        global[NamespacedKey(plugin, "below_name")] = BakedLine(-1, Line.Style(Line.Type.NAMETAG), ::belowName)

        plugin.server.globalRegionScheduler.runAtFixedRate(plugin, { _ -> refreshAll() }, 1, plugin.updateTicks.coerceAtLeast(1))
    }

    fun register(player: Player) {
        groups[player] = Group(player)
    }

    fun unregister(player: Player) {
        groups.remove(player)?.let {
            synchronized(it) {
                it.viewers.keys.toList().forEach { p -> detach(it, p) }
            }
        }

        groups.values.forEach {
            synchronized(it) {
                detach(it, player)
            }
        }

        exclusive.remove(player)
        overrides.remove(player)
        hidden.remove(player)
        self.remove(player)
    }

    /**
     * Removes a player's nametags from [viewer] and drops its cached state; Resent next update while the viewer still tracks the player
     *
     * @param holder Player/Nametags holder
     * @param viewer Player to reset for.
     */
    fun stateReset(holder: Player, viewer: Player) {
        val group = groups[holder] ?: return

        synchronized(group) {
            detach(group, viewer)
        }
    }

    /**
     * Resend entities next update;
     *
     * @param viewer Player
     */
    fun stateResetViewer(viewer: Player) = groups.values.forEach {
        synchronized(it) {
            detach(it, viewer)
        }
    }

    fun update(holder: Player, sneaking: Boolean = holder.isSneaking) {
        val group = groups[holder] ?: return

        synchronized(group) {
            val range = if (sneaking) 32.0 else 64.0
            val wanted = HashSet(holder.trackedBy)

            if (holder in self) wanted.add(holder)

            group.viewers.keys.filter { it !in wanted }.forEach { detach(group, it) }

            val invisible = holder in hidden || holder.isInvisible || holder.isDead || holder.gameMode == GameMode.SPECTATOR

            group.runs++
            for (viewer in wanted) {
                val far = viewer.world != holder.world || viewer.location.distanceSquared(holder.location) > range * range
                val dim = sneaking || (Nameplates.instance.dimWhileBlind && viewer.asNMS().let { it.hasEffect(MobEffects.BLINDNESS) || it.hasEffect(MobEffects.DARKNESS) })

                render(group, holder, viewer, if (invisible || far) emptyMap() else lines(holder, viewer), dim)
            }
        }
    }

    private fun render(group: Group, holder: Player, viewer: Player, lines: Map<NamespacedKey, Sent>, sneaking: Boolean) {
        val old = group.viewers[viewer]
        val outPacket = ArrayList<Packet<in ClientGamePacketListener>>()
        val ridePacket = ArrayList<Packet<in ClientGamePacketListener>>()
        val shown = LinkedHashMap<NamespacedKey, Sent>()
        val gone = old?.lines?.filter { (key, was) -> lines[key]?.style?.type != was.style.type }.orEmpty()
        val dead = gone.flatMap { (key, was) -> group.entity(key, was.style.type).ids }.toMutableList()
        val hadAnchor = old != null && old.lines.isEmpty()

        if (lines.isEmpty() && !hadAnchor) {
            outPacket.addAll(group.anchor.spawn(0f))
            outPacket.addAll(group.anchor.blank())
        }

        if (lines.isNotEmpty() && hadAnchor) dead.addAll(group.anchor.ids)
        if (dead.isNotEmpty()) outPacket.add(remove(dead))

        val lift = holder.passengers.maxOfOrNull { it.height }?.toFloat() ?: 0f
        var y = Nameplates.instance.verticalOffset.toFloat().coerceAtLeast(.275f) + lift

        for ((key, line) in lines) {
            val isTag = line.style.type == Line.Type.NAMETAG
            val entity = group.entity(key, line.style.type)
            val last = old?.lines?.get(key)?.takeIf { it.style.type == line.style.type }
            val fY = if (isTag) y - .275f else y
            val sent = line.copy(height = fY)

            if (last == null) outPacket.addAll(entity.spawn(fY))
            if (last != sent || old.sneaking != sneaking) outPacket.addAll(entity.data(sent.text, sent.style, fY, sneaking))
            if (last == null) entity.mount()?.let { ridePacket.add(it) }

            shown[key] = sent
            y += .275f * (if (isTag) 1f else line.style.scale)
        }

        val roots = if (shown.isEmpty()) listOf(group.anchor.root) else shown.map { (key, it) -> group.entity(key, it.style.type).root }
        val riders = holder.passengers.map { it.entityId } + roots

        HideNametagPacket.riders(viewer.asNMS().connection.connection.channel)[holder.entityId] = roots.toIntArray()

        if (old?.riders != riders) outPacket.add(PassengerPacketAccessor.build(holder.entityId, riders.toIntArray()))
        outPacket.addAll(ridePacket)

        group.viewers[viewer] = View(shown, sneaking, riders)

        if (outPacket.isNotEmpty()) send(viewer, ClientboundBundlePacket(outPacket))
    }

    private fun remove(ids: List<Int>) = ClientboundRemoveEntitiesPacket(*ids.toIntArray())

    private fun detach(group: Group, viewer: Player) {
        val view = group.viewers.remove(viewer) ?: return
        val ids = view.lines.flatMap { (key, it) -> group.entity(key, it.style.type).ids }

        send(viewer, remove(ids.ifEmpty { group.anchor.ids }))
    }

    private fun lines(holder: Player, viewer: Player): Map<NamespacedKey, Sent> {
        if (!teamVisibility(holder, viewer)) return emptyMap()

        overrides[holder]?.let {
            return it.asReversed().withIndex().associate { (i, text) -> NamespacedKey("nameplates", "override_$i") to Sent(text, Line.Style()) }
        }

        val result = LinkedHashMap<NamespacedKey, Sent>()
        val baked = global + (exclusive[holder] ?: emptyMap())

        baked.entries.sortedWith(compareBy({ it.value.priority }, { it.key.toString() })).forEach {
            (key, line) -> line.provider.line(holder, viewer)?.let { result[key] = Sent(it, line.style) }
        }

        return result
    }

    private fun teamVisibility(holder: Player, viewer: Player): Boolean {
        val team = viewer.scoreboard.getEntryTeam(holder.name) ?: return true
        val same = team.hasEntry(viewer.name)

        return when (team.getOption(Team.Option.NAME_TAG_VISIBILITY)) {
            Team.OptionStatus.ALWAYS -> true
            Team.OptionStatus.NEVER -> false
            Team.OptionStatus.FOR_OTHER_TEAMS -> same
            Team.OptionStatus.FOR_OWN_TEAM -> !same
        }
    }

    private fun send(viewer: Player, packet: Packet<*>) = viewer.asNMS().connection.send(packet)
    private fun updateLater(player: Player) = player.scheduler.run(Nameplates.instance, { _ -> update(player) }, null)

    fun refresh(player: Player) = updateLater(player)
    fun refreshAll() = groups.keys.forEach(::updateLater)

    /**
     * Replaces all of a player's lines.
     *
     * @param player Player
     * @param ordered List of [Component]. 1 per line! Uses default [Line.Style].
     */
    fun setLines(player: Player, ordered: List<Component>?) {
        if (ordered.isNullOrEmpty()) overrides.remove(player) else overrides[player] = ordered

        updateLater(player)
    }

    fun setHidden(player: Player, hide: Boolean) {
        if (hide) hidden.add(player) else hidden.remove(player)

        updateLater(player)
    }

    fun isHidden(player: Player?) = player != null && player in hidden

    fun setSelf(player: Player, toggle: Boolean) {
        if (toggle) self.add(player) else self.remove(player)

        updateLater(player)
    }

    fun isSelf(player: Player?) = player != null && player in self

    /**
     * Set/add a line globally.
     * Applies next update!
     *
     * @param key A identification key for the line
     * @param priority Priority, that can define its layer
     * @param style Style
     * @param provider Provider for the line's content
     */
    fun set(key: NamespacedKey, priority: Int, style: Line.Style = Line.Style(), provider: Line.Provider) {
        global[key] = BakedLine(priority, style, provider)
    }

    /**
     * Set/add a line for a given player (exclusively).
     * Same key overrides global.
     *
     * @param holder Player
     * @param key A identification key for the line
     * @param priority Priority, that can define its layer
     * @param style Style
     * @param provider Provider for the line's content
     */
    fun set(holder: Player, key: NamespacedKey, priority: Int, style: Line.Style = Line.Style(), provider: Line.Provider) {
        exclusive.computeIfAbsent(holder) { ConcurrentHashMap() }[key] = BakedLine(priority, style, provider)

        updateLater(holder)
    }

    /**
     * Remove a global line by its namespaced key
     */
    fun remove(key: NamespacedKey) {
        global.remove(key)
    }

    /**
     * Removes a player's exclusive line from a given [key]. Global lines stay!!
     *
     * @param holder Player
     * @param key Namespaced key that identifies the line
     * */
    fun remove(holder: Player, key: NamespacedKey) {
        exclusive[holder]?.remove(key)
        updateLater(holder)
    }

    /**
     * Clear all lines that come from one specific namespace
     */
    fun clearNamespace(key: String) {
        global.keys.removeIf { it.namespace == key }
        exclusive.values.forEach { a -> a.keys.removeIf { it.namespace == key } }
    }

    private fun belowName(holder: Player, viewer: Player): Component? {
        val board = (viewer.scoreboard as CraftScoreboard).handle
        val below = board.getDisplayObjective(DisplaySlot.BELOW_NAME) ?: return null

        if (holder.world != viewer.world || holder.location.distanceSquared(viewer.location) > (holder.getAttribute(Attribute.BELOW_NAME_DISTANCE)?.value ?: 10.0).pow(2)) return null

        val format = below.numberFormatOrDefault(StyledFormat.NO_STYLE)
        val value = board.getPlayerScoreInfo(holder.asNMS(), below)?.formatValue(format) ?: format.format(0)

        return Component.empty().append(PaperAdventure.asAdventure(value)).appendSpace().append(PaperAdventure.asAdventure(below.displayName))
    }
}