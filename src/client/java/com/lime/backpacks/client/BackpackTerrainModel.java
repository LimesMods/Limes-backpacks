package com.lime.backpacks.client;

import com.lime.backpacks.BackpackBlock;
import com.lime.backpacks.BackpackBlockEntity;
import com.lime.backpacks.BackpackColors;
import com.lime.backpacks.BackpackLantern;
import com.lime.backpacks.BackpackPlacement;
import com.lime.backpacks.ModBlocks;
import com.lime.backpacks.QuiverAmmo;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.wrapper.WrapperBlockStateModel;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Build placed backpacks once with the surrounding section. Only immutable faces reach chunk workers. */
public final class BackpackTerrainModel extends WrapperBlockStateModel {
    private BackpackTerrainModel(BlockStateModel original) {
        super(original);
    }

    static void register() {
        ModelLoadingPlugin.register(context -> context.modifyBlockModelAfterBake().register((model, info) ->
                info.state().is(ModBlocks.BACKPACK_BLOCK) ? new BackpackTerrainModel(model) : model));
    }

    private record Layer(List<BakedQuad> faces, int[] colors, boolean glow) {}
    private record Geometry(ItemQuads quads, Matrix4f transform) {}
    public record Appearance(Identifier model, BackpackColors colors, Identifier sprite, boolean lit,
                              boolean arrows, int rotation) {}

    // Glint needs a moving texture pass. Preserve the existing renderer for it
    // and for stacks with a custom item model supplied by a different pack.
    static boolean dynamic(ItemStack stack) {
        return !stack.isEmpty() && (stack.hasFoil() || !Objects.equals(stack.get(DataComponents.ITEM_MODEL),
                stack.getItem().components().get(DataComponents.ITEM_MODEL)));
    }

    // Inventory packets can arrive on every hopper transfer. Only the first or
    // last arrow affects the mesh. Never use the full contents as a cache key.
    public static Appearance appearance(BackpackBlockEntity entity) {
        var stack = entity.getBackpack();
        var state = entity.getBlockState();
        if (stack.isEmpty() || dynamic(stack) || !state.is(ModBlocks.BACKPACK_BLOCK)) return null;
        return new Appearance(stack.get(DataComponents.ITEM_MODEL), BackpackColors.read(stack),
                LanternSprites.forStack(stack), BackpackLantern.isEnabled(stack),
                QuiverAmmo.hasStoredArrows(stack), state.getValue(BackpackBlock.ROTATION));
    }

    private static BlockStateModelSet generation;
    private static Builder builder;

    // Fabric collects block entity render data before dispatching the section to a worker.
    public static synchronized Object snapshot(BackpackBlockEntity entity) {
        var stack = entity.getBackpack();
        Appearance key = appearance(entity);
        if (key == null) return null;
        var models = Minecraft.getInstance().getModelManager().getBlockStateModelSet();
        if (generation != models || builder == null || builder.flatFabric != IrisShaderCompat.hasFlatFabric()) {
            generation = models;
            builder = new Builder();
        }
        return builder.appearances.computeIfAbsent(key, k -> builder.build(stack, k.rotation));
    }

    @Override
    public Object createGeometryKey(BlockAndTintGetter world, BlockPos pos, BlockState state, RandomSource random) {
        return world.getBlockEntityRenderData(pos);
    }

    @Override
    public void emitQuads(QuadEmitter out, BlockAndTintGetter world, BlockPos pos, BlockState state,
                          RandomSource random, Predicate<Direction> cullTest) {
        if (!(world.getBlockEntityRenderData(pos) instanceof Snapshot snapshot)) return;
        for (Layer layer : snapshot.layers) {
            if (!layer.glow && state.getValue(BackpackBlock.LIT)) {
                IrisShaderCompat.emitFabric(out, () -> emitLayer(out, layer));
            } else {
                emitLayer(out, layer);
            }
        }
    }

    private static void emitLayer(QuadEmitter out, Layer layer) {
        for (var face : layer.faces) {
            var m = face.materialInfo();
            out.fromBakedQuad(face).tintIndex(-1).ambientOcclusion(TriState.FALSE);
            if (m.isTinted() && m.tintIndex() < layer.colors.length) {
                out.multiplyColor(layer.colors[m.tintIndex()]);
            }
            if (layer.glow || m.lightEmission() == 15) out.emissive(true);
            out.emit();
        }
    }

    private record Snapshot(List<Layer> layers) {}

    // Reuse the item pipeline for model selection, quiver, dyes and lantern UVs. Capture the
    // ground transform instead of submitting any item draw calls during the frame.
    private static final class Builder extends SubmitNodeStorage {
        // Bound memory even when players continuously place different combinations.
        // Colors share transformed geometry. Snapshots contain no inventories or worlds.
        final boolean flatFabric = IrisShaderCompat.hasFlatFabric();
        final Map<Appearance, Snapshot> appearances = bounded(16384);
        final Map<Geometry, List<BakedQuad>> geometry = bounded(1024);

        private static <K, V> Map<K, V> bounded(int limit) {
            return new LinkedHashMap<>(64, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<K, V> eldest) {
                    return size() > limit;
                }
            };
        }

        final List<Layer> layers = new ArrayList<>();
        boolean glow;

        Snapshot build(ItemStack stack, int rotation) {
            layers.clear();
            var pose = new PoseStack();
            pose.translate(0.5, 0, 0.5);
            pose.rotateDegrees(Axis.YP, BackpackPlacement.modelRotationDegrees(rotation));
            glow = false;
            capture(pose, BackpackBlockEntityRenderer.backpackRenderStack(stack));
            var overlay = BackpackBlockEntityRenderer.lanternGlowModel(stack);
            if (overlay != null) {
                var lantern = new ItemStack(BackpackLantern.item(stack));
                lantern.set(DataComponents.ITEM_MODEL, overlay);
                glow = true;
                capture(pose, lantern);
            }
            return new Snapshot(List.copyOf(layers));
        }

        private void capture(PoseStack pose, ItemStack stack) {
            var state = new ItemStackRenderState();
            var mc = Minecraft.getInstance();
            mc.getItemModelResolver().updateForTopItem(state, stack, ItemDisplayContext.GROUND, mc.level, null, 0);
            if (state.isEmpty()) return;
            if (!glow) PlacedBackpackModel.center(pose, state);
            state.submit(pose, this, 0, OverlayTexture.NO_OVERLAY, 0);
        }

        @Override
        public void submitItem(PoseStack pose, ItemDisplayContext context, int light, int overlay, int outline,
                               int[] colors, ItemQuads quads, ItemStackRenderState.FoilType foil) {
            var key = new Geometry(quads, new Matrix4f(pose.last().pose()));
            layers.add(new Layer(geometry.computeIfAbsent(key, this::transform), colors.clone(), glow));
        }

        // The front handle, side pocket and bedroll clasps share a 4 x 2 patch.
        // Skip the feet below y=7 and thin edging to keep the cached mesh small.
        private static boolean isMetalFastener(BakedQuad face, Identifier id) {
            String path = id.getPath();
            boolean inlay = path.startsWith("item/dyed/trim_");
            if (!id.getNamespace().equals("limesbackpacks")
                    || !(inlay || path.startsWith("item/armor_metal_"))
                    || path.equals("item/armor_metal_netherite")) return false;

            float y0 = face.position0().y(), y2 = face.position2().y();
            if (Math.min(y0, y2) < 7f / 16 || Math.abs(y0 - y2) < 0.59f / 16) return false;

            // Full inlay sprite or one sixteenth of the armour sheet on each axis.
            // Allow for UV shrink during baking, but leave single-pixel faces intact.
            var sprite = face.materialInfo().sprite();
            float span = inlay ? 1f : 1f / 16;
            long a = face.packedUV0(), b = face.packedUV2();
            float du = Math.abs(UVPair.unpackU(a) - UVPair.unpackU(b)) / (sprite.getU1() - sprite.getU0());
            float dv = Math.abs(UVPair.unpackV(a) - UVPair.unpackV(b)) / (sprite.getV1() - sprite.getV0());
            return Math.abs(du - span) < span * 0.1f && Math.abs(dv - span) < span * 0.1f;
        }

        // Generated normals sample neighbouring texels within a quad. Keep each sample
        // inside its original metal pixel, including the buckle with its 90 degree UVs.
        // This runs once per cached mesh, never per frame.
        private static void splitFastener(BakedQuad face, List<BakedQuad> result) {
            boolean rotated = UVPair.unpackU(face.packedUV0()) != UVPair.unpackU(face.packedUV1());
            int rows = rotated ? 4 : 2;
            int columns = rotated ? 2 : 4;
            for (int y = 0; y < rows; y++) {
                for (int x = 0; x < columns; x++) {
                    float left = (float) x / columns, right = (float) (x + 1) / columns;
                    float top = (float) y / rows, bottom = (float) (y + 1) / rows;
                    result.add(new BakedQuad(point(face, left, top), point(face, left, bottom),
                            point(face, right, bottom), point(face, right, top),
                            pixelUV(face, left, top, rotated), pixelUV(face, left, bottom, rotated),
                            pixelUV(face, right, bottom, rotated), pixelUV(face, right, top, rotated),
                            face.direction(), face.materialInfo()));
                }
            }
        }

        private static Vector3f point(BakedQuad face, float x, float y) {
            return new Vector3f(face.position0()).lerp(face.position3(), x)
                    .lerp(new Vector3f(face.position1()).lerp(face.position2(), x), y);
        }

        private static long pixelUV(BakedQuad face, float x, float y, boolean rotated) {
            long start = face.packedUV0(), end = face.packedUV2();
            float u = UVPair.unpackU(start), v = UVPair.unpackV(start);
            return UVPair.pack(u + (UVPair.unpackU(end) - u) * (rotated ? y : x),
                    v + (UVPair.unpackV(end) - v) * (rotated ? x : y));
        }

        private List<BakedQuad> transform(Geometry key) {
            var atlas = Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS);
            var result = new ArrayList<BakedQuad>();
            Matrix4f matrix = key.transform;
            for (var face : key.quads.all()) {
                if (PlacedBackpackModel.hidden(face, key.quads)) continue;
                var sprite = face.materialInfo().sprite();
                var id = sprite.contents().name();
                if (id.getNamespace().equals("limesbackpacks") && id.getPath().startsWith("item/")) {
                    face = LanternSprites.replace(face, atlas.getSprite(id.withPrefix("block/placed/")));
                }
                var placed = new BakedQuad(matrix.transformPosition(new Vector3f(face.position0())),
                        matrix.transformPosition(new Vector3f(face.position1())),
                        matrix.transformPosition(new Vector3f(face.position2())),
                        matrix.transformPosition(new Vector3f(face.position3())),
                        face.packedUV0(), face.packedUV1(), face.packedUV2(), face.packedUV3(),
                        Direction.rotate(matrix, face.direction()), face.materialInfo());
                if (!flatFabric && isMetalFastener(face, id)) {
                    splitFastener(placed, result);
                } else {
                    result.add(placed);
                }
            }
            return List.copyOf(result);
        }
    }
}
