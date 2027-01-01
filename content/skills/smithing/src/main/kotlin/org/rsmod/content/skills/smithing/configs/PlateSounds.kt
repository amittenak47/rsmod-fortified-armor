package org.rsmod.content.skills.smithing.configs

import org.rsmod.api.type.builders.synth.SynthBuilder

/** The new sound effects. The files are in `resources`, and their ids are in `synth.sym`. */
internal object PlateSounds : SynthBuilder() {
    /** The clank of an anvil with a crack, followed by six small pieces of metal landing. */
    const val PLATE_BURST = "plate_burst"

    override fun onPackSynthTask() {
        resourceFile<PlateSounds>("synths/$PLATE_BURST")
    }
}
