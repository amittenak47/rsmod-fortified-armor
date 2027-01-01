package org.rsmod.api.type.updater.fortified.edges

import kotlin.math.ceil
import org.rsmod.api.type.updater.fortified.Vec
import org.rsmod.game.type.obj.Wearpos

/**
 * Joins all edges of the armor that an [EdgeRule] has a band for. Edges belong to the same band if
 * they touch each other and point the same way. So at a corner of a sheet one band ends, and
 * another one begins.
 */
internal class BandFinder private constructor(private val design: ArmorDesign) {
    private val surface = design.surface
    private val rule = EdgeRule.of(design)

    /** Edges are divided into cells. This is a point between them, which [index] counts. */
    private data class NodeKey(val sheet: Int, val from: Int, val to: Int = -1, val index: Int = 0)

    private class Node(val place: Vec) {
        val widths = ArrayList<Double>()
        val directions = ArrayList<Vec>()
        val neighbours = ArrayList<Node>()
        var outward = Vec.ZERO
        var width = 0.0

        /** The most that fits on the sheet. */
        var limit = 0.0
    }

    private class Cell(val from: Node, val to: Node, val plate: Int?, val edge: SheetEdge) {
        val length = (to.place - from.place).length()
        val ends = listOf(from, to)
    }

    private val nodes = LinkedHashMap<NodeKey, Node>()
    private val cells = ArrayList<Cell>()

    /** Sheets with bright tassets over dark cloth. */
    private val overCloth = HashSet<Int>()

    private fun find(): List<EdgeBand> {
        SheetEdges.find(surface).forEach(::add)
        for (node in nodes.values) {
            node.width = node.widths.sum() / node.widths.size
            node.outward = node.directions.sum().unit()
        }
        repeat(SMOOTHING_ROUNDS) { smoothWidths() }
        for ((sheet, keys) in nodes.keys.groupBy { it.sheet }) {
            limitWidths(sheet, keys.map(nodes::getValue))
        }
        if (surface.wearpos == Wearpos.Torso) limitBelts()
        for (node in nodes.values) if (node.limit < LOWEST_LIMIT) node.width = 0.0
        return connected().mapNotNull(::band)
    }

    private fun add(edge: SheetEdge) {
        val places = surface.faces.places
        val band = rule.band(EdgeRule.Edge(surface, edge))
        val sheet = surface.sheetOf[edge.face]
        val from = places[edge.from]
        val along = places[edge.to] - from
        val count = ceil(along.length() / EdgeSettings.LONGEST_CELL).toInt().coerceAtLeast(1)
        val line =
            (0..count).map { index ->
                val key =
                    when (index) {
                        0 -> NodeKey(sheet, edge.from)
                        count -> NodeKey(sheet, edge.to)
                        else -> NodeKey(sheet, edge.from, edge.to, index)
                    }
                nodes.getOrPut(key) { Node(from + along * index.toDouble() / count.toDouble()) }
            }
        if (band?.isOverCloth == true) overCloth += sheet
        for ((index, node) in line.withIndex()) {
            // The edges of a scaled hide are long, so there the width can change along them.
            val own =
                if (band == null || !design.isScaled) band
                else
                    rule.band(
                        EdgeRule.Edge(
                            surface,
                            edge,
                            from + along * index.toDouble() / count.toDouble(),
                        )
                    )
            node.widths += own?.width ?: 0.0
            node.directions += edge.outward
        }
        for ((first, second) in line.zipWithNext()) {
            first.neighbours += second
            second.neighbours += first
            cells += Cell(first, second, band?.plate, edge)
        }
    }

    private fun smoothWidths() {
        val widths =
            nodes.values.map { node ->
                val around = node.neighbours.fold(0.0) { sum, other -> sum + other.width }
                0.5 * node.width + 0.5 * around / node.neighbours.size
            }
        nodes.values.zip(widths).forEach { (node, width) -> node.width = width }
    }

    /** A band can take less than half of a narrow sheet. */
    private fun limitWidths(sheet: Int, line: List<Node>) {
        val scale =
            when {
                // The narrow lames of a pauldron can have more.
                surface.sheets.getValue(sheet).part == BodyPart.Shoulder -> 1.3
                design.hint == EdgeHint.Mantle || design.hint == EdgeHint.Vambraces -> 1.5
                sheet in overCloth -> 1.5
                else -> 1.0
            }
        for (node in line) {
            var shortest = 1e9
            var opposite = line.first()
            for (other in line) {
                val apart = other.place - node.place
                val distance = apart.length()
                val isOpposite =
                    (node.outward fusedDot other.outward) < -0.2 &&
                        (apart dot -node.outward) > 0.5 * distance
                if (isOpposite && distance < shortest) {
                    shortest = distance
                    opposite = other
                }
            }
            node.limit = shortest * (if (opposite.width < 1) 0.58 else 0.38) * scale
        }
    }

    /** A belt goes around an emblem: it runs out before it, and stays lower. */
    private fun limitBelts() {
        val emblems = Emblems.find(surface)
        if (emblems.isEmpty()) return
        val belts =
            nodes.entries
                .filter { (key, node) ->
                    val part = surface.sheets.getValue(key.sheet).part
                    val isOnTrunk = part == BodyPart.Belt || part == BodyPart.Torso
                    isOnTrunk && node.width > 0 && node.outward.y > 0.5
                }
                .groupBy({ it.key.sheet }, { it.value })
        for (belt in belts.values) {
            val distances = belt.map { node -> emblems.minOf { (it - node.place).length() } - 1.5 }
            val isNear = belt.zip(distances).any { (node, distance) -> distance < 1.2 * node.width }
            if (!isNear) continue
            for ((node, distance) in belt.zip(distances)) {
                node.limit = minOf(node.limit, distance, EdgeSettings.BELT_AROUND_EMBLEM)
            }
        }
    }

    private fun connected(): List<List<Cell>> {
        val live = cells.filter { maxOf(it.from.width, it.to.width) > 0.35 }
        val groups = Groups(live.size)
        val cellsAt = HashMap<Node, MutableList<Int>>()
        for ((index, cell) in live.withIndex()) {
            for (node in cell.ends) {
                val others = cellsAt.getOrPut(node, ::ArrayList)
                for (other in others) {
                    val sameWay = cell.edge.outward dot live[other].edge.outward
                    if (sameWay > 0.05) groups.join(index, other)
                }
                others += index
            }
        }
        return live.indices.groupBy(groups::of).values.map { it.map(live::get) }
    }

    private fun band(cells: List<Cell>): EdgeBand? {
        val lengths = DoubleArray(cells.size) { cells[it].length }
        val length = EdgeMath.sum(lengths)
        if (length <= 0) return null
        val widths =
            DoubleArray(cells.size) {
                val (from, to) = cells[it].ends
                minOf((from.width + to.width) / 2, (from.limit + to.limit) / 2)
            }
        val areas = DoubleArray(cells.size) { widths[it] * lengths[it] }
        val squares = DoubleArray(cells.size) { widths[it] * widths[it] * lengths[it] }
        val middles =
            cells.mapIndexed { i, cell -> (cell.from.place + cell.to.place) / 2.0 * lengths[i] }
        val outward =
            cells.mapIndexed { i, cell -> (cell.from.outward + cell.to.outward) * lengths[i] }
        val middle = middles.sum() / length
        val part = cells.map { surface.parts[it.edge.face] }.mostCommon()
        val sheet = surface.sheetOf[cells.first().edge.face]
        return EdgeBand(
            plate = cells.mapNotNull { it.plate }.ifEmpty { listOf(EdgeBand.NEVER) }.mostCommon(),
            zone = BandZone.of(part),
            sheets = listOf(sheet),
            cells = cells.map(::toBandCell),
            middle = middle,
            width = EdgeMath.sum(squares) / EdgeMath.sum(areas).coerceAtLeast(TINY),
            length = length,
            visible = visible(cells, lengths) / length,
            part = part,
            side = if (middle.x < 0) -1 else 1,
            outward = outward.sum().unit(),
            isOverCloth = sheet in overCloth,
        )
    }

    private fun toBandCell(cell: Cell): EdgeBand.Cell {
        val (from, to) = cell.ends
        return EdgeBand.Cell(from.place, to.place, from.width, to.width, from.limit, to.limit)
    }

    /** Returns the length of all cells with a visible place on them or next to them. */
    private fun visible(cells: List<Cell>, lengths: DoubleArray): Double {
        val normals = cells.map { surface.faces.normals[it.edge.face] }
        val inward = cells.map { (it.from.outward + it.to.outward).unit() }
        val rows =
            listOf(1.0, 2.5, 4.0).map { distance ->
                val points =
                    cells.mapIndexed { i, cell ->
                        (cell.from.place + cell.to.place) / 2.0 - inward[i] * distance
                    }
                surface.sides.seen(points, normals, slack = 2.0)
            }
        return EdgeMath.sum(
            DoubleArray(cells.size) { i -> if (rows.any { it[i] > 0.4 }) lengths[i] else 0.0 }
        )
    }

    companion object {
        private const val SMOOTHING_ROUNDS = 3
        private const val LOWEST_LIMIT = 2.1

        fun find(design: ArmorDesign): List<EdgeBand> = BandFinder(design).find()
    }
}
