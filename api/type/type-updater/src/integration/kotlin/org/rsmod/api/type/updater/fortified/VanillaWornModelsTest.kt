package org.rsmod.api.type.updater.fortified

import java.nio.file.Path
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.openrs2.cache.Cache
import org.rsmod.api.cache.Js5Archives
import org.rsmod.api.cache.types.obj.ObjTypeDecoder
import org.rsmod.game.type.obj.FortifiedObjs
import org.rsmod.game.type.obj.Wearpos

/** Reads the files of the real game. They are not a part of this project. */
class VanillaWornModelsTest {
    private val cachePath = Path.of(".data", "cache", "vanilla")

    @Test
    fun `every worn model of all armor is the same after it is written and read`() {
        Cache.open(cachePath).use { cache ->
            val armor =
                ObjTypeDecoder.decodeAll(cache).values.filter {
                    Wearpos[it.wearpos1] in FortifiedObjs.armorWearpos
                }
            val ids =
                armor
                    .flatMap {
                        val man = listOf(it.manwear, it.manwear2, it.manwear3)
                        man + listOf(it.womanwear, it.womanwear2, it.womanwear3)
                    }
                    .filter { it != -1 }
                    .toSortedSet()
            assertTrue(ids.size > 2_500) { "Only ${ids.size} models." }

            val different =
                ids.filter { id ->
                    val buf = cache.read(Js5Archives.MODELS, id, file = 0)
                    val data = ByteArray(buf.readableBytes()).also(buf::readBytes)
                    buf.release()
                    val model = WornModelDecoder.decode(data)
                    WornModelDecoder.decode(WornModelEncoder.encode(model)) != model
                }
            assertEquals(emptyList<Int>(), different)
        }
    }
}
