package org.rsmod.api.type.updater.fortified.edges

/**
 * A part of the body, with the joints of the worn models that move it. They are sorted by name, as
 * the first one counts if two are equally large.
 */
internal enum class BodyPart(vararg val joints: Int) {
    Belt(29, 30),
    Elbow(17, 23),
    Fore(19, 22),
    Hand(27, 28, 67, 68),
    Head(1, 3, 49, 69),
    Heel(47, 48),
    Hip(39, 40, 41, 42, 57, 79, 89, 90),
    Knee(31, 33, 36, 37, 82, 83),
    Neck(2),
    Shin(32, 38, 76, 77),
    Shoulder(21, 25),
    Thigh(34, 35, 43, 44, 166, 167, 80, 81),
    Toe(45, 46),

    /** Also every joint that no other part has. */
    Torso,
    Upper(18, 24, 20, 26);

    companion object {
        private val byJoint = entries.flatMap { part -> part.joints.map { it to part } }.toMap()

        fun of(joint: Int): BodyPart = byJoint[joint] ?: Torso
    }
}
