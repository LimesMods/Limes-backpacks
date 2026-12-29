package com.lime.backpacks.mixin.client;

import com.lime.backpacks.client.RemoteLanternLights;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "net.irisshaders.iris.uniforms.CommonUniforms", remap = false)
public abstract class IrisRemoteLanternMixin {
    @Inject(method = "addNonDynamicUniforms", at = @At("TAIL"), require = 0, remap = false)
    private static void limesbackpacks$addLights(@Coerce Object holder, @Coerce Object ids,
            @Coerce Object directives, @Coerce Object notifier, CallbackInfo ci) {
        RemoteLanternLights.register(holder);
    }
}
