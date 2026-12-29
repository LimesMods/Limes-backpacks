package com.lime.backpacks.client;

import com.google.common.collect.ImmutableList;
import com.lime.backpacks.BackpackLantern;
import com.lime.backpacks.TrinketsCompat;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.Items;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector4f;
import org.slf4j.LoggerFactory;

import java.util.Arrays;
import java.util.function.Supplier;

/** Camera-relative lights for other players. The camera player's held-light channels stay independent. */
public final class RemoteLanternLights {
    private static final String PREFIX = "limeRemoteLamp";
    private static final Vec3d[] positions = new Vec3d[4];
    private static final int[] materials = new int[positions.length];
    private static final boolean TRINKETS = FabricLoader.getInstance().isModLoaded("trinkets");
    private static volatile boolean active;

    private RemoteLanternLights() {}

    public static void reset() {
        active = false;
        Arrays.fill(positions, null);
    }

    public static void tick(MinecraftClient client) {
        if (!active || !TRINKETS) return;
        Arrays.fill(positions, null);
        if (client.world == null || client.player == null) return;
        var camera = client.gameRenderer.getCamera().getCameraPos();
        for (var player : client.world.getPlayers()) {
            if (player == client.player || !player.isAlive() || player.isSpectator()
                    || player.getEntityPos().squaredDistanceTo(camera) > 32 * 32) continue;
            var stack = BackpackLantern.findEquipped(TrinketsCompat.getBackInventory(player));
            if (!BackpackLantern.isEnabled(stack)) continue;
            var item = BackpackLantern.item(stack);
            var offset = player.isInSwimmingPose() || player.isGliding()
                    ? new Vec3d(-.36, .30, -.32) : new Vec3d(-.36, player.isSneaking() ? .77 : .96, -.40);
            var pos = player.getEntityPos().add(offset.rotateY((float) Math.toRadians(-player.bodyYaw)));
            double distance = pos.squaredDistanceTo(camera);
            for (int i = 0; i < positions.length; i++) {
                if (positions[i] != null && positions[i].squaredDistanceTo(camera) <= distance) continue;
                int count = positions.length - i - 1;
                System.arraycopy(positions, i, positions, i + 1, count);
                System.arraycopy(materials, i, materials, i + 1, count);
                positions[i] = pos;
                materials[i] = item == Items.LANTERN ? 12 : item == Items.SOUL_LANTERN ? 29 : 84;
                break;
            }
        }
    }

    private static Vector4f light(int index) {
        var client = MinecraftClient.getInstance();
        if (positions[index] == null || client.world == null) return new Vector4f(0.0f);
        var delta = positions[index].subtract(client.gameRenderer.getCamera().getCameraPos());
        return new Vector4f((float) delta.x, (float) delta.y, (float) delta.z, materials[index]);
    }

    // Iris is optional. Its public uniform interface is absent on vanilla clients.
    public static void register(Object holder) {
        try {
            var frequency = Class.forName("net.irisshaders.iris.gl.uniform.UniformUpdateFrequency");
            var perFrame = frequency.getField("PER_FRAME").get(null);
            var uniform = Class.forName("net.irisshaders.iris.gl.uniform.UniformHolder")
                    .getMethod("uniform4f", frequency, String.class, Supplier.class);
            for (int i = 0; i < positions.length; i++) {
                int index = i;
                uniform.invoke(holder, perFrame, PREFIX + i, (Supplier<Vector4f>) () -> light(index));
            }
        } catch (ReflectiveOperationException e) {
            LoggerFactory.getLogger("Lime's Backpacks").warn("Cannot register Iris lantern lights", e);
        }
    }

    public static ImmutableList<String> tune(ImmutableList<String> lines) {
        if (lines == null) return null;
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            if (!line.trim().equals("blockLighting = mix(specialLighting, blockLighting, blocklightDecider);")) continue;
            var result = ImmutableList.<String>builder();
            for (int j = 0; j < positions.length; j++) result.add("uniform vec4 " + PREFIX + j + ";");
            result.addAll(lines.subList(0, i));
            result.add("vec3 limeTint = vec3(0.0);", "float limeWeight = 0.0;");
            for (int j = 0; j < positions.length; j++) {
                result.add("{ vec4 lamp = " + PREFIX + j + ";",
                        "if (lamp.w > 0.0) {",
                        "float d = distance(playerPos, lamp.xyz);",
                        "float w = 1.0 - smoothstep(3.0, 10.0, d);",
                        "limeTint += w * w * DoLuminanceCorrection(GetSpecialBlocklightColor(int(lamp.w)).rgb);",
                        "limeWeight += w * w; }}");
            }
            result.add(line);
            result.add("blockLighting = mix(blockLighting, GetLuminance(blockLighting) * limeTint / max(0.001, limeWeight), min(1.0, limeWeight) * (1.0 - smoothstep(0.02, 0.3, length(lightVolume.rgb))));");
            active = true;
            return result.addAll(lines.subList(i + 1, lines.size())).build();
        }
        return lines;
    }
}
