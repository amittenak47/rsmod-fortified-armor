package org.rsmod.api.type.updater.fortified

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.rsmod.game.type.obj.ObjTypeBuilder

class DragonhideTest {
    @Test
    fun `armor is made of dragonhide if its name says so, or if it is blessed`() {
        val hide =
            listOf(
                "Green d'hide body",
                "Gilded d'hide vambraces",
                "Saradomin d'hide boots",
                "Snakeskin chaps",
                "Red spiky vambraces",
                "Saradomin chaps",
                "Armadyl bracers",
                "Ancient coif",
            )
        // Gods also have armor that is made of something else, and so do most archers.
        val others =
            listOf(
                "Armadyl chestplate",
                "Armadyl chainskirt",
                "Saradomin robe top",
                "Leather chaps",
                "Studded chaps",
                "Sunlit bracers",
                "Coif",
                "Masori chaps",
            )
        assertEquals(hide, (hide + others).filter(::isDragonhide))
    }

    private fun isDragonhide(name: String): Boolean =
        Dragonhide.isMadeOf(ObjTypeBuilder("test_obj").apply { this.name = name }.build(1))
}
