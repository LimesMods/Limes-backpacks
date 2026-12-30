package com.lime.backpacks.mixin.client;

import com.lime.backpacks.client.PlacedBackpackModel;
import com.lime.backpacks.client.LanternSwing;
import com.lime.backpacks.client.LanternSprites;
import com.lime.backpacks.client.LanternSwingRenderState;
import java.util.ArrayList;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(ItemStackRenderState.LayerRenderState.class)
abstract class ItemLayerRenderStateMixin {
    @Shadow @Final
    private ItemStackRenderState this$0;

    @Unique
    private static final Identifier limesbackpacks$lantern =
            Identifier.fromNamespaceAndPath("limesbackpacks", "item/vanilla_lantern");
    @Unique
    private static final Identifier limesbackpacks$unlitPane =
            Identifier.fromNamespaceAndPath("limesbackpacks", "item/lantern_unlit_glass");

    // The unlit model uses an unused tint index to mark surfaces replaced by the glow pass.
    // These item models have no tint layers, so the marker leaves their color unchanged.
    @Unique
    private static final int limesbackpacks$replaceableLanternFace = 31;

    @ModifyArg(method = "submit", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitItem(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/item/ItemDisplayContext;III[ILnet/minecraft/client/resources/model/geometry/ItemQuads;Lnet/minecraft/client/renderer/item/ItemStackRenderState$FoilType;)V"),
            index = 6, require = 1)
    private ItemQuads limesbackpacks$swingLantern(ItemQuads quads) {
        if (this$0 instanceof PlacedBackpackModel.Part part) {
            ItemQuads cached = part.cachedFaces();
            if (cached != null) return cached;
        }
        var state = (LanternSwingRenderState) this$0;
        LanternSwing.Pose pose = state.limesbackpacks$getLanternPose();
        boolean replaceDarkFaces = state.limesbackpacks$replaceDarkLanternFaces();
        Identifier variant = state.limesbackpacks$getLanternSprite();
        if ((pose == null && !replaceDarkFaces && variant == null) || quads.isEmpty()) return quads;
        var replacement = variant == null ? null : LanternSprites.resolve(variant);

        Matrix4f swing = pose == null ? null : pose.mount().transform(pose.direction());
        var moved = new ArrayList<BakedQuad>(quads.all().size());
        for (BakedQuad quad : quads.all()) {
            var material = quad.materialInfo();
            if (replaceDarkFaces && material.tintIndex() == limesbackpacks$replaceableLanternFace) continue;
            Identifier sprite = material.sprite().contents().name();
            if (replacement != null && limesbackpacks$lantern.equals(sprite)) {
                quad = LanternSprites.replace(quad, replacement);
            }
            // The backpack and its cloth mount use other sprites. Both the dark
            // panes and the separate glowing pass get exactly the same motion.
            if (swing != null && (limesbackpacks$lantern.equals(sprite) || limesbackpacks$unlitPane.equals(sprite))) {
                moved.add(new BakedQuad(
                        swing.transformPosition(new Vector3f(quad.position0())),
                        swing.transformPosition(new Vector3f(quad.position1())),
                        swing.transformPosition(new Vector3f(quad.position2())),
                        swing.transformPosition(new Vector3f(quad.position3())),
                        quad.packedUV0(), quad.packedUV1(), quad.packedUV2(), quad.packedUV3(),
                        quad.direction(), quad.materialInfo()));
            } else {
                moved.add(quad);
            }
        }
        return ItemQuads.split(moved);
    }
}
