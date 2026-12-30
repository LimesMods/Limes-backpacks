package com.lime.backpacks.mixin.client;

import com.lime.backpacks.client.IrisShaderCompat;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.BlockRenderer", remap = false)
public abstract class BackpackLightingMixin implements IrisShaderCompat.FabricLighting {
    // Packed light has 16 steps per level. 13.5 approximates the previous block entity shading.
    @Unique private static final int FABRIC_LIGHT_LIMIT = 13 * 16 + 8;
    @Unique private boolean limesbackpacks$fabric;

    @Override
    public void limesbackpacks$setFabric(boolean fabric) {
        limesbackpacks$fabric = fabric;
    }

    // Keep skylight intact. The fabric receives nearby light, while only the lantern
    // should carry the full light level that shaders interpret as a light source.
    @ModifyExpressionValue(method = "bufferQuad", require = 0, remap = false,
            at = @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/client/render/model/MutableQuadViewImpl;getLight(I)I"))
    private int limesbackpacks$fabricLight(int light) {
        return limesbackpacks$fabric ? (light & 0xffff0000) | Math.min(light & 0xffff, FABRIC_LIGHT_LIMIT) : light;
    }
}
