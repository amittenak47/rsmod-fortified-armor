package org.rsmod.api.type.updater.orbit

import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** The three directions of a piece of metal: along its width, along its height and out of it. */
internal data class PlateAxes(val across: Vector, val down: Vector, val out: Vector) {
    companion object {
        /** Plates lean outwards a little at the bottom, as if they were hanging from the top. */
        const val LEAN: Double = 10.0

        /**
         * @param facing the angle that the plate faces, in degrees.
         * @param lean how far its lower end sticks out, in degrees.
         * @param roll how far it is turned in its own plane, in degrees.
         */
        fun of(facing: Double, lean: Double, roll: Double): PlateAxes {
            val leaning = Math.toRadians(lean)
            val turn = Math.toRadians(roll)
            val outward = Vector.outward(facing)
            val level = Vector(-outward.z, 0.0, outward.x)
            val hanging = Vector.DOWN * cos(leaning) + outward * sin(leaning)
            val across = level * cos(turn) + hanging * sin(turn)
            val down = hanging * cos(turn) - level * sin(turn)
            val out = (across cross down).unit()
            return PlateAxes(across, down, if (out dot outward > 0) out else -out)
        }
    }
}

/** The model of the pieces of metal in a ring, and where each of them is in that model. */
internal class OrbitPlates private constructor(val mesh: OrbitMesh, val joints: List<Joint>) {
    /**
     * @property middle where the middle of the piece is, in steps of the grid.
     * @property pivot the point that the client turns it around, in steps of the grid.
     */
    data class Joint(val middle: Vector, val axes: PlateAxes, val pivot: Vector)

    companion object {
        /** The colours that are replaced by the ones of each metal and gem. */
        const val METAL: Int = 20_672
        const val STUDS: Int = 20_704

        /**
         * The client works out the light on a plate once, before it is moved. The plates face this
         * angle in the model, which is between where the light comes from and the shade. So their
         * outer side is a little brighter than the side that faces the player.
         */
        private const val FACING = 30.0

        private val LARGE_STUDS = listOf(-0.42 to -0.45, 0.4 to -0.42, 0.0 to 0.48)
        private val MEDIUM_STUDS = listOf(0.0 to -0.4, 0.0 to 0.42)

        /**
         * Every piece is where it is at the start of the loop, and its label is its number.
         *
         * @param plates the number of plates on the armor.
         */
        fun create(ring: OrbitRing, plates: Int): OrbitPlates {
            val mesh = OrbitMesh()
            val joints =
                List(ring.groups.take(plates).sumOf { it.size }) { index ->
                    val piece = ring.pieces[index]
                    val middle = ring.pose(index, phase = 0.0, rush = 0.0).middle
                    val axes = PlateAxes.of(FACING, PlateAxes.LEAN, piece.roll)
                    mesh.addPiece(piece, middle, axes, label = index)
                    Joint(middle * OrbitMesh.GRID.toDouble(), axes, mesh.addPivot(index))
                }
            return OrbitPlates(mesh, joints)
        }

        /** A thick plate with bevelled edges, which looks the same from both sides. */
        private fun OrbitMesh.addPiece(
            piece: OrbitPiece,
            middle: Vector,
            axes: PlateAxes,
            label: Int,
        ) {
            val isLarge = piece.isLarge
            val isMedium = !isLarge && !piece.isSmall
            val wall = if (isLarge) 2.6 else if (isMedium) 2.0 else 1.3
            val thickness = wall + if (isLarge) 2.0 else if (isMedium) 1.5 else 0.9
            val bevel = min(3.6, piece.width * 0.34)
            val corners = piece.outline.indices

            fun place(x: Double, y: Double, out: Double): Vector =
                axes.across * (x * piece.width) + axes.down * (y * piece.height) + axes.out * out

            fun outline(scaleX: Double, scaleY: Double, out: Double): List<Int> =
                piece.outline.map { (x, y) ->
                    point(middle + place(x * scaleX, y * scaleY, out), label)
                }

            fun sideways(corner: Int): Vector {
                val (x, y) = piece.outline[corner]
                val (nextX, nextY) = piece.outline[(corner + 1) % corners.count()]
                return place((x + nextX) / 2, (y + nextY) / 2, 0.0)
            }

            val front = outline(1.0, 1.0, wall)
            val back = outline(1.0, 1.0, -wall)
            for (i in corners) {
                val next = (i + 1) % corners.count()
                quad(front[i], front[next], back[i], back[next], METAL, sideways(i))
            }

            for ((edge, side) in listOf(front to 1.0, back to -1.0)) {
                val out = axes.out * side
                val insetX = 1 - bevel / piece.width
                val insetY = 1 - bevel / piece.height
                val face = outline(insetX, insetY, side * thickness)
                for (i in corners) {
                    val next = (i + 1) % corners.count()
                    val slope = out + sideways(i).unit() * 0.5
                    quad(edge[i], edge[next], face[i], face[next], METAL, slope)
                }
                for (i in 1 until corners.last) {
                    triangle(face[0], face[i], face[i + 1], METAL, out)
                }
                val studs =
                    if (isLarge) LARGE_STUDS else if (isMedium) MEDIUM_STUDS else emptyList()
                for ((x, y) in studs) {
                    val size = if (isLarge) 1.9 else 1.4
                    addStud(middle + place(x, y, side * thickness), out, size, label)
                }
            }
        }

        /** A small pyramid that stands on a plate. */
        private fun OrbitMesh.addStud(at: Vector, out: Vector, size: Double, label: Int) {
            val side = (out cross Vector.DOWN).unit()
            val other = out cross side
            val base =
                listOf(side, other, -side, -other).map { point(at + out * 0.4 + it * size, label) }
            val top = point(at + out * 2.0, label)
            for (i in base.indices) {
                triangle(base[i], base[(i + 1) % base.size], top, STUDS, out)
            }
        }
    }
}
