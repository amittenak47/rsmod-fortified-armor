@file:OptIn(UncheckedType::class)

package org.rsmod.game.type.obj

import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode
import org.rsmod.game.inv.InvObj
import org.rsmod.game.type.obj.FortifiedTextures.Fabric
import org.rsmod.game.type.util.ParamMap
import org.rsmod.game.type.util.UncheckedType

/** The copies are the same for the whole server, so these tests have to run one after another. */
@Execution(ExecutionMode.SAME_THREAD)
class FortifiedObjsTest {
    @AfterEach
    fun unload() {
        FortifiedObjs.load(emptyList())
    }

    @Test
    fun `every number of plates has an id of its own, and all of them lead back`() {
        FortifiedObjs.load(armor + copies(armor))
        val ids =
            armor.flatMap { type ->
                assertEquals(type.id, FortifiedObjs.clientId(type.id, vars = 0))
                plates.mapIndexed { index, vars ->
                    val id = FortifiedObjs.clientId(type.id, vars)
                    assertEquals(type.id, FortifiedObjs.serverId(id))
                    assertEquals(index + 1, FortifiedObjs.plates(vars))
                    id
                }
            }
        assertEquals((45_000..45_002) + (45_006..45_008) + (45_012..45_014), ids)
    }

    @Test
    fun `it does not matter which of the three places the plates are in`() {
        FortifiedObjs.load(armor + copies(armor))
        for (bits in FortifiedObjs.plateBits) {
            for (plate in 1..15) {
                assertEquals(45_000, FortifiedObjs.clientId(HELMET, plate shl bits.first))
            }
        }
        // The other bits belong to something else.
        val others =
            FortifiedObjs.plateBits.fold(-1) { vars, bits -> vars and (15 shl bits.first).inv() }
        assertEquals(HELMET, FortifiedObjs.clientId(HELMET, others))
    }

    @Test
    fun `the client only gets a look together with a copy`() {
        val ranged = armor.map { it.copy(paramMap = ParamMap(mapOf(RANGED_ATTACK to 5))) }
        val woven = FortifiedObjs.wovenBits.sumOf { 1 shl it.first }
        // An enchanted mithril plate, which is the eighth kind, and then an iron one.
        val (first, second) = FortifiedObjs.plateBits
        val vars = (8 shl first.first) or (1 shl second.first)
        val solid = FortifiedLook(2, metal = 2, isEnchanted = true, isBlighted = false, false)

        fun look(vars: Int): FortifiedLook? {
            val look = FortifiedObjs.clientLook(InvObj(HELMET, 1, vars))
            assertEquals(look != null, FortifiedObjs.clientId(HELMET, vars) != HELMET)
            return look
        }

        // There are no copies yet, so the client would not know what to do with it.
        assertEquals(null, look(vars))
        FortifiedObjs.load(ranged + copies(ranged))
        assertEquals(null, look(vars = 0))
        assertEquals(solid, look(vars))
        assertEquals(solid.copy(isWoven = true), look(vars or woven))
        // The client has no copies of melee armor for metal fabric, and shows plates instead.
        FortifiedObjs.load(armor + copies(armor))
        assertEquals(solid, look(vars or woven))
    }

    @Test
    fun `metal fabric has copies of its own on ranged and magic armor`() {
        val types = armor.map { it.copy(paramMap = ParamMap(mapOf(RANGED_ATTACK to 5))) }
        val woven = FortifiedObjs.wovenBits.sumOf { 1 shl it.first }
        FortifiedObjs.load(types + copies(types))
        for ((index, vars) in plates.withIndex()) {
            assertEquals(45_000 + index, FortifiedObjs.clientId(HELMET, vars))
            val id = FortifiedObjs.clientId(HELMET, vars or woven)
            assertEquals(45_003 + index, id)
            assertEquals(HELMET, FortifiedObjs.serverId(id))
        }
        // The first one decides.
        val mixed = plates.last() or (1 shl FortifiedObjs.wovenBits[1].first)
        assertEquals(45_002, FortifiedObjs.clientId(HELMET, mixed))

        // It does not fit on melee armor, and there are no copies for it.
        FortifiedObjs.load(armor + copies(armor))
        assertEquals(45_000, FortifiedObjs.clientId(HELMET, plates.first() or woven))
        assertEquals(45_003, FortifiedObjs.serverId(45_003))
    }

    @Test
    fun `the first plate decides what it looks like`() {
        assertEquals(null, FortifiedLook.of(0))
        assertEquals(null, FortifiedLook.of(0xffff))
        val runiteBlighted = (15 shl 19) or (1 shl 23)
        assertEquals(FortifiedLook(2, 4, false, true, false), FortifiedLook.of(runiteBlighted))
        val steelEnchanted = (7 shl 19) or (1 shl 16)
        assertEquals(FortifiedLook(1, 1, true, false, true), FortifiedLook.of(steelEnchanted))
    }

    @Test
    fun `all looks have textures of their own`() {
        val looks = allLooks()
        val pairs =
            looks.associateWith { FortifiedTextures.first(it) to FortifiedTextures.second(it) }
        // Every number that is stored for a plate looks different, and so does metal fabric.
        assertEquals(30, looks.size)
        assertEquals(30, pairs.values.toSet().size)
        val first = pairs.values.map { it.first }.toSet()
        val second = pairs.values.map { it.second }.toSet()
        assertEquals(emptySet<Int>(), first intersect second)
        // None of them is drawn for nothing.
        assertEquals(FortifiedTextures.ids.toSet(), first + second)
        assertEquals(10 + 10 + 5 + 15 + 15, FortifiedTextures.ids.count())
        // RuneLite can not move a texture with a higher id, and has to do that with the threads.
        assertTrue(FortifiedTextures.ids.last <= 255)
    }

    @Test
    fun `plates have metal and studs, and metal fabric has edges and threads`() {
        // All of them are mithril.
        fun first(vararg kind: Kind) = FortifiedTextures.first(look(metal = 2, *kind))
        fun second(vararg kind: Kind) = FortifiedTextures.second(look(metal = 2, *kind))

        assertEquals(FortifiedTextures.metal(2, isBlighted = false), first())
        assertEquals(FortifiedTextures.metalStuds(2, isBlighted = false), second())
        // Only the studs of an enchanted plate look different.
        assertEquals(first(), first(Kind.Enchanted))
        assertEquals(FortifiedTextures.gemStuds(2), second(Kind.Enchanted))
        assertEquals(FortifiedTextures.metal(2, isBlighted = true), first(Kind.Blighted))
        assertEquals(FortifiedTextures.metalStuds(2, isBlighted = true), second(Kind.Blighted))

        // The light runs along all threads, so both textures are different for these.
        val fabrics =
            mapOf(
                Fabric.Normal to emptyArray(),
                Fabric.Enchanted to arrayOf(Kind.Enchanted),
                Fabric.Blighted to arrayOf(Kind.Blighted),
            )
        for ((fabric, kind) in fabrics) {
            assertEquals(FortifiedTextures.edge(2, fabric), first(Kind.Woven, *kind))
            assertEquals(FortifiedTextures.thread(2, fabric), second(Kind.Woven, *kind))
        }
    }

    @Test
    fun `the textures in the models are the ones of normal iron`() {
        val solid = look(metal = 0)
        assertEquals(FortifiedTextures.MAIN, FortifiedTextures.first(solid))
        assertEquals(FortifiedTextures.STUDS, FortifiedTextures.second(solid))
        val woven = look(metal = 0, Kind.Woven)
        assertEquals(FortifiedTextures.EDGES, FortifiedTextures.first(woven))
        assertEquals(FortifiedTextures.THREAD, FortifiedTextures.second(woven))
    }

    @Test
    fun `there are no textures for a metal that does not exist`() {
        for (metal in listOf(-1, FortifiedLook.METALS)) {
            assertThrows<IllegalArgumentException> { FortifiedTextures.metal(metal, false) }
            assertThrows<IllegalArgumentException> { FortifiedTextures.metalStuds(metal, true) }
            assertThrows<IllegalArgumentException> { FortifiedTextures.gemStuds(metal) }
            assertThrows<IllegalArgumentException> { FortifiedTextures.edge(metal, Fabric.Normal) }
            assertThrows<IllegalArgumentException> {
                FortifiedTextures.thread(metal, Fabric.Blighted)
            }
        }
    }

    @Test
    fun `the highest attack bonus decides the style`() {
        fun style(vararg bonuses: Pair<Int, Int>) =
            ArmorStyle.of(armor.first().copy(paramMap = ParamMap(mapOf(*bonuses))))
        assertEquals(ArmorStyle.Melee, style(5 to 80))
        assertEquals(ArmorStyle.Melee, style(0 to 5, 3 to -10, 4 to 2))
        assertEquals(ArmorStyle.Melee, style(0 to 5, 4 to 5))
        assertEquals(ArmorStyle.Magic, style(3 to 4, 5 to 20))
        assertEquals(ArmorStyle.Ranged, style(3 to -15, 4 to 30))
    }

    @Test
    fun `ids that are not copies never change, whatever the client sends`() {
        FortifiedObjs.load(armor + copies(armor))
        val ids = listOf(-1, 0, 6512, 44_999, 45_009, 65_535, Int.MIN_VALUE, Int.MAX_VALUE)
        for (id in ids + (60_000..60_029) + armor.map { it.id }) {
            assertEquals(id, FortifiedObjs.serverId(id))
        }
        for (id in ids) {
            assertEquals(id, FortifiedObjs.clientId(id, plates.last()))
        }
    }

    @Test
    fun `nothing changes without copies in the cache`() {
        for (types in listOf(emptyList(), armor)) {
            FortifiedObjs.load(types)
            assertEquals(emptySet<Int>(), FortifiedObjs.armorIds)
            assertEquals(HELMET, FortifiedObjs.clientId(HELMET, plates.last()))
            assertEquals(45_000, FortifiedObjs.serverId(45_000))
            val obj = InvObj(HELMET, 1, plates.last())
            assertEquals("Rune helm", FortifiedObjs.name(obj, armor.first()))
        }
    }

    @Test
    fun `armor keeps its normal id if the cache has the wrong copies of it`() {
        val copies = copies(armor)
        val wrong =
            listOf(
                copies.filter { it.id != 45_001 },
                copies.map { if (it.id == 45_001) it.copy(name = "Something else (f)") else it },
                copies.map { if (it.id == 45_001) it.copy(model = 5) else it },
                copies.map { if (it.id == 45_001) it.copy(wearpos1 = Wearpos.Feet.slot) else it },
            )
        for (types in wrong) {
            FortifiedObjs.load(armor + types)
            assertEquals(HELMET, FortifiedObjs.clientId(HELMET, plates.first()))
            assertEquals(45_001, FortifiedObjs.serverId(45_001))
            assertEquals(45_006, FortifiedObjs.clientId(BODY, plates.first()))
        }
    }

    @Test
    fun `weapons with the same bits, defenders and nameless objs are not armor`() {
        val others =
            listOf(
                type(1, "Toxic blowpipe", Wearpos.RightHand),
                type(2, "Rune defender", Wearpos.LeftHand, category = 494),
                type(3, "null", Wearpos.Torso),
                type(4, " ", Wearpos.Torso),
                type(5, "Coins", null),
                type(6, "Cape", Wearpos.Back),
                type(7, "Pink elegant shirt", Wearpos.Torso).copy(paramMap = null),
            )
        assertTrue(others.none(FortifiedObjs::isArmor))
        assertTrue(armor.all(FortifiedObjs::isArmor))

        FortifiedObjs.load(others + armor + copies(armor))
        assertEquals(armor.map { it.id }.toSet(), FortifiedObjs.armorIds)
        for (type in others) {
            assertEquals(type.id, FortifiedObjs.clientId(type.id, plates.last()))
        }
    }

    @Test
    fun `a copy is never called the same as another obj`() {
        val normal = setOf("Masori body", "Masori body (f)", "Rune platebody")
        assertEquals("Rune platebody (f)", FortifiedObjs.copyName("Rune platebody", normal))
        assertEquals("Masori body (fortified)", FortifiedObjs.copyName("Masori body", normal))
        assertEquals("Masori body (f++)", FortifiedObjs.copyName("Masori body (f)", normal))
    }

    @Test
    fun `armor is only called fortified while there are plates on it`() {
        FortifiedObjs.load(armor + copies(armor))
        val type = armor.first()
        assertEquals("Rune helm", FortifiedObjs.name(InvObj(HELMET, 1), type))
        for (vars in plates) {
            assertEquals("Rune helm (f)", FortifiedObjs.name(InvObj(HELMET, 1, vars), type))
        }
    }

    @Test
    fun `there are only copies for one to three plates`() {
        assertFalse(runCatching { FortifiedObjs.copyId(0, 1) }.isFailure)
        assertTrue(runCatching { FortifiedObjs.copyId(0, 0) }.isFailure)
        assertTrue(runCatching { FortifiedObjs.copyId(0, 4) }.isFailure)
    }

    private enum class Kind {
        Woven,
        Enchanted,
        Blighted,
    }

    private fun look(metal: Int, vararg kind: Kind): FortifiedLook =
        FortifiedLook(
            plates = 1,
            metal = metal,
            isEnchanted = Kind.Enchanted in kind,
            isBlighted = Kind.Blighted in kind,
            isWoven = Kind.Woven in kind,
        )

    /** The looks of all 15 plates, and the ones of the same metal fabric. */
    private fun allLooks(): List<FortifiedLook> =
        (1..15).flatMap { plate ->
            (0..1).map { checkNotNull(FortifiedLook.of((plate shl 19) or (it shl 16))) }
        }

    private companion object {
        private const val HELMET = 100
        private const val BODY = 200
        private const val RANGED_ATTACK = 4
        private const val STAB_DEFENCE = 5

        /** The vars of armor with one, two and three plates. */
        private val plates = listOf(3 shl 19, (3 shl 19) or (15 shl 23), 0xfff shl 19)

        private val armor =
            listOf(
                type(HELMET, "Rune helm", Wearpos.Hat),
                type(BODY, "Rune platebody", Wearpos.Torso),
                type(300, "Rune kiteshield", Wearpos.LeftHand),
            )

        private fun type(id: Int, name: String, wearpos: Wearpos?, category: Int = -1) =
            ObjTypeBuilder("test_obj_$id")
                .apply {
                    this.name = name
                    this.wearpos1 = wearpos?.slot ?: -1
                    this.category = category
                    this.paramMap = ParamMap(mapOf(STAB_DEFENCE to 10))
                }
                .build(id)

        private fun copies(types: List<UnpackedObjType>): List<UnpackedObjType> {
            val names = types.mapTo(HashSet()) { it.name }
            return FortifiedObjs.armor(types).flatMapIndexed { index, type ->
                val woven = FortifiedObjs.canBeWoven(type)
                (FortifiedObjs.copyId(index, 1)..FortifiedObjs.copyId(index, 3, woven)).map { id ->
                    type.copy(name = FortifiedObjs.copyName(type.name, names), internalId = id)
                }
            }
        }
    }
}
