@file:Suppress("SpellCheckingInspection", "unused")

package org.rsmod.api.config.refs

import org.rsmod.api.type.builders.varobjbit.VarObjBitBuilder

typealias varobjs = BaseVarObjBits

object BaseVarObjBits : VarObjBitBuilder() {
    val charges_16383 =
        build("charges_16383") {
            startBit = 0
            endBit = 13
        }

    val tumeken_charges =
        build("tumeken_charges") {
            startBit = 0
            endBit = 14
        }

    val stamina_charges =
        build("stamina_charges") {
            startBit = 0
            endBit = 10
        }

    val snakeboss_blowpipe_darrtype =
        build("snakeboss_blowpipe_darttype") {
            startBit = 0
            endBit = 3
        }

    val snakeboss_blowpipe_dartcount =
        build("snakeboss_blowpipe_dartcount") {
            startBit = 4
            endBit = 17
        }

    val snakeboss_blowpipe_flakes =
        build("snakeboss_blowpipe_flakes") {
            startBit = 18
            endBit = 31
        }

    // The highest bits are used so that armor with charges in the lower bits can be fortified.
    val fortification_1 =
        build("fortification_1") {
            startBit = 19
            endBit = 22
        }

    val fortification_2 =
        build("fortification_2") {
            startBit = 23
            endBit = 26
        }

    val fortification_3 =
        build("fortification_3") {
            startBit = 27
            endBit = 30
        }
}
