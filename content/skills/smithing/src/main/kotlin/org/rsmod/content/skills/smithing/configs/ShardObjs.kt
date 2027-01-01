package org.rsmod.content.skills.smithing.configs

import org.rsmod.api.type.builders.obj.ObjBuilder
import org.rsmod.api.type.refs.obj.ObjReferences
import org.rsmod.api.type.script.dsl.ObjPluginBuilder
import org.rsmod.game.type.obj.FortifiedObjs
import org.rsmod.game.type.obj.ObjType

internal typealias shard_objs = ShardObjs

internal object ShardObjs : ObjReferences() {
    val iron_bar = find("iron_bar")
    val steel_bar = find("steel_bar")
    val mithril_bar = find("mithril_bar")
    val adamantite_bar = find("adamantite_bar")
    val runite_bar = find("runite_bar")

    val iron_shards = find("iron_shards")
    val steel_shards = find("steel_shards")
    val mithril_shards = find("mithril_shards")
    val adamantite_shards = find("adamantite_shards")
    val runite_shards = find("runite_shards")

    val iron_armor_plate = find("iron_armor_plate")
    val steel_armor_plate = find("steel_armor_plate")
    val mithril_armor_plate = find("mithril_armor_plate")
    val adamantite_armor_plate = find("adamantite_armor_plate")
    val runite_armor_plate = find("runite_armor_plate")

    val iron_fortified_plate = find("iron_fortified_plate")
    val steel_fortified_plate = find("steel_fortified_plate")
    val mithril_fortified_plate = find("mithril_fortified_plate")
    val adamantite_fortified_plate = find("adamantite_fortified_plate")
    val runite_fortified_plate = find("runite_fortified_plate")

    val iron_blighted_fortified_plate = find("iron_blighted_fortified_plate")
    val steel_blighted_fortified_plate = find("steel_blighted_fortified_plate")
    val mithril_blighted_fortified_plate = find("mithril_blighted_fortified_plate")
    val adamantite_blighted_fortified_plate = find("adamantite_blighted_fortified_plate")
    val runite_blighted_fortified_plate = find("runite_blighted_fortified_plate")

    val iron_enchanted_fortified_plate = find("iron_enchanted_fortified_plate")
    val steel_enchanted_fortified_plate = find("steel_enchanted_fortified_plate")
    val mithril_enchanted_fortified_plate = find("mithril_enchanted_fortified_plate")
    val adamantite_enchanted_fortified_plate = find("adamantite_enchanted_fortified_plate")
    val runite_enchanted_fortified_plate = find("runite_enchanted_fortified_plate")

    val sapphire = find("sapphire")
    val emerald = find("emerald")
    val ruby = find("ruby")
    val diamond = find("diamond")
    val dragonstone = find("dragonstone")

    val sapphire_studs = find("sapphire_studs")
    val emerald_studs = find("emerald_studs")
    val ruby_studs = find("ruby_studs")
    val diamond_studs = find("diamond_studs")
    val dragonstone_studs = find("dragonstone_studs")

    val needle = find("needle")

    /** Any of these can be used at an anvil. */
    val hammers = listOf(find("hammer"), find("imcando_hammer"))
    val thread = find("thread")

    val dragon_leather_green = find("dragon_leather")
    val dragon_leather_blue = find("dragon_leather_blue")
    val dragon_leather_red = find("dragon_leather_red")
    val dragon_leather_black = find("dragon_leather_black")
    val mystic_fabric = find("mystic_fabric")

    val mystic_hats = mysticPieces("mystic_hat")
    val mystic_robe_tops = mysticPieces("mystic_robe_top")
    val mystic_robe_bottoms = mysticPieces("mystic_robe_bottom")
    val mystic_gloves = mysticPieces("mystic_gloves")
    val mystic_boots = mysticPieces("mystic_boots")

    /** Metal fabric of every metal and material, in the three kinds that plates have as well. */
    private val fabrics: List<ObjType> =
        FabricNames.metals.flatMap { metal ->
            FabricNames.materials.flatMap { material ->
                FabricNames.kinds.map { find(FabricNames.of(metal, it, material)) }
            }
        }

    fun fabric(metal: String, material: String): ObjType = fabric(metal, "", material)

    fun blightedFabric(metal: String, material: String): ObjType =
        fabric(metal, FabricNames.BLIGHTED, material)

    fun enchantedFabric(metal: String, material: String): ObjType =
        fabric(metal, FabricNames.ENCHANTED, material)

    private fun fabric(metal: String, kind: String, material: String): ObjType {
        val name = FabricNames.of(metal, kind, material)
        return fabrics.first { it.internalNameValue == name }
    }

    /** One piece of the mystic set in all of its colours. */
    private fun mysticPieces(name: String): List<ObjType> =
        listOf("", "_dark", "_light", "_dusk").map { find(name + it) }
}

/** The names of metal fabric in `obj.sym`. (e.g., `runite_blighted_fabric_black`) */
private object FabricNames {
    const val BLIGHTED = "blighted_"
    const val ENCHANTED = "enchanted_"

    val metals = listOf("iron", "steel", "mithril", "adamantite", "runite")
    val materials = listOf("green", "blue", "red", "black", "mystic")
    val kinds = listOf("", BLIGHTED, ENCHANTED)

    fun of(metal: String, kind: String, material: String): String =
        "${metal}_${kind}fabric_$material"
}

/**
 * The new objs. Each kind has one model (see [ShardModels]) that gets the colours of its metal, gem
 * and fabric material from [MetalColours], [GemColours] and [MaterialColours].
 */
internal object ShardObjBuilds : ObjBuilder() {
    init {
        buildMetal("iron", "Iron", MetalColours.iron, GemColours.sapphire)
        buildMetal("steel", "Steel", MetalColours.steel, GemColours.emerald)
        buildMetal("mithril", "Mithril", MetalColours.mithril, GemColours.ruby)
        buildMetal("adamantite", "Adamantite", MetalColours.adamantite, GemColours.diamond)
        buildMetal("runite", "Runite", MetalColours.runite, GemColours.dragonstone)

        buildStuds("sapphire", "Sapphire", GemColours.sapphire, metal = "iron")
        buildStuds("emerald", "Emerald", GemColours.emerald, metal = "steel")
        buildStuds("ruby", "Ruby", GemColours.ruby, metal = "mithril")
        buildStuds("diamond", "Diamond", GemColours.diamond, metal = "adamantite")
        buildStuds("dragonstone", "Dragonstone", GemColours.dragonstone, metal = "runite")

        buildMysticFabric()
    }

    private fun buildMetal(
        internal: String,
        metal: String,
        colours: MetalColours,
        gem: GemColours,
    ) {
        buildFabric(internal, metal, "green", MaterialColours.green, colours, gem)
        buildFabric(internal, metal, "blue", MaterialColours.blue, colours, gem)
        buildFabric(internal, metal, "red", MaterialColours.red, colours, gem)
        buildFabric(internal, metal, "black", MaterialColours.black, colours, gem)
        buildFabric(internal, metal, "mystic", MaterialColours.mystic, colours, gem)

        build("${internal}_shards") {
            name = "$metal shards"
            desc = "Magically volatile. Solid armor can't hold these, but a plate or fabric can."
            model = ShardModels.SHARDS
            zoom2d = 2500
            xan2d = 420
            yan2d = 60
            recolour(colours)
            stackable = true
            tradeable = true
        }

        build("${internal}_armor_plate") {
            name = "$metal armor plate (unf)"
            desc = "Unlike solid armor, it has channels to hold volatile shards. They're empty."
            model = ShardModels.ARMOR_PLATE
            zoom2d = 2300
            xan2d = 170
            yan2d = 1930
            zan2d = 60
            xof2d = 6
            recolour(colours)
            tradeable = true
        }

        build("${internal}_fortified_plate") {
            name = "$metal armor plate"
            desc = "Volatile shards fill its channels. I can use it on the armor I'm wearing."
            model = ShardModels.FORTIFIED_PLATE
            iop1 = FortifiedObjs.FORTIFY
            zoom2d = 2300
            xan2d = 120
            yan2d = 1960
            recolour(colours)
            tradeable = true
        }

        build("${internal}_blighted_fortified_plate") {
            name = "Blighted ${metal.lowercase()} plate"
            desc = "Only half its channels are filled. It does nothing outside the Wilderness."
            model = ShardModels.BLIGHTED_FORTIFIED_PLATE
            iop1 = FortifiedObjs.FORTIFY
            zoom2d = 2300
            xan2d = 120
            yan2d = 1960
            recolour(colours.blighted())
            tradeable = true
        }

        build("${internal}_enchanted_fortified_plate") {
            name = "$metal armor plate (e)"
            desc = "It hums with magic. I can use it on the armor I'm wearing."
            model = ShardModels.ENCHANTED_FORTIFIED_PLATE
            iop1 = FortifiedObjs.FORTIFY
            zoom2d = 2300
            xan2d = 120
            yan2d = 1960
            recolour(colours)
            recolourStuds(gem)
            tradeable = true
        }
    }

    private fun buildStuds(internal: String, gem: String, colours: GemColours, metal: String) {
        build("${internal}_studs") {
            name = "$gem studs"
            desc = "I can enchant ${article(metal)} armor plate or fabric with these."
            model = ShardModels.STUDS
            zoom2d = 2350
            xan2d = 300
            yan2d = 60
            // The colours have to start at 1, or the server does not start.
            recol1s = ShardModels.GEM
            recol1d = colours.base
            recol2s = ShardModels.GEM_LIGHT
            recol2d = colours.light
            recol3s = ShardModels.GEM_DARK
            recol3d = colours.dark
            stackable = true
            tradeable = true
        }
    }

    private fun buildMysticFabric() {
        build("mystic_fabric") {
            name = "Mystic fabric"
            desc = "Cut from mystic robes. I can sew metal shards onto it with a needle and thread."
            model = ShardModels.MYSTIC_FABRIC
            zoom2d = 2350
            xan2d = 230
            yan2d = 1930
            recol1s = ShardModels.MATERIAL
            recol1d = MaterialColours.mystic.base
            recol2s = ShardModels.MATERIAL_LIGHT
            recol2d = MaterialColours.mystic.light
            recol3s = ShardModels.MATERIAL_DARK
            recol3d = MaterialColours.mystic.dark
            stackable = true
            tradeable = true
        }
    }

    private fun buildFabric(
        internal: String,
        metal: String,
        material: String,
        materialColours: MaterialColours,
        colours: MetalColours,
        gem: GemColours,
    ) {
        val armor = if (material == "mystic") "magic armor" else "ranged armor"
        build(FabricNames.of(internal, kind = "", material)) {
            name = "$metal fabric ($material)"
            desc = "Volatile shards, woven tight. I can use it on the $armor I'm wearing."
            fabricModel(ShardModels.METAL_FABRIC)
            recolour(colours)
            recolourMaterial(materialColours)
        }

        build(FabricNames.of(internal, FabricNames.BLIGHTED, material)) {
            name = "Blighted ${metal.lowercase()} fabric ($material)"
            desc = "Only half the shards it should have. It does nothing outside the Wilderness."
            fabricModel(ShardModels.BLIGHTED_METAL_FABRIC)
            recolour(colours.blighted())
            recolourMaterial(materialColours.blighted())
        }

        build(FabricNames.of(internal, FabricNames.ENCHANTED, material)) {
            name = "$metal fabric ($material) (e)"
            desc = "It hums with magic. I can use it on the $armor I'm wearing."
            fabricModel(ShardModels.ENCHANTED_METAL_FABRIC)
            recolour(colours)
            recolourMaterial(materialColours)
            recolourFabricStuds(gem)
        }
    }

    private fun ObjPluginBuilder.fabricModel(id: Int) {
        model = id
        iop1 = FortifiedObjs.FORTIFY
        zoom2d = 2480
        xan2d = 120
        yan2d = 1960
        tradeable = true
    }

    private fun article(metal: String): String =
        if (metal.first() in "aeiou") "an $metal" else "a $metal"

    private fun ObjPluginBuilder.recolour(metal: MetalColours) {
        recol1s = ShardModels.METAL
        recol1d = metal.base
        recol2s = ShardModels.METAL_LIGHT
        recol2d = metal.light
        recol3s = ShardModels.METAL_DARK
        recol3d = metal.dark
        recol4s = ShardModels.METAL_SHINE
        recol4d = metal.shine
    }

    /** Comes after the four colours of the metal. */
    private fun ObjPluginBuilder.recolourStuds(gem: GemColours) {
        recol5s = ShardModels.GEM
        recol5d = gem.base
        recol6s = ShardModels.GEM_LIGHT
        recol6d = gem.light
        recol7s = ShardModels.GEM_DARK
        recol7d = gem.dark
    }

    /** Comes after the four colours of the metal. */
    private fun ObjPluginBuilder.recolourMaterial(material: MaterialColours) {
        recol5s = ShardModels.MATERIAL
        recol5d = material.base
        recol6s = ShardModels.MATERIAL_LIGHT
        recol6d = material.light
        recol7s = ShardModels.MATERIAL_DARK
        recol7d = material.dark
    }

    /** Comes after the colours of the metal and the material. */
    private fun ObjPluginBuilder.recolourFabricStuds(gem: GemColours) {
        recol8s = ShardModels.GEM
        recol8d = gem.base
        recol9s = ShardModels.GEM_LIGHT
        recol9d = gem.light
        recol10s = ShardModels.GEM_DARK
        recol10d = gem.dark
    }
}
