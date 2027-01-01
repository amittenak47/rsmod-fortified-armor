package org.rsmod.api.type.builders.synth

import jakarta.inject.Inject
import java.io.FileNotFoundException
import java.io.InputStream
import org.rsmod.api.cache.types.synth.SynthByteDefinition
import org.rsmod.api.type.builders.resource.TypeResourceFile
import org.rsmod.api.type.symbols.name.NameMapping

public class SynthCollector @Inject constructor(private val names: NameMapping) {
    public fun loadAndCollect(builders: Iterable<SynthBuilder>): List<SynthByteDefinition> {
        builders.forEach(SynthBuilder::onPackSynthTask)
        val definitions = builders.flatMap(SynthBuilder::resources).map { it.synthType() }
        val duplicates = definitions.groupBy(SynthByteDefinition::type).filterValues { it.size > 1 }
        check(duplicates.isEmpty()) { "Duplicate synth files found for ids: ${duplicates.keys}" }
        return definitions
    }

    private fun TypeResourceFile.synthType(): SynthByteDefinition {
        val input = clazz.getResourceAsStream(relativePath)
        if (input == null) {
            val message = "Synth resource file not found: path=$relativePath, class=$clazz"
            throw FileNotFoundException(message)
        }
        val fileName = relativePath.substringAfterLast('/')
        val id = checkNotNull(names.synths[fileName]) { "Name not found in `synth.sym`: $fileName" }
        return SynthByteDefinition(id, input.use(InputStream::readAllBytes))
    }
}
