package org.rsmod.content.skills.smithing

import org.rsmod.api.invtx.invTransaction
import org.rsmod.api.invtx.select
import org.rsmod.game.entity.Player
import org.rsmod.game.inv.InvObj
import org.rsmod.game.type.obj.ObjType
import org.rsmod.objtx.TransactionResultList

/**
 * Takes [input] from the inventory and gives [output] in one go. If either of the two is not
 * possible (e.g., not enough shards, or no space) then neither happens.
 */
internal fun Player.convertItems(
    input: ObjType,
    inputCount: Int,
    output: ObjType,
    outputCount: Int,
): TransactionResultList<InvObj> =
    invTransaction(inv) {
        val inventory = select(inv)
        delete {
            this.from = inventory
            this.obj = input.id
            this.strictCount = inputCount
        }
        insert {
            this.into = inventory
            this.obj = output.id
            this.strictCount = outputCount
        }
    }

/**
 * Turns the fortified plate in [plateSlot] into the enchanted plate of [metal], and uses up the
 * studs for it, in one go. If either is missing then nothing happens.
 */
internal fun Player.enchantPlate(metal: ShardMetal, plateSlot: Int): TransactionResultList<InvObj> =
    invTransaction(inv) {
        val inventory = select(inv)
        delete {
            this.from = inventory
            this.obj = metal.gem.studs.id
            this.strictCount = ShardRecipe.STUDS_PER_ENCHANT
        }
        delete {
            this.from = inventory
            this.obj = metal.fortifiedPlate.id
            this.strictSlot = plateSlot
            this.strictCount = 1
        }
        insert {
            this.into = inventory
            this.obj = metal.enchantedPlate.id
            this.strictSlot = plateSlot
            this.strictCount = 1
        }
    }
