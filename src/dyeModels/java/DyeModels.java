import com.google.gson.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;

/** Generate tinted variants from the real models so edits to the originals stay in sync. */
public class DyeModels {
    static Path source, output;
    static final String PREFIX = "limesbackpacks:item/";
    static final Set<String> BODY = Set.of("main_body", "upper_front_panel", "lower_front_panel",
            "front_pocket_back", "side_pocket_left", "side_pocket_left_flap");

    static JsonObject read(String file) throws Exception {
        return JsonParser.parseString(Files.readString(source.resolve(file))).getAsJsonObject();
    }

    static void save(String name, JsonObject model) throws Exception {
        Files.writeString(output.resolve(name + ".json"), model.toString() + "\n");
    }

    static double brightness(int rgb) {
        return (rgb >> 16 & 255) * .30 + (rgb >> 8 & 255) * .59 + (rgb & 255) * .11;
    }

    // Normalize around the base fabric, preserving seams, folds and the full pixel grid.
    static void neutral(String name) throws Exception {
        var path = "textures/item/" + name + ".png";
        var image = ImageIO.read(source.resolve(path).toFile());
        int limit = name.startsWith("canvas") ? 16 : 8;
        double base = 0;
        for (int y = 2; y < limit; y++) for (int x = 2; x < limit; x++)
            base += brightness(image.getRGB(x, y));
        base /= (limit - 2) * (limit - 2);
        for (int y = 0; y < image.getHeight(); y++) for (int x = 0; x < image.getWidth(); x++) {
            int value = Math.clamp(Math.round(209 * brightness(image.getRGB(x,y)) / base), 0, 255);
            image.setRGB(x,y,0xff000000 | value * 0x010101);
        }
        ImageIO.write(image, "png", output.resolve("textures/item/dyed/" + name + ".png").toFile());
    }

    static void tint(JsonObject f, String sprite, int index) {
        f.addProperty("texture", "#" + sprite);
        f.addProperty("tintindex", index);
    }

    static JsonArray uv(double... values) {
        var result = new JsonArray();
        for (double v : values) result.add(v);
        return result;
    }

    // Divide the two visible sides along texel boundaries. Only the coloured stitches
    // use tint 0. No overlapping faces or tinted leather on the canteen.
    static void stitches(JsonObject part, JsonArray parts) {
        var faces = part.getAsJsonObject("faces");
        for (String dir : List.of("west", "east")) {
            var face = faces.getAsJsonObject(dir);
            if (face == null) continue;
            var region = face.getAsJsonArray("uv");
            int u = region.get(0).getAsInt(), row = region.get(1).getAsInt();
            int right = region.get(2).getAsInt(), bottom = region.get(3).getAsInt();
            if (u >= 10 || row < 4 || row > 12) continue;
            String[] pattern = {"...cbbc...", "..cbaabc..", ".csbaabsc.", "csbaaaabsc",
                    "cbaddddabc", "csaddddasc", "cbaddddabc", ".csbbbbsc.", "..ccsscc.."};
            if (!pattern[row-4].substring(u,right).contains("s")) continue;
            faces.remove(dir);
            double z = part.getAsJsonArray("from").get(2).getAsDouble();
            double end = part.getAsJsonArray("to").get(2).getAsDouble();
            double step = (end-z)/(right-u);
            for (int a = u; a < right;) {
                boolean stitch = pattern[row-4].charAt(a) == 's';
                int b = a+1;
                while (b < right && (pattern[row-4].charAt(b) == 's') == stitch) b++;
                var strip = new JsonObject();
                var from = part.getAsJsonArray("from").deepCopy();
                var to = part.getAsJsonArray("to").deepCopy();
                from.set(2, new JsonPrimitive(z + step * (dir.equals("west") ? a-u : right-b)));
                to.set(2, new JsonPrimitive(z + step * (dir.equals("west") ? b-u : right-a)));
                strip.add("from", from);
                strip.add("to", to);
                var f = face.deepCopy();
                f.add("uv", uv(a,row,b,bottom));
                if (stitch) {
                    tint(f, "highlight", 0);
                    f.add("uv", uv(0,0,4,4));
                }
                var single = new JsonObject();
                single.add(dir, f);
                strip.add("faces", single);
                parts.add(strip);
                a = b;
            }
        }
    }

    // Item and trim colours, ordered from the darkest edge to the specular highlight.
    // These materials have no humanoid armour sprite to sample directly.
    static final Map<String, int[]> INLAYS = Map.of(
            "amethyst", new int[]{0x6f4fab, 0x8d6acc, 0xb38ef3, 0xcfa0f3, 0xfecbe6},
            "emerald",  new int[]{0x009529, 0x00aa2c, 0x17dd62, 0x41f384, 0xaffdcd},
            "lapis",    new int[]{0x12408b, 0x1c53a8, 0x345ec3, 0x5a82e2, 0x7497ea},
            "quartz",   new int[]{0xb6a48e, 0xd4caba, 0xe5dfd6, 0xeae5de, 0xf7f5f2},
            "redstone", new int[]{0x720000, 0x971607, 0xbd2008, 0xe62008, 0xff5142},
            "resin",    new int[]{0xc7490a, 0xe05504, 0xf3791b, 0xfab326, 0xffdbb1}
    );

    static void inlay(String material, int[] palette) throws Exception {
        // Same 4 x 2 layout as the original Gold buckle, including its bright second pixel.
        int[] pattern = {1, 4, 2, 2, 0, 3, 3, 3};
        var sprite = new BufferedImage(4, 2, BufferedImage.TYPE_INT_RGB);
        for (int i = 0; i < pattern.length; i++)
            sprite.setRGB(i % 4, i / 4, palette[pattern[i]]);
        ImageIO.write(sprite, "png", output.resolve("textures/item/dyed/trim_" + material + ".png").toFile());
    }

    // Netherite samples a different patch of armour. Preserve the mirrored U
    // coordinates of worn models and the single-pixel highlight along the top.
    static void metalFace(JsonObject face, String suffix) {
        boolean netherite = suffix.equals("_netherite");
        var region = face.getAsJsonArray("uv");
        double u = region.get(0).getAsDouble(), end = region.get(2).getAsDouble();
        double width = Math.abs(u - end);
        double start = width == 1 ? (netherite ? 5.5 : 5)
                : Math.min(u, end) == 5.5 ? 5.5 : (netherite ? 5.25 : 5);
        region.set(0, new JsonPrimitive(u < end ? start : start + width));
        region.set(2, new JsonPrimitive(u < end ? start + width : start));
        face.addProperty("texture", "#metal");
        if (suffix.isEmpty()) face.addProperty("tintindex", 2);
        else if (INLAYS.containsKey(suffix.substring(1))) {
            // Map the original armour patch to the standalone sprite without stretching
            // the one-pixel sides or reversing the worn model.
            for (int i = 0; i < 4; i++) {
                double offset = i % 2 == 0 ? 5 : 12;
                region.set(i, new JsonPrimitive((region.get(i).getAsDouble() - offset) * 16));
            }
        }
    }

    static JsonObject model(String name, int mask, String suffix) throws Exception {
        var model = read("models/item/" + name + ".json");
        var textures = model.getAsJsonObject("textures");
        var extra = new JsonArray();
        for (var el : model.getAsJsonArray("elements")) {
            var part = el.getAsJsonObject();
            String n = part.get("name").getAsString();
            if ((mask & 1) != 0 && n.startsWith("waterskin_")) stitches(part, extra);
            for (var entry : part.getAsJsonObject("faces").entrySet()) {
                var f = entry.getValue().getAsJsonObject();
                String texture = f.get("texture").getAsString();
                if ((mask & 1) != 0 && BODY.contains(n) && texture.equals("#canvas")) {
                    tint(f, "fabric", 0);
                } else if ((mask & 1) != 0 && n.equals("waterskin_collar")) {
                    tint(f, "highlight", 0);
                    f.add("uv", uv(0,4,16,12));
                } else if ((mask & 2) != 0 && n.startsWith("sleeping_bag_roll_")) {
                    tint(f, "blanket", 1);
                } else if ((mask & 4) != 0 && texture.equals("#armor") && !n.startsWith("quiver_")) {
                    metalFace(f, suffix);
                }
            }
        }
        model.getAsJsonArray("elements").addAll(extra);
        if ((mask & 1) != 0) {
            textures.addProperty("fabric", textures.get("canvas").getAsString().replace("item/", "item/dyed/"));
            textures.addProperty("highlight", PREFIX + "dyed/hardware");
        }
        if ((mask & 2) != 0)
            textures.addProperty("blanket", textures.get("rolled").getAsString().replace("item/", "item/dyed/"));
        if ((mask & 4) != 0) {
            String material = suffix.isEmpty() ? "iron" : suffix.substring(1);
            textures.addProperty("metal", INLAYS.containsKey(material) ? PREFIX + "dyed/trim_" + material
                    : read("models/item/" + material + "_backpack.json")
                    .getAsJsonObject("textures").get("armor").getAsString());
        }
        save("models/item/dyed/" + name + "_" + mask + suffix, model);
        return model;
    }

    // Iron and soul lanterns glow across the full width. Copper has a metal
    // border, so reuse the unlit mesh's separate pane and rails in every view.
    static void copperModel(String name, JsonObject original, JsonObject unlit, boolean dark, boolean overlay) throws Exception {
        var model = original.deepCopy();
        var parts = model.getAsJsonArray("elements");
        parts.asList().removeIf(e -> {
            if (!e.getAsJsonObject().has("name")) return false;
            String part = e.getAsJsonObject().get("name").getAsString();
            return part.startsWith("lantern_glow_") || part.startsWith("lantern_frame_") || part.startsWith("lantern_unlit_");
        });
        for (var element : unlit.getAsJsonArray("elements")) {
            String part = element.getAsJsonObject().get("name").getAsString();
            boolean pane = part.startsWith("lantern_unlit_");
            if (!pane && (overlay || !part.startsWith("lantern_frame_"))) continue;
            var cube = element.getAsJsonObject().deepCopy();
            parts.add(cube);
            if (pane && dark) continue; // Only the dark pane keeps the replacement marker.
            if (pane) {
                cube.addProperty("name", part.replace("unlit", "glow"));
                cube.addProperty("shade", false);
                cube.addProperty("light_emission", 15);
            }
            for (var entry : cube.getAsJsonObject("faces").entrySet()) {
                var face = entry.getValue().getAsJsonObject();
                face.remove("tintindex");
                face.addProperty("texture", "#lantern");
                // Slice the vanilla 6x7 body and 4x2 cap without stretching any rows.
                face.add("uv", switch (part) {
                    case "lantern_frame_body_upper" -> uv(0,2,6,3);
                    case "lantern_frame_body_lower" -> uv(0,8,6,9);
                    case "lantern_frame_cap_upper" -> uv(1,0,5,1);
                    case "lantern_frame_cap_dark_band" -> uv(1,1,5,2);
                    default -> {
                        if (pane) yield uv(1,3,5,8);
                        if (!part.startsWith("lantern_frame_strip_")) throw new IllegalArgumentException(part);
                        boolean reversed = entry.getKey().equals("north") || entry.getKey().equals("east");
                        int u = part.endsWith("_near") != reversed ? 0 : 5;
                        yield uv(u,3,u+1,8);
                    }
                });
            }
        }
        save("models/item/copper_lantern/" + name, model);
    }

    static void copperItem(String id, String name, JsonObject definition) throws Exception {
        var copy = definition.deepCopy();
        copy.getAsJsonObject("model").addProperty("model", PREFIX + "copper_lantern/" + name);
        save("items/copper_lantern/" + id, copy);
    }

    public static void main(String[] args) throws Exception {
        source = Path.of(args[0]);
        output = Path.of(args[1], "assets/limesbackpacks");
        for (String folder : List.of("models/item", "textures/item", "items"))
            Files.createDirectories(output.resolve(folder + "/dyed"));
        for (String folder : List.of("models/item", "items"))
            Files.createDirectories(output.resolve(folder + "/copper_lantern/dyed"));
        var hardware = new BufferedImage(4,4,BufferedImage.TYPE_INT_RGB);
        int[] values = {255,255,247,252, 219,230,252,225, 203,213,225,208, 170,185,184,179};
        for (int i = 0; i < 16; i++) hardware.setRGB(i%4,i/4,values[i]*0x010101);
        ImageIO.write(hardware,"png",output.resolve("textures/item/dyed/hardware.png").toFile());

        var finishes = new ArrayList<>(List.of("", "_copper", "_iron", "_gold", "_diamond", "_netherite"));
        for (var entry : new TreeMap<>(INLAYS).entrySet()) {
            inlay(entry.getKey(), entry.getValue());
            finishes.add("_" + entry.getKey());
        }
        var tints = new JsonArray();
        for (int i = 0; i < 3; i++) {
            var tint = new JsonObject();
            tint.addProperty("type", "minecraft:custom_model_data");
            tint.addProperty("index", i);
            tint.addProperty("default", 0xffffff);
            tints.add(tint);
        }
        var done = new HashSet<String>();
        try (var files = Files.list(source.resolve("items"))) {
            for (var file : files.toList()) {
                String id = file.getFileName().toString().replace(".json", "");
                if (!id.contains("_backpack")) continue;
                var definition = read("items/" + id + ".json");
                var item = definition.getAsJsonObject("model");
                String name = item.get("model").getAsString().substring(PREFIX.length());
                boolean overlay = id.endsWith("_glow");
                boolean dark = id.endsWith("_unlit");
                var original = read("models/item/" + name + ".json");
                JsonObject unlit = null;
                if (id.startsWith("diamond_backpack") || id.startsWith("netherite_backpack")) {
                    String tier = id.substring(0, id.indexOf('_'));
                    unlit = read("models/item/" + tier + "_backpack_unlit.json");
                    copperModel(name, original, unlit, dark, overlay);
                    copperItem(id, name, definition);
                }
                if (overlay) continue;
                var textures = original.getAsJsonObject("textures");
                int supported = 1 | (textures.has("rolled") ? 2 : 0) | (textures.has("armor") ? 4 : 0);
                boolean first = done.add(name);
                if (first) {
                    neutral(textures.get("canvas").getAsString().substring(PREFIX.length()));
                    if (textures.has("rolled")) neutral(textures.get("rolled").getAsString().substring(PREFIX.length()));

                }
                item.add("tints", tints);
                for (int mask = 1; mask <= 7; mask++) if ((mask & supported) == mask) {
                    var variants = (mask & 4) == 0 ? List.of("") : finishes;
                    for (String suffix : variants) {
                        String dyed = "dyed/" + name + "_" + mask + suffix;
                        if (first) {
                            var tinted = model(name, mask, suffix);
                            if (unlit != null) copperModel(dyed, tinted, unlit, dark, false);
                        }
                        if (unlit != null) copperItem("dyed/" + id + "_" + mask + suffix, dyed, definition);
                        item.addProperty("model", PREFIX + "dyed/" + name + "_" + mask + suffix);
                        save("items/dyed/" + id + "_" + mask + suffix, definition);
                    }
                }
            }
        }
        terrainAtlas();
    }

    // One non-aligned sprite can disable all four mip levels for the entire world.
    // Keep item textures untouched. Only make block copies for incompatible sizes.
    static boolean writeTerrainCopy(Path file, String name) throws Exception {
        var image = ImageIO.read(file.toFile());
        int w = image.getWidth(), h = image.getHeight();
        if (w % 16 == 0 && h % 16 == 0) return false;
        int width = (w + 15) / 16 * 16, height = (h + 15) / 16 * 16;
        var copy = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < height; y++) {
            int v = (2 * y + 1) * h / (2 * height);
            for (int x = 0; x < width; x++) {
                int u = (2 * x + 1) * w / (2 * width);
                copy.setRGB(x, y, image.getRGB(u, v));
            }
        }
        // Minecraft automatically stitches textures/block under the placed sprite ID.
        var target = output.resolve("textures/block/placed/item/" + name + ".png");
        Files.createDirectories(target.getParent());
        ImageIO.write(copy, "png", target.toFile());
        return true;
    }

    // Terrain meshes sample the block atlas. Give the same item sprites distinct block IDs
    // so the normal item atlas and inventory rendering stay unchanged.
    static void terrainAtlas() throws Exception {
        var atlas = read("../minecraft/atlases/items.json");
        var entries = atlas.getAsJsonArray("sources");
        for (var entry : entries) {
            var obj = entry.getAsJsonObject();
            obj.addProperty("sprite", obj.get("sprite").getAsString().replace(PREFIX, PREFIX_BLOCK));
        }
        for (var root : List.of(source, output)) {
            var dir = root.resolve("textures/item");
            try (var files = Files.walk(dir)) {
                for (var file : files.filter(p -> p.toString().endsWith(".png")).sorted().toList()) {
                    String name = dir.relativize(file).toString().replace('\\', '/').replace(".png", "");
                    // Legacy bedroll sheets are unused. The models use rolled_blanket_*.
                    if (name.startsWith("sleeping_bag_") || writeTerrainCopy(file, name)) continue;
                    var obj = new JsonObject();
                    obj.addProperty("type", "minecraft:single");
                    obj.addProperty("resource", PREFIX + name);
                    obj.addProperty("sprite", PREFIX_BLOCK + name);
                    entries.add(obj);
                }
            }
        }
        var dir = Files.createDirectories(output.resolveSibling("minecraft/atlases"));
        Files.writeString(dir.resolve("blocks.json"), atlas.toString() + "\n");
    }

    static final String PREFIX_BLOCK = "limesbackpacks:block/placed/item/";
}
