package com.lime.backpacks;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

public final class BackpackDyeRecipe extends CustomRecipe {
    private static final BackpackDyeRecipe INSTANCE = new BackpackDyeRecipe();
    static final RecipeSerializer<BackpackDyeRecipe> SERIALIZER =
            new RecipeSerializer<>(MapCodec.unit(INSTANCE), StreamCodec.unit(INSTANCE));

    public interface Grid {
        int limesbackpacks$center();
    }

    @Override public RecipeSerializer<BackpackDyeRecipe> getSerializer() { return SERIALIZER; }

    @Override public boolean matches(CraftingInput input, Level level) {
        return !assemble(input).isEmpty();
    }

    @Override
    public ItemStack assemble(CraftingInput input) {
        if (input.ingredientCount() < 2 || input.ingredientCount() > 4) return ItemStack.EMPTY;
        int center = ((Grid) input).limesbackpacks$center();
        if (center < 0) return ItemStack.EMPTY;
        var bag = input.getItem(center);
        if (!(bag.getItem() instanceof BackpackItem item)) return ItemStack.EMPTY;
        var tier = item.getTier();
        var original = BackpackColors.read(bag);
        int body = original.fabric(), roll = original.roll(), metal = original.trim();
        boolean sideUsed = false;
        for (int i = 0; i < input.size(); i++) {
            var ingredient = input.getItem(i);
            if (i == center || ingredient.isEmpty()) continue;
            int dx = i % input.width() - center % input.width();
            int dy = i / input.width() - center / input.width();
            var dye = ingredient.get(DataComponents.DYE);
            if (dy == 0 && Math.abs(dx) == 1 && dye != null && !sideUsed) {
                body = dye.getId();
                sideUsed = true;
            } else if (dx == 0 && dy == -1 && dye != null && tier.hasSleepingBag()) {
                roll = dye.getId();
            } else if (dx == 0 && dy == 1 && tier != BackpackTier.LEATHER) {
                var material = ingredient.get(DataComponents.PROVIDES_TRIM_MATERIAL);
                if (material == null || !material.isBound()) return ItemStack.EMPTY;
                var color = material.value().description().getStyle().getColor();
                if (color == null) return ItemStack.EMPTY;
                metal = color.getValue() & 0xffffff;
            } else return ItemStack.EMPTY;
        }
        var colors = new BackpackColors(body, roll, metal);
        if (original.equals(colors)) return ItemStack.EMPTY;
        var result = bag.copyWithCount(1);
        colors.write(result);
        return result;
    }
}
