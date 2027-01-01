package org.rsmod.api.net.rsprot

import com.github.michaelbull.logging.InlineLogger
import jakarta.inject.Inject
import org.openrs2.cache.Cache
import org.rsmod.annotations.Js5Cache
import org.rsmod.api.cache.types.obj.ObjTypeDecoder
import org.rsmod.game.type.obj.FortifiedObjs
import org.rsmod.plugin.scripts.PluginScript
import org.rsmod.plugin.scripts.ScriptContext

/**
 * Looks up which copies of fortified armor are in the cache that the client gets. They are missing
 * if that cache was packed by older code, and then the client has to be sent the normal ids.
 */
class FortifiedObjsScript @Inject constructor(@Js5Cache private val cache: Cache) : PluginScript() {
    private val logger = InlineLogger()

    override fun ScriptContext.startup() {
        FortifiedObjs.load(ObjTypeDecoder.decodeAll(cache).values)
        if (FortifiedObjs.armorIds.isEmpty()) {
            logger.warn {
                "Armor with plates on it looks like normal armor until `packCache` is run."
            }
        }
    }
}
