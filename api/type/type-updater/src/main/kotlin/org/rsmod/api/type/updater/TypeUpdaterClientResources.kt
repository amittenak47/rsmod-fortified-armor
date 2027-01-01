package org.rsmod.api.type.updater

import jakarta.inject.Inject
import java.nio.file.Path
import org.openrs2.cache.Cache
import org.rsmod.annotations.GameCache
import org.rsmod.annotations.Js5Cache
import org.rsmod.api.cache.types.clientscript.ClientScriptByteEncoder
import org.rsmod.api.cache.types.model.ModelByteEncoder
import org.rsmod.api.cache.types.synth.SynthByteEncoder
import org.rsmod.api.type.builders.clientscript.ClientScriptBuilder
import org.rsmod.api.type.builders.clientscript.ClientScriptCollector
import org.rsmod.api.type.builders.model.ModelBuilder
import org.rsmod.api.type.builders.model.ModelCollector
import org.rsmod.api.type.builders.synth.SynthBuilder
import org.rsmod.api.type.builders.synth.SynthCollector

/**
 * Packs only the client scripts, models and synths. When the game server packs cache additions on
 * startup, it replaces the js5 cache with a clean copy, which would otherwise be left without our
 * own client scripts, models and synths.
 */
public class TypeUpdaterClientResources
@Inject
constructor(
    @Js5Cache private val js5CachePath: Path,
    @GameCache private val gameCachePath: Path,
    private val clientscriptCollector: ClientScriptCollector,
    private val modelCollector: ModelCollector,
    private val synthCollector: SynthCollector,
) {
    public fun updateAll(
        clientscripts: Collection<ClientScriptBuilder>,
        models: Collection<ModelBuilder>,
        synths: Collection<SynthBuilder>,
    ) {
        val clientscriptDefinitions = clientscriptCollector.loadAndCollect(clientscripts)
        val modelDefinitions = modelCollector.loadAndCollect(models)
        val synthDefinitions = synthCollector.loadAndCollect(synths)
        for (cachePath in listOf(gameCachePath, js5CachePath)) {
            Cache.open(cachePath).use { cache ->
                ClientScriptByteEncoder.encodeAll(cache, clientscriptDefinitions)
                ModelByteEncoder.encodeAll(cache, modelDefinitions)
                SynthByteEncoder.encodeAll(cache, synthDefinitions)
            }
        }
        clientscripts.forEach(ClientScriptBuilder::cleanup)
        models.forEach(ModelBuilder::cleanup)
        synths.forEach(SynthBuilder::cleanup)
    }
}
