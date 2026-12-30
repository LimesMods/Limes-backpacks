package com.lime.backpacks.mixin.client;

import com.lime.backpacks.BackpackBlockEntity;
import com.lime.backpacks.client.BackpackTerrainModel;
import java.util.Objects;
import net.fabricmc.fabric.api.blockgetter.v2.RenderDataBlockEntity;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.storage.ValueInput;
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

    @Inject(method = "loadAdditional", at = @At("TAIL"), require = 1)
    private void limesbackpacks$refreshModel(ValueInput input, CallbackInfo ci) {
        var bag = (BackpackBlockEntity) (Object) this;
        if (bag.getLevel() instanceof ClientLevel level) {
            var appearance = BackpackTerrainModel.appearance(bag);
            if (appearance != null && Objects.equals(appearance, limesbackpacks$appearance)) return;
            limesbackpacks$appearance = appearance;
            var state = bag.getBlockState();
            level.sendBlockUpdated(bag.getBlockPos(), state, state, Block.UPDATE_CLIENTS);
        }
    }
}
