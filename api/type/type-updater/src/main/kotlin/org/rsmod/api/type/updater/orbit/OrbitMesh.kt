package org.rsmod.api.type.updater.orbit

import io.netty.buffer.ByteBuf
import io.netty.buffer.Unpooled
import kotlin.math.floor
import org.openrs2.buffer.writeShortSmart

/**
 * A model that is put together from flat triangles. Its points are on a grid that is [GRID] times
 * as fine as the one of normal models, because the plates would visibly shake on their way if they
 * could only be moved by whole units. The spot animation makes the model small again with [RESIZE].
 */
internal class OrbitMesh {
    data class Point(val x: Int, val y: Int, val z: Int, val label: Int)

    data class Face(val a: Int, val b: Int, val c: Int, val colour: Int)

    private val _points = mutableListOf<Point>()
    val points: List<Point>
        get() = _points

    private val _faces = mutableListOf<Face>()
    val faces: List<Face>
        get() = _faces

    /** Returns the number of the new point. */
    fun point(position: Vector, label: Int): Int {
        _points += Point(snap(position.x), snap(position.y), snap(position.z), label)
        return _points.lastIndex
    }

    /** Adds a triangle of which the visible side is the one that points to [outward]. */
    fun triangle(a: Int, b: Int, c: Int, colour: Int, outward: Vector) {
        val normal = (position(b) - position(a)) cross (position(c) - position(a))
        if (normal == Vector.ZERO) {
            return
        }
        _faces += if (normal dot outward < 0) Face(a, c, b, colour) else Face(a, b, c, colour)
    }

    /** Adds the area between the lines [a] to [b] and [c] to [d], split on its short diagonal. */
    fun quad(a: Int, b: Int, c: Int, d: Int, colour: Int, outward: Vector) {
        if ((position(a) - position(d)).length <= (position(b) - position(c)).length) {
            triangle(a, b, d, colour, outward)
            triangle(a, d, c, colour, outward)
        } else {
            triangle(a, b, c, colour, outward)
            triangle(b, d, c, colour, outward)
        }
    }

    /**
     * The client turns everything with the same [label] around the average of those points, and it
     * rounds that average. This adds one more point, which is not part of any face, so that there
     * is nothing to round. Returns the average, in steps of the grid.
     */
    fun addPivot(label: Int): Vector {
        val labelled = _points.filter { it.label == label }
        val count = labelled.size + 1
        fun balance(coordinate: (Point) -> Int): Pair<Int, Int> {
            val sum = labelled.sumOf(coordinate)
            val average = Math.floorDiv(sum, labelled.size)
            val rest = Math.floorMod(-sum - average, count)
            val added = average + if (rest > count / 2) rest - count else rest
            return added to (sum + added) / count
        }
        val (x, averageX) = balance(Point::x)
        val (y, averageY) = balance(Point::y)
        val (z, averageZ) = balance(Point::z)
        _points += Point(x, y, z, label)
        return Vector(averageX.toDouble(), averageY.toDouble(), averageZ.toDouble())
    }

    private fun position(index: Int): Vector =
        with(_points[index]) { Vector(x.toDouble(), y.toDouble(), z.toDouble()) }

    private fun snap(value: Double): Int = floor(value * GRID + 0.5).toInt()

    /** Returns the model file, in the newer one of the two formats that models of armor have. */
    fun encode(): ByteArray {
        val flags = Unpooled.buffer()
        val labels = Unpooled.buffer()
        val coordinates = List(3) { Unpooled.buffer() }
        var last = Point(0, 0, 0, 0)
        for (point in _points) {
            val moved = listOf(point.x - last.x, point.y - last.y, point.z - last.z)
            flags.writeByte(moved.indices.sumOf { if (moved[it] != 0) 1 shl it else 0 })
            labels.writeByte(point.label)
            moved
                .zip(coordinates)
                .filter { it.first != 0 }
                .forEach { (by, data) -> data.writeShortSmart(by) }
            last = point
        }

        val corners = Unpooled.buffer()
        val colours = Unpooled.buffer()
        var corner = 0
        for (face in _faces) {
            for (next in listOf(face.a, face.b, face.c)) {
                corners.writeShortSmart(next - corner)
                corner = next
            }
            colours.writeShort(face.colour)
        }

        val footer = Unpooled.buffer()
        footer.writeShort(_points.size)
        footer.writeShort(_faces.size)
        footer.writeByte(0) // Textures.
        footer.writeByte(1) // Every face has a type, see `FLAT` below.
        footer.writeByte(PRIORITY)
        footer.writeByte(0) // No faces that can be seen through.
        footer.writeByte(0) // No labels for faces.
        footer.writeByte(0) // No faces with a texture.
        footer.writeByte(1) // Every point has a label.
        footer.writeByte(0) // No weights for skeletal animations.
        coordinates.forEach { footer.writeShort(it.readableBytes()) }
        footer.writeShort(corners.readableBytes())
        footer.writeShort(0) // Texture coordinates.
        footer.writeShort(labels.readableBytes())
        footer.writeShort(FORMAT)

        val parts =
            listOf(
                flags,
                _faces.filled(FLAT),
                _faces.filled(NEW_CORNERS),
                labels,
                corners,
                colours,
                *coordinates.toTypedArray(),
                Unpooled.buffer().writeZero(UNUSED_BYTES),
                footer,
            )
        val data = Unpooled.wrappedBuffer(*parts.toTypedArray<ByteBuf>())
        return ByteArray(data.readableBytes()).also(data::readBytes)
    }

    private fun List<Face>.filled(value: Int): ByteBuf =
        Unpooled.wrappedBuffer(ByteArray(size) { value.toByte() })

    companion object {
        /** Steps per unit of a normal model. */
        const val GRID: Int = 8

        /** The size of the spot animation that undoes the [GRID]. `128` is the normal size. */
        const val RESIZE: Int = 128 / GRID

        /**
         * The client paints faces by priority and not by depth. Only `10` and `11` are sorted in
         * between the others, so that a plate can be both in front of the player and behind it.
         */
        private const val PRIORITY = 10

        /** The whole face gets the same light, so that the edges of the metal stay sharp. */
        private const val FLAT = 1

        /** None of the faces share their corners with the one before it. */
        private const val NEW_CORNERS = 1

        /** The client reads two more switches after the points. Both are off. */
        private const val UNUSED_BYTES = 2

        private const val FORMAT = 0xFFFD
    }
}
