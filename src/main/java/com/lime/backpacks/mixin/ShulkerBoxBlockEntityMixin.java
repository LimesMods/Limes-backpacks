package com.lime.backpacks.mixin;

import com.lime.backpacks.BackpackItem;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ShulkerBoxBlockEntity.class)
abstract class ShulkerBoxBlockEntityMixin {
    // Hoppers bypass the shulker menu's container-item check.
    @Inject(method = "canPlaceItemThroughFace", at = @At("HEAD"), cancellable = true, require = 1)
    private void limesbackpacks$rejectBackpack(int slot, ItemStack stack, Direction side,
                                               CallbackInfoReturnable<Boolean> result) {
        if (stack.getItem() instanceof BackpackItem) result.setReturnValue(false);
    }
}
