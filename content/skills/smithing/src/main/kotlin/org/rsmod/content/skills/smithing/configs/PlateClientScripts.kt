package org.rsmod.content.skills.smithing.configs

import org.rsmod.api.type.builders.clientscript.ClientScriptBuilder

/**
 * The files in `resources` are the compiled versions of the scripts below.
 *
 * This one writes text (e.g., `+3`) in the bottom right corner of a worn equipment slot:
 * ```
 * [clientscript,wear_fortified_level](component $component0, int $colour1, string $text0)
 * // The slot already has three children: its background, the obj and the empty slot icon.
 * if (cc_find($component0, 2) = false) {
 *     return;
 * }
 * cc_create($component0, ^iftype_text, 3, 0);
 * cc_setsize(3, 1, ^setsize_minus, ^setsize_minus);
 * cc_setposition(0, 0, ^setpos_abs_left, ^setpos_abs_top);
 * cc_setcolour($colour1);
 * cc_settextfont(p11_full);
 * cc_settextalign(^settextalign_right, ^settextalign_bottom, 0);
 * cc_settextshadow(true);
 * cc_settext($text0);
 * ```
 *
 * This one changes what a click on a worn equipment slot says that it does. The name of the obj
 * that comes after it stays the same:
 * ```
 * [clientscript,wear_remove_option](component $component0, string $text0)
 * if_setop(1, $text0, $component0);
 * ```
 *
 * The other three are scripts of the game with one part added to each, right before they set the
 * option `Examine`. It shows two more options on objs that have a text for them, which is only
 * armor that can be fortified, see `FortifiedObjs`:
 * ```
 * cc_setop(8, oc_param($obj, wear_op7));
 * cc_setop(9, oc_param($obj, wear_op8));
 * ```
 * - `[proc,inventory_setophelds]` is for the inventory.
 * - `[proc,wear_updateslot]` is for the worn equipment tab and the equipment stats, with
 *   `if_setop`.
 * - `[proc,interface_inv_draw_slot_big]` is for the inventory next to the equipment stats. Many
 *   other interfaces use it, so there the new part is inside `if ($component =
 *   equipment_side:items)`.
 */
internal object PlateClientScripts : ClientScriptBuilder() {
    /** The id of `[clientscript,wear_fortified_level]` in `clientscript.sym`. */
    const val WORN_TEXT: Int = 20_000

    /** The id of `[clientscript,wear_remove_option]` in `clientscript.sym`. */
    const val REMOVE_OPTION: Int = 20_001

    override fun onPackCs2Task() {
        resourceFile<PlateClientScripts>("cs2/[clientscript,wear_fortified_level]")
        resourceFile<PlateClientScripts>("cs2/[clientscript,wear_remove_option]")
        resourceFile<PlateClientScripts>("cs2/[proc,inventory_setophelds]")
        resourceFile<PlateClientScripts>("cs2/[proc,wear_updateslot]")
        resourceFile<PlateClientScripts>("cs2/[proc,interface_inv_draw_slot_big]")
    }
}
