package com.lime.backpacks.client;

import com.lime.backpacks.BackpackBlock;
import com.lime.backpacks.ModBlocks;
import it.unimi.dsi.fastutil.objects.Object2IntFunction;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;

/**
 * Keeps backpack lanterns consistent with vanilla lanterns in Iris shader packs
 * without making Iris a required dependency.
 *
 * <p>Placed lit backpack states inherit the vanilla lantern block material so
 * Complementary uses the lantern's warm light color instead of nearby emissive
 * ore colors. The visible glow remains a separate four-pane item model.</p>
 */
public final class IrisShaderCompat {
    private static final Logger LOGGER = LoggerFactory.getLogger("Lime's Backpacks/Iris Compat");
    private static boolean blockMaterialLogged;
    private static volatile int fabricMaterial = -1;

    // Complementary skips height inferred from pixel brightness on banner cloth.
    // Resolve the pack's own ID on reload. Other packs may animate banners.
    static boolean hasFlatFabric() {
        return fabricMaterial >= 0;
    }

    private static Method currentPackMethod;
    private static Method irisConfigMethod;
    private static Method shadersEnabledMethod;
    private static boolean currentPackMethodResolved;

    private IrisShaderCompat() {}

    /**
     * Returns whether Iris is currently rendering a shader pack. Reflection
     * keeps Iris optional while still allowing the worn-light implementation
     * to avoid feeding the same lantern through both Iris and LambDynamicLights.
     */
    public static boolean isShaderPackActive() {
        if (!currentPackMethodResolved) {
            currentPackMethodResolved = true;
            try {
                currentPackMethod = Class.forName("net.irisshaders.iris.Iris")
                        .getMethod("getCurrentPack");
                irisConfigMethod = Class.forName("net.irisshaders.iris.Iris")
                        .getMethod("getIrisConfig");
                shadersEnabledMethod = Class.forName("net.irisshaders.iris.config.IrisConfig")
                        .getMethod("areShadersEnabled");
            } catch (ReflectiveOperationException ignored) {
                currentPackMethod = null;
                irisConfigMethod = null;
                shadersEnabledMethod = null;
            }
        }
        if (currentPackMethod == null || irisConfigMethod == null || shadersEnabledMethod == null) return false;
        try {
            Object config = irisConfigMethod.invoke(null);
            return config != null && Boolean.TRUE.equals(shadersEnabledMethod.invoke(config))
                    && currentPackMethod.invoke(null) instanceof java.util.Optional<?> pack
                    && pack.isPresent();
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return false;
        }
    }

    public static String shaderPackName() {
        try {
            return (String) Class.forName("net.irisshaders.iris.Iris").getMethod("getCurrentPackName").invoke(null);
        } catch (ReflectiveOperationException ignored) {
            return null;
        }
    }

    public static Object2IntMap<BlockState> addLanternMaterial(Object2IntMap<BlockState> mapping) {
        fabricMaterial = -1;
        if (mapping == null) return null;

        int materialId = -1;
        for (BlockState lanternState : Blocks.LANTERN.getStateManager().getStates()) {
            if (mapping.containsKey(lanternState)) {
                materialId = mapping.getInt(lanternState);
                break;
            }
        }
        if (materialId < 0) {
            if (!blockMaterialLogged) {
                LOGGER.warn("Iris loaded, but the active shader pack has no vanilla lantern material mapping.");
                blockMaterialLogged = true;
            }
            return mapping;
        }

        String pack = shaderPackName();
        int cloth = pack != null && pack.toLowerCase(java.util.Locale.ROOT).contains("complementary")
                ? mapping.getOrDefault(Blocks.WHITE_BANNER.getDefaultState(), -1) : -1;
        fabricMaterial = cloth;
        int soulId = mapping.getOrDefault(Blocks.SOUL_LANTERN.getDefaultState(), materialId);
        int copperId = mapping.getOrDefault(Blocks.COPPER_LANTERNS.unaffected().getDefaultState(), materialId);
        int mappedStates = 0;
        for (BlockState backpackState : ModBlocks.BACKPACK_BLOCK.getStateManager().getStates()) {
            if (backpackState.get(BackpackBlock.LIT)) {
                mapping.put(backpackState, backpackState.get(BackpackBlock.SOUL) ? soulId
                        : backpackState.get(BackpackBlock.COPPER) ? copperId : materialId);
                mappedStates++;
            } else if (cloth >= 0) {
                mapping.put(backpackState, cloth);
            }
        }
        if (!blockMaterialLogged) {
            LOGGER.info("Mapped {} lit backpack states to Iris lantern materials regular={}, soul={}, copper={}, fabric={}.",
                    mappedStates, materialId, soulId, copperId, cloth);
            blockMaterialLogged = true;
        }
        return mapping;
    }

    /**
     * Teaches Iris that the two custom glow-only model IDs use the same shader
     * material as a vanilla lantern. Iris prefers an item's model component ID
     * over its registry item ID, so constructing the overlay from Items.LANTERN
     * is not sufficient by itself.
     */
    public static Object2IntFunction<Object> addLanternOverlayMaterials(
            Object2IntFunction<Object> mapping) {
        if (mapping == null) return null;
        try {
            Class<?> namespacedId = Class.forName(
                    "net.irisshaders.iris.shaderpack.materialmap.NamespacedId");
            Constructor<?> constructor = namespacedId.getConstructor(String.class, String.class);
            Object lantern = constructor.newInstance("minecraft", "lantern");
            Object diamondGlow = constructor.newInstance(
                    "limesbackpacks", "diamond_backpack_lantern_glow");
            Object netheriteGlow = constructor.newInstance(
                    "limesbackpacks", "netherite_backpack_lantern_glow");
            int lanternMaterial = mapping.getInt(lantern);
            if (!mapping.containsKey(lantern)) return mapping;

            return new Object2IntFunction<>() {
                @Override
                public int getInt(Object key) {
                    if (diamondGlow.equals(key) || netheriteGlow.equals(key)) return lanternMaterial;
                    return mapping.getInt(key);
                }

                @Override
                public boolean containsKey(Object key) {
                    return diamondGlow.equals(key) || netheriteGlow.equals(key) || mapping.containsKey(key);
                }

                @Override
                public int defaultReturnValue() {
                    return mapping.defaultReturnValue();
                }
            };
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return mapping;
        }
    }

    // Iris assigns one material to every face in a block. While Sodium is writing the
    // fabric, temporarily use cloth or ordinary terrain shading. The emitter belongs to this
    // chunk worker. Always restore its actual material before emitting the lantern.
    public interface FabricLighting {
        void limesbackpacks$setFabric(boolean fabric);
    }

    private record TerrainAccess(Method originalQuad, java.lang.reflect.Field owner, java.lang.reflect.Field material,
                                 java.lang.reflect.Field emission) {
        static TerrainAccess find() {
            try {
                var renderer = Class.forName("net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.BlockRenderer");
                var emitter = Class.forName("net.caffeinemc.mods.sodium.client.render.model.AbstractBlockRenderContext$BlockEmitter");
                var original = Class.forName("net.caffeinemc.mods.sodium.client.render.frapi.wrapper.MutableQuadViewWrapper")
                        .getMethod("getOriginal");
                var owner = emitter.getDeclaredField("this$0");
                var material = renderer.getDeclaredField("blockId");
                var emission = renderer.getDeclaredField("lightEmission");
                if (material.getType() == int.class && emission.getType() == byte.class
                        && owner.trySetAccessible() && material.trySetAccessible() && emission.trySetAccessible()) {
                    return new TerrainAccess(original, owner, material, emission);
                }
            } catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) {
                // Optional integration. Other renderers still get normal Fabric quads.
            }
            return null;
        }
    }

    private static final class Terrain {
        static final TerrainAccess ACCESS = TerrainAccess.find();
    }

    static void emitFabric(Object emitter, Runnable emit) {
        var access = Terrain.ACCESS;
        if (access != null && access.originalQuad.getDeclaringClass().isInstance(emitter)) {
            try {
                Object quad = access.originalQuad.invoke(emitter);
                if (!access.owner.getDeclaringClass().isInstance(quad)) {
                    emit.run();
                    return;
                }
                Object renderer = access.owner.get(quad);
                if (access.material.getDeclaringClass().isInstance(renderer)) {
                    int original = access.material.getInt(renderer);
                    byte light = access.emission.getByte(renderer);
                    FabricLighting lighting = original >= 0 && renderer instanceof FabricLighting f ? f : null;
                    access.material.setInt(renderer, fabricMaterial);
                    try {
                        // Complementary checks both the source emission and the vertex light level.
                        access.emission.setByte(renderer, (byte) 0);
                        if (lighting != null) lighting.limesbackpacks$setFabric(true);
                        emit.run();
                    } finally {
                        if (lighting != null) lighting.limesbackpacks$setFabric(false);
                        access.material.setInt(renderer, original);
                        access.emission.setByte(renderer, light);
                    }
                    return;
                }
            } catch (ReflectiveOperationException ex) {
                LOGGER.warn("Could not separate backpack and lantern terrain materials", ex);
            }
        }
        emit.run();
    }

}
