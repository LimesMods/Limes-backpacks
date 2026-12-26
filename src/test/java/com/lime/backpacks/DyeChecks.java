package com.lime.backpacks;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.text.Text;
import net.minecraft.item.equipment.trim.ArmorTrimAssets;
import net.minecraft.util.DyeColor;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.recipe.input.CraftingRecipeInput;
import net.minecraft.item.equipment.trim.ArmorTrimMaterial;

final class DyeChecks {
    private static final BackpackDyeRecipe RECIPE = new BackpackDyeRecipe(net.minecraft.recipe.book.CraftingRecipeCategory.MISC);
    private static final net.minecraft.registry.RegistryWrapper.WrapperLookup LOOKUP =
            net.minecraft.registry.DynamicRegistryManager.of(net.minecraft.registry.Registries.REGISTRIES);

    private static void check(boolean ok, String reason) {
        if (!ok) throw new AssertionError(reason);
    }

    private static ItemStack craft(ItemStack bag, Object... slots) {
        var grid = new ArrayList<>(Collections.nCopies(9, ItemStack.EMPTY));
        grid.set(4, bag);
        for (int i = 0; i < slots.length; i += 2) grid.set((int) slots[i], (ItemStack) slots[i+1]);
        var input = CraftingRecipeInput.create(3,3,grid);
        return RECIPE.craft(input, LOOKUP);
    }

    // The test launcher doesn't load vanilla item components from world data.
    private static ItemStack dye(DyeColor color) {
        return new ItemStack(net.minecraft.item.DyeItem.byColor(color));
    }

    static void run() throws Exception {
        var red = dye(DyeColor.RED);
        var blue = dye(DyeColor.BLUE);
        var trim = new ItemStack(Items.DIAMOND);
        trim.set(DataComponentTypes.PROVIDES_TRIM_MATERIAL, new net.minecraft.component.type.ProvidesTrimMaterialComponent(RegistryEntry.of(new ArmorTrimMaterial(
                ArmorTrimAssets.DIAMOND, Text.literal("Diamond").withColor(0x6eecd2)))));
        var leather = new ItemStack(ModItems.LEATHER_BACKPACK);
        check(craft(leather,7,trim).isEmpty(), "Leather trim");
        check(craft(leather,3,red,7,trim).isEmpty(), "Partial invalid recipe");
        check(craft(leather,3,red,5,blue).isEmpty(), "Mixed dyes");
        check(craft(leather,3,red,5,red).isEmpty(), "Duplicate side dye");
        check(craft(leather,0,red).isEmpty() && craft(leather,7,red).isEmpty(), "Misplaced dye");
        check(craft(ItemStack.EMPTY,0,leather,1,red).isEmpty(), "Off-centre pack");
        check(RECIPE.craft(CraftingRecipeInput.create(2,2,List.of(leather,red,ItemStack.EMPTY,ItemStack.EMPTY)), LOOKUP).isEmpty(),
                "Inventory crafting");
        for (var item : List.of(ModItems.LEATHER_BACKPACK, ModItems.COPPER_BACKPACK, ModItems.IRON_BACKPACK,
                ModItems.GOLD_BACKPACK, ModItems.DIAMOND_BACKPACK, ModItems.NETHERITE_BACKPACK)) {
            var bag = new ItemStack(item);
            var tier = ((BackpackItem)item).getTier();
            boolean roll = List.of(BackpackTier.GOLD, BackpackTier.DIAMOND, BackpackTier.NETHERITE).contains(tier);
            check(!craft(bag,7,trim).isEmpty() == (tier != BackpackTier.LEATHER), "Metal " + tier);
            for (var color : DyeColor.values()) {
                var dye = dye(color);
                for (int side : new int[]{3,5})
                    check(BackpackColors.read(craft(bag,side,dye)).fabric() == color.getIndex(), "Fabric " + tier);
                var result = craft(bag,1,dye);
                check(roll ? BackpackColors.read(result).roll() == color.getIndex() : result.isEmpty(), "Roll " + tier);
            }
            check(BackpackColors.read(bag).mask() == 0, "Modified input");
        }
        var bag = new ItemStack(ModItems.NETHERITE_BACKPACK);
        bag.set(DataComponentTypes.CUSTOM_NAME, Text.literal("Trail"));
        BackpackLantern.toggle(bag);
        var inventory = new BackpackInventory(bag,81);
        inventory.setStack(80, new ItemStack(Items.ARROW,7));
        var all = craft(bag,1,blue,3,red,7,trim);
        var changed = craft(all,5,blue);
        var colors = BackpackColors.read(changed);
        check(colors.equals(new BackpackColors(DyeColor.BLUE.getIndex(), DyeColor.BLUE.getIndex(), 0x6eecd2)),
                "Replacing a color must not mix dyes");
        check(colors.washed(true).mask() == 3 && colors.washed(false).mask() == 4, "Separate reset");
        colors.washed(false).washed(true).write(changed);
        check(!BackpackLantern.isEnabled(changed) && ItemStack.areItemsAndComponentsEqual(changed,bag),
                "Name, contents, lantern or custom data changed");
        System.out.println("PASS: 16 dyes, six tiers, table positions, no mixing, combined crafting and separate resets.");
    }
}
