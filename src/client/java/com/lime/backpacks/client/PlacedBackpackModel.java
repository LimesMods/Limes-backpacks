package com.lime.backpacks.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.loader.api.FabricLoader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;

/** Static ground models only. The original item path still handles special materials and glint. */
public final class PlacedBackpackModel {
    private static final int FULL_BRIGHT = 0xf000f0;
    private final Object contents;
    private final Object customData;
    private final Part body, glow;

    private PlacedBackpackModel(ItemStack stack, Part body, Part glow) {
        this.contents = stack.get(DataComponents.CONTAINER);
        this.customData = stack.get(DataComponents.CUSTOM_DATA);
        this.body = body;
        this.glow = glow;
    }

    /** Keep vanilla's layer transforms and Iris item context around cached batches. */
    public static final class Part extends ItemStackRenderState {
        private Mesh mesh;
        private int detail;

        public ItemQuads cachedFaces() {
            return mesh == null ? null : mesh.view(detail);
        }
    }

    boolean matches(ItemStack stack) {
        return contents == stack.get(DataComponents.CONTAINER) && customData == stack.get(DataComponents.CUSTOM_DATA);
    }

    private static void center(PoseStack pose, ItemStackRenderState state) {
        pose.scale(2, 2, 2);
        var bounds = state.getModelBoundingBox();
        pose.translate(-(bounds.minX + bounds.maxX) / 2, -bounds.minY, -(bounds.minZ + bounds.maxZ) / 2);
    }

    void submit(PoseStack pose, SubmitNodeCollector queue, int light, int detail) {
        if (body.isEmpty()) return;
        center(pose, body);
        body.detail = detail;
        body.submit(pose, queue, light, OverlayTexture.NO_OVERLAY, 0);
        if (glow != null) glow.submit(pose, queue, FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);
    }

    private record Layer(Matrix4f transform, RenderType type, ItemQuads quads) {}
    private record Pair(ItemQuads body, ItemQuads glow) {}

    /** Capture the actual baked item transformations, tint layers and lantern sprite once. */
    static final class Baker extends SubmitNodeStorage {
        private final Map<Pair, Mesh> geometry = new HashMap<>();
        private Layer layer;
        private boolean unsupported;

        private static final boolean IRIS = FabricLoader.getInstance().isModLoaded("iris");

        PlacedBackpackModel bake(ItemStack stack, Part base, Part light) {
            unsupported = false;
            var pose = new PoseStack();
            Layer body = capture(pose, base);
            Layer glow = capture(pose, light);
            if (unsupported || body == null) return new PlacedBackpackModel(stack, base, light);
            // Without Iris, compatible full-emission glass can share one item
            // submission with the body. Iris needs the separate lantern identity.
            boolean merge = !IRIS && glow != null && body.type == glow.type && body.transform.equals(glow.transform)
                    && glow.quads.all().stream().allMatch(q -> q.materialInfo().lightEmission() == 15
                            && !q.materialInfo().isTinted());
            var pair = new Pair(body.quads, merge ? glow.quads : ItemQuads.EMPTY);
            base.mesh = geometry.computeIfAbsent(pair, Mesh::new);
            if (glow == null || merge) return new PlacedBackpackModel(stack, base, null);
            light.mesh = geometry.computeIfAbsent(new Pair(ItemQuads.EMPTY, glow.quads), Mesh::new);
            return new PlacedBackpackModel(stack, base, light);
        }

        private Layer capture(PoseStack pose, ItemStackRenderState state) {
            if (state.isEmpty()) return null;
            layer = null;
            state.submit(pose, this, 0, OverlayTexture.NO_OVERLAY, 0);
            if (layer == null) unsupported = true;
            return layer;
        }

        @Override
        public void submitItem(PoseStack pose, ItemDisplayContext context, int light, int overlay, int outline,
                               int[] colors, ItemQuads quads, ItemStackRenderState.FoilType foil) {
            if (layer != null || foil != ItemStackRenderState.FoilType.NONE || !quads.translucent().isEmpty()
                    || quads.isEmpty()) {
                unsupported = true;
                return;
            }
            RenderType type = quads.all().getFirst().materialInfo().itemRenderType();
            for (var face : quads.all()) {
                if (face.materialInfo().itemRenderType() != type) {
                    unsupported = true;
                    return;
                }
            }
            layer = new Layer(new Matrix4f(pose.last().pose()), type, quads);
        }
    }

    // Share geometry across all colors using the same model and lantern.
    private static final class Mesh {
        final ItemQuads full;
        final ItemQuads[] views = new ItemQuads[128];

        Mesh(Pair pair) {
            var faces = new ArrayList<BakedQuad>();
            for (var face : pair.body.all()) {
                if (!hidden(face, pair.body)) faces.add(face);
            }
            faces.addAll(pair.glow.all());
            full = ItemQuads.split(faces);
        }

        ItemQuads view(int detail) {
            if (detail == 0) return full;
            if (views[detail] != null) return views[detail];
            var faces = new ArrayList<BakedQuad>();
            float minArea = detail >= 64 ? 1.25f : 0.3f;
            for (var face : full.all()) {
                if ((detail & (1 << face.direction().ordinal())) != 0) continue;
                float area = face.position0().distance(face.position1()) * face.position0().distance(face.position3()) * 256;
                if (area >= minArea || face.materialInfo().sprite().contents().name().getPath().contains("lantern"))
                    faces.add(face);
            }
            return views[detail] = ItemQuads.split(faces);
        }
    }

    // Only discard a rectangular contact face entirely covered by the opposite
    // side of an adjoining cuboid. Retain angled faces and partial overlaps.
    private static boolean hidden(BakedQuad face, ItemQuads quads) {
        int axis = face.direction().getAxis().ordinal();
        int u = (axis + 1) % 3, v = (axis + 2) % 3;
        if (!rectangle(face, axis, u, v)) return false;
        for (var other : quads.all()) {
            if (other.direction() != face.direction().getOpposite()
                    || other.position0().get(axis) != face.position0().get(axis)
                    || !rectangle(other, axis, u, v)) continue;
            if (covers(other, face, u) && covers(other, face, v)) return true;
        }
        return false;
    }

    private static boolean rectangle(BakedQuad q, int axis, int u, int v) {
        var a = q.position0();
        var b = q.position1();
        var c = q.position2();
        var d = q.position3();
        return a.get(axis) == b.get(axis) && a.get(axis) == c.get(axis) && a.get(axis) == d.get(axis)
                && ((a.get(u) == b.get(u) && b.get(v) == c.get(v) && c.get(u) == d.get(u) && d.get(v) == a.get(v))
                || (a.get(v) == b.get(v) && b.get(u) == c.get(u) && c.get(v) == d.get(v) && d.get(u) == a.get(u)));
    }

    private static boolean covers(BakedQuad outer, BakedQuad inner, int axis) {
        float a = outer.position0().get(axis), b = outer.position2().get(axis);
        float c = inner.position0().get(axis), d = inner.position2().get(axis);
        return Math.min(a, b) <= Math.min(c, d) && Math.max(a, b) >= Math.max(c, d);
    }
}
