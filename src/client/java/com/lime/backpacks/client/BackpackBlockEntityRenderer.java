package com.lime.backpacks.client;

import com.lime.backpacks.BackpackBlock;
import com.lime.backpacks.BackpackBlockEntity;
import com.lime.backpacks.BackpackLantern;
import com.lime.backpacks.ModItems;
import com.lime.backpacks.QuiverAmmo;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import java.util.WeakHashMap;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

public final class BackpackBlockEntityRenderer
        implements BlockEntityRenderer<BackpackBlockEntity, BackpackBlockEntityRenderState> {
    private final ItemModelResolver itemModelManager;
    // The client replaces the stack on every block entity update. Weak keys let
    // unloaded chunks go, and a new renderer on resource reload drops all meshes.
    private final WeakHashMap<ItemStack, PlacedBackpackModel> models = new WeakHashMap<>();
    private final PlacedBackpackModel.Baker baker = new PlacedBackpackModel.Baker();

    public BackpackBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
        this.itemModelManager = context.itemModelResolver();
    }

    @Override
    public boolean shouldRender(BackpackBlockEntity entity, Vec3 cameraPos) {
        return BackpackTerrainModel.dynamic(entity.getBackpack())
                && BlockEntityRenderer.super.shouldRender(entity, cameraPos);
    }

    @Override
    public BackpackBlockEntityRenderState createRenderState() {
        return new BackpackBlockEntityRenderState();
    }

    @Override
    public void extractRenderState(BackpackBlockEntity entity, BackpackBlockEntityRenderState state,
                                  float tickProgress, Vec3 cameraPos,
                                  ModelFeatureRenderer.CrumblingOverlay crumblingOverlay) {
        BlockEntityRenderState.extractBase(entity, state, crumblingOverlay);
        state.rotation = entity.getBlockState().getValue(BackpackBlock.ROTATION);
        ItemStack stack = entity.getBackpack();
        state.model = null;
        if (entity.getLevel() == null || !BackpackTerrainModel.dynamic(stack)) return;
        var model = models.get(stack);
        if (model == null || !model.matches(stack)) {
            var body = new PlacedBackpackModel.Part();
            var glow = new PlacedBackpackModel.Part();
            // The chosen quiver model (with or without arrows) stays cached
            // until an inventory update changes the container component.
            itemModelManager.updateForTopItem(body, backpackRenderStack(stack),
                    ItemDisplayContext.GROUND, entity.getLevel(), null, 0);
            Identifier glowModel = lanternGlowModel(stack);
            if (glowModel != null) {
                ItemStack lantern = new ItemStack(BackpackLantern.item(stack));
                lantern.set(DataComponents.ITEM_MODEL, glowModel);
                itemModelManager.updateForTopItem(glow, lantern,
                        ItemDisplayContext.GROUND, entity.getLevel(), null, 0);
            }
            model = baker.bake(stack, body, glow);
            // The component-driven dye tints are marked animated by Minecraft,
            // but are constant for this placed stack until its next update.
            models.put(stack, model);
        }
        state.model = model;
        double distance = entity.getBlockPos().distToCenterSqr(cameraPos);
        state.detail = 0;
        if (distance >= 16 * 16) {
            // Transform camera direction into the rotated model's local axes.
            double yaw = Math.toRadians(com.lime.backpacks.BackpackPlacement.modelRotationDegrees(state.rotation));
            double dx = cameraPos.x - entity.getBlockPos().getX() - 0.5;
            double dz = cameraPos.z - entity.getBlockPos().getZ() - 0.5;
            state.detail = (distance >= 32 * 32 ? 64 : 0)
                    | away(Math.cos(yaw) * dx - Math.sin(yaw) * dz, Direction.WEST, Direction.EAST)
                    | away(Math.sin(yaw) * dx + Math.cos(yaw) * dz, Direction.NORTH, Direction.SOUTH)
                    | away(cameraPos.y - entity.getBlockPos().getY() - 0.5, Direction.DOWN, Direction.UP);
        }
    }

    private static int away(double offset, Direction negative, Direction positive) {
        if (Math.abs(offset) < 1.5) return 0;
        return 1 << (offset > 0 ? negative : positive).ordinal();
    }

    static ItemStack backpackRenderStack(ItemStack backpack) {
        String model = null;
        if (backpack.is(ModItems.DIAMOND_BACKPACK)) {
            model = "diamond_backpack_unlit";
        } else if (backpack.is(ModItems.NETHERITE_BACKPACK)) {
            model = QuiverAmmo.hasStoredArrows(backpack)
                    ? "netherite_backpack_unlit"
                    : "netherite_backpack_empty_quiver_unlit";
        }

        if (model == null || !BackpackLantern.isEnabled(backpack)) return backpack;

        ItemStack renderStack = backpack.copy();
        renderStack.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath("limesbackpacks", model));
        return renderStack;
    }

    static Identifier lanternGlowModel(ItemStack backpack) {
        if (!BackpackLantern.isEnabled(backpack)) return null;
        if (backpack.is(ModItems.DIAMOND_BACKPACK)) {
            return Identifier.fromNamespaceAndPath("limesbackpacks", "diamond_backpack_lantern_glow");
        }
        if (backpack.is(ModItems.NETHERITE_BACKPACK)) {
            return Identifier.fromNamespaceAndPath("limesbackpacks", "netherite_backpack_lantern_glow");
        }
        return null;
    }

    @Override
    public void submit(BackpackBlockEntityRenderState state, PoseStack matrices,
                       SubmitNodeCollector renderQueue, CameraRenderState cameraState) {
        if (state.model == null) return;
        matrices.pushPose();
        matrices.translate(0.5, 0.0, 0.5);
        matrices.mulPose(Axis.YP.rotationDegrees(
                com.lime.backpacks.BackpackPlacement.modelRotationDegrees(state.rotation)));
        state.model.submit(matrices, renderQueue, state.lightCoords, state.detail);
        matrices.popPose();
    }
}
