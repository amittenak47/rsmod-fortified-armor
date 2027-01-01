package org.rsmod.api.type.updater.fortified

/**
 * What a part of a plate is made of, and how thick it looks.
 *
 * @property rim the colour of its sides.
 * @property thickness the sides slope back to the body by this much, at almost 45 degrees.
 * @property rimWidth how far the sides go out, next to the part itself.
 * @property rimDepth how far the sides go back to the body.
 */
internal class Material(
    val paint: Paint,
    val rim: Paint,
    val thickness: Double = 2.0,
    val rimWidth: Double = thickness * 0.95,
    val rimDepth: Double = thickness,
) {
    fun withThickness(thickness: Double): Material = Material(paint, rim, thickness)

    companion object {
        val METAL = Material(Paint.Metal, Paint.METAL_RIM)

        /** Loose pieces of hide on ranged armor. */
        val HIDE = Material(Paint.Hide.Flap, Paint.Hide.FlapRim, thickness = 1.5)

        /** Hide that makes the armor itself look larger. */
        val BODY = Material(Paint.Hide.Body, Paint.Hide.FlapRim, thickness = 1.4)

        /** Slim lines on hide. */
        val LINE = Material(Paint.Hide.Line, Paint.Hide.LineRim, thickness = 1.1)
    }
}
