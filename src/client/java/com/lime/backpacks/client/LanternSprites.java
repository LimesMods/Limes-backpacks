package com.lime.backpacks.client;

import com.lime.backpacks.BackpackLantern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.data.AtlasIds;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class LanternSprites {
    // AtlasManager indexes definitions by ID, separately from their GPU texture paths.
    private static final Identifier ITEM_ATLAS = AtlasIds.ITEMS;

    private LanternSprites() {}

    public static Identifier forStack(ItemStack stack) {
        Item item;
        if (BackpackLantern.hasLantern(stack)) item = BackpackLantern.item(stack);
        else {
            var model = stack.get(DataComponents.ITEM_MODEL);
            if (model == null || !model.getPath().endsWith("_lantern_glow")
                    || !BackpackLantern.accepts(stack.getItem())) return null;
            item = stack.getItem();
        }
        if (item == Items.LANTERN) return null;
        String path = BuiltInRegistries.ITEM.getKey(item).getPath().replace("waxed_", "");
        return Identifier.fromNamespaceAndPath("limesbackpacks", "item/" + path);
    }

    public static TextureAtlasSprite resolve(Identifier sprite) {
        return Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(ITEM_ATLAS).getSprite(sprite);
    }

    // All lanterns share vanilla's texture layout. Preserve the existing mesh and glow mask.
    public static BakedQuad replace(BakedQuad face, TextureAtlasSprite to) {
        var m = face.materialInfo();
        var from = m.sprite();
        return new BakedQuad(face.position0(), face.position1(), face.position2(), face.position3(),
                remap(face.packedUV0(), from, to), remap(face.packedUV1(), from, to),
                remap(face.packedUV2(), from, to), remap(face.packedUV3(), from, to),
                face.direction(), new BakedQuad.MaterialInfo(to, m.layer(), m.itemRenderType(),
                m.itemGlintRenderType(), m.itemGlintSpecialRenderType(), m.tintIndex(),
                m.shadeDirectionOverride(), m.lightEmission()));
    }

    private static long remap(long uv, TextureAtlasSprite from, TextureAtlasSprite to) {
        float u = (UVPair.unpackU(uv) - from.getU0()) / (from.getU1() - from.getU0());
        float v = (UVPair.unpackV(uv) - from.getV0()) / (from.getV1() - from.getV0());
        return UVPair.pack(to.getU(u), to.getV(v));
    }
}
