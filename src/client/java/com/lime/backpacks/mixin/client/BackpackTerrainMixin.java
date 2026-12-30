package com.lime.backpacks.mixin.client;

import com.lime.backpacks.BackpackBlockEntity;
import com.lime.backpacks.client.BackpackTerrainModel;
import java.util.Objects;
import net.fabricmc.fabric.api.blockview.v2.RenderDataBlockEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.block.Block;
import net.minecraft.storage.ReadView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BackpackBlockEntity.class)
abstract class BackpackTerrainMixin implements RenderDataBlockEntity {
    @Unique private BackpackTerrainModel.Appearance limesbackpacks$appearance;

    @Override
    public Object getRenderData() {
        return BackpackTerrainModel.snapshot((BackpackBlockEntity) (Object) this);
    }

    @Inject(method = "readData", at = @At("TAIL"), require = 1)
    private void limesbackpacks$refreshModel(ReadView input, CallbackInfo ci) {
        var bag = (BackpackBlockEntity) (Object) this;
        if (bag.getWorld() instanceof ClientWorld level) {
            var appearance = BackpackTerrainModel.appearance(bag);
            if (appearance != null && Objects.equals(appearance, limesbackpacks$appearance)) return;
            limesbackpacks$appearance = appearance;
            var state = bag.getCachedState();
            level.updateListeners(bag.getPos(), state, state, Block.NOTIFY_LISTENERS);
        }
    }
}
