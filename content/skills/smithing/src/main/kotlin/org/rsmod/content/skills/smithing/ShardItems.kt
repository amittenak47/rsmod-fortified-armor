package org.rsmod.content.skills.smithing

import org.rsmod.api.invtx.invTransaction
import org.rsmod.api.invtx.select
import org.rsmod.content.skills.smithing.configs.shard_objs
import org.rsmod.game.entity.Player
import org.rsmod.game.inv.InvObj
import org.rsmod.objtx.TransactionResultList

/**
 * Takes the materials of [recipe] from the inventory and gives what it makes, in one go. If any of
 * it is not possible (e.g., not enough shards, or no space) then nothing happens.
 */
internal fun Player.makeItem(recipe: MakeRecipe): TransactionResultList<InvObj> =
    invTransaction(inv) {
        val inventory = select(inv)
        for (material in recipe.materials) {
            delete {
                this.from = inventory
                this.obj = material.obj.id
                this.strictCount = material.count
            }
        }
        insert {
            this.into = inventory
            this.obj = recipe.output.id
            this.strictCount = recipe.outputCount
        }
    }

/**
 * Turns the normal [plate] in [plateSlot] into the enchanted one, and uses up the studs for it, in
 * one go. If either is missing then nothing happens.
 */
internal fun Player.enchantPlate(
    plate: Reinforcement,
    plateSlot: Int,
): TransactionResultList<InvObj> =
    invTransaction(inv) {
        val inventory = select(inv)
        delete {
            this.from = inventory
            this.obj = plate.metal.gem.studs.id
            this.strictCount = ShardRecipe.STUDS_PER_ENCHANT
        }
        delete {
            this.from = inventory
            this.obj = plate.normal.id
            this.strictSlot = plateSlot
            this.strictCount = 1
        }
        insert {
            this.into = inventory
            this.obj = plate.enchanted.id
            this.strictSlot = plateSlot
            this.strictCount = 1
        }
    }

/**
 * Turns the mystic [obj] in [slot] into the fabric that [piece] gives, in one go. The piece makes
 * room for the fabric, so this also works with a full inventory.
 */
internal fun Player.cutMysticPiece(
    piece: MysticPiece,
    obj: InvObj,
    slot: Int,
): TransactionResultList<InvObj> =
    invTransaction(inv) {
        val inventory = select(inv)
        delete {
            this.from = inventory
            this.obj = obj.id
            this.strictSlot = slot
            this.strictCount = 1
        }
        insert {
            this.into = inventory
            this.obj = shard_objs.mystic_fabric.id
            this.strictCount = piece.fabric
        }
    }
