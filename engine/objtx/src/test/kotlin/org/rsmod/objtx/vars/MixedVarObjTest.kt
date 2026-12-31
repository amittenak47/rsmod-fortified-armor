package org.rsmod.objtx.vars

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode
import org.rsmod.objtx.Obj
import org.rsmod.objtx.abyssal_whip
import org.rsmod.objtx.bank
import org.rsmod.objtx.inv
import org.rsmod.objtx.placeholder_abyssal_whip
import org.rsmod.objtx.red_partyhat
import org.rsmod.objtx.select
import org.rsmod.objtx.transaction
import org.rsmod.objtx.worn

/** Verifies that a plain obj and an obj with vars never mix, even when they share the same id. */
@Execution(ExecutionMode.SAME_THREAD)
class MixedVarObjTest {
    @Test
    fun `deposit plain obj does not stack on top of var obj`() {
        val invInventory = inv()
        val bankInventory = bank()
        invInventory[0] = Obj(red_partyhat)
        bankInventory[0] = Obj(red_partyhat, vars = 3)
        val result = transaction {
            val inv = select(invInventory)
            val bank = select(bankInventory)
            transfer {
                from = inv
                into = bank
                fromSlot = 0
                uncert = true
            }
        }
        assertNull(result.err)
        assertNull(invInventory[0])
        assertEquals(Obj(red_partyhat, vars = 3), bankInventory[0])
        assertEquals(Obj(red_partyhat), bankInventory[1])
    }

    @Test
    fun `deposit var obj does not stack on top of plain obj`() {
        val invInventory = inv()
        val bankInventory = bank()
        invInventory[0] = Obj(red_partyhat, vars = 3)
        bankInventory[0] = Obj(red_partyhat, 10)
        val result = transaction {
            val inv = select(invInventory)
            val bank = select(bankInventory)
            transfer {
                from = inv
                into = bank
                fromSlot = 0
                uncert = true
            }
        }
        assertNull(result.err)
        assertNull(invInventory[0])
        assertEquals(Obj(red_partyhat, 10), bankInventory[0])
        assertEquals(Obj(red_partyhat, vars = 3), bankInventory[1])
    }

    @Test
    fun `deposit all plain objs leaves var obj behind`() {
        val invInventory = inv()
        val bankInventory = bank()
        invInventory[0] = Obj(red_partyhat, vars = 3)
        invInventory[1] = Obj(red_partyhat)
        invInventory[2] = Obj(red_partyhat)
        val result = transaction {
            val inv = select(invInventory)
            val bank = select(bankInventory)
            transfer {
                from = inv
                into = bank
                fromSlot = 1
                count = Int.MAX_VALUE
                uncert = true
                strict = false
            }
        }
        assertNull(result.err)
        assertEquals(2, result.completed())
        assertEquals(Obj(red_partyhat, vars = 3), invInventory[0])
        assertEquals(1, invInventory.occupiedSpace())
        assertEquals(Obj(red_partyhat, 2), bankInventory[0])
        assertEquals(1, bankInventory.occupiedSpace())
    }

    @Test
    fun `deposit all var objs leaves plain obj behind`() {
        val invInventory = inv()
        val bankInventory = bank()
        invInventory[0] = Obj(red_partyhat, vars = 3)
        invInventory[1] = Obj(red_partyhat)
        invInventory[2] = Obj(red_partyhat, vars = 5)
        val result = transaction {
            val inv = select(invInventory)
            val bank = select(bankInventory)
            transfer {
                from = inv
                into = bank
                fromSlot = 0
                count = Int.MAX_VALUE
                uncert = true
                strict = false
            }
        }
        assertNull(result.err)
        assertEquals(Obj(red_partyhat), invInventory[1])
        assertEquals(1, invInventory.occupiedSpace())
        assertEquals(Obj(red_partyhat, vars = 3), bankInventory[0])
        assertEquals(Obj(red_partyhat, vars = 5), bankInventory[1])
        assertEquals(2, bankInventory.occupiedSpace())
    }

    @Test
    fun `withdraw all plain objs when var obj has earlier slot`() {
        val invInventory = inv()
        val bankInventory = bank()
        bankInventory[0] = Obj(red_partyhat, vars = 3)
        bankInventory[1] = Obj(red_partyhat, 4)
        val result = transaction {
            val bank = select(bankInventory)
            val inv = select(invInventory)
            transfer {
                from = bank
                into = inv
                fromSlot = 1
                count = Int.MAX_VALUE
                strict = false
            }
        }
        assertNull(result.err)
        assertEquals(4, result.completed())
        assertEquals(Obj(red_partyhat, vars = 3), bankInventory[0])
        assertEquals(1, bankInventory.occupiedSpace())
        assertEquals(4, invInventory.occupiedSpace())
        assertTrue((0 until 4).all { invInventory[it] == Obj(red_partyhat) })
    }

    @Test
    fun `withdraw var obj as cert keeps it as is`() {
        val invInventory = inv()
        val bankInventory = bank()
        bankInventory[0] = Obj(red_partyhat, 4)
        bankInventory[1] = Obj(red_partyhat, vars = 3)
        val result = transaction {
            val bank = select(bankInventory)
            val inv = select(invInventory)
            transfer {
                from = bank
                into = inv
                fromSlot = 1
                cert = true
                strict = false
            }
        }
        assertNull(result.err)
        assertEquals(Obj(red_partyhat, 4), bankInventory[0])
        assertNull(bankInventory[1])
        assertEquals(Obj(red_partyhat, vars = 3), invInventory[0])
    }

    @Test
    fun `deposit plain obj prefers its stack over a placeholder`() {
        val invInventory = inv()
        val bankInventory = bank()
        invInventory[0] = Obj(abyssal_whip)
        bankInventory[0] = Obj(placeholder_abyssal_whip)
        bankInventory[1] = Obj(abyssal_whip, 4)
        val result = transaction {
            val inv = select(invInventory)
            val bank = select(bankInventory)
            transfer {
                from = inv
                into = bank
                fromSlot = 0
                uncert = true
            }
        }
        assertNull(result.err)
        assertEquals(Obj(placeholder_abyssal_whip), bankInventory[0])
        assertEquals(Obj(abyssal_whip, 5), bankInventory[1])
    }

    @Test
    fun `move var obj within bank ignores placeholder in other slot`() {
        val bankInventory = bank()
        bankInventory[0] = Obj(abyssal_whip, vars = 3)
        bankInventory[1] = Obj(red_partyhat, 2)
        bankInventory[2] = Obj(placeholder_abyssal_whip)
        val result = transaction {
            val bank = select(bankInventory)
            swap {
                from = bank
                into = bank
                fromSlot = 0
                intoSlot = 1
            }
        }
        assertNull(result.err)
        assertEquals(Obj(red_partyhat, 2), bankInventory[0])
        assertEquals(Obj(abyssal_whip, vars = 3), bankInventory[1])
        assertEquals(Obj(placeholder_abyssal_whip), bankInventory[2])
    }

    @Test
    fun `equip and unequip var obj that can be certed`() {
        val invInventory = inv()
        val wornInventory = worn()
        invInventory[4] = Obj(red_partyhat, vars = 3)
        wornInventory[0] = Obj(red_partyhat)
        val equip = transaction {
            val inv = select(invInventory)
            val worn = select(wornInventory)
            swap {
                from = inv
                into = worn
                fromSlot = 4
                intoSlot = 0
                merge = true
            }
        }
        assertNull(equip.err)
        assertEquals(Obj(red_partyhat, vars = 3), wornInventory[0])
        assertEquals(Obj(red_partyhat), invInventory[4])

        val unequip = transaction {
            val worn = select(wornInventory)
            val inv = select(invInventory)
            transfer {
                from = worn
                into = inv
                fromSlot = 0
            }
        }
        assertNull(unequip.err)
        assertNull(wornInventory[0])
        assertEquals(Obj(red_partyhat, vars = 3), invInventory[0])
    }

    @Test
    fun `deposit everything keeps var objs separate`() {
        val invInventory = inv()
        val bankInventory = bank()
        invInventory[0] = Obj(red_partyhat)
        invInventory[1] = Obj(red_partyhat, vars = 3)
        invInventory[2] = Obj(red_partyhat)
        val result = transaction {
            val inv = select(invInventory)
            val bank = select(bankInventory)
            dump {
                from = inv
                into = bank
                uncert = true
            }
        }
        assertNull(result.err)
        assertTrue(invInventory.isEmpty())
        assertEquals(Obj(red_partyhat, 2), bankInventory[0])
        assertEquals(Obj(red_partyhat, vars = 3), bankInventory[1])
        assertEquals(2, bankInventory.occupiedSpace())
    }
}
