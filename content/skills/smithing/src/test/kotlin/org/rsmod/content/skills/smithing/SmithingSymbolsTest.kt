package org.rsmod.content.skills.smithing

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.api.config.refs.BaseCategories
import org.rsmod.api.config.refs.BaseContent
import org.rsmod.api.config.refs.BaseInterfaces
import org.rsmod.api.config.refs.varobjs
import org.rsmod.content.skills.smithing.configs.PlateClientScripts
import org.rsmod.content.skills.smithing.configs.ShardModels
import org.rsmod.content.skills.smithing.configs.ShardObjs
import org.rsmod.content.skills.smithing.configs.SmithingLocs
import org.rsmod.content.skills.smithing.configs.SmithingQueues
import org.rsmod.content.skills.smithing.configs.SmithingSeqs
import org.rsmod.content.skills.smithing.configs.SmithingSpotanims
import org.rsmod.content.skills.smithing.configs.SmithingSynths
import org.rsmod.content.skills.smithing.configs.SmithingTimers
import org.rsmod.content.skills.smithing.configs.SmithingVarBits
import org.rsmod.game.type.CacheType
import org.rsmod.game.type.obj.FortifiedObjs

/** The server does not start if a name that is used by a script is missing from the symbols. */
class SmithingSymbolsTest {
    @Test
    fun `all names exist`() {
        val objs =
            ShardMetal.entries.flatMap {
                listOf(it.bar, it.shards, it.unfinishedPlate, it.fortifiedPlate) +
                    listOf(it.blightedPlate, it.enchantedPlate)
            }
        val studs = StudGem.entries.flatMap { listOf(it.gem, it.studs, it.enchantSpell) }
        assertNamesExist("obj", objs + studs + TestSymbols.typesOf(ShardObjs))
        assertNamesExist("loc", SmithingLocs.anvils)
        assertNamesExist("queue", TestSymbols.typesOf(SmithingQueues))
        assertNamesExist("seq", TestSymbols.typesOf(SmithingSeqs))
        assertNamesExist("spotanim", TestSymbols.typesOf(SmithingSpotanims))
        assertNamesExist("synth", TestSymbols.typesOf(SmithingSynths))
        assertNamesExist("synth", StudGem.entries.map { it.enchantSound })
        assertNamesExist("timer", TestSymbols.typesOf(SmithingTimers))
        assertNamesExist("varbit", TestSymbols.typesOf(SmithingVarBits))
        assertNamesExist("category", listOf(BaseCategories.defender))
        assertNamesExist("content", listOf(BaseContent.anvil))
        assertNamesExist("interface", listOf(BaseInterfaces.skillmulti))
        val plates =
            listOf(varobjs.fortification_1, varobjs.fortification_2, varobjs.fortification_3)
        val woven =
            listOf(
                varobjs.fortification_woven_1,
                varobjs.fortification_woven_2,
                varobjs.fortification_woven_3,
            )
        assertNamesExist("varobj", plates + woven + varobjs.fortification_leather)
    }

    @Test
    fun `the ids of all metal fabric follow each other, like the client script expects`() {
        val fabrics = Reinforcement.fabrics.flatMap { listOf(it.normal, it.blighted, it.enchanted) }
        val ids = fabrics.map { TestSymbols.objs.getValue(it.internalNameValue) }
        assertEquals((60_031..60_105).toList(), ids)
    }

    @Test
    fun `client script and model ids match their symbols`() {
        val scripts = TestSymbols.read("clientscript")
        assertEquals(PlateClientScripts.WORN_TEXT, scripts["[clientscript,wear_fortified_level]"])
        val models = TestSymbols.read("model")
        assertEquals(ShardModels.names, ShardModels.names.mapValues { models[it.key] })
    }

    @Test
    fun `the copies of fortified armor leave out defenders and use no ids of other objs`() {
        val defender = TestSymbols.read("category")[BaseCategories.defender.internalNameValue]
        assertEquals(defender, FortifiedObjs.DEFENDER_CATEGORY)
        val taken = TestSymbols.objs.filterValues { it in FortifiedObjs.copyIds }
        assertEquals(emptyMap<String, Int>(), taken)
    }

    @Test
    fun `no id is used twice`() {
        for (symbols in
            listOf(
                "obj",
                "model",
                "clientscript",
                "queue",
                "varobj",
                "category",
                "synth",
                "timer",
            )) {
            val ids = TestSymbols.read(symbols).values
            val twice = ids.groupBy { it }.filterValues { it.size > 1 }.keys
            assertEquals(emptySet<Int>(), twice, symbols)
        }
    }

    private fun assertNamesExist(symbols: String, types: Collection<CacheType>) {
        val names = TestSymbols.read(symbols)
        assertTrue(types.isNotEmpty())
        val missing = types.map { it.internalNameValue }.filter { it !in names }
        assertEquals(emptyList<String>(), missing)
    }
}
