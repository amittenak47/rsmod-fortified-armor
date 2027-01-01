package org.rsmod.api.type.updater.fortified.edges

/** Something about the design of a piece that the rules can not read from its model. */
internal enum class EdgeHint {
    /** A wide collar lies over both shoulders. */
    Mantle,

    /** A pointed collar hangs over a chest of scaled hide. */
    Bib,

    /** Only the forearms are armor, so both of their edges are strong. */
    Vambraces,

    /** A short skirt with small teeth on its hem. */
    Tassets,

    /** Knee plates with teeth, and an opening between the tassets. */
    OathLegs,

    /** A low belt under a smooth chest. */
    OathChest,

    /** A closed helmet with a ridge over the eyes. */
    Brow,

    /** The head of an animal, or a helmet that is looked at from the front. Its face stays bare. */
    Beast,

    /** A ring that floats over the head. */
    Halo,

    /** A plain skirt with so many folds that none of its edges goes all the way around. */
    Pleats;

    companion object {
        /** All objs with the same worn model as one of these have the same hint. */
        private val byName: Map<String, EdgeHint> =
            mapOf(
                "Corrupted plateskirt" to Pleats,
                "Masori body" to Mantle,
                "Masori body (f)" to Mantle,
                "Hueycoatl hide body" to Bib,
                "Hueycoatl hide vambraces" to Vambraces,
                "Bandos tassets" to Tassets,
                "Oathplate legs" to OathLegs,
                "Oathplate chest" to OathChest,
                "Oathplate helm" to Brow,
                "Radiant oathplate legs" to OathLegs,
                "Radiant oathplate chest" to OathChest,
                "Radiant oathplate helm" to Brow,
                "Bearhead" to Beast,
                "Armadyl helmet" to Beast,
                "Armadyl helmet (or)" to Beast,
                "Kyatt hat" to Beast,
                "Larupia hat" to Beast,
                "Graahk headdress" to Beast,
                "Sunfire fanatic helm" to Beast,
                "Helm of raedwald" to Beast,
                "Dragonstone full helm" to Beast,
            )

        private val FACES_OF_WOMEN = setOf("Dragon full helm", "Crystal helm")
        private val SLAYER_HELMETS = listOf("slayer helmet", "slayer helmet (i)")

        fun of(name: String): EdgeHint? {
            val lowercase = name.lowercase()
            return when {
                SLAYER_HELMETS.any(lowercase::endsWith) -> Beast
                lowercase.endsWith(" halo") -> Halo
                else -> byName[name]
            }
        }

        /** Some helmets have another shape on women, which the rules for men do not fit. */
        fun ofWoman(name: String): EdgeHint? = if (name in FACES_OF_WOMEN) Beast else of(name)
    }
}
