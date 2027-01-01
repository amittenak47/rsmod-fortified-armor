package org.rsmod.api.type.updater.fortified

import java.nio.ByteBuffer

/**
 * Gives ids to the models for plates. Models that are the same share one id. The ids only depend on
 * the order that the models are added in, so that a new cache has the same ones.
 *
 * @param reserved the ids of our other models.
 */
internal class ModelIds(reserved: Set<Int>, ranges: List<IntRange> = FREE_RANGES) {
    private val free = ranges.flatten().filter { it !in reserved }
    private val ids = LinkedHashMap<ByteBuffer, Int>()

    /** All models by their id. */
    val models: Map<Int, ByteArray>
        get() = ids.entries.associate { (data, id) -> id to data.array() }

    fun add(data: ByteArray): Int =
        ids.getOrPut(ByteBuffer.wrap(data)) {
            checkNotNull(free.getOrNull(ids.size)) {
                "There are only enough model ids for ${free.size} different models of plates. " +
                    "Use fewer different shapes, or colours that more armor can share."
            }
        }

    companion object {
        /**
         * The models of the game end at 57,359, and our other ones start at 64,000. This leaves
         * some space for more of those. The client stores the ids in two bytes, and uses 65,535 for
         * no model.
         */
        val FREE_RANGES: List<IntRange> = listOf(57_360..63_999, 64_100..65_534)
    }
}
