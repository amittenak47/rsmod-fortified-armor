package org.rsmod.api.shops.operation

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode
import org.rsmod.api.config.Constants
import org.rsmod.api.config.refs.currencies
import org.rsmod.api.config.refs.objs
import org.rsmod.api.player.bonus.Fortification
import org.rsmod.api.player.bonus.FortifiedArmor
import org.rsmod.api.shops.ShopScript
import org.rsmod.api.shops.Shops
import org.rsmod.api.shops.config.ShopComponents
import org.rsmod.api.testing.GameTestState
import org.rsmod.api.testing.scope.GameTestScope
import org.rsmod.api.type.script.dsl.InvPluginBuilder
import org.rsmod.game.inv.InvObj
import org.rsmod.game.inv.Inventory
import org.rsmod.game.shop.Shop
import org.rsmod.game.type.interf.IfButtonOp
import org.rsmod.game.type.inv.InvScope
import org.rsmod.game.type.inv.InvStackType
import org.rsmod.game.type.inv.InvTypeList

/**
 * Transactions share a list for the slots that they find, as the server only ever runs one at a
 * time. So these tests can not run at the same time either.
 */
@Execution(ExecutionMode.SAME_THREAD)
class StandardGpShopOperationsSellTest {
    @Test
    fun GameTestState.`selling armor without plates leaves the one with plates alone`() =
        runGameTest(ShopScript::class) {
            val shop = openGeneralShop()
            val plain = InvObj(objs.rune_platebody, 1)
            val fortified = fortified()
            listOf(fortified, plain, fortified, plain).forEachIndexed { slot, obj ->
                player.inv[slot] = obj
            }

            sell(slot = 3, OP_SELL1)
            assertEquals(listOf(fortified, plain, fortified, null), armor())
            assertEquals(1, shop.inv.count(objs.rune_platebody))

            sell(slot = 1, OP_SELL5)
            assertEquals(listOf(fortified, null, fortified, null), armor())
            assertEquals(2, shop.inv.count(objs.rune_platebody))
        }

    @Test
    fun GameTestState.`armor with plates is not sold until they are off`() =
        runGameTest(ShopScript::class) {
            val shop = openGeneralShop()
            val plain = InvObj(objs.rune_platebody, 1)
            val fortified = fortified()
            listOf(plain, fortified, plain, fortified).forEachIndexed { slot, obj ->
                player.inv[slot] = obj
            }

            val before = armor()
            val refusal = "You can't sell this while it has plates on it. Unfortify it first."
            for (op in listOf(OP_VALUE, OP_SELL1, OP_SELL5)) {
                sell(slot = 1, op)
                assertMessageSent(refusal)
                assertEquals(before, armor())
                assertEquals(0, shop.inv.count(objs.rune_platebody))
                assertEquals(0, player.count(objs.coins))
            }

            player.inv[1] = FortifiedArmor.withFortifications(fortified, emptyList())
            sell(slot = 1, OP_SELL5)
            assertEquals(listOf(null, null, null, fortified), armor())
            assertEquals(3, shop.inv.count(objs.rune_platebody))
        }

    @Test
    fun GameTestState.`objs in one stack are still sold together`() =
        runGameTest(ShopScript::class) {
            val shop = openGeneralShop()
            player.inv[0] = InvObj(objs.fire_rune, 7)

            sell(slot = 0, OP_SELL5)
            assertEquals(2, player.count(objs.fire_rune))
            sell(slot = 0, OP_SELL5)
            assertEquals(0, player.count(objs.fire_rune))
            assertEquals(7, shop.inv.count(objs.fire_rune))
        }

    private fun fortified(): InvObj =
        FortifiedArmor.withFortifications(
            InvObj(objs.rune_platebody, 1),
            listOf(Fortification.Runite, Fortification.Iron),
        )

    /** Everything in the first four slots, without the coins that were paid for it. */
    private fun GameTestScope.armor(): List<InvObj?> =
        (0..3).map { slot -> player.inv[slot]?.takeIf { it.id != objs.coins.id } }

    private fun GameTestScope.sell(slot: Int, op: IfButtonOp) {
        val obj = player.inv.getValue(slot)
        player.ifButton(ShopComponents.shop_side_inv, comsub = slot, obj = obj.id, op = op)
        advance(ticks = 1)
    }

    private fun GameTestScope.openGeneralShop(): Shop {
        val type =
            InvPluginBuilder()
                .apply {
                    internal = "test_shop"
                    scope = InvScope.Shared
                    stack = InvStackType.Always
                    size = Constants.shop_default_size
                    restock = true
                    allStock = true
                }
                .build(-1)
        Shops(InvTypeList(mutableMapOf(type.id to type)), eventBus)
            .open(
                player = player,
                title = "",
                shopInv = Inventory.create(type),
                sideInv = player.inv,
                currency = currencies.standard_gp,
                buyPercentage = 40.0,
                sellPercentage = 130.0,
                changePercentage = 3.0,
                subtext = "",
            )
        return checkNotNull(player.openedShop)
    }

    private companion object {
        private val OP_VALUE = IfButtonOp.Op1
        private val OP_SELL1 = IfButtonOp.Op2
        private val OP_SELL5 = IfButtonOp.Op3
    }
}
