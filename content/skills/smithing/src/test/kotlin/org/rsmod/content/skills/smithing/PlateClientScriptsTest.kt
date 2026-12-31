package org.rsmod.content.skills.smithing

import io.netty.buffer.Unpooled
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.rsmod.api.cache.types.clientscript.ClientScriptTypeDecoder
import org.rsmod.content.skills.smithing.configs.PlateClientScripts
import org.rsmod.game.type.clientscript.UnpackedClientScriptType

/** Runs the compiled client scripts and records the client commands that they use. */
class PlateClientScriptsTest {
    private val inventory = TestSymbols.components.getValue("inventory:items")
    private val wornTorso = TestSymbols.components.getValue("wornitems:slot4")
    private val objs = TestSymbols.objs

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
    fun `selecting a normal or enchanted fortified plate opens the worn equipment tab`() {
        for (metal in listOf("iron", "steel", "mithril", "adamantite", "runite")) {
            for (kind in listOf("fortified_plate", "enchanted_fortified_plate")) {
                val calls = select(objs.getValue("${metal}_$kind"))
                val expected =
                    listOf(
                        "cc_find($inventory, 11)",
                        "cc_setoutline(2)",
                        "inv_getobj(93, 11)",
                        "~toplevel_sidebutton_switch(4)",
                    )
                assertEquals(expected, calls) { "$metal $kind" }
            }
        }
    }

    @Test
    fun `selecting anything else only draws the outline, like before`() {
        val others = listOf("iron_armor_plate", "runite_shards", "sapphire_studs", "rune_platebody")
        for (obj in others.map(objs::getValue) + -1) {
            assertEquals(outlineOnly(inventory, 2), select(obj).filter { "inv_getobj" !in it })
        }
    }

    @Test
    fun `dropping the selection, or selecting in another place, does not switch tabs`() {
        val plate = objs.getValue("runite_fortified_plate")
        val bank = TestSymbols.components.getValue("bankside:items")
        assertEquals(outlineOnly(inventory, 1), run(OUTLINE, inventory, 11, 1, obj = plate))
        assertEquals(outlineOnly(bank, 2), run(OUTLINE, bank, 11, 2, obj = plate))
        val missing = run(OUTLINE, inventory, 11, 2, obj = plate, slotExists = false)
        assertEquals(listOf("cc_find($inventory, 11)"), missing)
    }

    private fun outlineOnly(component: Int, outline: Int) =
        listOf("cc_find($component, 11)", "cc_setoutline($outline)")

    private fun select(obj: Int): List<String> = run(OUTLINE, inventory, 11, 2, obj = obj)

    private fun load(name: String): UnpackedClientScriptType {
        val input = checkNotNull(PlateClientScripts::class.java.getResourceAsStream("cs2/$name"))
        val bytes = input.use { it.readAllBytes() }
        return ClientScriptTypeDecoder.decode(Unpooled.wrappedBuffer(bytes)).build(0)
    }

    private fun run(
        name: String,
        vararg args: Int,
        text: String? = null,
        obj: Int = -1,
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
                7 -> if (ints.removeLast() != ints.removeLast()) pc += operand
                8 -> if (ints.removeLast() == ints.removeLast()) pc += operand
                21 -> break
                33 -> ints += locals[operand]
                34 -> locals[operand] = ints.removeLast()
                35 -> strings += listOfNotNull(text)[operand]
                40 -> {
                    assertEquals(SIDEBUTTON_SWITCH, operand)
                    call("~toplevel_sidebutton_switch", 1)
                }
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
                1116 -> call("cc_setoutline", 1)
                3301 -> {
                    call("inv_getobj", 2)
                    ints += obj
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
        private const val OUTLINE = "[clientscript,cc_outline_swapper]"
        private const val SIDEBUTTON_SWITCH = 915
    }
}
