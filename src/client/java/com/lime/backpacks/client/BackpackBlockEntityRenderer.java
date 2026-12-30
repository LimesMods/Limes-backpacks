package com.lime.backpacks.client;

import com.lime.backpacks.BackpackBlock;
import com.lime.backpacks.BackpackBlockEntity;
import com.lime.backpacks.BackpackLantern;
import com.lime.backpacks.ModItems;
import com.lime.backpacks.QuiverAmmo;
import net.minecraft.client.item.ItemModelManager;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactory;
import net.minecraft.client.render.block.entity.state.BlockEntityRenderState;
import net.minecraft.client.render.command.ModelCommandRenderer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.ItemDisplayContext;
import net.minecraft.item.ItemStack;
import java.util.WeakHashMap;
import net.minecraft.util.math.Direction;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;

public final class BackpackBlockEntityRenderer
        implements BlockEntityRenderer<BackpackBlockEntity, BackpackBlockEntityRenderState> {
    private final ItemModelManager itemModelManager;

    // The client replaces the stack on every block entity update. Weak keys let
    // unloaded chunks go, and a new renderer on resource reload drops all meshes.
    private final WeakHashMap<ItemStack, PlacedBackpackModel> models = new WeakHashMap<>();
    private final PlacedBackpackModel.Baker baker = new PlacedBackpackModel.Baker();

    public BackpackBlockEntityRenderer(BlockEntityRendererFactory.Context context) {
        this.itemModelManager = context.itemModelManager();
    }

    @Override
    public boolean isInRenderDistance(BackpackBlockEntity entity, Vec3d cameraPos) {
        return BackpackTerrainModel.dynamic(entity.getBackpack())
                && BlockEntityRenderer.super.isInRenderDistance(entity, cameraPos);
    }

    @Override
    public BackpackBlockEntityRenderState createRenderState() {
        return new BackpackBlockEntityRenderState();
    }

    @Override
    public void updateRenderState(BackpackBlockEntity entity, BackpackBlockEntityRenderState state,
                                  float tickProgress, Vec3d cameraPos,
                                  ModelCommandRenderer.CrumblingOverlayCommand crumblingOverlay) {
        BlockEntityRenderState.updateBlockEntityRenderState(entity, state, crumblingOverlay);
        state.rotation = entity.getCachedState().get(BackpackBlock.ROTATION);
        ItemStack stack = entity.getBackpack();
        state.model = null;
        if (entity.getWorld() == null || !BackpackTerrainModel.dynamic(stack)) return;
        var model = models.get(stack);
        if (model == null || !model.matches(stack)) {
            var body = new PlacedBackpackModel.Part();
            var glow = new PlacedBackpackModel.Part();
            // The chosen quiver model (with or without arrows) stays cached
            // until an inventory update changes the container component.
            itemModelManager.clearAndUpdate(body, backpackRenderStack(stack),
                    ItemDisplayContext.GROUND, entity.getWorld(), null, 0);
            Identifier glowModel = lanternGlowModel(stack);
            if (glowModel != null) {
                ItemStack lantern = new ItemStack(BackpackLantern.item(stack));
                lantern.set(DataComponentTypes.ITEM_MODEL, glowModel);
                itemModelManager.clearAndUpdate(glow, lantern,
                        ItemDisplayContext.GROUND, entity.getWorld(), null, 0);
            }
            model = baker.bake(stack, body, glow);
            // The component-driven dye tints are marked animated by Minecraft,
            // but are constant for this placed stack until its next update.
            models.put(stack, model);
        }
        state.model = model;
        double distance = entity.getPos().getSquaredDistanceFromCenter(cameraPos.x, cameraPos.y, cameraPos.z);
        state.detail = 0;
        if (distance >= 16 * 16) {
            // Transform camera direction into the rotated model's local axes.
            double yaw = Math.toRadians(com.lime.backpacks.BackpackPlacement.modelRotationDegrees(state.rotation));
            double dx = cameraPos.x - entity.getPos().getX() - 0.5;
            double dz = cameraPos.z - entity.getPos().getZ() - 0.5;
            state.detail = (distance >= 32 * 32 ? 64 : 0)
                    | away(Math.cos(yaw) * dx - Math.sin(yaw) * dz, Direction.WEST, Direction.EAST)
                    | away(Math.sin(yaw) * dx + Math.cos(yaw) * dz, Direction.NORTH, Direction.SOUTH)
                    | away(cameraPos.y - entity.getPos().getY() - 0.5, Direction.DOWN, Direction.UP);
        }
    }

    private static int away(double offset, Direction negative, Direction positive) {
        if (Math.abs(offset) < 1.5) return 0;
        return 1 << (offset > 0 ? negative : positive).ordinal();
    }

    static ItemStack backpackRenderStack(ItemStack backpack) {
        String model = null;
        if (backpack.isOf(ModItems.DIAMOND_BACKPACK)) {
            model = "diamond_backpack_unlit";
        } else if (backpack.isOf(ModItems.NETHERITE_BACKPACK)) {
            model = QuiverAmmo.hasStoredArrows(backpack)
                    ? "netherite_backpack_unlit"
                    : "netherite_backpack_empty_quiver_unlit";
        }

        if (model == null || !BackpackLantern.isEnabled(backpack)) return backpack;

        ItemStack renderStack = backpack.copy();
        renderStack.set(DataComponentTypes.ITEM_MODEL, Identifier.of("limesbackpacks", model));
        return renderStack;
    }

    static Identifier lanternGlowModel(ItemStack backpack) {
        if (!BackpackLantern.isEnabled(backpack)) return null;
        if (backpack.isOf(ModItems.DIAMOND_BACKPACK)) {
            return Identifier.of("limesbackpacks", "diamond_backpack_lantern_glow");
        }
        if (backpack.isOf(ModItems.NETHERITE_BACKPACK)) {
            return Identifier.of("limesbackpacks", "netherite_backpack_lantern_glow");
        }
        return null;
    }

    @Override
    public void render(BackpackBlockEntityRenderState state, MatrixStack matrices,
                       OrderedRenderCommandQueue renderQueue, CameraRenderState cameraState) {
        if (state.model == null) return;

        matrices.push();
        matrices.translate(0.5, 0.0, 0.5);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(
                com.lime.backpacks.BackpackPlacement.modelRotationDegrees(state.rotation)));

        state.model.submit(matrices, renderQueue, state.lightmapCoordinates, state.detail);
        matrices.pop();
    }
}
