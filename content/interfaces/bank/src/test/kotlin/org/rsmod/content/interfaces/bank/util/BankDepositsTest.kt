@file:OptIn(UncheckedType::class)

package org.rsmod.content.interfaces.bank.util

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.rsmod.content.interfaces.bank.util.BankDeposits.Deposit
import org.rsmod.game.inv.InvObj
import org.rsmod.game.type.util.UncheckedType

class BankDepositsTest {
    @Test
    fun `plain obj goes to its own stack and not to one with vars`() {
        val bank = listOf(InvObj(PLATEBODY, 1, vars = 5), null, InvObj(PLATEBODY, 10))
        val slot = BankDeposits.findContainedSlot(bank, InvObj(PLATEBODY, 1), PLATEBODY_HOLDER)
        assertEquals(2, slot)
    }

    @Test
    fun `obj with vars never goes to an occupied slot`() {
        val bank = listOf(InvObj(PLATEBODY, 1, vars = 5), InvObj(PLATEBODY, 10))
        val obj = InvObj(PLATEBODY, 1, vars = 5)
        assertNull(BankDeposits.findContainedSlot(bank, obj, PLATEBODY_HOLDER))
        assertNull(BankDeposits.findContainedSlot(bank, obj, placeholder = PLATEBODY))
    }

    @Test
    fun `obj with vars can take the slot of its placeholder`() {
        val bank = listOf(InvObj(PLATEBODY, 10), InvObj(PLATEBODY_HOLDER, 1))
        val obj = InvObj(PLATEBODY, 1, vars = 5)
        assertEquals(1, BankDeposits.findContainedSlot(bank, obj, PLATEBODY_HOLDER))
    }

    @Test
    fun `plain objs with the same id require a single slot`() {
        val deposits = List(3) { Deposit(PLATEBODY, PLATEBODY_HOLDER, vars = 0) }
        assertEquals(1, BankDeposits.countRequiredSlots(emptyList(), deposits))
        assertEquals(0, BankDeposits.countRequiredSlots(listOf(InvObj(PLATEBODY, 1)), deposits))
    }

    @Test
    fun `objs with vars require one slot each`() {
        val deposits =
            listOf(
                Deposit(PLATEBODY, PLATEBODY_HOLDER, vars = 1),
                Deposit(PLATEBODY, PLATEBODY_HOLDER, vars = 1),
                Deposit(PLATEBODY, PLATEBODY_HOLDER, vars = 0),
                Deposit(HELM, null, vars = 5),
            )
        assertEquals(4, BankDeposits.countRequiredSlots(emptyList(), deposits))

        val withStack = listOf(InvObj(PLATEBODY, 10), InvObj(HELM, 1))
        assertEquals(3, BankDeposits.countRequiredSlots(withStack, deposits))

        val withPlaceholder = listOf(InvObj(PLATEBODY_HOLDER, 1))
        assertEquals(3, BankDeposits.countRequiredSlots(withPlaceholder, deposits))
    }

    private companion object {
        private const val PLATEBODY = 1127
        private const val PLATEBODY_HOLDER = 14_000
        private const val HELM = 1163
    }
}
