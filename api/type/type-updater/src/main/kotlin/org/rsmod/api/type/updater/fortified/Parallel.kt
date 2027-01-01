package org.rsmod.api.type.updater.fortified

/** Uses all processors, and returns the results in the same order as this list. */
internal fun <T, R> List<T>.inParallel(transform: (T) -> R): List<R> =
    parallelStream().map { transform(it) }.toList()
