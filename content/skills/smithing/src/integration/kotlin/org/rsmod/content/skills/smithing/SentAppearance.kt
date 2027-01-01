package org.rsmod.content.skills.smithing

import io.netty.buffer.ByteBuf
import io.netty.buffer.ByteBufAllocator
import io.netty.buffer.Unpooled
import net.rsprot.compression.provider.HuffmanCodecProvider
import net.rsprot.protocol.api.NetworkService
import net.rsprot.protocol.api.Session
import net.rsprot.protocol.common.client.OldSchoolClientType
import net.rsprot.protocol.game.outgoing.info.playerinfo.PlayerAvatarExtendedInfo
import net.rsprot.protocol.game.outgoing.map.util.XteaProvider
import org.rsmod.api.net.rsprot.RspCycle
import org.rsmod.api.registry.region.RegionRegistry
import org.rsmod.game.client.ClientCycle
import org.rsmod.game.entity.Player
import org.rsmod.game.type.obj.ObjTypeList
import org.rsmod.game.type.obj.Wearpos

/**
 * What the game client is told about the way a player looks.
 *
 * @property objs the ids of everything that is worn and that can be seen.
 * @property textures what the client has to use instead of the textures in the list of an obj, by
 *   their place in that list. The client resets an obj that is not in here.
 */
internal data class SentAppearance(
    val objs: Map<Wearpos, Int>,
    val textures: Map<Wearpos, Map<Int, Int>>,
) {
    companion object {
        private const val SLOTS = 12

        private const val FIRST_OBJ = 2_048

        private const val COLOURS = 1

        private const val TEXTURES = 2

        private const val NO_INDEX = 15

        /** Reads the same bytes in the same order as the client. */
        fun read(buf: ByteBuf): SentAppearance {
            check(buf.readUnsignedByte().toInt() == buf.readableBytes())
            buf.skipBytes(3) // Body type and the two icons.
            val worn = List(SLOTS) { readSlot(buf) }
            repeat(SLOTS) { readSlot(buf) } // The body without anything on it.
            buf.skipBytes(5) // Colours of the body.
            buf.skipBytes(7 * Short.SIZE_BYTES) // Animations.
            while (buf.readByte() != 0.toByte()) {
                continue // The name.
            }
            buf.skipBytes(4) // Levels, and if the player is hidden.

            val changed = buf.readUnsignedShort()
            val slots = (0 until SLOTS).filter { changed and (1 shl SLOTS - it) != 0 }
            return SentAppearance(
                objs =
                    worn
                        .withIndex()
                        .filter { it.value >= FIRST_OBJ }
                        .associate { (slot, id) -> wearpos(slot) to id - FIRST_OBJ },
                textures = slots.associate { wearpos(it) to readTextures(buf) },
            )
        }

        private fun wearpos(slot: Int): Wearpos = checkNotNull(Wearpos[slot])

        private fun readSlot(buf: ByteBuf): Int {
            val high = buf.readUnsignedByte().toInt()
            return if (high == 0) 0 else (high shl 8) or buf.readUnsignedByte().toInt()
        }

        private fun readTextures(buf: ByteBuf): Map<Int, Int> {
            val flags = buf.readUnsignedByte().toInt()
            check(flags and TEXTURES.inv() == 0) { "Only textures are expected: $flags" }
            val indices = if (flags == TEXTURES) buf.readUnsignedByte().toInt() else 0xFF
            return listOf(indices and 0xF, indices shr 4)
                .filter { it != NO_INDEX }
                .associateWith { buf.readUnsignedShort() }
        }
    }
}

/**
 * Lets the server update the looks of a player in every tick, in the same way as with a real
 * client, but without a connection. This player can not go far, as a new part of the map would have
 * to be sent.
 */
internal class AppearanceClientCycle(
    slot: Int,
    private val service: NetworkService<Player>,
    xtea: XteaProvider,
    objTypes: ObjTypeList,
    regions: RegionRegistry,
) : ClientCycle {
    private val playerInfo = service.playerInfoProtocol.alloc(slot, OldSchoolClientType.DESKTOP)
    private val npcInfo = service.npcInfoProtocol.alloc(slot, OldSchoolClientType.DESKTOP)
    private val cycle = RspCycle(closedSession(), playerInfo, npcInfo, xtea, objTypes, regions)

    override fun update(player: Player) = cycle.update(player)

    override fun flush(player: Player) = cycle.release()

    override fun release() = cycle.release()

    /** The part of the message about all players that says what this player looks like. */
    fun appearance(): SentAppearance {
        val blocks = read<PlayerAvatarExtendedInfo>(playerInfo.avatar.extendedInfo, "blocks")
        val appearance = read(blocks.javaClass, blocks, "appearance")
        val encoder = Class.forName(ENCODER).getConstructor().newInstance()
        val types = listOf(ByteBufAllocator::class.java, HuffmanCodecProvider::class.java)
        val encode =
            encoder.javaClass.methods.single {
                it.parameterTypes.toList() == types + appearance.javaClass
            }
        val huffman = service.huffmanCodecProvider
        val buf = encode.invoke(encoder, Unpooled.EMPTY_BUFFER.alloc(), huffman, appearance)
        buf as ByteBuf
        return SentAppearance.read(buf).also { buf.release() }
    }

    private companion object {
        /** The library does not let other modules use this, or the values that it encodes. */
        private const val ENCODER =
            "net.rsprot.protocol.game.outgoing.codec.playerinfo.extendedinfo." +
                "PlayerAppearanceEncoder"

        private inline fun <reified T : Any> read(from: T, field: String): Any =
            read(T::class.java, from, field)

        private fun read(type: Class<*>, from: Any, field: String): Any =
            type.getDeclaredField(field).apply { isAccessible = true }.get(from)

        /** Messages can only be sent with a network connection, and that is not needed here. */
        private fun closedSession(): Session<Player> {
            val unsafe = read(sun.misc.Unsafe::class.java, Unit, "theUnsafe") as sun.misc.Unsafe
            @Suppress("UNCHECKED_CAST")
            return unsafe.allocateInstance(Session::class.java) as Session<Player>
        }
    }
}
