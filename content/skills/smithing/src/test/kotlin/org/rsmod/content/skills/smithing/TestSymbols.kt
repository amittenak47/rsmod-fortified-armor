package org.rsmod.content.skills.smithing

import java.nio.file.Path
import kotlin.io.path.isDirectory
import org.rsmod.api.type.symbols.name.NameLoader
import org.rsmod.game.type.CacheType
import org.rsmod.game.type.TypeResolver

/** Reads the real names and ids in `.data/symbols`, so that tests catch missing ones. */
internal object TestSymbols {
    private val directory: Path =
        generateSequence(Path.of("").toAbsolutePath(), Path::getParent)
            .map { it.resolve(".data").resolve("symbols") }
            .first { it.isDirectory() }

    private val files = mutableMapOf<String, Map<String, Int>>()

    val objs: Map<String, Int>
        get() = read("obj")

    val components: Map<String, Int> by lazy {
        val interfaces = NameLoader.read(directory.resolve("interface.sym"))
        directory
            .resolve("component.sym")
            .toFile()
            .readLines()
            .filter(String::isNotBlank)
            .associate {
                val (id, name) = it.split('\t')
                val (parent, child) = id.split(':')
                name to ((interfaces.getValue(parent) shl 16) or child.toInt())
            }
    }

    fun read(type: String): Map<String, Int> =
        files.getOrPut(type) { NameLoader.read(directory.resolve("$type.sym")) }

    /** Gives every name in [references] (e.g., `BaseObjs`) its real id, like the server does. */
    fun resolve(references: Any, names: Map<String, Int>) {
        for (type in typesOf(references)) {
            names[type.internalNameValue]?.let { TypeResolver[type] = it }
        }
    }

    /** Some references are in a list. (e.g., a piece of armor in all of its colours) */
    fun typesOf(references: Any): List<CacheType> =
        references.javaClass.declaredFields
            .onEach { it.isAccessible = true }
            .map { it.get(references) }
            .flatMap { it as? List<*> ?: listOf(it) }
            .filterIsInstance<CacheType>()
}
