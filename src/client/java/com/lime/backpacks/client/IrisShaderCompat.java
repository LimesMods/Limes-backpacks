package com.lime.backpacks.client;

import com.lime.backpacks.BackpackBlock;
import com.lime.backpacks.ModBlocks;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Method;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Makes lit placed backpacks use the same shader material as a vanilla lantern.
 * Iris loads shader material mappings at runtime. Optional pseudo-mixins call
 * this class only when Iris is present, so Iris remains an optional dependency.
 */
public final class IrisShaderCompat {
    private static final Logger LOGGER = LoggerFactory.getLogger("Lime's Backpacks/Iris Compat");
    private static boolean logged;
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
        for (BlockState lanternState : Blocks.LANTERN.getStateDefinition().getPossibleStates()) {
            if (mapping.containsKey(lanternState)) {
                materialId = mapping.getInt(lanternState);
                break;
            }
        }
        if (materialId < 0) {
            if (!logged) {
                LOGGER.warn("Iris loaded, but the active shader pack has no vanilla lantern material mapping.");
                logged = true;
            }
            return mapping;
        }

        String pack = shaderPackName();
        int cloth = pack != null && pack.toLowerCase(java.util.Locale.ROOT).contains("complementary")
                ? mapping.getOrDefault(Blocks.BANNER.white().defaultBlockState(), -1) : -1;
        fabricMaterial = cloth;
        int soulId = mapping.getOrDefault(Blocks.SOUL_LANTERN.defaultBlockState(), materialId);
        int copperId = mapping.getOrDefault(Blocks.COPPER_LANTERN.asList().getFirst().defaultBlockState(), materialId);
        int mappedStates = 0;
        for (BlockState backpackState : ModBlocks.BACKPACK_BLOCK.getStateDefinition().getPossibleStates()) {
            if (backpackState.getValue(BackpackBlock.LIT)) {
                mapping.put(backpackState, backpackState.getValue(BackpackBlock.SOUL) ? soulId
                        : backpackState.getValue(BackpackBlock.COPPER) ? copperId : materialId);
                mappedStates++;
            } else if (cloth >= 0) {
                mapping.put(backpackState, cloth);
            }
        }
        if (!logged) {
            LOGGER.info("Mapped {} lit backpack states to Iris lantern materials regular={}, soul={}, copper={}, fabric={}.",
                    mappedStates, materialId, soulId, copperId, cloth);
            logged = true;
        }
        return mapping;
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
