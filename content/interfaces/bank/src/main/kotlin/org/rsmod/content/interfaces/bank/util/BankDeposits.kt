package org.rsmod.content.interfaces.bank.util

import org.rsmod.game.inv.InvObj

/**
 * Plain objs of the same id share a single bank slot. Objs that carry vars (e.g., fortified armour)
 * each take a slot of their own, or the slot of a matching placeholder.
 */
object BankDeposits {
    /**
     * Returns the bank slot that is already set aside for [obj], or `null` if it requires a new
     * one.
     *
     * @param placeholder the placeholder id for [obj], or the [obj] id itself if it has none.
     */
    fun findContainedSlot(bank: List<InvObj?>, obj: InvObj, placeholder: Int): Int? {
        if (obj.vars == 0) {
            val stackSlot = bank.indexOfFirst { it?.id == obj.id && it.vars == 0 }
            if (stackSlot != -1) {
                return stackSlot
            }
        }
        if (placeholder == obj.id) {
            return null
        }
        val placeholderSlot = bank.indexOfFirst { it?.id == placeholder }
        return placeholderSlot.takeIf { it != -1 }
    }

    /**
     * Returns the number of bank slots required to store all [deposits], leaving out the ones that
     * fit into a stack or placeholder that is already in the [bank].
     */
    fun countRequiredSlots(bank: List<InvObj?>, deposits: List<Deposit>): Int {
        val stacks = bank.filter { it != null && it.vars == 0 }.mapNotNullTo(HashSet()) { it?.id }
        val placeholders = bank.mapNotNull { it?.id }.groupingBy { it }.eachCount().toMutableMap()
        var required = 0
        for (deposit in deposits) {
            val plain = deposit.vars == 0
            if (plain && deposit.id in stacks) {
                continue
            }
            if (plain) {
                stacks += deposit.id
            }
            val available = deposit.placeholder?.let(placeholders::get) ?: 0
            if (deposit.placeholder != null && available > 0) {
                placeholders[deposit.placeholder] = available - 1
                continue
            }
            required++
        }
        return required
    }

    /**
     * @param id the obj id as stored in the bank. (i.e., uncerted)
     * @param placeholder the obj id of its placeholder, if any.
     */
    data class Deposit(val id: Int, val placeholder: Int?, val vars: Int)
}
