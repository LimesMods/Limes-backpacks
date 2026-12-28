package com.lime.backpacks.client;

import com.lime.backpacks.BackpackLantern;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.math.Vector2f;
import net.minecraft.util.Atlases;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.render.model.BakedQuad;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

public final class LanternSprites {
    // AtlasManager indexes definitions by ID, separately from their GPU texture paths.
    private static final Identifier ITEM_ATLAS = Atlases.ITEMS;

    private LanternSprites() {}

    public static Identifier forStack(ItemStack stack) {
        Item item;
        if (BackpackLantern.hasLantern(stack)) item = BackpackLantern.item(stack);
        else {
            var model = stack.get(DataComponentTypes.ITEM_MODEL);
            if (model == null || !model.getPath().endsWith("_lantern_glow")
                    || !BackpackLantern.accepts(stack.getItem())) return null;
            item = stack.getItem();
        }
        if (item == Items.LANTERN) return null;
        String path = Registries.ITEM.getId(item).getPath().replace("waxed_", "");
        return Identifier.of("limesbackpacks", "item/" + path);
    }

    public static Sprite resolve(Identifier sprite) {
        return MinecraftClient.getInstance().getAtlasManager().getAtlasTexture(ITEM_ATLAS).getSprite(sprite);
    }

    // All lanterns share vanilla's texture layout. Preserve the existing mesh and glow mask.
    public static BakedQuad replace(BakedQuad face, Sprite to) {
        var from = face.sprite();
        return new BakedQuad(face.position0(), face.position1(), face.position2(), face.position3(),
                remap(face.packedUV0(), from, to), remap(face.packedUV1(), from, to),
                remap(face.packedUV2(), from, to), remap(face.packedUV3(), from, to),
                face.tintIndex(), face.face(), to, face.shade(), face.lightEmission());
    }

    private static long remap(long uv, Sprite from, Sprite to) {
        float u = (Vector2f.getX(uv) - from.getMinU()) / (from.getMaxU() - from.getMinU());
        float v = (Vector2f.getY(uv) - from.getMinV()) / (from.getMaxV() - from.getMinV());
        return Vector2f.toLong(to.getFrameU(u), to.getFrameV(v));
    }
}
