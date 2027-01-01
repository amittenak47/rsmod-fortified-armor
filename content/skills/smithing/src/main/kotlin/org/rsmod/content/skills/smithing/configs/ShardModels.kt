package org.rsmod.content.skills.smithing.configs

import kotlin.math.roundToInt
import org.rsmod.api.type.builders.model.ModelBuilder

/**
 * The models of the new objs, which are also what their inventory icons are drawn from. The files
 * are in `resources`, and their ids have to match the ones in `model.sym`.
 */
internal object ShardModels : ModelBuilder() {
    const val SHARDS: Int = 64_000
    const val ARMOR_PLATE: Int = 64_001
    const val FORTIFIED_PLATE: Int = 64_002
    const val ENCHANTED_FORTIFIED_PLATE: Int = 64_003
    const val STUDS: Int = 64_004

    /** The same as [FORTIFIED_PLATE], but without rivets. */
    const val BLIGHTED_FORTIFIED_PLATE: Int = 64_005

    const val METAL_FABRIC: Int = 64_006
    const val ENCHANTED_METAL_FABRIC: Int = 64_007

    /** The same as [METAL_FABRIC], but without studs. */
    const val BLIGHTED_METAL_FABRIC: Int = 64_008

    const val MYSTIC_FABRIC: Int = 64_009

    /** The colours in the model files that are replaced by the ones of a metal. */
    const val METAL: Int = 61
    const val METAL_LIGHT: Int = 74
    const val METAL_DARK: Int = 44
    const val METAL_SHINE: Int = 95

    /** The colours in the model files that are replaced by the ones of a gem. */
    const val GEM: Int = 43_964
    const val GEM_LIGHT: Int = 43_994
    const val GEM_DARK: Int = 43_944

    /** The colours in the model files that are replaced by the ones of a fabric material. */
    const val MATERIAL: Int = 11_196
    const val MATERIAL_LIGHT: Int = 11_226
    const val MATERIAL_DARK: Int = 11_176

    val names: Map<String, Int> =
        mapOf(
            "metal_shards_model" to SHARDS,
            "armor_plate_model" to ARMOR_PLATE,
            "fortified_plate_model" to FORTIFIED_PLATE,
            "enchanted_fortified_plate_model" to ENCHANTED_FORTIFIED_PLATE,
            "gem_studs_model" to STUDS,
            "blighted_fortified_plate_model" to BLIGHTED_FORTIFIED_PLATE,
            "metal_fabric_model" to METAL_FABRIC,
            "enchanted_metal_fabric_model" to ENCHANTED_METAL_FABRIC,
            "blighted_metal_fabric_model" to BLIGHTED_METAL_FABRIC,
            "mystic_fabric_model" to MYSTIC_FABRIC,
        )

    override fun onPackModelTask() {
        for (name in names.keys) {
            resourceFile<ShardModels>("models/$name")
        }
    }
}

/**
 * Colours are in the format of the game's models: hue (6 bits), saturation (3 bits) and lightness
 * (7 bits). The base colours are the ones that the game uses for objs of the same metal.
 */
internal data class MetalColours(val base: Int, val light: Int, val dark: Int, val shine: Int) {
    /**
     * Returns the much darker colours of blighted metal. The light colour is only used for the rim
     * of a plate. That stays a bit lighter, or else the shape is hard to see in the inventory.
     */
    fun blighted(): MetalColours =
        MetalColours(
            base = base.darker(BLIGHTED),
            light = light.darker(BLIGHTED_RIM),
            dark = dark.darker(BLIGHTED),
            shine = shine.darker(BLIGHTED),
        )

    companion object {
        val iron = MetalColours(base = 33, light = 40, dark = 24, shine = 53)
        val steel = MetalColours(base = 61, light = 74, dark = 44, shine = 99)
        val mithril = MetalColours(base = 43_297, light = 43_304, dark = 43_288, shine = 43_317)
        val adamantite = MetalColours(base = 21_662, light = 21_669, dark = 21_654, shine = 21_681)
        val runite = MetalColours(base = 36_133, light = 36_141, dark = 36_123, shine = 36_156)

        private const val BLIGHTED = 0.34
        private const val BLIGHTED_RIM = 0.55
    }
}

/** See [MetalColours] for the format. */
internal data class GemColours(val base: Int, val light: Int, val dark: Int) {
    companion object {
        val sapphire = GemColours(base = 43_951, light = 42_964, dark = 43_932)
        val emerald = GemColours(base = 22_443, light = 21_460, dark = 22_433)
        val ruby = GemColours(base = 934, light = 954, dark = 922)
        val diamond = GemColours(base = 222, light = 127, dark = 70)
        val dragonstone = GemColours(base = 51_111, light = 50_752, dark = 50_074)
    }
}

/** The colours of what metal fabric is made of, see [MetalColours] for the format. */
internal data class MaterialColours(val base: Int, val light: Int, val dark: Int) {
    /** Returns the darker colours of blighted fabric. It stays light enough to tell them apart. */
    fun blighted(): MaterialColours =
        MaterialColours(base.darker(BLIGHTED), light.darker(BLIGHTED), dark.darker(BLIGHTED))

    companion object {
        val green = MaterialColours(base = 22_420, light = 22_427, dark = 22_412)
        val blue = MaterialColours(base = 43_929, light = 43_938, dark = 43_919)
        val red = MaterialColours(base = 920, light = 928, dark = 910)
        val black = MaterialColours(base = 15, light = 22, dark = 8)
        val mystic = MaterialColours(base = 40_394, light = 40_288, dark = 40_372)

        private const val BLIGHTED = 0.6
    }
}

/** Returns this colour with [factor] times the lightness, and never completely black. */
private fun Int.darker(factor: Double): Int {
    val lightness = (this and 0x7f) * factor
    return (this and 0x7f.inv()) or maxOf(2, lightness.roundToInt())
}
