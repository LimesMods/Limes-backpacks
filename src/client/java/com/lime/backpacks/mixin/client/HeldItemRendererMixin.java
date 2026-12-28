package com.lime.backpacks.mixin.client;

import com.lime.backpacks.BackpackLantern;
import com.lime.backpacks.ModItems;
import com.lime.backpacks.client.LanternSwingRenderState;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.util.Identifier;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemDisplayContext;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Adds the backpack lantern panes after the normal held item has rendered.
 * The backpack itself is switched to its unlit model by QuiverItemModelMixin,
 * so Complementary cannot apply the lantern material to the whole backpack.
 */
@Mixin(HeldItemRenderer.class)
public abstract class HeldItemRendererMixin {
    @Unique
    private final ItemRenderState limesbackpacks$lanternGlow = new ItemRenderState();

    @Inject(method = "renderItem(Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/item/ItemStack;Lnet/minecraft/item/ItemDisplayContext;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;I)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/render/item/ItemRenderState;render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;III)V"),
            require = 1)
    private void limesbackpacks$prepareLanternGlow(LivingEntity player, ItemStack stack, ItemDisplayContext display,
                                                 MatrixStack matrices, OrderedRenderCommandQueue renderQueue, int light,
                                                 CallbackInfo ci, @Local ItemRenderState itemState) {
        ((LanternSwingRenderState) itemState).limesbackpacks$setReplaceDarkLanternFaces(
                BackpackLantern.isEnabled(stack));
    }

    @Inject(
            method = "renderItem(Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/item/ItemStack;Lnet/minecraft/item/ItemDisplayContext;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;I)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/render/item/ItemRenderState;render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;III)V",
                    shift = At.Shift.AFTER
            ),
            require = 1
    )
    private void limesbackpacks$renderLanternGlow(
            LivingEntity player,
            ItemStack stack,
            ItemDisplayContext display,
            MatrixStack matrices,
            OrderedRenderCommandQueue renderQueue,
            int light,
            CallbackInfo ci, @Local ItemRenderState itemState) {
        var base = (LanternSwingRenderState) itemState;
        base.limesbackpacks$setReplaceDarkLanternFaces(false);
        if (!BackpackLantern.isEnabled(stack)) return;

        Identifier model = lanternModel(stack);
        if (model == null) return;

        MinecraftClient client = MinecraftClient.getInstance();
        ItemStack lantern = new ItemStack(BackpackLantern.item(stack));
        lantern.set(DataComponentTypes.ITEM_MODEL, model);
        limesbackpacks$lanternGlow.clear();
        client.getItemModelManager().updateForLivingEntity(
                limesbackpacks$lanternGlow, lantern, display, player);
        ((LanternSwingRenderState) limesbackpacks$lanternGlow).limesbackpacks$setLanternPose(
                base.limesbackpacks$getLanternPose());
        limesbackpacks$lanternGlow.render(
                matrices, renderQueue,
                0xF000F0,
                OverlayTexture.DEFAULT_UV, 0);
    }

    @Unique
    private static Identifier lanternModel(ItemStack stack) {
        if (stack.isOf(ModItems.DIAMOND_BACKPACK)) {
            return Identifier.of("limesbackpacks", "diamond_backpack_lantern_glow");
        }
        if (stack.isOf(ModItems.NETHERITE_BACKPACK)) {
            return Identifier.of("limesbackpacks", "netherite_backpack_lantern_glow");
        }
        return null;
    }

}
