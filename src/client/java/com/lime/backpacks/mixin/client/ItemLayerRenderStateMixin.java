package com.lime.backpacks.mixin.client;

import com.lime.backpacks.client.PlacedBackpackModel;
import com.lime.backpacks.client.LanternSwing;
import com.lime.backpacks.client.LanternSprites;
import com.lime.backpacks.client.LanternSwingRenderState;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.render.model.BakedQuad;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(ItemRenderState.LayerRenderState.class)
abstract class ItemLayerRenderStateMixin {
    @Shadow @Final
    private ItemRenderState field_55345;

    @Unique
    private static final Identifier limesbackpacks$lantern =
            Identifier.of("limesbackpacks", "item/vanilla_lantern");
    @Unique
    private static final Identifier limesbackpacks$unlitPane =
            Identifier.of("limesbackpacks", "item/lantern_unlit_glass");

    // The unlit model uses an unused tint index to mark surfaces replaced by the glow pass.
    // These item models have no tint layers, so the marker leaves their color unchanged.
    @Unique
    private static final int limesbackpacks$replaceableLanternFace = 31;

    @ModifyArg(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;submitItem(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/item/ItemDisplayContext;III[ILjava/util/List;Lnet/minecraft/client/render/RenderLayer;Lnet/minecraft/client/render/item/ItemRenderState$Glint;)V"),
            index = 6, require = 1)
    private List<BakedQuad> limesbackpacks$swingLantern(List<BakedQuad> quads) {
        if (field_55345 instanceof PlacedBackpackModel.Part part) {
            List<BakedQuad> cached = part.cachedFaces();
            if (cached != null) return cached;
        }
        var state = (LanternSwingRenderState) field_55345;
        LanternSwing.Pose pose = state.limesbackpacks$getLanternPose();
        boolean replaceDarkFaces = state.limesbackpacks$replaceDarkLanternFaces();
        Identifier variant = state.limesbackpacks$getLanternSprite();
        if ((pose == null && !replaceDarkFaces && variant == null) || quads.isEmpty()) return quads;
        var replacement = variant == null ? null : LanternSprites.resolve(variant);

        Matrix4f swing = pose == null ? null : pose.mount().transform(pose.direction());
        var moved = new ArrayList<BakedQuad>(quads.size());
        for (BakedQuad quad : quads) {

            if (replaceDarkFaces && quad.tintIndex() == limesbackpacks$replaceableLanternFace) continue;
            Identifier sprite = quad.sprite().getContents().getId();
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
                        quad.tintIndex(), quad.face(), quad.sprite(), quad.shade(), quad.lightEmission()));
            } else {
                moved.add(quad);
            }
        }
        return moved;
    }
}
