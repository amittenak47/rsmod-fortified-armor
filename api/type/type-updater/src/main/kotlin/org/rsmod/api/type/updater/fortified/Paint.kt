package org.rsmod.api.type.updater.fortified

import org.rsmod.game.type.obj.FortifiedTextures

/** What a face of a plate looks like. The first two are different for each player. */
internal sealed interface Paint {
    /** The client blends the light between smooth faces, which makes them look round. */
    val isSmooth: Boolean
        get() = true

    /** The metal of the plate. */
    data object Metal : Paint

    /** Studs, which have the colour of the gem on enchanted plates. */
    data object Studs : Paint {
        override val isSmooth: Boolean
            get() = false
    }

    /**
     * Ranged armor is made larger with hide that matches it, so these depend on the colours of the
     * armor. See [HideColours].
     */
    enum class Hide : Paint {
        /** The main colour of the armor itself. */
        Body,

        /** Loose pieces of hide below the metal. */
        Flap,
        FlapRim,

        /** Slim lines that stand out on the hide. */
        Line,
        LineRim;

        override val isSmooth: Boolean
            get() = this == Body
    }

    /** A colour that is the same on all armor, in the format of the client. */
    data class Colour(val hsl: Int) : Paint {
        override val isSmooth: Boolean
            get() = false
    }

    companion object {
        /** The dark rim of a metal plate. */
        val METAL_RIM = Colour(hsl = 26)

        fun textureOf(paint: Paint): Int =
            when (paint) {
                Metal -> FortifiedTextures.MAIN
                Studs -> FortifiedTextures.STUDS
                is Hide,
                is Colour -> WornModel.NONE
            }
    }
}
