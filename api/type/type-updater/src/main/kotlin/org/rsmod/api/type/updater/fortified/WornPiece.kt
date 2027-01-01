package org.rsmod.api.type.updater.fortified

/**
 * The worn models of a piece of armor for men or women, at the height where the client draws them.
 * Shapes are measured on this. It remembers what was measured, so it must only be used by one
 * thread at a time.
 *
 * @property models the models that the client draws, in the same order.
 */
internal class WornPiece(val models: List<WornModel>) {
    class Point(val place: Vec, val label: Int)

    class Triangle(val corners: List<Vec>, val labels: List<Int>, val priority: Int)

    /** All faces that can be seen. */
    val triangles: List<Triangle> =
        models.flatMap { model ->
            (0 until model.faceCount)
                .filter { model.alphas[it] < FIRST_HIDDEN_ALPHA }
                .map { face ->
                    val corners = listOf(model.a[face], model.b[face], model.c[face])
                    Triangle(
                        corners = corners.map(model::point),
                        labels = corners.map { model.labels[it] },
                        priority = model.priorities[face],
                    )
                }
        }

    /** All points with their joints, also the ones that no face uses. */
    val points: List<Point> =
        models.flatMap { model ->
            (0 until model.pointCount).map { Point(model.point(it), model.labels[it]) }
        }

    /** All points that are part of a face, also of hidden ones. */
    val usedPoints: List<Vec> =
        models.flatMap { model ->
            val corners = model.a.toList() + model.b.toList() + model.c.toList()
            corners.distinct().sorted().map(model::point)
        }

    private val limbs = HashMap<Limb.Place, Limb>()
    private val surfaces = HashMap<Surface.View, Surface>()

    /**
     * Returns the priority for a plate that would normally have [base]. It is higher if the client
     * paints more than a few faces of the armor after that, but never higher than [highest].
     */
    fun priority(base: Int, highest: Int): Int =
        (base + 1..highest).lastOrNull { later -> triangles.count { it.priority == later } > 3 }
            ?: base

    fun limb(place: Limb.Place): Limb = limbs.getOrPut(place) { Limb(this, place) }

    fun surface(view: Surface.View): Surface = surfaces.getOrPut(view) { Surface(this, view) }

    companion object {
        /** Faces from this are almost or completely see-through. */
        const val FIRST_HIDDEN_ALPHA = 200
    }
}

internal fun WornModel.point(index: Int): Vec =
    Vec(x[index].toDouble(), y[index].toDouble(), z[index].toDouble())
