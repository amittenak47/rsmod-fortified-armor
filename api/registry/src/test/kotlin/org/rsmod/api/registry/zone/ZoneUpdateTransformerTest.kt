package org.rsmod.api.registry.zone

import net.rsprot.protocol.game.outgoing.zone.payload.ObjAdd
import net.rsprot.protocol.game.outgoing.zone.payload.ObjCount
import net.rsprot.protocol.game.outgoing.zone.payload.ObjDel
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode
import org.rsmod.api.testing.factory.objTypeFactory
import org.rsmod.game.obj.Obj
import org.rsmod.game.obj.ObjEntity
import org.rsmod.game.obj.ObjScope
import org.rsmod.game.type.obj.FortifiedObjs
import org.rsmod.game.type.obj.Wearpos
import org.rsmod.game.type.util.ParamMap
import org.rsmod.map.CoordGrid

@Execution(ExecutionMode.SAME_THREAD)
class ZoneUpdateTransformerTest {
    @AfterEach
    fun unload() {
        FortifiedObjs.load(emptyList())
    }

    @Test
    fun `every message about the same obj on the ground has the same id`() {
        val armor =
            objTypeFactory.create(ARMOR) {
                name = "Rune platebody"
                wearpos1 = Wearpos.Torso.slot
                paramMap = ParamMap(mapOf(STAB_DEFENCE to 10))
            }
        val copies =
            (1..3).map {
                armor.copy(name = "Rune platebody (f)", internalId = FortifiedObjs.copyId(0, it))
            }
        FortifiedObjs.load(copies + armor)

        val expected = listOf(0 to ARMOR, (1 shl 19) to 45_000, (0x111 shl 19) to 45_002)
        for ((vars, id) in expected) {
            assertEquals(List(7) { id }, sentIds(obj(vars)))
        }
    }

    private fun sentIds(obj: Obj): List<Int> =
        listOf(
                ZoneUpdateTransformer.toPersistentObjAdd(obj, observerId = null),
                ZoneUpdateTransformer.toPublicObjAddProt(obj),
                ZoneUpdateTransformer.toPrivateObjAddProt(obj),
                ZoneUpdateTransformer.toPublicObjDelProt(obj),
                ZoneUpdateTransformer.toPrivateObjDelProt(obj),
                ZoneUpdateTransformer.toObjCountProt(obj, oldCount = 1, newCount = 2),
                ZoneUpdateTransformer.toObjRevealProt(obj),
            )
            .map { prot ->
                val isWrapped = prot is ZoneUpdateTransformer.PartialFollowsZoneProt
                when (val sent = if (isWrapped) prot.backing else prot) {
                    is ObjAdd -> sent.id
                    is ObjDel -> sent.id
                    is ObjCount -> sent.id
                    else -> error("Unexpected message: $sent")
                }
            }

    private fun obj(vars: Int): Obj =
        Obj(
            coords = CoordGrid(3222, 3218, 0),
            entity = ObjEntity(ARMOR, 1, ObjScope.Temp.id),
            creationCycle = 0,
            receiverId = Obj.NULL_OBSERVER_ID,
            vars = vars,
        )

    private companion object {
        private const val ARMOR = 1127
        private const val STAB_DEFENCE = 5
    }
}
