package org.rsmod.api.type.updater.fortified.edges

import kotlin.math.abs
import org.rsmod.api.type.updater.fortified.ClientColour
import org.rsmod.api.type.updater.fortified.edges.ArmorShape.Companion.NONE
import org.rsmod.api.type.updater.fortified.edges.ArmorShape.Companion.hueDistance
import org.rsmod.api.type.updater.fortified.edges.ArmorSurface.Kind
import org.rsmod.game.type.obj.ArmorStyle
import org.rsmod.game.type.obj.Wearpos

/**
 * One piece of armor while its metal is designed. Everything that looks for bands adds them here,
 * together with what the next ones have to know about it.
 *
 * @property surface changes when a part of the armor turns out to be something else.
 */
internal class ArmorDesign(shape: ArmorShape, val style: ArmorStyle, val hint: EdgeHint?) {
    private val faces = shape.faces

    var surface: ArmorSurface = prepare(ArmorSurface(shape))
        private set

    /** All bands that the armor has so far. */
    val bands: MutableList<EdgeBand> = ArrayList()

    /** How far the metal stands out on sheets that differ from all others. See [MetalForm]. */
    val heights: MutableMap<Int, Double> = HashMap()

    /** What the metal on some sheets has to be drawn after. See [MetalForm]. */
    val priorities: MutableMap<Int, Int> = HashMap()

    /** If the armor is mostly skin, with straps and maybe one shoulder piece. */
    val isBare: Boolean = isMostlySkin()

    val skirt: ShortSkirt? = ShortSkirt.find(surface)

    init {
        if (skirt != null) {
            surface = skirt.surface
            heights[skirt.sheet] = skirt.height
            if (skirt.priority != null) priorities[skirt.sheet] = skirt.priority
        }
    }

    /**
     * Sheets that have the colour of metal already. They stay as they are, so that metal is never
     * next to its own colour.
     */
    val metalColoured: Set<Int> = findMetalColoured()

    /** If plain shoulders have a band around them. */
    var hasShoulderRings: Boolean = false

    /** If there are pointed edges below the knees, which a line down the shins belongs to. */
    var hasSpurs: Boolean = false

    /** Scales with a frame around them. Metal never goes over these. */
    var framedScales: Set<Int> = emptySet()

    /** If all edges of the piece are known, so that none of them has to come early. */
    val isFamous: Boolean
        get() = hint == EdgeHint.Tassets || hint == EdgeHint.OathLegs || hint == EdgeHint.OathChest

    val isScaled: Boolean
        get() = surface.shape.isScaled

    /** Chaps with scales have no edges at all, so all of theirs are made. */
    val isScaledChaps: Boolean
        get() = isScaled && surface.wearpos == Wearpos.Legs

    private fun prepare(surface: ArmorSurface): ArmorSurface =
        when (hint) {
            EdgeHint.Tassets -> {
                // These broad plates have sharp corners, but they are no spikes.
                surface.withKinds(Kind.Plain) {
                    surface.kinds[it] == Kind.Spike &&
                        faces.areas[it] > 20 &&
                        abs(faces.middles[it].x) < 20
                }
            }
            EdgeHint.Brow -> {
                // The lower side of the ridge over the eyes.
                val chin = surface.chin()
                surface.withKinds(Kind.Never) {
                    val middle = faces.middles[it]
                    surface.isPlain(it) &&
                        abs(middle.y - chin + 15) < 3 &&
                        middle.z < -8 &&
                        faces.normals[it].y > -0.1 &&
                        faces.areas[it] < 30
                }
            }
            else -> surface
        }

    private fun isMostlySkin(): Boolean {
        if (surface.wearpos != Wearpos.Torso) return false
        val all = (0 until faces.count).toList()
        return faces.areaOf(all.filter(faces::isSkin)) > 0.5 * faces.areaOf(all)
    }

    private fun findMetalColoured(): Set<Int> {
        // If the colours do not matter, then there is only one material.
        if (surface.shape.reading.ignoresColours) return emptySet()
        val visible = (0 until faces.count).filter { surface.kinds[it] != Kind.Never }
        val plain = visible.filter(surface::isPlain)
        val isMetal = BooleanArray(faces.count) { isLikeMetal(faces.colours[it]) }
        val share =
            faces.areaOf(visible.filter { isMetal[it] }) / faces.areaOf(visible).coerceAtLeast(TINY)
        val others = faces.areaOf(plain.filterNot { isMetal[it] })
        // There have to be enough other sheets for the metal.
        if (share < 0.12 || others < 0.4 * faces.areaOf(plain)) return emptySet()
        return surface.sheets
            .filterValues { sheet ->
                faces.areaOf(sheet.faces.filter { isMetal[it] }) > 0.5 * sheet.area
            }
            .keys
    }

    /** Returns the numbers of all sheets on one of these [parts] that can still get metal. */
    fun sheetsOn(vararg parts: BodyPart): List<Int> =
        surface.sheetsOn(parts.toSet()) - metalColoured

    /**
     * Makes a strap, a belt or a painted border metal as a whole, as it is narrow already.
     *
     * @param height how far it stands out of the armor.
     */
    fun addStrip(
        members: List<Int>,
        plate: Int,
        zone: BandZone,
        height: Double = EdgeSettings.HEIGHT,
    ) {
        val sheet = maxOf(faces.count, surface.sheetOf.max() + 1)
        surface = surface.withSheetOf(members, sheet)
        heights[sheet] = height
        val corners = members.flatMap { face -> faces.placesOf[face].map(faces.places::get) }
        val box = Box.around(corners)
        val length = box.size.length()
        bands +=
            EdgeBand(
                    plate = plate,
                    zone = zone,
                    sheets = listOf(sheet),
                    cells = listOf(EdgeBand.Cell(box.low, box.high, STRIP_WIDTH, STRIP_WIDTH)),
                    middle = corners.sum() / corners.size.toDouble(),
                    width = 4.0,
                    length = length,
                    isFirm = true,
                )
                .also { it.score = it.width * length }
    }

    /**
     * Loose scales are cut where the band below them runs. They have sheets of their own for this,
     * see [sheetBelow].
     */
    fun separateScales() {
        val shape = surface.shape
        if (!shape.isScaled) return
        val below = surface.sheetOf
        surface =
            surface.withSameSizes(
                IntArray(below.size) {
                    if (isLooseScale(it)) below[shape.scaleOn[it]] + FIRST_SCALE else below[it]
                }
            )
    }

    fun isLooseScale(face: Int): Boolean =
        surface.shape.scaleOn[face] != NONE && face !in framedScales

    /** The slanted lower side of a shoulder turns to metal together with the edge above it. */
    fun joinUndersides() {
        if (!isScaled || surface.wearpos != Wearpos.Torso) return
        val withBand = bands.flatMapTo(HashSet()) { it.sheets }
        val sheetOf = surface.sheetOf.copyOf()
        for (face in sheetOf.indices) {
            val isShoulder =
                surface.parts[face] == BodyPart.Shoulder || surface.parts[face] == BodyPart.Upper
            val isSlanted = faces.normals[face].y < 0.85 && surface.shape.isUnderside(face)
            if (sheetOf[face] == NONE || !isShoulder || !isSlanted) continue
            val above =
                surface.neighbours[face].firstOrNull {
                    it != NONE && sheetOf[it] in withBand && !surface.shape.isUnderside(it)
                }
            if (above != null) sheetOf[face] = sheetOf[above]
        }
        surface = surface.withSameSizes(sheetOf)
    }

    companion object {
        /** So wide that the whole strip is inside of it. */
        private const val STRIP_WIDTH = 60.0

        /** The numbers of the sheets of loose scales begin here. */
        private const val FIRST_SCALE = 1_000_000

        private val METAL = ClientColour.of(hue = 35, saturation = 2, lightness = 45)

        fun isScaleSheet(sheet: Int): Boolean = sheet >= FIRST_SCALE

        /** Returns the sheet below a loose scale, and every other sheet as it is. */
        fun sheetBelow(sheet: Int): Int = if (isScaleSheet(sheet)) sheet - FIRST_SCALE else sheet

        private fun isLikeMetal(colour: Int): Boolean =
            hueDistance(ClientColour.hue(colour), ClientColour.hue(METAL)) <= 5 &&
                abs(ClientColour.saturation(colour) - ClientColour.saturation(METAL)) <= 2 &&
                abs(ClientColour.lightness(colour) - ClientColour.lightness(METAL)) <= 18
    }
}

/** Returns the height where the largest sheet of a helmet ends. */
internal fun ArmorSurface.chin(): Double = largestSheet()?.let { sheets.getValue(it).high.y } ?: 0.0
