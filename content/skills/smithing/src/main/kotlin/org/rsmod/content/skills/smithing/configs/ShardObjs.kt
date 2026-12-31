package org.rsmod.content.skills.smithing.configs

import org.rsmod.api.type.builders.obj.ObjBuilder
import org.rsmod.api.type.refs.obj.ObjReferences
import org.rsmod.api.type.script.dsl.ObjPluginBuilder
import org.rsmod.content.skills.smithing.ShardRecipe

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
}

/**
 * The new objs. Each kind has one model (see [ShardModels]) that gets the colours of its metal and
 * gem from [MetalColours] and [GemColours].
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
    }

    private fun buildMetal(
        internal: String,
        metal: String,
        colours: MetalColours,
        gem: GemColours,
    ) {
        build("${internal}_shards") {
            name = "$metal shards"
            desc = "I can combine ${ShardRecipe.SHARDS_PER_PLATE} of these into an armor plate."
            model = ShardModels.SHARDS
            zoom2d = 2500
            xan2d = 420
            yan2d = 60
            recolour(colours)
            stackable = true
            tradeable = true
            iop1 = "Combine"
        }

        build("${internal}_armor_plate") {
            name = "$metal armor plate"
            desc = "I can shape this into a fortified plate on an anvil."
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
            name = "$metal fortified plate"
            desc = "I can use this on the armor I'm wearing to fortify it, or enchant it first."
            model = ShardModels.FORTIFIED_PLATE
            zoom2d = 2300
            xan2d = 120
            yan2d = 1960
            recolour(colours)
            tradeable = true
        }

        build("${internal}_enchanted_fortified_plate") {
            name = "$metal fortified plate (e)"
            desc = "I can use this on the armor I'm wearing to fortify it. It hums with magic."
            model = ShardModels.ENCHANTED_FORTIFIED_PLATE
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
            desc = "I can enchant $metal fortified plates with these."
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
}
