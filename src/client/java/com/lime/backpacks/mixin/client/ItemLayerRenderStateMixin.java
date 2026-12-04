package com.lime.backpacks.mixin.client;

import com.lime.backpacks.client.LanternSwing;
import com.lime.backpacks.client.LanternSwingRenderState;
import java.util.ArrayList;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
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

    @ModifyArg(method = "submit", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitItem(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/item/ItemDisplayContext;III[ILnet/minecraft/client/resources/model/geometry/ItemQuads;Lnet/minecraft/client/renderer/item/ItemStackRenderState$FoilType;)V"),
            index = 6, require = 1)
    private ItemQuads limesbackpacks$swingLantern(ItemQuads quads) {
        LanternSwing.Pose pose = ((LanternSwingRenderState) this$0).limesbackpacks$getLanternPose();
        if (pose == null || quads.isEmpty()) return quads;

        // The pivot is the upper centre of the moving metal loop in each model.
        float x = (pose.netherite() ? 13.8f : 13.58f) / 16;
        float y = (pose.netherite() ? 12.082f : 12.45f) / 16;
        float z = (pose.netherite() ? 5.949f : 6.031f) / 16;
        Vec3 direction = pose.direction();
        var rotation = new Quaternionf().rotationTo(0, -1, 0,
                (float) direction.x, (float) direction.y, (float) direction.z);
        Matrix4f swing = new Matrix4f().translate(x, y, z).rotate(rotation).translate(-x, -y, -z);
        var moved = new ArrayList<BakedQuad>(quads.all().size());
        for (BakedQuad quad : quads.all()) {
            Identifier sprite = quad.materialInfo().sprite().contents().name();
            // The backpack and its cloth mount use other sprites. Both the dark
            // panes and the separate glowing pass get exactly the same motion.
            if (limesbackpacks$lantern.equals(sprite) || limesbackpacks$unlitPane.equals(sprite)) {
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
