package com.lime.backpacks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Prediction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.HoneycombItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.WeatheringCopper;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.BlockHitResult;

final class LanternInteraction {
    private LanternInteraction() {}

    static InteractionResult use(Player player, Level level, InteractionHand clicked, BlockHitResult hit) {
        BlockPos pos = hit.getBlockPos();
        if (!player.isShiftKeyDown() || player.isSpectator()
                || !(level.getBlockEntity(pos) instanceof BackpackBlockEntity entity)
                || !BackpackLantern.hasLantern(entity.getBackpack())) return InteractionResult.PASS;

        // Resolve both hands before a main-hand click can pick the backpack up.
        InteractionHand hand = InteractionHand.MAIN_HAND;
        if (!BackpackLantern.accepts(player.getMainHandItem().getItem())
                && (BackpackLantern.accepts(player.getOffhandItem().getItem())
                    || !tool(player.getMainHandItem()))) hand = InteractionHand.OFF_HAND;
        ItemStack held = player.getItemInHand(hand);
        boolean swap = BackpackLantern.accepts(held.getItem());
        if (!swap && !tool(held)) return InteractionResult.PASS;
        if (!player.mayUseItemAt(pos, hit.getDirection(), held)) return InteractionResult.FAIL;
        if (!(level instanceof ServerLevel server)) return InteractionResult.SUCCESS;

        ItemStack bag = entity.getBackpack();
        Block old = Block.byItem(BackpackLantern.item(bag));
        SoundEvent sound;
        ParticleOptions particles = null;
        if (swap) {
            if (held.is(old.asItem())) return InteractionResult.SUCCESS;
            sound = Block.byItem(held.getItem()).defaultBlockState().getSoundType().getPlaceSound();
            BackpackLantern.attach(bag, held.getItem());
            ItemStack returned = new ItemStack(old);
            held.shrink(1);
            if (held.isEmpty()) player.setItemInHand(hand, returned);
            else if (!player.getInventory().add(returned)) player.drop(returned, false, Prediction.SERVER_ONLY);
        } else {
            boolean wax = held.is(Items.HONEYCOMB);
            boolean removeWax = HoneycombItem.WAX_OFF_BY_BLOCK.get().containsKey(old);
            Block next = treatment(old, wax);
            if (next == null) return InteractionResult.SUCCESS;
            BackpackLantern.attach(bag, next.asItem());
            if (wax) held.consume(1, player);
            else held.hurtAndBreak(1, player, hand);
            particles = wax ? ParticleTypes.WAX_ON : removeWax ? ParticleTypes.WAX_OFF : ParticleTypes.SCRAPE;
            sound = wax ? SoundEvents.HONEYCOMB_WAX_ON
                    : removeWax ? SoundEvents.AXE_WAX_OFF.value() : SoundEvents.AXE_SCRAPE.value();
        }
        entity.syncLanternLight();
        entity.setChanged();
        server.playSound(null, pos, sound, SoundSource.BLOCKS, 1, 1);
        if (particles != null) {
            BackpackTier tier = ((BackpackItem) bag.getItem()).getTier();
            int rotation = entity.getBlockState().getValue(BackpackBlock.ROTATION);
            frameParticles(server, pos, tier, rotation, particles);
        }
        return InteractionResult.SUCCESS;
    }

    private static boolean tool(ItemStack stack) {
        return stack.is(Items.HONEYCOMB) || stack.is(ItemTags.AXES);
    }

    static Block treatment(Block block, boolean wax) {
        if (wax) return HoneycombItem.WAXABLES.get().get(block);
        Block bare = HoneycombItem.WAX_OFF_BY_BLOCK.get().get(block);
        return bare != null ? bare : WeatheringCopper.getPrevious(block).orElse(null);
    }

    private static void frameParticles(ServerLevel level, BlockPos pos, BackpackTier tier,
                                       int rotation, ParticleOptions particles) {
        // Sample the upper and lower rims before rotating. No block-wide event or random spread.
        for (int i = 0; i < 12; i++) {
            float side = (i & 2) == 0 ? 1.4f : -1.4f;
            float offset = (level.getRandom().nextFloat() - .5f) * 2.6f;
            boolean alongX = (i & 1) == 0;
            var point = BackpackShapes.lanternPoint(tier, rotation, alongX ? offset : side,
                    i < 6 ? 1.45f : -1.45f, alongX ? side : offset);
            level.sendParticles(particles, pos.getX() + point.x, pos.getY() + point.y,
                    pos.getZ() + point.z, 1, 0, 0, 0, 0);
        }
    }

    static boolean tickWorn(ServerPlayer player, ItemStack stack) {
        if (!BackpackLantern.hasLantern(stack) || !player.level().tickRateManager().runsNormally()) return false;
        Block block = Block.byItem(BackpackLantern.item(stack));
        if (!(block instanceof WeatheringCopper) || WeatheringCopper.getNext(block).isEmpty()) return false;
        int speed = player.level().getGameRules().get(GameRules.RANDOM_TICK_SPEED);
        RandomSource random = player.getRandom();
        // Vanilla samples one of 4096 block positions per random tick attempt.
        boolean changed = false;
        for (int i = 0; i < speed; i++) {
            if (random.nextInt(4096) == 0) changed |= age(stack, player.level(), player.blockPosition(), random);
        }
        return changed;
    }

    static boolean age(ItemStack stack, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!BackpackLantern.hasLantern(stack)) return false;
        Block block = Block.byItem(BackpackLantern.item(stack));
        // ChangeOverTimeBlock's initial roll, then vanilla's stage and nearby copper checks.
        // Apply only the resulting item, never replace the backpack block.
        if (!(block instanceof WeatheringCopper copper) || WeatheringCopper.getNext(block).isEmpty()
                || random.nextFloat() >= 0.05688889F) return false;
        var next = copper.getNextState(block.defaultBlockState(), level, pos, random);
        if (next.isEmpty()) return false;
        BackpackLantern.attach(stack, next.get().getBlock().asItem());
        return true;
    }
}
