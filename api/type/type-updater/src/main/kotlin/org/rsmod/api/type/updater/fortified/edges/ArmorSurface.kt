package org.rsmod.api.type.updater.fortified.edges

import kotlin.math.abs
import org.rsmod.api.type.updater.fortified.Vec
import org.rsmod.api.type.updater.fortified.edges.ArmorShape.Companion.NONE
import org.rsmod.game.type.obj.Wearpos

/**
 * Reads how a piece of armor is made: which faces are plain armor, and which sheets of metal or
 * hide they form. [SheetEdges] finds the edges of those.
 *
 * This never changes after it is made, so several threads can use it. The rules for a few pieces
 * divide their sheets in another way, and get a new surface for that.
 *
 * @property sheetOf the number of the sheet of each face, or [NONE] if it is not plain armor.
 */
internal class ArmorSurface
private constructor(
    val shape: ArmorShape,
    val kinds: List<Kind>,
    val sheetOf: IntArray,
    private val measured: Map<Int, Sheet>?,
) {
    /** What a face is. Only plain ones can become metal. */
    enum class Kind {
        Plain,

        /** Trims and emblems. */
        Trim,

        /** Horns, spikes and the tips of wings. */
        Spike,

        /** Skin, faces with a texture, and everything that is black or see-through. */
        Never,
    }

    /**
     * Faces that form one part of the armor: they touch each other, and no other colour or hard
     * fold divides them.
     *
     * @property part the part of the body that most of it is on.
     * @property isSkirt if it hangs in front of both legs or between them.
     * @property isLongSkirt if it also reaches below the knees.
     */
    class Sheet(
        val faces: IntArray,
        box: Box,
        val area: Double,
        val part: BodyPart,
        val isSkirt: Boolean,
        val isLongSkirt: Boolean,
    ) {
        val low: Vec = box.low
        val high: Vec = box.high
        val middle: Vec = box.middle
        val size: Vec = box.size
    }

    val faces: ArmorFaces = shape.faces
    val wearpos: Wearpos = shape.wearpos
    val sides: VisibleSides = shape.sides
    val parts: List<BodyPart> = shape.parts
    val neighbours: List<IntArray> = shape.neighbours

    /** All sheets by their number. */
    val sheets: Map<Int, Sheet> by lazy { measured ?: measure() }

    /** Sheets that meet without a step share their metal, and then they have the same number. */
    val metalOf: IntArray by lazy { findMetal() }

    constructor(
        shape: ArmorShape,
        kinds: List<Kind> = shape.kinds,
    ) : this(shape, kinds, SheetFinder(shape, kinds).sheetOf, measured = null)

    /** Returns the same armor with other sheets. */
    fun withSheets(sheetOf: IntArray): ArmorSurface =
        ArmorSurface(shape, kinds, sheetOf, measured = null)

    /** Returns the same armor, but the [chosen][isChosen] faces are something else. */
    fun withKinds(kind: Kind, isChosen: (face: Int) -> Boolean): ArmorSurface =
        ArmorSurface(shape, List(kinds.size) { if (isChosen(it)) kind else kinds[it] })

    /** The same as [withSheets], but all sheets are still thought to be as large as before. */
    fun withSameSizes(sheetOf: IntArray): ArmorSurface =
        ArmorSurface(shape, kinds, sheetOf, measured = sheets)

    /**
     * Returns the same armor with one more sheet that is made from these [members]. The sheets that
     * they were a part of are still thought to be as large as before.
     */
    fun withSheetOf(members: Collection<Int>, number: Int): ArmorSurface {
        val newKinds = kinds.toMutableList()
        val newSheets = sheetOf.copyOf()
        for (face in members) {
            newKinds[face] = Kind.Plain
            newSheets[face] = number
        }
        return ArmorSurface(shape, newKinds, newSheets, measured = sheets)
    }

    fun sheet(face: Int): Sheet = sheets.getValue(sheetOf[face])

    fun isPlain(face: Int): Boolean = kinds[face] == Kind.Plain

    fun side(face: Int): Double = shape.side(face)

    /** Returns the numbers of all sheets with a face on one of these [parts]. */
    fun sheetsOn(parts: Set<BodyPart>): List<Int> =
        sheetOf.indices
            .filter { sheetOf[it] != NONE && this.parts[it] in parts }
            .map(sheetOf::get)
            .distinct()
            .sorted()

    /** Returns the sheet with the largest area, and of equal ones the first one. */
    fun largestSheet(): Int? = sheets.keys.sorted().maxByOrNull { sheets.getValue(it).area }

    private fun measure(): Map<Int, Sheet> =
        (0 until faces.count)
            .filter { sheetOf[it] != NONE }
            .groupBy { sheetOf[it] }
            .mapValues { (_, members) -> sheet(members.toIntArray()) }

    private fun sheet(members: IntArray): Sheet {
        val corners = members.flatMap { face -> faces.placesOf[face].map(faces.places::get) }
        val areas = HashMap<BodyPart, Double>()
        for (face in members) areas.merge(parts[face], faces.areas[face], Double::plus)
        return Sheet(
            faces = members,
            box = Box.around(corners),
            area = faces.areaOf(members.toList()),
            part = areas.keys.sorted().maxBy(areas::getValue),
            isSkirt = betweenLegs(members, width = 4.0, top = -72) > 40,
            isLongSkirt = betweenLegs(members, width = 2.5, top = -54) > 20,
        )
    }

    /** Returns the area of cloth in the middle that looks to the front or to the back. */
    private fun betweenLegs(members: IntArray, width: Double, top: Int): Double {
        if (wearpos != Wearpos.Legs) return 0.0
        return faces.areaOf(
            members.filter {
                val middle = faces.middles[it]
                abs(middle.x) < width && abs(faces.normals[it].z) > 0.5 && middle.y > top
            }
        )
    }

    private fun findMetal(): IntArray {
        val numbers = sheetOf.filter { it != NONE }.distinct().sorted()
        val indices = numbers.withIndex().associate { (index, number) -> number to index }
        val groups = Groups(numbers.size)
        for (face in 0 until faces.count) {
            for (other in neighbours[face]) {
                if (other == NONE || sheetOf[face] == NONE || sheetOf[other] == NONE) continue
                if ((faces.normals[face] dot faces.normals[other]) > 0.8) {
                    groups.join(indices.getValue(sheetOf[face]), indices.getValue(sheetOf[other]))
                }
            }
        }
        return IntArray(faces.count) {
            if (sheetOf[it] == NONE) NONE else groups.of(indices.getValue(sheetOf[it]))
        }
    }
}
