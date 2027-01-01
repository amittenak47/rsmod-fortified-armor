package org.rsmod.api.type.builders.resource

import org.rsmod.api.type.builders.clientscript.ClientScriptBuilder
import org.rsmod.api.type.builders.map.MapBuilderList
import org.rsmod.api.type.builders.model.ModelBuilder
import org.rsmod.api.type.builders.synth.SynthBuilder

public data class TypeResourcePack(
    public val maps: MapBuilderList,
    public val clientscripts: Collection<ClientScriptBuilder>,
    public val models: Collection<ModelBuilder>,
    public val synths: Collection<SynthBuilder>,
)
