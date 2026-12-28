package com.lime.backpacks.client;

import com.google.common.collect.ImmutableList;
import com.lime.backpacks.BackpackLantern;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Selection for Iris's two camera-player light channels; never changes inventory stacks. */
public final class CarriedLanternLight {
    private CarriedLanternLight() {}

    // Reserved only in the matching Complementary held-light lookup. Other packs
    // and older layouts keep using their standard item IDs.
    private static final int WORN_SOUL = 44991;
    private static final int WORN_COPPER = 44992;
    private static volatile boolean customPalette;

    public static void resetPalette() {
        customPalette = false;
    }

    public static ImmutableList<String> tuneHeldLight(ImmutableList<String> lines) {
        if (lines == null) return null;
        String lookup = "GetSpecialBlocklightColor(heldItemId2 - 44000).rgb";
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            if (!line.trim().equals("vec3 heldLightCol2 = " + lookup + ";")) continue;
            // Keep green close to blue for soul fire and suppress the pale violet cast.
            // Complementary normalizes luminance after choosing the color.
            String tuned = line.replace(lookup,
                    "heldItemId2 == " + WORN_SOUL + " ? vec3(0.035, 0.9285, 1.0) : " +
                    "heldItemId2 == " + WORN_COPPER + " ? vec3(0.79, 1.30, 0.91) : " + lookup);
            var result = ImmutableList.<String>builderWithExpectedSize(lines.size())
                    .addAll(lines.subList(0, i)).add(tuned).addAll(lines.subList(i + 1, lines.size())).build();
            customPalette = true;
            return result;
        }
        return lines;
    }

    public static int shaderId(int mappedId, boolean worn, String packName) {
        if (!worn || packName == null || !packName.toLowerCase(java.util.Locale.ROOT).contains("complementary")) {
            return mappedId;
        }
        return switch (mappedId) {
            case 44029 -> customPalette ? WORN_SOUL : 44075;
            case 44084 -> customPalette ? WORN_COPPER : 44008;
            default -> mappedId;
        };
    }

    public static Item select(InteractionHand channel, ItemStack main, ItemStack off,
                              ItemStack worn, int existingBrightness) {
        ItemStack held = channel == InteractionHand.MAIN_HAND ? main : off;
        if (BackpackLantern.isEnabled(held)) return BackpackLantern.item(held);
        // Share the offhand channel without doubling a held backpack or replacing a full-strength light.
        if (channel == InteractionHand.OFF_HAND && existingBrightness < 15
                && !BackpackLantern.isEnabled(main) && BackpackLantern.isEnabled(worn)) {
            return BackpackLantern.item(worn);
        }
        return null;
    }
}
