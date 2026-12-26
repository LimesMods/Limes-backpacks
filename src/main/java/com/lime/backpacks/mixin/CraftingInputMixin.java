package com.lime.backpacks.mixin;

import com.lime.backpacks.BackpackDyeRecipe;
import java.util.List;
import net.minecraft.item.ItemStack;
import net.minecraft.recipe.input.CraftingRecipeInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Vanilla crops empty borders. Preserve the actual table centre without changing other recipes.
@Mixin(CraftingRecipeInput.class)
abstract class CraftingInputMixin implements BackpackDyeRecipe.Grid {
    @Unique private int limesbackpacks$center = -1;
    @Override public int limesbackpacks$center() { return limesbackpacks$center; }

    @Inject(method = "createPositioned", at = @At("RETURN"), require = 1)
    private static void limesbackpacks$rememberCenter(int width, int height, List<ItemStack> stacks,
            CallbackInfoReturnable<CraftingRecipeInput.Positioned> callback) {
        if (width != 3 || height != 3 || stacks.get(4).isEmpty()) return;
        var positioned = callback.getReturnValue();
        var input = positioned.input();
        int center = (1 - positioned.top()) * input.getWidth() + 1 - positioned.left();
        ((CraftingInputMixin) (Object) input).limesbackpacks$center = center;
    }
}
