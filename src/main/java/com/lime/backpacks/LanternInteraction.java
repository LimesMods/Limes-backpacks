package com.lime.backpacks;

import net.minecraft.util.math.BlockPos;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.sound.SoundCategory;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.math.random.Random;
import net.minecraft.util.Hand;
import net.minecraft.util.ActionResult;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.HoneycombItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.world.World;
import net.minecraft.block.Block;
import net.minecraft.block.Oxidizable;
import net.minecraft.world.rule.GameRules;
import net.minecraft.util.hit.BlockHitResult;

final class LanternInteraction {
    private LanternInteraction() {}

    static ActionResult use(PlayerEntity player, World level, Hand clicked, BlockHitResult hit) {
        BlockPos pos = hit.getBlockPos();
        if (!player.isSneaking() || player.isSpectator()
                || !(level.getBlockEntity(pos) instanceof BackpackBlockEntity entity)
                || !BackpackLantern.hasLantern(entity.getBackpack())) return ActionResult.PASS;

        // Resolve both hands before a main-hand click can pick the backpack up.
        Hand hand = Hand.MAIN_HAND;
        if (!BackpackLantern.accepts(player.getMainHandStack().getItem())
                && (BackpackLantern.accepts(player.getOffHandStack().getItem())
                    || !tool(player.getMainHandStack()))) hand = Hand.OFF_HAND;
        ItemStack held = player.getStackInHand(hand);
        boolean swap = BackpackLantern.accepts(held.getItem());
        if (!swap && !tool(held)) return ActionResult.PASS;
        if (!player.canPlaceOn(pos, hit.getSide(), held)) return ActionResult.FAIL;
        if (!(level instanceof ServerWorld server)) return ActionResult.SUCCESS;

        ItemStack bag = entity.getBackpack();
        Block old = Block.getBlockFromItem(BackpackLantern.item(bag));
        SoundEvent sound;
        ParticleEffect particles = null;
        if (swap) {
            if (held.isOf(old.asItem())) return ActionResult.SUCCESS;
            sound = Block.getBlockFromItem(held.getItem()).getDefaultState().getSoundGroup().getPlaceSound();
            BackpackLantern.attach(bag, held.getItem());
            ItemStack returned = new ItemStack(old);
            held.decrement(1);
            if (held.isEmpty()) player.setStackInHand(hand, returned);
            else if (!player.getInventory().insertStack(returned)) player.dropItem(returned, false);
        } else {
            boolean wax = held.isOf(Items.HONEYCOMB);
            boolean removeWax = HoneycombItem.WAXED_TO_UNWAXED_BLOCKS.get().containsKey(old);
            Block next = treatment(old, wax);
            if (next == null) return ActionResult.SUCCESS;
            BackpackLantern.attach(bag, next.asItem());
            if (wax) held.decrementUnlessCreative(1, player);
            else held.damage(1, player, hand);
            particles = wax ? ParticleTypes.WAX_ON : removeWax ? ParticleTypes.WAX_OFF : ParticleTypes.SCRAPE;
            sound = wax ? SoundEvents.ITEM_HONEYCOMB_WAX_ON
                    : removeWax ? SoundEvents.ITEM_AXE_WAX_OFF : SoundEvents.ITEM_AXE_SCRAPE;
        }
        entity.syncLanternLight();
        entity.markDirty();
        server.playSound(null, pos, sound, SoundCategory.BLOCKS, 1, 1);
        if (particles != null) {
            BackpackTier tier = ((BackpackItem) bag.getItem()).getTier();
            int rotation = entity.getCachedState().get(BackpackBlock.ROTATION);
            frameParticles(server, pos, tier, rotation, particles);
        }
        return ActionResult.SUCCESS;
    }

    private static boolean tool(ItemStack stack) {
        return stack.isOf(Items.HONEYCOMB) || stack.isIn(ItemTags.AXES);
    }

    static Block treatment(Block block, boolean wax) {
        if (wax) return HoneycombItem.UNWAXED_TO_WAXED_BLOCKS.get().get(block);
        Block bare = HoneycombItem.WAXED_TO_UNWAXED_BLOCKS.get().get(block);
        return bare != null ? bare : Oxidizable.getDecreasedOxidationBlock(block).orElse(null);
    }

    private static void frameParticles(ServerWorld level, BlockPos pos, BackpackTier tier,
                                       int rotation, ParticleEffect particles) {
        // Sample the upper and lower rims before rotating. No block-wide event or random spread.
        for (int i = 0; i < 12; i++) {
            float side = (i & 2) == 0 ? 1.4f : -1.4f;
            float offset = (level.getRandom().nextFloat() - .5f) * 2.6f;
            boolean alongX = (i & 1) == 0;
            var point = BackpackShapes.lanternPoint(tier, rotation, alongX ? offset : side,
                    i < 6 ? 1.45f : -1.45f, alongX ? side : offset);
            level.spawnParticles(particles, pos.getX() + point.x, pos.getY() + point.y,
                    pos.getZ() + point.z, 1, 0, 0, 0, 0);
        }
    }

    static boolean tickWorn(ServerPlayerEntity player, ItemStack stack) {
        if (!BackpackLantern.hasLantern(stack) || !player.getEntityWorld().getTickManager().shouldTick()) return false;
        Block block = Block.getBlockFromItem(BackpackLantern.item(stack));
        if (!(block instanceof Oxidizable) || Oxidizable.getIncreasedOxidationBlock(block).isEmpty()) return false;
        int speed = player.getEntityWorld().getGameRules().getValue(GameRules.RANDOM_TICK_SPEED);
        Random random = player.getRandom();
        // Vanilla samples one of 4096 block positions per random tick attempt.
        boolean changed = false;
        for (int i = 0; i < speed; i++) {
            if (random.nextInt(4096) == 0) changed |= age(stack, player.getEntityWorld(), player.getBlockPos(), random);
        }
        return changed;
    }

    static boolean age(ItemStack stack, ServerWorld level, BlockPos pos, Random random) {
        if (!BackpackLantern.hasLantern(stack)) return false;
        Block block = Block.getBlockFromItem(BackpackLantern.item(stack));
        // ChangeOverTimeBlock's initial roll, then vanilla's stage and nearby copper checks.
        // Apply only the resulting item, never replace the backpack block.
        if (!(block instanceof Oxidizable copper) || Oxidizable.getIncreasedOxidationBlock(block).isEmpty()
                || random.nextFloat() >= 0.05688889F) return false;
        var next = copper.tryDegrade(block.getDefaultState(), level, pos, random);
        if (next.isEmpty()) return false;
        BackpackLantern.attach(stack, next.get().getBlock().asItem());
        return true;
    }
}
