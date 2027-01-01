package org.rsmod.content.skills.smithing

import io.netty.buffer.Unpooled
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.api.cache.types.clientscript.ClientScriptTypeDecoder
import org.rsmod.content.skills.smithing.configs.PlateClientScripts
import org.rsmod.game.type.clientscript.UnpackedClientScriptType
import org.rsmod.game.type.obj.FortifiedObjs
import org.rsmod.game.type.obj.FortifiedObjs.UNFORTIFY_PARAM

/** Runs the compiled client scripts and records the client commands that they use. */
class PlateClientScriptsTest {
    private val wornTorso = TestSymbols.components.getValue("wornitems:slot4")

    @Test
    fun `the number is written in the bottom right corner in the given colour`() {
        val calls = run(WORN_TEXT, wornTorso, 0x00ffff, text = "+15")
        val expected =
            listOf(
                "cc_find($wornTorso, 2)",
                "cc_create($wornTorso, 4, 3, 0)",
                "cc_setsize(3, 1, 1, 1)",
                "cc_setposition(0, 0, 0, 0)",
                "cc_setcolour(65535)",
                "cc_settextfont(494)",
                "cc_settextalign(2, 2, 0)",
                "cc_settextshadow(1)",
                "cc_settext(+15)",
            )
        assertEquals(expected, calls)
    }

    @Test
    fun `the number is left out if the slot is not ready`() {
        val calls = run(WORN_TEXT, wornTorso, 0x00ff00, text = "+3", slotExists = false)
        assertEquals(listOf("cc_find($wornTorso, 2)"), calls)
    }

    @Test
    fun `a click on a worn slot can say something else`() {
        val calls = run("[clientscript,wear_remove_option]", wornTorso, text = "Fortify")
        assertEquals(listOf("if_setop(1, $wornTorso, Fortify)"), calls)
    }

    @Test
    fun `the three scripts of the game show both new options right before Examine`() {
        val cases =
            mapOf(
                "[proc,inventory_setophelds]" to CC_SETOP,
                "[proc,wear_updateslot]" to IF_SETOP,
                "[proc,interface_inv_draw_slot_big]" to CC_SETOP,
            )
        for ((name, setOp) in cases) {
            val script = load(name)
            val examine = script.stringOperands.indexOfFirst { it == "Examine" }
            val params = script.intOperands.indices.filter { script.commands[it] == OC_PARAM }
            val added = params.filter { it < examine }.takeLast(2)
            assertEquals(2, added.size) { name }
            val shown =
                added.map { at ->
                    val end = (at..at + 2).first { script.commands[it] == setOp }
                    check(end < examine)
                    script.intOperands[at - 3] to script.intOperands[at - 1]
                }
            val expected = listOf(8 to FortifiedObjs.FORTIFY_PARAM, 9 to UNFORTIFY_PARAM)
            assertEquals(expected, shown) { name }
        }
    }

    @Test
    fun `no script jumps to a place outside of it`() {
        for (name in
            listOf("inventory_setophelds", "wear_updateslot", "interface_inv_draw_slot_big")) {
            val script = load("[proc,$name]")
            val jumps = script.commands.indices.filter { script.commands[it] in JUMPS }
            for (at in jumps) {
                assertTrue(at + 1 + script.intOperands[at] in script.commands.indices) { name }
            }
        }
    }

    private fun load(name: String): UnpackedClientScriptType {
        val input = checkNotNull(PlateClientScripts::class.java.getResourceAsStream("cs2/$name"))
        val bytes = input.use { it.readAllBytes() }
        return ClientScriptTypeDecoder.decode(Unpooled.wrappedBuffer(bytes)).build(0)
    }

    private fun run(
        name: String,
        vararg args: Int,
        text: String? = null,
        slotExists: Boolean = true,
    ): List<String> {
        val script = load(name)
        assertEquals(args.size, script.intArgumentCount)
        assertEquals(listOfNotNull(text).size, script.stringArgumentCount)

        val calls = mutableListOf<String>()
        val locals = args.copyOf(script.intLocalCount)
        val ints = ArrayDeque<Int>()
        val strings = ArrayDeque<String>()

        fun call(command: String, args: Int) {
            val values = List(args) { ints.removeLast() }.reversed()
            calls += "$command(${values.joinToString()})"
        }

        var pc = 0
        while (true) {
            val operand = script.intOperands[pc]
            when (val command = script.commands[pc]) {
                0 -> ints += operand
                8 -> if (ints.removeLast() == ints.removeLast()) pc += operand
                21 -> break
                33 -> ints += locals[operand]
                34 -> locals[operand] = ints.removeLast()
                35 -> strings += listOfNotNull(text)[operand]
                100 -> call("cc_create", 4)
                200 -> {
                    call("cc_find", 2)
                    ints += if (slotExists) 1 else 0
                }
                1000 -> call("cc_setposition", 4)
                1001 -> call("cc_setsize", 4)
                1101 -> call("cc_setcolour", 1)
                1112 -> calls += "cc_settext(${strings.removeLast()})"
                1113 -> call("cc_settextfont", 1)
                1114 -> call("cc_settextalign", 3)
                1115 -> call("cc_settextshadow", 1)
                IF_SETOP -> {
                    val component = ints.removeLast()
                    calls += "if_setop(${ints.removeLast()}, $component, ${strings.removeLast()})"
                }
                else -> error("Unexpected command: $command")
            }
            pc++
        }
        assertEquals(0, ints.size + strings.size) { "Script left values behind." }
        return calls
    }

    private companion object {
        private const val WORN_TEXT = "[clientscript,wear_fortified_level]"
        private const val CC_SETOP = 1300
        private const val IF_SETOP = 2300
        private const val OC_PARAM = 6515
        private val JUMPS = setOf(6, 7, 8, 9, 10, 31, 32)
    }
}
