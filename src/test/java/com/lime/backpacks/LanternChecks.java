package com.lime.backpacks;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.Bootstrap;
import net.minecraft.SharedConstants;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

public final class LanternChecks {
    public static void run() throws Exception {
        SharedConstants.createGameVersion();
        Bootstrap.initialize();
        ModItems.register();
        PlacedBackpackChecks.run();
        BackpackSoundChecks.run();
        check(!BackpackLantern.hasLantern(ItemStack.EMPTY), "Empty stack emits light");
        check(!BackpackLantern.hasLantern(new ItemStack(Items.LANTERN)), "Loose lantern classified as backpack");
        for (var item : new net.minecraft.item.Item[]{ModItems.LEATHER_BACKPACK, ModItems.COPPER_BACKPACK,
                ModItems.IRON_BACKPACK, ModItems.GOLD_BACKPACK}) {
            check(!BackpackLantern.hasLantern(new ItemStack(item)), "Lower tier emits light");
        }
        check(BackpackLantern.hasLantern(new ItemStack(ModItems.DIAMOND_BACKPACK)), "Diamond not lit");
        check(BackpackLantern.hasLantern(new ItemStack(ModItems.NETHERITE_BACKPACK)), "Netherite not lit");
        DyeChecks.run();
        VisibilityChecks.run();
        checkPerBackpackState();
        checkCarriedShaderLight();
        checkShaderMaterialIsolation();
        checkLanternSwing();
        checkLanternBaseModel();
        checkVariantSprites();
        checkCopperFrames();
        checkLanternFaceReplacement();
        if (FabricLoader.getInstance().isModLoaded("modmenu")) {
            checkLanternOptionsFactory();
        }

        // No optional API should be needed to load the normal client entrypoint or models.
        Class.forName("com.lime.backpacks.client.LimesBackpacksClient");
        var deserialize = Class.forName("net.minecraft.client.render.model.json.JsonUnbakedModel")
                .getMethod("deserialize", java.io.Reader.class);
        for (String name : new String[]{"diamond_backpack", "diamond_backpack_worn", "diamond_backpack_lantern_glow",
                "netherite_backpack", "netherite_backpack_worn", "netherite_backpack_empty_quiver",
                "netherite_backpack_lantern_glow"}) {
            try (var stream = LanternChecks.class.getClassLoader().getResourceAsStream(
                    "assets/limesbackpacks/models/item/" + name + ".json")) {
                check(stream != null, "Missing lantern model " + name);
                String json = new String(stream.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
                check(deserialize.invoke(null, new java.io.StringReader(json)) != null, "Invalid Minecraft model " + name);
                var parsed = com.google.gson.JsonParser.parseString(json).getAsJsonObject();
                var elements = parsed.getAsJsonArray("elements");
                int windows = 0;
                int bands = 0;
                for (var element : elements) {
                    var cube = element.getAsJsonObject();
                    if (!cube.has("light_emission") || cube.get("light_emission").getAsInt() == 0) continue;
                    String part = cube.get("name").getAsString();
                    var faces = cube.getAsJsonObject("faces");
                    if (part.equals("lantern_glow_band")) {
                        bands++;
                        check(faces.size() == 4, name + " is missing part of the glowing band");
                    } else {
                        check(part.startsWith("lantern_glow_") && faces.size() == 1, name + " has an extra glowing part");
                        windows++;
                    }
                    for (var face : faces.asMap().values()) {
                        var details = face.getAsJsonObject();
                        check(details.get("texture").getAsString().equals("#lantern"), name + " has an incorrect glow texture");
                        var uv = details.getAsJsonArray("uv");
                        boolean band = part.equals("lantern_glow_band");
                        check(uv.get(1).getAsInt() == (band ? 1 : 3)
                                        && uv.get(3).getAsInt() == (band ? 2 : 8),
                                name + " glow samples the wrong texture row");
                        int width = Math.abs(uv.get(0).getAsInt() - uv.get(2).getAsInt());
                        check(width == (band ? 4 : 6), name + " glow misses the lantern band or edge strips");
                    }
                }
                check(windows == 4 && bands == 1, name + " must have four glowing sides and one band");
                checkNoLanternOverlap(name, lanternFaces(elements, false));
            }
        }
        System.out.println("PASS: both lit lanterns have an emissive band and bright edge strips.");
        for (String name : new String[]{"diamond_backpack", "netherite_backpack", "netherite_backpack_empty_quiver"}) {
            try (var stream = LanternChecks.class.getClassLoader().getResourceAsStream(
                    "assets/limesbackpacks/models/item/" + name + "_unlit.json")) {
                check(stream != null, "Missing unlit variant");
                String json = new String(stream.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
                check(deserialize.invoke(null, new java.io.StringReader(json)) != null, "Invalid Minecraft model " + name);
                var elements = com.google.gson.JsonParser.parseString(json).getAsJsonObject().getAsJsonArray("elements");
                int windows = 0;
                int replaceable = 0;
                for (var element : elements) {
                    var cube = element.getAsJsonObject();
                    check(!cube.has("light_emission") || cube.get("light_emission").getAsInt() == 0, "Unlit model emits light");
                    for (var face : cube.getAsJsonObject("faces").asMap().values()) {
                        var details = face.getAsJsonObject();
                        if (details.has("tintindex") && details.get("tintindex").getAsInt() == 31) replaceable++;
                    }
                    String part = cube.get("name").getAsString();
                    if (name.endsWith("empty_quiver")) check(!part.startsWith("arrow_"), "Unlit empty quiver gained arrows");
                    if (part.startsWith("lantern_frame_")) {
                        for (var face : cube.getAsJsonObject("faces").asMap().values()) {
                            var uv = face.getAsJsonObject().getAsJsonArray("uv");
                            check(uv.get(1).getAsInt() >= 9 && uv.get(3).getAsInt() <= 15,
                                    name + " samples lit colors on its unlit frame");
                        }
                    }
                    if (part.startsWith("lantern_unlit_")) {
                        windows++;
                        check(cube.get("shade").getAsBoolean(), "Unlit window lacks shading");
                        for (var face : cube.getAsJsonObject("faces").asMap().values()) {
                            check(face.getAsJsonObject().get("texture").getAsString().equals("#unlit_glass"), "Flame still visible");
                        }
                    }
                }
                check(windows == 4 && replaceable == 16, "Missing dark lantern faces or replacement markers");
                checkNoLanternOverlap(name + " off", lanternFaces(elements, false));
                var lit = lanternFaces(elements, true);
                String glow = name.startsWith("diamond") ? "diamond_backpack_lantern_glow" : "netherite_backpack_lantern_glow";
                lit.addAll(lanternFaces(readModelElements(glow), false));
                checkNoLanternOverlap(name + " with glow pass", lit);
            }
        }
        System.out.println("PASS: both lanterns use non-overlapping surfaces when lit, when unlit, and with the glow pass.");
        if (FabricLoader.getInstance().isModLoaded("lambdynlights_api")) {
            Class<?> sourceType = Class.forName("dev.lambdaurora.lambdynlights.api.item.ItemLightSource");
            Object source = sourceType.getConstructor(net.minecraft.predicate.item.ItemPredicate.class, int.class)
                    .newInstance(net.minecraft.predicate.item.ItemPredicate.Builder.create().build(), 15);
            var luminance = sourceType.getMethod("getLuminance", ItemStack.class);
            check((int) luminance.invoke(source, new ItemStack(ModItems.DIAMOND_BACKPACK)) == 15, "On backpack should emit light");
            for (var backpack : new net.minecraft.item.Item[]{ModItems.DIAMOND_BACKPACK, ModItems.NETHERITE_BACKPACK}) {
                ItemStack off = new ItemStack(backpack);
                ItemStack other = new ItemStack(backpack);
                BackpackLantern.toggle(off);
                check((int) luminance.invoke(source, off) == 0, "Off held/dropped backpack still emits light");
                check((int) luminance.invoke(source, other) == 15, "Toggle affected another backpack of the same tier");
                check((int) luminance.invoke(source, new ItemStack(Items.LANTERN)) == 15, "Toggle affected vanilla lantern");
                BackpackLantern.toggle(off);
                check((int) luminance.invoke(source, off) == 15, "Turning back on failed");
            }
            System.out.println("PASS: real optional API mixin isolates each backpack's light state and preserves vanilla light.");
            Class<?> type = Class.forName("com.lime.backpacks.client.lighting.WornLanternLight");
            Object light = type.getConstructor().newInstance();
            var update = type.getMethod("update", Vec3d.class, int.class);
            var sample = type.getMethod("lightAtPos", BlockPos.class, double.class);
            var changed = type.getMethod("hasChanged");
            update.invoke(light, new Vec3d(.5, 64.5, .5), 15);
            check((double) sample.invoke(light, new BlockPos(0,64,0), 1d) == 15, "Source brightness");
            check((double) sample.invoke(light, new BlockPos(5,64,0), 1d) == 10, "Light falloff");
            check((double) sample.invoke(light, new BlockPos(20,64,0), 1d) == 0, "Light range");
            check((boolean) changed.invoke(light), "Initial update missing");
            check(!(boolean) changed.invoke(light), "Idle light must not rebuild constantly");
            update.invoke(light, new Vec3d(-2.5, 64.5, .5), 15);
            check((boolean) changed.invoke(light), "Moving source not invalidated");
            var bounds = type.getMethod("getBoundingBox").invoke(light);
            check((int) bounds.getClass().getMethod("startX").invoke(bounds) == -3, "Negative-coordinate bounds");
            update.invoke(light, new Vec3d(.5, 64.5, .5), 0);
            check((double) sample.invoke(light, new BlockPos(0,64,0), 1d) == 0, "Disabled light remains lit");
            type.getMethod("remove").invoke(light);
            check((boolean) type.getMethod("isRemoved").invoke(light), "Light removal");
            check((double) sample.invoke(light, new BlockPos(0,64,0), 1d) == 0, "Ghost light after removal");
            Class.forName("com.lime.backpacks.client.lighting.BackpackDynamicLights").getConstructor().newInstance();
            System.out.println("PASS optional lighting API: source brightness, movement, falloff, bounds and removal.");
        } else {
            System.out.println("PASS without LambDynamicLights/API: normal backpack classes load and tier rules work.");
        }
        if (FabricLoader.getInstance().isModLoaded("trinkets")) {
            Class.forName("com.lime.backpacks.client.BackpackRenderer");
            System.out.println("PASS Trinkets renderer links successfully.");
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static void checkLanternSwing() throws Exception {
        var loader = LanternChecks.class.getClassLoader();
        var layer = Class.forName("net.minecraft.client.render.item.ItemRenderState$LayerRenderState", false, loader);
        check(java.util.Arrays.stream(layer.getDeclaredMethods())
                        .anyMatch(method -> method.getName().contains("limesbackpacks$swingLantern")),
                "Lantern swing render hook is missing");

        var motion = Class.forName("com.lime.backpacks.client.LanternSwing$Motion", false, loader);
        var mountType = Class.forName("com.lime.backpacks.client.LanternMount", false, loader);
        var mounts = mountType.getEnumConstants();
        var constructor = motion.getDeclaredConstructor(mountType);
        constructor.setAccessible(true);
        var tick = motion.getDeclaredMethod("tick", Vec3d.class, float.class, boolean.class);
        tick.setAccessible(true);
        var direction = motion.getDeclaredField("direction");
        direction.setAccessible(true);
        var state = constructor.newInstance(mounts[0]);

        tick.invoke(state, Vec3d.ZERO, 90f, true);
        check(((Vec3d) direction.get(state)).y == -1, "A newly tracked lantern moved at rest");
        var position = new Vec3d(0, 0, -0.3);
        tick.invoke(state, position, 90f, true);
        check(Math.abs(((Vec3d) direction.get(state)).x) > 0.08, "Walking did not swing the lantern");
        var jumping = constructor.newInstance(mounts[0]);
        tick.invoke(jumping, Vec3d.ZERO, 0f, true);
        double jumpPeak = 0;
        for (double height : new double[]{0.4, 0.72, 0.96, 1.12}) {
            tick.invoke(jumping, new Vec3d(0, height, 0), 0f, false);
            jumpPeak = Math.min(jumpPeak, ((Vec3d) direction.get(jumping)).z);
        }
        check(jumpPeak < -0.045, "A vertical jump did not swing the lantern");

        for (int i = 0; i < 80; i++) tick.invoke(state, position, 120f, true);
        check(((Vec3d) direction.get(state)).horizontalLengthSquared() < 1.0e-7,
                "Lantern did not settle after stopping");
        tick.invoke(state, position, 170f, true);
        check(Math.abs(((Vec3d) direction.get(state)).x) > 0.08, "Turning at rest did not swing the lantern");
        tick.invoke(state, position.add(20, 0, 0), 170f, true);
        check(((Vec3d) direction.get(state)).y == -1, "Teleport left a swing impulse");

        var falling = constructor.newInstance(mounts[1]);
        var fallPosition = new Vec3d(0, 100, 0);
        tick.invoke(falling, fallPosition, 0f, false);
        for (int i = 0; i < 24; i++) {
            fallPosition = fallPosition.add(0, -0.65, 0);
            tick.invoke(falling, fallPosition, 0f, false);
        }
        Vec3d fallingPose = (Vec3d) direction.get(falling);
        check(fallingPose.z < -0.5 && fallingPose.y > -0.85 && Math.abs(fallingPose.x) < 0.005,
                "Steady descent did not move the lantern backward and up");
        for (int i = 0; i < 16; i++) {
            fallPosition = fallPosition.add(0, -2, 0);
            tick.invoke(falling, fallPosition, 0f, false);
        }
        Vec3d fasterPose = (Vec3d) direction.get(falling);
        check(fasterPose.y > fallingPose.y + 0.10, "Faster descent did not lift the lantern farther");
        check(Math.abs(fasterPose.lengthSquared() - 1) < 1.0e-6, "Swing changed the hinge length");
        for (int i = 0; i < 80; i++) tick.invoke(falling, fallPosition, 0f, true);
        check(((Vec3d) direction.get(falling)).horizontalLengthSquared() < 1.0e-7,
                "Lantern did not settle after landing");
        var steadyWalk = constructor.newInstance(mounts[0]);
        tick.invoke(steadyWalk, Vec3d.ZERO, 0f, true);
        double stridePeak = 0;
        for (int i = 1; i <= 80; i++) {
            tick.invoke(steadyWalk, new Vec3d(0, 0, i * 0.22), 0f, true);
            if (i > 40) {
                Vec3d pose = (Vec3d) direction.get(steadyWalk);
                stridePeak = Math.max(stridePeak, Math.toDegrees(Math.atan2(pose.horizontalLength(), -pose.y)));
            }
        }
        var quickTurn = constructor.newInstance(mounts[0]);
        tick.invoke(quickTurn, Vec3d.ZERO, 0f, true);
        double turnPeak = 0;
        int turnPeakTick = 0;
        for (int i = 0; i < 12; i++) {
            tick.invoke(quickTurn, Vec3d.ZERO, 45f, true);
            Vec3d pose = (Vec3d) direction.get(quickTurn);
            double angle = Math.toDegrees(Math.atan2(pose.horizontalLength(), -pose.y));
            if (angle > turnPeak) {
                turnPeak = angle;
                turnPeakTick = i + 1;
            }
        }
        System.out.printf(java.util.Locale.ROOT,
                "Lantern peaks: %.1f degrees walking, %.1f degrees turning after %d ticks.%n",
                stridePeak, turnPeak, turnPeakTick);
        check(stridePeak > 2 && stridePeak < 8, "Walking should produce a small, visible lantern swing");
        check(turnPeak > 20 && turnPeak < 35, "A quick turn should pull the lantern without throwing it too far");
        check(turnPeakTick >= 4 && turnPeakTick <= 7, "The lantern should follow a quick turn with a short lag");

        checkLanternCollision(mountType, mounts);
        var intersects = mountType.getDeclaredMethod("intersects", Vec3d.class);
        intersects.setAccessible(true);
        var sample = motion.getDeclaredMethod("sample", float.class);
        sample.setAccessible(true);
        for (Object mount : mounts) {
            var diagonalFall = constructor.newInstance(mount);
            var airborne = new Vec3d(0, 100, 0);
            tick.invoke(diagonalFall, airborne, 0f, true);
            for (int i = 0; i < 24; i++) {
                airborne = airborne.add(0.28, -0.65, 0.18);
                tick.invoke(diagonalFall, airborne, 0f, false);
                for (float partial : new float[]{0.2f, 0.5f, 0.8f}) {
                    Vec3d displayed = (Vec3d) sample.invoke(diagonalFall, partial);
                    check(!(boolean) intersects.invoke(mount, displayed),
                            mount + " lantern crossed the backpack between simulation steps");
                }
            }
            check(((Vec3d) direction.get(diagonalFall)).z < -0.5,
                    mount + " lantern stayed pinned instead of rising backwards");
        }
        System.out.println("PASS: Diamond and Netherite lanterns slide at contact, move during falls, and stay clear between frames.");
    }

    private static void checkLanternCollision(Class<?> mountType, Object[] mounts) throws Exception {
        var intersects = mountType.getDeclaredMethod("intersects", Vec3d.class);
        intersects.setAccessible(true);
        var stopAtContact = mountType.getDeclaredMethod("stopAtContact", Vec3d.class, Vec3d.class);
        var slideAtContact = mountType.getDeclaredMethod("slideAtContact", Vec3d.class, Vec3d.class);
        slideAtContact.setAccessible(true);
        stopAtContact.setAccessible(true);
        var rest = new Vec3d(0, -1, 0);
        var clearSwing = new Vec3d(0.48, -0.77, -0.42).normalize();
        Object diamond = mounts[0];
        Vec3d smallInwardSwing = new Vec3d(-0.04, -1, 0).normalize();
        check(smallInwardSwing.equals(stopAtContact.invoke(diamond, rest, smallInwardSwing)),
                "Diamond lantern caught on the bag during a small inward swing");
        for (Object mount : mounts) {
            check(!(boolean) intersects.invoke(mount, rest), mount + " lantern collides in its resting pose");
            check(clearSwing.equals(stopAtContact.invoke(mount, rest, clearSwing)),
                    mount + " backpack blocked a swing into open space");
            Vec3d diagonal = new Vec3d(-0.34, -0.82, -0.46).normalize();
            Vec3d stopped = (Vec3d) stopAtContact.invoke(mount, rest, diagonal);
            Vec3d sliding = (Vec3d) slideAtContact.invoke(mount, rest, diagonal);
            check(sliding.z < stopped.z - 0.20 && !(boolean) intersects.invoke(mount, sliding),
                    mount + " lantern got stuck when it could still move backwards");
            for (Vec3d blocked : new Vec3d[]{new Vec3d(-0.65, -0.75, 0).normalize(), new Vec3d(0, -0.8, 0.6)}) {
                check((boolean) intersects.invoke(mount, blocked), mount + " missed a lantern clipping pose");
                Vec3d resolved = (Vec3d) stopAtContact.invoke(mount, rest, blocked);
                check(!(boolean) intersects.invoke(mount, resolved), mount + " left the lantern inside the backpack");
                check(Math.abs(resolved.lengthSquared() - 1) < 1.0e-6,
                        mount + " collision moved the lantern off its hinge");
            }
        }
    }

    private static JsonArray readModelElements(String name) throws IOException {
        try (var stream = LanternChecks.class.getClassLoader().getResourceAsStream(
                "assets/limesbackpacks/models/item/" + name + ".json")) {
            check(stream != null, "Missing lantern model " + name);
            return JsonParser.parseString(new String(stream.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonArray("elements");
        }
    }

    private record LanternFace(String part, String side, double plane, double left, double right,
                               double bottom, double top) {
        boolean overlaps(LanternFace other) {
            double epsilon = 0.0001;
            return side.equals(other.side) && Math.abs(plane - other.plane) < 0.015
                    && Math.min(right, other.right) - Math.max(left, other.left) > epsilon
                    && Math.min(top, other.top) - Math.max(bottom, other.bottom) > epsilon;
        }
    }

    private static List<LanternFace> lanternFaces(JsonArray elements, boolean removeReplacedFaces) {
        var result = new ArrayList<LanternFace>();
        for (var element : elements) {
            var cube = element.getAsJsonObject();
            String part = cube.get("name").getAsString();
            if (!(part.equals("vanilla_lantern_0") || part.equals("vanilla_lantern_1")
                    || part.startsWith("lantern_glow_") || part.startsWith("lantern_unlit_")
                    || part.startsWith("lantern_frame_"))) continue;
            var from = cube.getAsJsonArray("from");
            var to = cube.getAsJsonArray("to");
            for (var entry : cube.getAsJsonObject("faces").asMap().entrySet()) {
                String side = entry.getKey();
                if (side.equals("up") || side.equals("down")) continue;
                var face = entry.getValue().getAsJsonObject();
                if (removeReplacedFaces && face.has("tintindex") && face.get("tintindex").getAsInt() == 31) continue;
                int depth = side.equals("east") || side.equals("west") ? 0 : 2;
                int width = depth == 0 ? 2 : 0;
                var plane = side.equals("north") || side.equals("west") ? from : to;
                result.add(new LanternFace(part, side, plane.get(depth).getAsDouble(),
                        from.get(width).getAsDouble(), to.get(width).getAsDouble(),
                        from.get(1).getAsDouble(), to.get(1).getAsDouble()));
            }
        }
        return result;
    }

    private static void checkNoLanternOverlap(String model, List<LanternFace> faces) {
        for (int i = 0; i < faces.size(); i++) {
            for (int j = i + 1; j < faces.size(); j++) {
                var face = faces.get(i);
                var other = faces.get(j);
                check(!face.overlaps(other), model + " overlaps " + face.part() + " and " + other.part());
            }
        }
    }

    private static void checkCopperFrames() throws IOException {
        for (String tier : List.of("diamond_backpack", "netherite_backpack")) {
            String prefix = "copper_lantern/" + tier;
            var glow = readModelElements(prefix + "_lantern_glow");
            check(glow.size() == 4, "Copper overlay must only contain glass");
            for (var element : glow) {
                var pane = element.getAsJsonObject();
                var face = pane.getAsJsonObject("faces").entrySet().iterator().next().getValue().getAsJsonObject();
                check(pane.get("light_emission").getAsInt() == 15
                        && face.get("uv").equals(JsonParser.parseString("[1,3,5,8]")), "Copper glow extends onto metal");
            }
            var base = readModelElements(prefix + "_unlit");
            var faces = lanternFaces(base, true);
            check(faces.size() == 24, "Copper frame lost metal when lit");
            faces.addAll(lanternFaces(glow, false));
            checkNoLanternOverlap(prefix, faces);
            for (var element : base) {
                var cube = element.getAsJsonObject();
                String part = cube.get("name").getAsString();
                if (!part.startsWith("lantern_frame_")) continue;
                for (var entry : cube.getAsJsonObject("faces").entrySet()) {
                    var uv = entry.getValue().getAsJsonObject().getAsJsonArray("uv");
                    if (part.startsWith("lantern_frame_strip_")) {
                        check(uv.get(1).getAsInt() == 3 && uv.get(3).getAsInt() == 8
                                && (uv.get(0).getAsInt() == 0 || uv.get(0).getAsInt() == 5), "Wrong copper strip pixels");
                    } else if (part.endsWith("dark_band")) {
                        check(uv.equals(JsonParser.parseString("[1,1,5,2]")), "Wrong copper cap band");
                    }
                }
            }
        }
        System.out.println("PASS: copper lantern metal stays separate from the four glowing panes.");
    }

    private static void checkVariantSprites() throws Exception {
        var loader = LanternChecks.class.getClassLoader();
        var type = Class.forName("net.minecraft.client.item.ItemModelManager", false, loader);
        var manager = Class.forName("net.minecraft.client.render.model.BakedModelManager", false, loader);
        var models = manager.getConstructors()[0].newInstance(null, null, null);
        var resolver = type.getConstructor(manager).newInstance(models);
        var choose = java.util.Arrays.stream(type.getDeclaredMethods())
                .filter(method -> method.getName().contains("limesbackpacks$chooseQuiver"))
                .findFirst().orElseThrow();
        choose.setAccessible(true);
        var stateType = Class.forName("net.minecraft.client.render.item.ItemRenderState", true, loader);
        var state = stateType.getConstructor().newInstance();
        var sprite = Class.forName("com.lime.backpacks.client.LanternSwingRenderState", true, loader)
                .getMethod("limesbackpacks$getLanternSprite");
        // Check the lookup key against the client registry without creating a GPU device.
        var atlas = Class.forName("com.lime.backpacks.client.LanternSprites", true, loader)
                .getDeclaredField("ITEM_ATLAS");
        atlas.setAccessible(true);
        check("minecraft:items".equals(atlas.get(null).toString()), "Invalid item atlas lookup");
        var tracking = Class.forName("net.minecraft.client.render.item.KeyedItemRenderState", true, loader);
        var identity = tracking.getMethod("getModelKey");
        var variants = new ArrayList<>(java.util.List.of(Items.COPPER_LANTERNS.unaffected(), Items.COPPER_LANTERNS.exposed(), Items.COPPER_LANTERNS.weathered(), Items.COPPER_LANTERNS.oxidized(), Items.COPPER_LANTERNS.waxed(), Items.COPPER_LANTERNS.waxedExposed(), Items.COPPER_LANTERNS.waxedWeathered(), Items.COPPER_LANTERNS.waxedOxidized()));
        variants.add(Items.SOUL_LANTERN);
        variants.add(Items.LANTERN);
        for (var pack : List.of(ModItems.DIAMOND_BACKPACK, ModItems.NETHERITE_BACKPACK)) {
            var bag = new ItemStack(pack);
            var icons = new java.util.HashMap<Object, String>();
            for (var item : variants) {
                BackpackLantern.attach(bag, Items.LANTERN);
                BackpackLantern.attach(bag, item);
                var overlay = new ItemStack(item);
                overlay.set(net.minecraft.component.DataComponentTypes.ITEM_MODEL,
                        net.minecraft.util.Identifier.of("limesbackpacks", pack == ModItems.NETHERITE_BACKPACK ? "netherite_backpack_lantern_glow" : "diamond_backpack_lantern_glow"));
                var path = net.minecraft.registry.Registries.ITEM.getId(item).getPath().replace("waxed_", "");
                // The GUI atlas caches identical models together. Simulate adjacent slots
                // with matching tier, tint and contents and only the attached lantern changed.
                var slot = tracking.getConstructor().newInstance();
                var icon = bag.copy();
                choose.invoke(resolver, icon, slot, icon, net.minecraft.item.ItemDisplayContext.FIXED, null, null, 0);
                var previous = icons.putIfAbsent(identity.invoke(slot), path);
                check(previous == null || previous.equals(path),
                        "Inventory icon collision on " + pack + " between " + previous + " and " + path);
                for (var stack : List.of(bag, overlay)) {
                    var selected = (ItemStack) choose.invoke(resolver, stack, state, stack, net.minecraft.item.ItemDisplayContext.NONE, null, null, 0);
                    var id = selected.get(net.minecraft.component.DataComponentTypes.ITEM_MODEL);
                    if (stack == overlay || id != null) {
                        check(id.getPath().startsWith("copper_lantern/") == path.endsWith("copper_lantern"), "Wrong frame for " + path);
                    }
                    var actual = sprite.invoke(state);
                    check(item == Items.LANTERN ? actual == null : ("limesbackpacks:item/" + path).equals(String.valueOf(actual)),
                            "Wrong lantern sprite " + actual + " for " + path);
                    stateType.getMethod("clear").invoke(state);
                    check(sprite.invoke(state) == null, "Lantern texture leaked into another draw");
                }
            }
            check(icons.size() == 6, "Waxed lanterns should reuse their matching copper icons");
        }
        System.out.println("PASS: registered item atlas and all ten lantern frame and glow textures on both tiers.");
    }

    private static void checkLanternBaseModel() throws Exception {
        var loader = LanternChecks.class.getClassLoader();
        var type = Class.forName("net.minecraft.client.item.ItemModelManager", false, loader);
        var manager = Class.forName("net.minecraft.client.render.model.BakedModelManager", false, loader);
        var models = manager.getConstructors()[0].newInstance(null, null, null);
        var resolver = type.getConstructor(manager).newInstance(models);
        var choose = java.util.Arrays.stream(type.getDeclaredMethods())
                .filter(method -> method.getName().contains("limesbackpacks$chooseQuiver"))
                .findFirst().orElseThrow();
        choose.setAccessible(true);

        var netherite = new ItemStack(ModItems.NETHERITE_BACKPACK);
        var model = net.minecraft.component.DataComponentTypes.ITEM_MODEL;
        var dark = net.minecraft.util.Identifier.of("limesbackpacks",
                "netherite_backpack_empty_quiver_unlit");
        netherite.set(model, dark);
        var worn = (ItemStack) choose.invoke(resolver, netherite, null, netherite,
                net.minecraft.item.ItemDisplayContext.NONE, null, null, 0);
        var placed = (ItemStack) choose.invoke(resolver, netherite, null, netherite,
                net.minecraft.item.ItemDisplayContext.GROUND, null, null, 0);
        check(dark.equals(worn.get(model)) && dark.equals(placed.get(model)),
                "Empty Netherite quiver replaced the dark base under the lit overlay");
        netherite.remove(model);
        var lit = (ItemStack) choose.invoke(resolver, netherite, null, netherite,
                net.minecraft.item.ItemDisplayContext.FIXED, null, null, 0);
        check(lit.get(model).getPath().equals("netherite_backpack_empty_quiver"),
                "Lit backpack lost its empty-quiver model");
        BackpackLantern.toggle(netherite);
        var off = (ItemStack) choose.invoke(resolver, netherite, null, netherite,
                net.minecraft.item.ItemDisplayContext.FIXED, null, null, 0);
        check(dark.equals(off.get(model)), "Switched-off backpack still selected a lit model");
        System.out.println("PASS: the empty Netherite quiver respects the dark base and lit/unlit selection.");
    }

    private static void checkLanternFaceReplacement() throws Exception {
        var loader = LanternChecks.class.getClassLoader();
        var stateType = Class.forName("net.minecraft.client.render.item.ItemRenderState", true, loader);
        var quadType = Class.forName("net.minecraft.client.render.model.BakedQuad", true, loader);
        var setReplace = Class.forName("com.lime.backpacks.client.LanternSwingRenderState", true, loader)
                .getMethod("limesbackpacks$setReplaceDarkLanternFaces", boolean.class);
        Object state = stateType.getConstructor().newInstance();
        Object layer = stateType.getMethod("newLayer").invoke(state);
        var filter = java.util.Arrays.stream(layer.getClass().getDeclaredMethods())
                .filter(method -> method.getName().contains("limesbackpacks$swingLantern"))
                .findFirst().orElseThrow();
        filter.setAccessible(true);

        Object marked = quadType.getConstructors()[0].newInstance(null, null, null, null, 0L, 0L, 0L, 0L, 31, null, null, true, 0);
        var markedFaces = List.of(marked);
        List<?> quads = markedFaces;
        check(filter.invoke(layer, quads) == quads, "Off-state renderer removed the dark face");
        setReplace.invoke(state, true);
        Object litQuads = filter.invoke(layer, quads);
        check(((List<?>) litQuads).isEmpty(), "Lit renderer still submitted the dark face");
        stateType.getMethod("clear").invoke(state);
        check(filter.invoke(layer, quads) == quads, "Reused item state kept the previous glow-pass flag");
        System.out.println("PASS: submitting the glow pass removes the marked dark face and clears it only for that draw.");
    }

    private static void checkLanternOptionsFactory() throws Exception {
        var loader = LanternChecks.class.getClassLoader();
        var menuApi = Class.forName("com.terraformersmc.modmenu.api.ModMenuApi", false, loader);
        var factoryType = Class.forName("com.terraformersmc.modmenu.api.ConfigScreenFactory", false, loader);
        // The verification launcher has no Minecraft instance to create a screen.
        var entries = FabricLoader.getInstance().getEntrypointContainers("modmenu", menuApi);
        var entry = entries.stream().filter(value -> value.getProvider().getMetadata().getId().equals("limesbackpacks"))
                .findFirst().orElseThrow().getEntrypoint();
        var factory = menuApi.getMethod("getModConfigScreenFactory").invoke(entry);
        check(factoryType.isInstance(factory), "Mod Menu could not load the backpack settings factory");
        System.out.println("PASS: Mod Menu loads the backpack settings factory.");
    }

    private static void checkCarriedShaderLight() throws Exception {
        // Loading the targets runs real mixin validation, including require=1
        // at the hand-local render call (the old hook silently matched nothing).
        for (String target : new String[]{"net.minecraft.client.render.item.HeldItemRenderer",
                "net.minecraft.client.render.entity.feature.HeldItemFeatureRenderer"}) {
            var type = Class.forName(target, false, LanternChecks.class.getClassLoader());
            check(java.util.Arrays.stream(type.getDeclaredMethods()).anyMatch(
                    method -> method.getName().contains("limesbackpacks$renderLanternGlow")),
                    "Missing hand glow injection: " + target);
        }
        var choose = Class.forName("com.lime.backpacks.client.CarriedLanternLight").getMethod(
                "select", net.minecraft.util.Hand.class, ItemStack.class, ItemStack.class,
                ItemStack.class, int.class);
        var main = net.minecraft.util.Hand.MAIN_HAND;
        var off = net.minecraft.util.Hand.OFF_HAND;
        var empty = ItemStack.EMPTY;
        var variants = new ArrayList<>(java.util.List.of(Items.COPPER_LANTERNS.unaffected(), Items.COPPER_LANTERNS.exposed(), Items.COPPER_LANTERNS.weathered(), Items.COPPER_LANTERNS.oxidized(), Items.COPPER_LANTERNS.waxed(), Items.COPPER_LANTERNS.waxedExposed(), Items.COPPER_LANTERNS.waxedWeathered(), Items.COPPER_LANTERNS.waxedOxidized()));
        variants.add(Items.LANTERN);
        variants.add(Items.SOUL_LANTERN);
        var shaderId = Class.forName("com.lime.backpacks.client.CarriedLanternLight").getMethod(
                "shaderId", int.class, boolean.class, String.class);
        String pack = "ComplementaryUnbound_r5.9.3 + EuphoriaPatches_1.10.5";
        for (int id : new int[]{44012, 44029, 44084, 0}) {
            int expected = id == 44029 ? 44075 : id == 44084 ? 44008 : id;
            check((int) shaderId.invoke(null, id, true, pack) == expected, "Wrong Complementary worn light");
            check((int) shaderId.invoke(null, id, false, pack) == id, "Handheld color changed");
            check((int) shaderId.invoke(null, id, true, "Other") == id, "Another shader changed");
            check((int) shaderId.invoke(null, id, true, null) == id, "Missing shader fallback");
        }
        var palette = shaderId.getDeclaringClass();
        var tune = palette.getMethod("tuneHeldLight", com.google.common.collect.ImmutableList.class);
        var original = com.google.common.collect.ImmutableList.of(
                "vec3 heldLightCol2 = GetSpecialBlocklightColor(heldItemId2 - 44000).rgb;");
        var tuned = tune.invoke(null, original);
        check(tuned.toString().contains("44991") && tuned.toString().contains("44992"), "Missing worn colors");
        check((int) shaderId.invoke(null, 44029, true, pack) == 44991, "Soul palette inactive");
        check((int) shaderId.invoke(null, 44084, true, pack) == 44992, "Copper palette inactive");
        check((int) shaderId.invoke(null, 44084, false, pack) == 44084, "Held palette changed");
        check((int) shaderId.invoke(null, 44029, true, "Other") == 44029, "Changed another shader");
        palette.getMethod("resetPalette").invoke(null);
        String shaderPath = System.getenv("LIMES_TEST_SHADER_DIR");
        if (shaderPath != null && FabricLoader.getInstance().isModLoaded("iris")) {
            // The standalone test launcher skips Iris client initialization.
            var config = Class.forName("net.irisshaders.iris.Iris").getDeclaredField("irisConfig");
            config.setAccessible(true);
            if (config.get(null) == null) {
                var root = java.nio.file.Path.of("build", "iris-test");
                config.set(null, config.getType().getConstructor(java.nio.file.Path.class, java.nio.file.Path.class)
                        .newInstance(root.resolve("iris.properties"), root.resolve("iris-excluded.json")));
            }
            String prefix = "net.irisshaders.iris.shaderpack.include.";
            var pathType = Class.forName(prefix + "AbsolutePackPath");
            var path = pathType.getMethod("fromAbsolutePath", String.class).invoke(null, "/lib/lighting/heldLighting.glsl");
            var graphType = Class.forName(prefix + "IncludeGraph");
            var graph = graphType.getConstructor(java.nio.file.Path.class, com.google.common.collect.ImmutableList.class,
                    boolean.class).newInstance(java.nio.file.Path.of(shaderPath),
                    com.google.common.collect.ImmutableList.of(path), false);
            var processorType = Class.forName(prefix + "IncludeProcessor");
            var processor = processorType.getConstructor(graphType).newInstance(graph);
            var result = processorType.getMethod("getIncludedFile", pathType).invoke(processor, path);
            check(result.toString().contains("heldItemId2 == 44991 ? vec3(0.035, 0.9285, 1.0)")
                    && result.toString().contains("heldItemId2 == 44992 ? vec3(0.79, 1.30, 0.91)"),
                    "Iris did not apply the worn palette to the installed shader");
            System.out.println("PASS: Iris loaded the tuned worn palette from the installed shader include.");
        }
        var materials = new it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap<net.minecraft.block.BlockState>();
        for (var variant : variants) {
            var block = net.minecraft.block.Block.getBlockFromItem(variant);
            materials.put(block.getDefaultState(), variant == Items.LANTERN ? 10560 : variant == Items.SOUL_LANTERN ? 10564 : 10988);
        }
        Class.forName("com.lime.backpacks.client.IrisShaderCompat").getMethod("addLanternMaterial",
                it.unimi.dsi.fastutil.objects.Object2IntMap.class).invoke(null, materials);
        for (var item : List.of(ModItems.DIAMOND_BACKPACK, ModItems.NETHERITE_BACKPACK)) {
            var bag = new ItemStack(item);
            for (var variant : variants) {
                BackpackLantern.attach(bag, variant);
                check(choose.invoke(null, main, bag, empty, empty, 0) == variant, "Wrong main light");
                check(choose.invoke(null, off, empty, bag, empty, 0) == variant, "Wrong offhand light");
                check(choose.invoke(null, off, empty, empty, bag, 0) == variant, "Wrong worn light");
                var state = BackpackLantern.placedLight(ModBlocks.BACKPACK_BLOCK.getDefaultState(), bag);
                check(materials.getInt(state) == materials.getInt(net.minecraft.block.Block.getBlockFromItem(variant)
                        .getDefaultState()), "Wrong placed shader material for " + variant);
                check(choose.invoke(null, off, bag, empty, bag, 0) == null, "Worn/held light doubled");
                check(choose.invoke(null, main, empty, empty, bag, 0) == null, "Worn light occupies both channels");
                check(choose.invoke(null, off, empty, new ItemStack(Items.LANTERN), bag, 15) == null,
                        "Worn lantern replaces full-strength held light");
                BackpackLantern.toggle(bag);
                check(choose.invoke(null, main, bag, empty, empty, 0) == null, "Disabled bag still lights shaders");
                check(choose.invoke(null, off, empty, empty, bag, 0) == null, "Disabled worn light");
                check(!materials.containsKey(BackpackLantern.placedLight(state, bag)), "Disabled placed shader light");
                BackpackLantern.toggle(bag);
            }
        }
        check(choose.invoke(null, off, empty, empty, empty, 0) == null, "Removed backpack still lights shaders");
        if (FabricLoader.getInstance().isModLoaded("iris")) {
            var supplier = Class.forName("net.irisshaders.iris.uniforms.IdMapUniforms$HeldItemSupplier",
                    false, LanternChecks.class.getClassLoader());
            check(java.util.Arrays.stream(supplier.getDeclaredMethods()).anyMatch(
                    method -> method.getName().contains("limesbackpacks$updateCarriedLight")),
                    "Iris brightness/color supplier injection missing");
        }
        System.out.println("PASS: hand render injections and held/worn shader light selection, toggles and removal.");
    }

    private static void checkShaderMaterialIsolation() throws Exception {
        // The placed block needs vanilla lantern light-color classification,
        // while visible emission must remain limited to the lantern panes and band.
        try (var stream = LanternChecks.class.getClassLoader().getResourceAsStream(
                "limesbackpacks.client.mixins.json")) {
            check(stream != null, "Missing client mixin configuration");
            String mixins = new String(stream.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            check(mixins.contains("IrisPipelineMaterialMixin")
                            && mixins.contains("IrisWorldRenderingSettingsMixin"),
                    "Placed or overlay Iris lantern material mapping is missing");
        }
        for (String tier : new String[]{"diamond", "netherite"}) {
            try (var stream = LanternChecks.class.getClassLoader().getResourceAsStream(
                    "assets/limesbackpacks/models/item/" + tier + "_backpack_lantern_glow.json")) {
                check(stream != null, "Missing isolated lantern glow model for " + tier);
                String json = new String(stream.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
                var elements = com.google.gson.JsonParser.parseString(json).getAsJsonObject()
                        .getAsJsonArray("elements");
                check(elements.size() == 5, "Lantern overlay contains non-lantern geometry for " + tier);
                for (var element : elements) {
                    check(element.getAsJsonObject().get("name").getAsString().startsWith("lantern_glow_"),
                            "Lantern overlay contains backpack geometry for " + tier);
                }
            }
        }
        var blockMaterials = new it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap<net.minecraft.block.BlockState>();
        blockMaterials.defaultReturnValue(-1);
        blockMaterials.put(net.minecraft.block.Blocks.LANTERN.getDefaultState(), 10562);
        blockMaterials.put(net.minecraft.block.Blocks.SOUL_LANTERN.getDefaultState(), 10564);
        blockMaterials.put(net.minecraft.block.Blocks.COPPER_LANTERNS.unaffected().getDefaultState(), 10988);
        com.lime.backpacks.client.IrisShaderCompat.addLanternMaterial(blockMaterials);
        int litStates = 0;
        for (var state : ModBlocks.BACKPACK_BLOCK.getStateManager().getStates()) {
            if (state.get(BackpackBlock.LIT)) {
                int expected = state.get(BackpackBlock.SOUL) ? 10564 : state.get(BackpackBlock.COPPER) ? 10988 : 10562;
                check(blockMaterials.getInt(state) == expected,
                        "Lit placed backpack did not inherit vanilla lantern light color");
                litStates++;
            } else {
                check(!blockMaterials.containsKey(state),
                        "Unlit placed backpack received lantern light material");
            }
        }
        check(litStates == 192, "Expected 192 lit placed-backpack states");
        if (FabricLoader.getInstance().isModLoaded("iris")) {
            var namespacedId = Class.forName(
                    "net.irisshaders.iris.shaderpack.materialmap.NamespacedId");
            var constructor = namespacedId.getConstructor(String.class, String.class);
            Object lantern = constructor.newInstance("minecraft", "lantern");
            var original = new it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap<Object>();
            original.defaultReturnValue(-1);
            original.put(lantern, 44012);
            var mapped = com.lime.backpacks.client.IrisShaderCompat.addLanternOverlayMaterials(original);
            for (String tier : new String[]{"diamond", "netherite"}) {
                Object glow = constructor.newInstance(
                        "limesbackpacks", tier + "_backpack_lantern_glow");
                check(mapped.containsKey(glow) && mapped.getInt(glow) == 44012,
                        "Iris did not inherit vanilla lantern material for " + tier);
            }
        }
        System.out.println("PASS: placed light uses vanilla lantern color and visible emission stays on the lantern panes and band.");
    }

    private static void checkPerBackpackState() {
        var equipped = new ItemStack(ModItems.NETHERITE_BACKPACK);
        var main = new ItemStack(ModItems.DIAMOND_BACKPACK);
        var off = new ItemStack(ModItems.NETHERITE_BACKPACK);
        var stored = new ItemStack(ModItems.DIAMOND_BACKPACK);
        var back = new net.minecraft.inventory.SimpleInventory(1);
        back.setStack(0, equipped);
        var target = BackpackLantern.selectTarget(BackpackLantern.findEquipped(back), main, off);
        check(target == equipped, "Back slot must beat both hands");
        BackpackLantern.toggle(target);
        check(!BackpackLantern.isEnabled(equipped), "Equipped lantern did not turn off");
        check(BackpackLantern.isEnabled(main) && BackpackLantern.isEnabled(off)
                && BackpackLantern.isEnabled(stored), "Changed an untargeted backpack");
        check(BackpackLantern.selectTarget(equipped, main, off) == equipped, "Off backpack must retain priority");
        BackpackLantern.toggle(BackpackLantern.selectTarget(equipped, main, off));
        check(BackpackLantern.isEnabled(equipped), "Equipped backpack could not turn back on");
        check(BackpackLantern.selectTarget(ItemStack.EMPTY, main, off) == main, "Main hand priority");
        check(BackpackLantern.selectTarget(ItemStack.EMPTY, new ItemStack(Items.STICK), off) == off, "Offhand fallback");
        check(BackpackLantern.selectTarget(new ItemStack(ModItems.LEATHER_BACKPACK), main, off) == main,
                "Non-lantern back slot should allow held lantern");
        check(BackpackLantern.selectTarget(ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY).isEmpty(), "Should not select stored backpack");
        check(BackpackLantern.findEquipped(null).isEmpty(), "Missing Trinkets/back slot");
        for (var item : new net.minecraft.item.Item[]{ModItems.DIAMOND_BACKPACK, ModItems.NETHERITE_BACKPACK}) {
            var bag = new ItemStack(item);
            check(BackpackLantern.isEnabled(bag), "Existing bag should default on");
            var custom = new net.minecraft.nbt.NbtCompound();
            custom.putString("other_mod", "preserve me");
            bag.set(net.minecraft.component.DataComponentTypes.CUSTOM_DATA,
                    net.minecraft.component.type.NbtComponent.of(custom));
            bag.set(net.minecraft.component.DataComponentTypes.CUSTOM_NAME, net.minecraft.text.Text.literal("My backpack"));
            var inventory = new BackpackInventory(bag, ((BackpackItem) item).getTier().getSlotCount());
            inventory.setStack(0, new ItemStack(Items.DIAMOND, 12));
            BackpackLantern.toggle(bag);
            check(!BackpackLantern.isEnabled(bag), "Lantern should be off");
            inventory.setStack(1, new ItemStack(Items.ARROW, 32));
            check(!BackpackLantern.isEnabled(bag), "Saving backpack contents reset lantern");
            // The real item codec is the save/load boundary for chests, dropped items and player inventories.
            var ops = net.minecraft.registry.RegistryOps.of(net.minecraft.nbt.NbtOps.INSTANCE,
                    net.minecraft.registry.DynamicRegistryManager.of(net.minecraft.registry.Registries.REGISTRIES));
            var encoded = ItemStack.CODEC.encodeStart(ops, bag).getOrThrow();
            var restored = ItemStack.CODEC.parse(ops, encoded).getOrThrow();
            check(!BackpackLantern.isEnabled(restored), "Off state lost across save/load");
            check(ItemStack.areItemsAndComponentsEqual(bag, restored), "Save/load altered item contents or metadata");
            var contents = new BackpackInventory(restored, inventory.size());
            check(contents.getStack(0).getCount() == 12 && contents.getStack(1).getCount() == 32, "Toggle lost backpack contents");
            check(restored.get(net.minecraft.component.DataComponentTypes.CUSTOM_DATA).copyNbt()
                    .getString("other_mod", "").equals("preserve me"), "Toggle overwrote unrelated custom data");
            BackpackLantern.toggle(restored);
            check(BackpackLantern.isEnabled(restored) && !BackpackLantern.isEnabled(bag), "Independent copies share toggle state");
        }
        System.out.println("PASS: back/main/offhand priority, isolated state, real item save/load, contents and metadata preservation.");
    }
}
