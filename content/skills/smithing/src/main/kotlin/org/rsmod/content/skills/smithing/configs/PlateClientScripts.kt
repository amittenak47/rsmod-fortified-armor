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
 * And this one replaces a script of the game, which the client runs whenever an obj in the
 * inventory is selected (outline `2`) or no longer selected (outline `1`). The first half is what
 * the original does. The second half is new, and opens the worn equipment tab when a fortified
 * plate is selected. Clicking the icon of a tab makes the client drop the selected obj, so without
 * this the only way to get there would be the F key of the tab. High Alchemy does the same thing
 * with the inventory tab.
 *
 * ```
 * [clientscript,cc_outline_swapper](component $component0, int $slot1, int $outline2)
 * if (cc_find($component0, $slot1) = false) {
 *     return;
 * }
 * cc_setoutline($outline2);
 * if ($outline2 ! 2 | $component0 ! inventory:items) {
 *     return;
 * }
 * def_obj $obj3 = inv_getobj(inv, $slot1);
 * if ($obj3 = iron_fortified_plate | $obj3 = steel_fortified_plate | ...) {
 *     ~toplevel_sidebutton_switch(4);
 * }
 * ```
 */
internal object PlateClientScripts : ClientScriptBuilder() {
    /** The id of `[clientscript,wear_fortified_level]` in `clientscript.sym`. */
    const val WORN_TEXT: Int = 20_000

    override fun onPackCs2Task() {
        resourceFile<PlateClientScripts>("cs2/[clientscript,wear_fortified_level]")
        resourceFile<PlateClientScripts>("cs2/[clientscript,cc_outline_swapper]")
    }
}
