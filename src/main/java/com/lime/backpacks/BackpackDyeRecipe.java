package com.lime.backpacks;

import net.minecraft.recipe.book.CraftingRecipeCategory;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.item.ItemStack;
import net.minecraft.recipe.input.CraftingRecipeInput;
import net.minecraft.recipe.SpecialCraftingRecipe;
import net.minecraft.recipe.RecipeSerializer;
import net.minecraft.world.World;

public final class BackpackDyeRecipe extends SpecialCraftingRecipe {
    static final RecipeSerializer<BackpackDyeRecipe> SERIALIZER = new SpecialRecipeSerializer<>(BackpackDyeRecipe::new);

    public BackpackDyeRecipe(CraftingRecipeCategory category) { super(category); }

    public interface Grid {
        int limesbackpacks$center();
    }

    @Override public RecipeSerializer<BackpackDyeRecipe> getSerializer() { return SERIALIZER; }

    @Override public boolean matches(CraftingRecipeInput input, World level) {
        return !craft(input, level.getRegistryManager()).isEmpty();
    }

    @Override
    public ItemStack craft(CraftingRecipeInput input, RegistryWrapper.WrapperLookup lookup) {
        if (input.getStackCount() < 2 || input.getStackCount() > 4) return ItemStack.EMPTY;
        int center = ((Grid) input).limesbackpacks$center();
        if (center < 0) return ItemStack.EMPTY;
        var bag = input.getStackInSlot(center);
        if (!(bag.getItem() instanceof BackpackItem item)) return ItemStack.EMPTY;
        var tier = item.getTier();
        var original = BackpackColors.read(bag);
        int body = original.fabric(), roll = original.roll(), metal = original.trim();
        boolean sideUsed = false;
        for (int i = 0; i < input.size(); i++) {
            var ingredient = input.getStackInSlot(i);
            if (i == center || ingredient.isEmpty()) continue;
            int dx = i % input.getWidth() - center % input.getWidth();
            int dy = i / input.getWidth() - center / input.getWidth();
            var dye = ingredient.getItem() instanceof net.minecraft.item.DyeItem itemDye ? itemDye.getColor() : null;
            if (dy == 0 && Math.abs(dx) == 1 && dye != null && !sideUsed) {
                body = dye.getIndex();
                sideUsed = true;
            } else if (dx == 0 && dy == -1 && dye != null && tier.hasSleepingBag()) {
                roll = dye.getIndex();
            } else if (dx == 0 && dy == 1 && tier != BackpackTier.LEATHER) {
                var material = ingredient.get(DataComponentTypes.PROVIDES_TRIM_MATERIAL);
                if (material == null) return ItemStack.EMPTY;
                var entry = material.getMaterial(lookup).orElse(null);
                if (entry == null) return ItemStack.EMPTY;
                var color = entry.value().description().getStyle().getColor();
                if (color == null) return ItemStack.EMPTY;
                metal = color.getRgb() & 0xffffff;
            } else return ItemStack.EMPTY;
        }
        var colors = new BackpackColors(body, roll, metal);
        if (original.equals(colors)) return ItemStack.EMPTY;
        var result = bag.copyWithCount(1);
        colors.write(result);
        return result;
    }
}
