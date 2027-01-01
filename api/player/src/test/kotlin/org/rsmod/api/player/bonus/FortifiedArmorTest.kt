@file:OptIn(UncheckedType::class)

package org.rsmod.api.player.bonus

import net.rsprot.protocol.game.outgoing.misc.player.MessageGame
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.rsmod.api.config.refs.params
import org.rsmod.api.config.refs.varobjs
import org.rsmod.api.config.refs.varps
import org.rsmod.api.player.Wilderness
import org.rsmod.api.player.bonus.Fortification.BlightedIron
import org.rsmod.api.player.bonus.Fortification.BlightedIronFabric
import org.rsmod.api.player.bonus.Fortification.BlightedRunite
import org.rsmod.api.player.bonus.Fortification.EnchantedAdamantite
import org.rsmod.api.player.bonus.Fortification.EnchantedIron
import org.rsmod.api.player.bonus.Fortification.EnchantedMithril
import org.rsmod.api.player.bonus.Fortification.EnchantedRunite
import org.rsmod.api.player.bonus.Fortification.EnchantedSteel
import org.rsmod.api.player.bonus.Fortification.Iron
import org.rsmod.api.player.bonus.Fortification.Mithril
import org.rsmod.api.player.bonus.Fortification.Runite
import org.rsmod.api.player.bonus.Fortification.RuniteFabric
import org.rsmod.api.player.bonus.Fortification.Steel
import org.rsmod.api.testing.capture.CaptureClient
import org.rsmod.api.testing.factory.invFactory
import org.rsmod.api.testing.factory.objTypeFactory
import org.rsmod.api.testing.factory.playerFactory
import org.rsmod.game.inv.InvObj
import org.rsmod.game.type.TypeResolver
import org.rsmod.game.type.obj.FortifiedObjs
import org.rsmod.game.type.obj.ObjTypeList
import org.rsmod.game.type.obj.Wearpos
import org.rsmod.game.type.param.ParamType
import org.rsmod.game.type.util.UncheckedType
import org.rsmod.map.CoordGrid
import org.rsmod.utils.bits.getBits

class FortifiedArmorTest {
    @Test
    fun `the defence of every plate on every piece is added to all five defences`() {
        val bonuses =
            calculate(
                Wearpos.LeftHand to fortified(Runite, Runite, Runite),
                Wearpos.Feet to fortified(Iron, Mithril),
                Wearpos.Front to InvObj(OBJ, 1),
            )
        // The shield adds 9 and the boots add 3.
        assertEquals(List(5) { 12 }, bonuses.defences())
        assertEquals(List(9) { 0 }, bonuses.offences())
    }

    @Test
    fun `enchanted plates add melee accuracy and strength on top of their defence`() {
        val expected =
            mapOf(
                EnchantedIron to Triple(1, 2, 0),
                EnchantedSteel to Triple(2, 4, 0),
                EnchantedMithril to Triple(2, 2, 2),
                EnchantedAdamantite to Triple(3, 0, 2),
                EnchantedRunite to Triple(3, 0, 4),
            )
        for ((plate, amounts) in expected) {
            val (defence, accuracy, strength) = amounts
            val bonuses = calculate(Wearpos.Torso to fortified(plate))
            assertEquals(List(5) { defence }, bonuses.defences())
            val offences = List(3) { accuracy } + listOf(0, 0, strength, 0, 0, 0)
            assertEquals(offences, bonuses.offences())
        }
    }

    @Test
    fun `halves are added up over all pieces before they are rounded up`() {
        val steel = fortified(Steel)
        assertEquals(2, calculate(Wearpos.Torso to steel).defStab)
        assertEquals(3, calculate(Wearpos.Torso to steel, Wearpos.Legs to steel).defStab)
        val three = calculate(Wearpos.Torso to steel, Wearpos.Legs to steel, Wearpos.Hat to steel)
        assertEquals(5, three.defStab)
    }

    @Test
    fun `three of the same enchanted plate count three times`() {
        val plates = fortified(EnchantedRunite, EnchantedRunite, EnchantedRunite)
        val bonuses = calculate(Wearpos.Legs to plates)
        assertEquals(12, bonuses.meleeStr)
        assertEquals(9, bonuses.defStab)
    }

    @Test
    fun `only three pieces count, starting with the body, legs and shield`() {
        val full = fortified(EnchantedRunite, EnchantedRunite, EnchantedRunite)
        val all = FortifiedArmor.armorWearpos.map { it to full }.toTypedArray()
        val bonuses = calculate(*all)
        assertEquals(6, all.size)
        assertEquals(36, bonuses.meleeStr)
        assertEquals(List(5) { 27 }, bonuses.defences())

        // Iron on the first three, so the runite on the others would show if it did count.
        val body = listOf(Wearpos.Torso, Wearpos.Legs, Wearpos.LeftHand)
        val mixed = all.map { (pos, obj) -> pos to if (pos in body) fortified(Iron) else obj }
        assertEquals(List(5) { 3 }, calculate(*mixed.toTypedArray()).defences())
        assertEquals(36, calculate(*all.takeLast(3).toTypedArray()).meleeStr)
    }

    @Test
    fun `blighted plates add nothing outside the Wilderness`() {
        val worn =
            arrayOf(
                Wearpos.Torso to fortified(BlightedRunite, BlightedRunite, Steel),
                Wearpos.Legs to fortified(BlightedIron),
            )
        assertEquals(List(5) { 2 }, calculate(*worn).defences())
        assertEquals(List(5) { 9 }, calculate(*worn, coords = WILDERNESS).defences())
    }

    @Test
    fun `a piece with only blighted plates takes up a spot only in the Wilderness`() {
        val worn =
            arrayOf(
                Wearpos.Torso to fortified(BlightedIron),
                Wearpos.Legs to fortified(Runite, Runite),
                Wearpos.Hat to fortified(Runite, Runite),
                Wearpos.Feet to fortified(Runite, Runite),
            )
        assertEquals(18, calculate(*worn).defStab)
        assertEquals(13, calculate(*worn, coords = WILDERNESS).defStab)
    }

    @Test
    fun `the Wilderness starts at the ditch and has dungeons below it`() {
        val inside = listOf(3087 to 3523, 3250 to 3700, 2944 to 3967, 3391 to 3523, 3240 to 10_100)
        val outside = listOf(3087 to 3520, 3222 to 3218, 2943 to 3600, 3392 to 3600, 3090 to 9_900)
        assertEquals(
            inside,
            (inside + outside).filter { CoordGrid(it.first, it.second) in Wilderness },
        )
    }

    @Test
    fun `every plate has an id of its own that fits in the four bits it is stored in`() {
        val (woven, solid) = Fortification.entries.partition { it.isWoven }
        assertEquals((1..15).toList(), solid.map { it.id }.sorted())
        assertEquals((1..15).toList(), woven.map { it.id }.sorted())
    }

    @Test
    fun `metal fabric adds exactly what the plate of its metal does`() {
        for (fabric in Fortification.entries.filter { it.isWoven }) {
            val plate = checkNotNull(Fortification[fabric.id])
            assertEquals("${plate.name}Fabric", fabric.name)
            assertEquals(plate.isBlighted, fabric.isBlighted)
            for (count in 1..3) {
                val worn = { kind: Fortification ->
                    Wearpos.Torso to fortified(*Array(count) { kind })
                }
                val expected = calculate(worn(plate), coords = WILDERNESS)
                assertEquals(expected, calculate(worn(fabric), coords = WILDERNESS))
            }
        }
    }

    @Test
    fun `plates and fabric are read back in the order that they were put on`() {
        val kinds = Fortification.entries
        for (first in kinds) {
            for (second in kinds) {
                for (count in 1..3) {
                    val plates = listOf(first, second, first).take(count)
                    val obj = fortified(*plates.toTypedArray())
                    assertEquals(plates, FortifiedArmor.fortifications(obj, Wearpos.Legs))
                }
            }
        }
    }

    @Test
    fun `the fabric bits are cleared along with their plate, and other bits are kept`() {
        val obj = InvObj(OBJ, 1, vars = 0x3fff)
        val full =
            FortifiedArmor.withFortifications(obj, listOf(RuniteFabric, Iron, BlightedIronFabric))
        assertEquals(listOf(1, 0, 1), wovenBits(full))
        val two = FortifiedArmor.withFortifications(full, listOf(RuniteFabric, Iron))
        assertEquals(listOf(1, 0, 0), wovenBits(two))
        val moved = FortifiedArmor.withFortifications(full, listOf(Iron, BlightedIronFabric))
        assertEquals(listOf(0, 1, 0), wovenBits(moved))
        assertEquals(obj, FortifiedArmor.withFortifications(full, emptyList()))
    }

    @Test
    fun `the leather is remembered until the last piece of fabric is gone`() {
        val obj = InvObj(OBJ, 1, vars = 0x3fff)
        val mixed = listOf(RuniteFabric, Iron)
        val blue = FortifiedArmor.withLeather(FortifiedArmor.withFortifications(obj, mixed), 1)
        assertEquals(1, FortifiedArmor.leather(blue))
        assertEquals(mixed, FortifiedArmor.fortifications(blue, Wearpos.Torso))
        val more = FortifiedArmor.withFortifications(blue, mixed + BlightedIronFabric)
        assertEquals(1, FortifiedArmor.leather(more))
        val plate = FortifiedArmor.withFortifications(blue, listOf(Iron))
        assertEquals(0, FortifiedArmor.leather(plate))
        assertEquals(obj, FortifiedArmor.withFortifications(plate, emptyList()))
    }

    @Test
    fun `armor that was saved before there was fabric still has solid plates`() {
        // Runite, enchanted iron and blighted steel, in the way that they were always stored.
        val saved = InvObj(OBJ, 1, vars = (5 shl 19) or (6 shl 23) or (12 shl 27))
        val plates = listOf(Runite, EnchantedIron, Fortification.BlightedSteel)
        assertEquals(plates, FortifiedArmor.fortifications(saved, Wearpos.Torso))
        assertEquals(saved, FortifiedArmor.withFortifications(saved, plates))
        assertEquals(saved, fortified(*plates.toTypedArray()))
    }

    @Test
    fun `examining armor tells what kind is on it`() {
        fun examined(vararg plates: Fortification): List<String> {
            val client = CaptureClient()
            val player = playerFactory.create { this.client = client }
            val type = objTypeFactory.create(OBJ) { wearpos1 = Wearpos.Torso.slot }
            FortifiedArmor.examine(player, fortified(*plates), type)
            return client.filterIsInstance<MessageGame>().map { it.message }
        }
        assertEquals(listOf("Fortified with 1 of 3 plates: +3 defence."), examined(Runite))
        assertEquals(
            listOf("Fortified with 2 of 3 layers of fabric: +6 defence."),
            examined(RuniteFabric, RuniteFabric),
        )
        assertEquals(
            listOf(
                "Fortified with 2 of 3 plates and layers: +4 defence.",
                "Blighted layers of fabric on it: 1. Those only work in the Wilderness.",
            ),
            examined(Runite, BlightedIronFabric),
        )
        assertEquals(emptyList<String>(), examined())
    }

    @Test
    fun `the plates are stored in the bits that are also checked for the client`() {
        val varobjbits =
            listOf(varobjs.fortification_1, varobjs.fortification_2, varobjs.fortification_3)
        assertEquals(varobjbits.map { it.bits }, FortifiedObjs.plateBits)
        val woven =
            listOf(
                varobjs.fortification_woven_1,
                varobjs.fortification_woven_2,
                varobjs.fortification_woven_3,
            )
        assertEquals(woven.map { it.bits }, FortifiedObjs.wovenBits)
        for (plate in Fortification.entries) {
            for (count in 0..3) {
                val obj = fortified(*Array(count) { plate })
                assertEquals(count, FortifiedObjs.plates(obj.vars)) { "$count x $plate" }
            }
        }
    }

    @Test
    fun `a fourth plate can not be stored`() {
        assertThrows<IllegalArgumentException> { fortified(Iron, Iron, Iron, Iron) }
    }

    @Test
    fun `charges of things that are not armor do not count as plates`() {
        val charged = InvObj(OBJ, 1, vars = -1)
        val bonuses = calculate(Wearpos.Front to charged, Wearpos.Ring to charged)
        assertEquals(List(5) { 0 }, bonuses.defences())
        assertEquals(List(9) { 0 }, bonuses.offences())
        assertEquals(
            emptyList<Fortification>(),
            FortifiedArmor.fortifications(charged, Wearpos.RightHand),
        )
    }

    @Test
    fun `the description leaves out what is not added`() {
        assertEquals("+3 defence", FortifiedArmor.describe(listOf(Runite)))
        assertEquals(
            "+5.5 defence, +6 melee accuracy, +2 melee strength",
            FortifiedArmor.describe(listOf(EnchantedSteel, EnchantedMithril, Mithril)),
        )
    }

    private fun WornBonuses.Bonuses.defences(): List<Int> =
        listOf(defStab, defSlash, defCrush, defRange, defMagic)

    private fun WornBonuses.Bonuses.offences(): List<Int> =
        listOf(
            offStab,
            offSlash,
            offCrush,
            offMagic,
            offRange,
            meleeStr,
            rangedStr,
            magicDmg,
            prayer,
        )

    private fun calculate(
        vararg worn: Pair<Wearpos, InvObj>,
        coords: CoordGrid = LUMBRIDGE,
    ): WornBonuses.Bonuses {
        val player = playerFactory.create { this.worn = invFactory.createWorn() }
        player.coords = coords
        for ((wearpos, obj) in worn) {
            player.worn[wearpos.slot] = obj
        }
        val objTypes = ObjTypeList(mutableMapOf(OBJ to objTypeFactory.create(OBJ)))
        return WornBonuses(objTypes).calculate(player)
    }

    private fun wovenBits(obj: InvObj): List<Int> =
        FortifiedObjs.wovenBits.map { obj.vars.getBits(it) }

    private fun fortified(vararg plates: Fortification): InvObj =
        FortifiedArmor.withFortifications(InvObj(OBJ, 1), plates.toList())

    private companion object {
        private const val OBJ = 1201

        private val LUMBRIDGE = CoordGrid(3222, 3218)
        private val WILDERNESS = CoordGrid(3087, 3530)

        /** These are usually loaded from the game cache, which is not available in unit tests. */
        @JvmStatic
        @BeforeAll
        fun setUp() {
            TypeResolver[varps.com_mode] = 43
            val numbers: List<ParamType<Int>> =
                listOf(
                    params.attack_stab,
                    params.attack_slash,
                    params.attack_crush,
                    params.attack_magic,
                    params.attack_ranged,
                    params.defence_stab,
                    params.defence_slash,
                    params.defence_crush,
                    params.defence_ranged,
                    params.defence_magic,
                    params.melee_strength,
                    params.ranged_strength,
                    params.additive_ranged_strength,
                    params.magic_damage,
                    params.item_prayer_bonus,
                    params.bonus_undead_buff,
                    params.bonus_slayer_buff,
                )
            numbers.forEach { TypeResolver.setDefault(it, 0) }
            TypeResolver.setDefault(params.bonus_undead_meleeonly, false)
            TypeResolver.setDefault(params.bonus_slayer_meleeonly, false)
        }
    }
}
