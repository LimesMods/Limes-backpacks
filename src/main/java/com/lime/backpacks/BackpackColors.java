package com.lime.backpacks;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.phys.BlockHitResult;

/** Fabric and roll are vanilla dye IDs. Trim is the material's RGB. -1 restores the original texture. */
public record BackpackColors(int fabric, int roll, int trim) {
    private static final String KEY = "limesbackpacks:colors";
    static final BackpackColors ORIGINAL = new BackpackColors(-1, -1, -1);

    public static BackpackColors read(ItemStack stack) {
        var data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return ORIGINAL;
        var tag = data.copyTag().getCompoundOrEmpty(KEY);
        return new BackpackColors(tag.getIntOr("fabric", -1), tag.getIntOr("roll", -1), tag.getIntOr("trim", -1));
    }

    public int mask() {
        return (fabric >= 0 ? 1 : 0) | (roll >= 0 ? 2 : 0) | (trim >= 0 ? 4 : 0);
    }

    void write(ItemStack stack) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, data -> {
            if (mask() == 0) {
                data.remove(KEY);
                return;
            }
            var colors = new CompoundTag();
            if (fabric >= 0) colors.putInt("fabric", fabric);
            if (roll >= 0) colors.putInt("roll", roll);
            if (trim >= 0) colors.putInt("trim", trim);
            data.put(KEY, colors);
        });
    }

    BackpackColors washed(boolean metal) {
        return metal ? new BackpackColors(fabric, roll, -1) : new BackpackColors(-1, -1, trim);
    }

    static InteractionResult wash(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
        var stack = player.getItemInHand(hand);
        if (!(stack.getItem() instanceof BackpackItem) || player.isSpectator()) return InteractionResult.PASS;
        var pos = hit.getBlockPos();
        var state = level.getBlockState(pos);
        if (!state.is(Blocks.WATER_CAULDRON)) return InteractionResult.PASS;
        var current = read(stack);
        var next = current.washed(player.isShiftKeyDown());
        if (current.equals(next) || !player.mayUseItemAt(pos, hit.getDirection(), stack)) return InteractionResult.FAIL;
        if (!level.isClientSide()) {
            next.write(stack);
            LayeredCauldronBlock.lowerFillLevel(state, level, pos);
            player.getInventory().setChanged();
        }
        return InteractionResult.SUCCESS;
    }
}
