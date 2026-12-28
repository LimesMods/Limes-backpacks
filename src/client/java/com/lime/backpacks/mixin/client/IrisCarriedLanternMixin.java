package com.lime.backpacks.mixin.client;

import com.lime.backpacks.BackpackLantern;
import com.lime.backpacks.TrinketsCompat;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import com.lime.backpacks.client.CarriedLanternLight;
import com.lime.backpacks.client.IrisShaderCompat;
import it.unimi.dsi.fastutil.objects.Object2IntFunction;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import org.joml.Vector3f;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Supplies brightness AND the lantern ID to the actual held-light uniforms.
 * Does not change currentRenderedItemId, which controls the backpack's surface material.
 */
@Pseudo
@Mixin(targets = "net.irisshaders.iris.uniforms.IdMapUniforms$HeldItemSupplier", remap = false)
public abstract class IrisCarriedLanternMixin {
    @Shadow @Final private InteractionHand hand;
    @Shadow @Final private Object2IntFunction<Object> itemIdMap;
    @Shadow private int intID;
    @Shadow private int lightValue;
    @Shadow private Vector3f lightColor;
    @Unique private Object limesbackpacks$lanternId;
    @Unique private Item limesbackpacks$lastLantern;
    @Unique private boolean limesbackpacks$lastWorn;
    @Unique private String limesbackpacks$packName;

    @Inject(method = "update", at = @At("TAIL"), require = 1, remap = false)
    private void limesbackpacks$updateCarriedLight(CallbackInfo ci) {
        var player = Minecraft.getInstance().player;
        if (player == null || !player.isAlive() || player.isSpectator()) return;
        ItemStack worn = hand == InteractionHand.OFF_HAND && FabricLoader.getInstance().isModLoaded("trinkets")
                ? BackpackLantern.findEquipped(TrinketsCompat.getBackInventory(player)) : ItemStack.EMPTY;
        Item lantern = CarriedLanternLight.select(hand, player.getMainHandItem(),
                player.getOffhandItem(), worn, lightValue);
        if (lantern == null) return;

        // A held backpack takes priority, even if it has the same lantern as the worn one.
        boolean fromBack = hand == InteractionHand.OFF_HAND && !BackpackLantern.isEnabled(player.getOffhandItem());
        boolean changed = lantern != limesbackpacks$lastLantern || fromBack != limesbackpacks$lastWorn;
        if (changed) {
            limesbackpacks$lastLantern = lantern;
            limesbackpacks$lastWorn = fromBack;
            limesbackpacks$packName = fromBack ? IrisShaderCompat.shaderPackName() : null;
            limesbackpacks$lanternId = null;
            var key = BuiltInRegistries.ITEM.getKey(lantern);
            try {
                limesbackpacks$lanternId = Class.forName(
                        "net.irisshaders.iris.shaderpack.materialmap.NamespacedId")
                        .getConstructor(String.class, String.class).newInstance(key.getNamespace(), key.getPath());
            } catch (ReflectiveOperationException exception) {
                LoggerFactory.getLogger("Lime's Backpacks/Iris Compat")
                        .warn("Cannot resolve Iris's lantern light identifier", exception);
            }
        }
        if (limesbackpacks$lanternId == null) return;
        // Complementary picks the hue from the active pack's item map, independently of brightness.
        int mappedId = itemIdMap.getInt(limesbackpacks$lanternId);
        intID = CarriedLanternLight.shaderId(mappedId, fromBack, limesbackpacks$packName);
        lightValue = 15;
        lightColor = new Vector3f(1.0f);
        if (changed) {
            LoggerFactory.getLogger("Lime's Backpacks/Iris Compat").info(
                    "Carried backpack shader light: channel={}, worn={}, lantern={}, mapped={}, id={}, brightness={}",
                    hand, fromBack, limesbackpacks$lanternId, mappedId, intID, lightValue);
        }
    }
}
