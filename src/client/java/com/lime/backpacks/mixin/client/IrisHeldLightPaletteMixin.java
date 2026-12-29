package com.lime.backpacks.mixin.client;

import com.google.common.collect.ImmutableList;
import com.lime.backpacks.client.CarriedLanternLight;
import com.lime.backpacks.client.RemoteLanternLights;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Adjust only the in-memory held-light include before Iris caches it. */
@Pseudo
@Mixin(targets = "net.irisshaders.iris.shaderpack.include.IncludeProcessor", remap = false)
public abstract class IrisHeldLightPaletteMixin {
    @Inject(method = "<init>", at = @At("RETURN"), require = 0, remap = false)
    private void limesbackpacks$resetPalette(CallbackInfo ci) {
        CarriedLanternLight.resetPalette();
        RemoteLanternLights.reset();
    }

    @Inject(method = "process", at = @At("RETURN"), cancellable = true, require = 0, remap = false)
    private void limesbackpacks$tunePalette(@Coerce Object path, CallbackInfoReturnable<ImmutableList<String>> cir) {
        if (path.toString().contains("/lib/lighting/mainLighting.glsl")) {
            var original = cir.getReturnValue();
            var tuned = RemoteLanternLights.tune(original);
            if (tuned != original) cir.setReturnValue(tuned);
            return;
        }
        if (!path.toString().contains("/lib/lighting/heldLighting.glsl")) return;
        var lines = cir.getReturnValue();
        var tuned = CarriedLanternLight.tuneHeldLight(lines);
        if (tuned != lines) cir.setReturnValue(tuned);
    }
}
