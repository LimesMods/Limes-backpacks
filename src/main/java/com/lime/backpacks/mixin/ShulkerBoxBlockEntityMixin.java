package com.lime.backpacks.mixin;

import com.lime.backpacks.BackpackItem;
import net.minecraft.util.math.Direction;
import net.minecraft.item.ItemStack;
import net.minecraft.block.entity.ShulkerBoxBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ShulkerBoxBlockEntity.class)
abstract class ShulkerBoxBlockEntityMixin {
    // Hoppers bypass the shulker menu's container-item check.
    @Inject(method = "canInsert", at = @At("HEAD"), cancellable = true, require = 1)
    private void limesbackpacks$rejectBackpack(int slot, ItemStack stack, Direction side,
                                               CallbackInfoReturnable<Boolean> result) {
        if (stack.getItem() instanceof BackpackItem) result.setReturnValue(false);
    }
}
