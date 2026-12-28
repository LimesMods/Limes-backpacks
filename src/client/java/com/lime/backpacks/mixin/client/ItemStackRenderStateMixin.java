package com.lime.backpacks.mixin.client;

import com.lime.backpacks.client.LanternSwing;
import com.lime.backpacks.client.LanternSwingRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemStackRenderState.class)
abstract class ItemStackRenderStateMixin implements LanternSwingRenderState {
    @Unique
    private Identifier limesbackpacks$lanternSprite;

    @Override
    public Identifier limesbackpacks$getLanternSprite() {
        return limesbackpacks$lanternSprite;
    }

    @Override
    public void limesbackpacks$setLanternSprite(Identifier sprite) {
        limesbackpacks$lanternSprite = sprite;
    }

    @Unique
    private LanternSwing.Pose limesbackpacks$lanternPose;
    @Unique
    private boolean limesbackpacks$replaceDarkLanternFaces;

    @Override
    public LanternSwing.Pose limesbackpacks$getLanternPose() {
        return limesbackpacks$lanternPose;
    }

    @Override
    public void limesbackpacks$setLanternPose(LanternSwing.Pose pose) {
        limesbackpacks$lanternPose = pose;
    }

    @Override
    public boolean limesbackpacks$replaceDarkLanternFaces() {
        return limesbackpacks$replaceDarkLanternFaces;
    }

    @Override
    public void limesbackpacks$setReplaceDarkLanternFaces(boolean replace) {
        limesbackpacks$replaceDarkLanternFaces = replace;
    }

    @Inject(method = "clear", at = @At("HEAD"), require = 1)
    private void limesbackpacks$clearLanternPose(CallbackInfo ci) {
        limesbackpacks$lanternSprite = null;
        limesbackpacks$lanternPose = null;
        limesbackpacks$replaceDarkLanternFaces = false;
    }
}
