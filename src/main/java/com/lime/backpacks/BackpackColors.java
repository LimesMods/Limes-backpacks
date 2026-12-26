package com.lime.backpacks;

import net.minecraft.component.DataComponentTypes;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.Hand;
import net.minecraft.util.ActionResult;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.world.World;
import net.minecraft.block.Blocks;
import net.minecraft.block.LeveledCauldronBlock;
import net.minecraft.util.hit.BlockHitResult;

/** Fabric and roll are vanilla dye IDs. Trim is the material's RGB. -1 restores the original texture. */
public record BackpackColors(int fabric, int roll, int trim) {
    private static final String KEY = "limesbackpacks:colors";
    static final BackpackColors ORIGINAL = new BackpackColors(-1, -1, -1);

    public static BackpackColors read(ItemStack stack) {
        var data = stack.get(DataComponentTypes.CUSTOM_DATA);
        if (data == null) return ORIGINAL;
        var tag = data.copyNbt().getCompoundOrEmpty(KEY);
        return new BackpackColors(tag.getInt("fabric", -1), tag.getInt("roll", -1), tag.getInt("trim", -1));
    }

    public int mask() {
        return (fabric >= 0 ? 1 : 0) | (roll >= 0 ? 2 : 0) | (trim >= 0 ? 4 : 0);
    }

    void write(ItemStack stack) {
        NbtComponent.set(DataComponentTypes.CUSTOM_DATA, stack, data -> {
            if (mask() == 0) {
                data.remove(KEY);
                return;
            }
            var colors = new NbtCompound();
            if (fabric >= 0) colors.putInt("fabric", fabric);
            if (roll >= 0) colors.putInt("roll", roll);
            if (trim >= 0) colors.putInt("trim", trim);
            data.put(KEY, colors);
        });
    }

    BackpackColors washed(boolean metal) {
        return metal ? new BackpackColors(fabric, roll, -1) : new BackpackColors(-1, -1, trim);
    }

    static ActionResult wash(PlayerEntity player, World level, Hand hand, BlockHitResult hit) {
        var stack = player.getStackInHand(hand);
        if (!(stack.getItem() instanceof BackpackItem) || player.isSpectator()) return ActionResult.PASS;
        var pos = hit.getBlockPos();
        var state = level.getBlockState(pos);
        if (!state.isOf(Blocks.WATER_CAULDRON)) return ActionResult.PASS;
        var current = read(stack);
        var next = current.washed(player.isSneaking());
        if (current.equals(next) || !player.canPlaceOn(pos, hit.getSide(), stack)) return ActionResult.FAIL;
        if (!level.isClient()) {
            next.write(stack);
            LeveledCauldronBlock.decrementFluidLevel(state, level, pos);
            player.getInventory().markDirty();
        }
        return ActionResult.SUCCESS;
    }
}
