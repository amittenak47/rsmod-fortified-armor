package org.rsmod.api.type.builders.synth

import org.rsmod.api.type.builders.resource.ResourceTypeBuilder

/** Adds new sound effects, in the same way as `ModelBuilder` adds new models. */
public abstract class SynthBuilder : ResourceTypeBuilder() {
    /**
     * Registers sound effects to pack. The file name must be the synth symbol name, without a file
     * extension. The file content must be in the game client's own sound effect format.
     *
     * ### Example Usage
     *
     * ```
     * override fun onPackSynthTask() {
     *    resourceFile<MySynthBuilder>("synths/example_synth")
     * }
     * ```
     */
    public abstract fun onPackSynthTask()

    override fun cleanup() {
        resources.clear()
    }
}
