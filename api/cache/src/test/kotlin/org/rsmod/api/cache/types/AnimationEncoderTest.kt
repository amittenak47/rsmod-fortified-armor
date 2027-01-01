package org.rsmod.api.cache.types

import io.netty.buffer.ByteBuf
import io.netty.buffer.ByteBufUtil
import io.netty.buffer.Unpooled
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.rsmod.api.cache.types.anim.AnimBase
import org.rsmod.api.cache.types.anim.AnimFrame
import org.rsmod.api.cache.types.seq.SeqTypeDecoder
import org.rsmod.api.cache.types.seq.SeqTypeEncoder
import org.rsmod.api.cache.types.spot.SpotanimTypeDecoder
import org.rsmod.api.cache.types.spot.SpotanimTypeEncoder
import org.rsmod.api.cache.util.encodeConfig
import org.rsmod.game.type.seq.PostanimMove
import org.rsmod.game.type.seq.PreanimMove
import org.rsmod.game.type.seq.SeqFrameSound
import org.rsmod.game.type.seq.SeqTypeBuilder
import org.rsmod.game.type.seq.UnpackedSeqType
import org.rsmod.game.type.spot.SpotanimTypeBuilder
import org.rsmod.game.type.spot.UnpackedSpotanimType
import org.rsmod.game.type.util.CompactableIntArray

/** The bytes are written out by hand here, in the order in which the client reads them. */
class AnimationEncoderTest {
    @Test
    fun `a base has the types first, then how many labels there are, and then the labels`() {
        val base =
            AnimBase(
                listOf(
                    AnimBase.Joint(AnimBase.PIVOT, listOf(4, 200)),
                    AnimBase.Joint(AnimBase.TURN, listOf(4)),
                    AnimBase.Joint(AnimBase.MOVE, emptyList()),
                )
            )
        val data = bytes { AnimBase.encode(base, it) }
        assertEquals("03" + "000201" + "020100" + "04c8" + "04", hex(data))
        assertEquals(base, AnimBase.decode(data))
        assertFalse(data.isReadable)
    }

    @Test
    fun `a frame has a byte for each joint, and then only the numbers that are needed`() {
        val frame =
            AnimFrame(
                base = 2465,
                listOf(
                    AnimFrame.Change(),
                    AnimFrame.Change(y = -64),
                    AnimFrame.Change(x = 63, y = 64, z = -16_384),
                ),
            )
        val data = bytes { AnimFrame.encode(frame, it) }
        assertEquals("09a1" + "03" + "000207" + "00" + "7f" + "c040" + "8000", hex(data))
        assertEquals(frame, AnimFrame.decode(data))
        assertFalse(data.isReadable)
    }

    @Test
    fun `numbers that do not fit are refused`() {
        val tooFar = AnimFrame(0, listOf(AnimFrame.Change(x = 16_384)))
        assertThrows<IllegalArgumentException> { bytes { AnimFrame.encode(tooFar, it) } }
        val noLabel = AnimBase(listOf(AnimBase.Joint(AnimBase.MOVE, listOf(256))))
        assertThrows<IllegalArgumentException> { bytes { AnimBase.encode(noLabel, it) } }
    }

    @Test
    fun `a seq has the length, the file and the group of its frames`() {
        val type =
            SeqTypeBuilder("test")
                .apply {
                    delay = shortArrayOf(1, 2)
                    frameGroup = shortArrayOf(7, 8)
                    frameIndex = shortArrayOf(13_217, 13_217)
                }
                .build(1)
        val data = bytes { it.encodeConfig { SeqTypeEncoder.encodeJs5(type, this) } }
        assertEquals("01" + "0002" + "00010002" + "00070008" + "33a133a1" + "00", hex(data))
        assertEquals(type, decodeSeq(data))
    }

    @Test
    fun `everything else in a seq survives as well`() {
        val type =
            SeqTypeBuilder("test")
                .apply {
                    delay = shortArrayOf(1)
                    frameGroup = shortArrayOf(-1)
                    frameIndex = shortArrayOf(2)
                    loops = 3
                    walkMerge = intArrayOf(4, 255, 9_999_999)
                    stretches = true
                    priority = 6
                    replaceHeldLeft = 0
                    replaceHeldRight = 40_000
                    maxLoops = 1
                    preanimMove = PreanimMove.entries.last()
                    postanimMove = PostanimMove.entries.last()
                    duplicateBehaviour = 1
                    iframeGroup = shortArrayOf(5)
                    iframeIndex = shortArrayOf(6)
                    keyframeSet = 123_456_789
                    mayaAnimationSounds =
                        mapOf(
                            9 to SeqFrameSound(type = 2000, weight = 1, loops = 2, 3, size = 4),
                            0 to SeqFrameSound(type = 1, weight = 0, loops = 1, 0, size = 0),
                        )
                    keyframeRangeStart = 0
                    keyframeRangeEnd = 70
                    keyframeWalkMerge = BooleanArray(256) { it == 0 || it == 255 }
                    debugName = "name"
                    crossWorldSound = true
                }
                .build(1)
        val decoded = decodeSeq(bytes { it.encodeConfig { SeqTypeEncoder.encodeJs5(type, this) } })
        assertEquals(type, decoded)
        assertEquals(type.debugName, decoded.debugName)
    }

    @Test
    fun `a spotanim has its model, animation, size and colours`() {
        val type =
            SpotanimTypeBuilder("test")
                .apply {
                    model = 65_000
                    anim = 12_528
                    resizeH = 16
                    resizeV = 17
                    recolS = CompactableIntArray(1, 2)
                    recolD = CompactableIntArray(3, 50_000)
                }
                .build(1)
        val data = bytes { it.encodeConfig { SpotanimTypeEncoder.encodeJs5(type, this) } }
        val expected = "01fde8" + "0230f0" + "040010" + "050011" + "2802" + "00010003" + "0002c350"
        assertEquals(expected + "00", hex(data))
        assertEquals(type, decodeSpotanim(data))
    }

    @Test
    fun `everything else in a spotanim survives as well`() {
        val type =
            SpotanimTypeBuilder("test")
                .apply {
                    model = 0
                    rotation = 270
                    ambient = 255
                    contrast = 1
                    debugName = "name"
                    retexS = CompactableIntArray(40)
                    retexD = CompactableIntArray(41)
                }
                .build(1)
        val data = bytes { it.encodeConfig { SpotanimTypeEncoder.encodeJs5(type, this) } }
        assertEquals(type, decodeSpotanim(data))
    }

    private fun bytes(encode: (ByteBuf) -> Unit): ByteBuf = Unpooled.buffer().also(encode)

    private fun hex(data: ByteBuf): String = ByteBufUtil.hexDump(data)

    private fun decodeSeq(data: ByteBuf): UnpackedSeqType =
        SeqTypeDecoder.decode(data).apply { internal = "test" }.build(1)

    private fun decodeSpotanim(data: ByteBuf): UnpackedSpotanimType {
        val builder = SpotanimTypeBuilder("test")
        while (true) {
            val code = data.readUnsignedByte().toInt()
            if (code == 0) {
                return builder.build(1)
            }
            SpotanimTypeDecoder.decode(builder, data, code)
        }
    }
}
