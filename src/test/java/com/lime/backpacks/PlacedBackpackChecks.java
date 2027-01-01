package com.lime.backpacks;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import net.minecraft.Bootstrap;
import net.minecraft.SharedConstants;
import net.minecraft.block.Blocks;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.recipe.input.CraftingRecipeInput;
import net.minecraft.registry.DynamicRegistryManager;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryOps;
import net.minecraft.storage.NbtReadView;
import net.minecraft.text.Text;
import net.minecraft.util.ErrorReporter;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

public final class PlacedBackpackChecks {
    public static void run() throws IOException {
        ModBlocks.register();
        checkLanternVariants();
        checkCustomNames();
        checkShapesAndParticles();
        checkClientSync();
        checkBreakLifecycle();

        var defaultState = ModBlocks.BACKPACK_BLOCK.getDefaultState();
        check(defaultState.get(BackpackBlock.ROTATION) == 0, "Placed backpack missing default rotation");
        check(ModBlocks.BACKPACK_BLOCK_ENTITY != null, "Placed backpack block entity was not registered");

        var entity = new BackpackBlockEntity(new BlockPos(0, 64, 0), defaultState);
        var backpack = new ItemStack(ModItems.NETHERITE_BACKPACK);
        entity.setBackpack(backpack);
        check(entity.size() == BackpackTier.NETHERITE.getSlotCount(), "Placed backpack lost tier capacity");
        entity.setStack(0, new ItemStack(Items.DIAMOND, 3));
        var lootContext = new net.minecraft.loot.context.LootWorldContext.Builder(null)
                .add(net.minecraft.loot.context.LootContextParameters.BLOCK_ENTITY, entity);
        var drops = ((BackpackBlock) ModBlocks.BACKPACK_BLOCK).getDroppedStacks(defaultState, lootContext);
        check(drops.size() == 1 && ItemStack.areItemsAndComponentsEqual(drops.getFirst(), entity.getBackpack()),
                "Mining must return exactly one backpack with contents");
        check(drops.getFirst() != entity.getBackpack(), "Drop must be independent of removed entity");
        for (int step = 0; step < 8; step++) {
            float yaw = step * 45f;
            int rotation = Math.floorMod(Math.round((yaw + 180f) / 45f), 8);
            var facing = new org.joml.Vector3f(0, 0, -1).rotateY(
                    (float) Math.toRadians(BackpackPlacement.modelRotationDegrees(rotation)));
            double radians = Math.toRadians(yaw);
            check(Math.abs(facing.x - Math.sin(radians)) < 0.00001
                    && Math.abs(facing.z + Math.cos(radians)) < 0.00001,
                    "Pocket side must face placer at yaw " + yaw);
        }
        check(entity.getStack(0).getCount() == 3, "Placed backpack inventory did not accept an item");
        check(entity.getAvailableSlots(Direction.UP).length == 81, "Hopper slots do not expose the full backpack");
        check(entity.canInsert(1, new ItemStack(Items.DIRT), Direction.DOWN), "Hopper insertion rejected normal item");
        check(!entity.canInsert(1, new ItemStack(ModItems.LEATHER_BACKPACK), Direction.DOWN),
                "Placed backpack allows nested backpacks");
        var shulker = new net.minecraft.block.entity.ShulkerBoxBlockEntity(
                BlockPos.ORIGIN, Blocks.SHULKER_BOX.getDefaultState());
        check(!shulker.canInsert(0, new ItemStack(ModItems.LEATHER_BACKPACK), Direction.UP),
                "Hopper bypassed the shulker box backpack restriction");
        check(shulker.canInsert(0, new ItemStack(Items.DIAMOND), Direction.UP),
                "Shulker box rejected ordinary cargo");
        check(!shulker.canInsert(0, new ItemStack(Items.SHULKER_BOX), Direction.UP),
                "Vanilla shulker nesting restriction was lost");

        ItemStack box = new ItemStack(Items.SHULKER_BOX);
        box.set(DataComponentTypes.CONTAINER, net.minecraft.component.type.ContainerComponent.fromStacks(
                List.of(new ItemStack(Items.DIAMOND))));
        check(entity.canInsert(1, box, Direction.DOWN), "Ordinary shulker contents should be allowed");
        box.set(DataComponentTypes.CONTAINER, net.minecraft.component.type.ContainerComponent.fromStacks(
                List.of(new ItemStack(ModItems.LEATHER_BACKPACK))));
        check(!entity.canInsert(1, box, Direction.DOWN), "Hopper accepted a backpack in a shulker box");
        check(!BackpackInventory.canStore(box), "Menu accepted a backpack in a shulker box");

        var restored = entity.getBackpack().copy();
        var restoredInventory = new BackpackInventory(restored, 81);
        check(restoredInventory.getStack(0).getCount() == 3, "Placed backpack did not save its contents");
        check(restored.getItem() == ModItems.NETHERITE_BACKPACK, "Placed backpack changed tier");
        check(ModBlocks.BACKPACK_BLOCK.getDefaultState().with(BackpackBlock.ROTATION, 7)
                .get(BackpackBlock.ROTATION) == 7, "45-degree rotation states are unavailable");
        System.out.println("PASS: placed backpacks preserve tier/contents and expose safe hopper inventory slots.");
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static void checkCustomNames() throws IOException {
        var registries = DynamicRegistryManager.of(Registries.REGISTRIES);
        BackpackUpgradeRecipe recipe;
        try (var stream = PlacedBackpackChecks.class.getResourceAsStream(
                "/data/limesbackpacks/recipe/netherite_backpack_upgrade.json")) {
            check(stream != null, "Missing Netherite upgrade recipe");
            var json = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
            // This test runs without a world, so Minecraft has not loaded item tags.
            json.getAsJsonObject().getAsJsonObject("key").addProperty("H", "minecraft:shulker_box");
            var ops = RegistryOps.of(JsonOps.INSTANCE, registries);
            recipe = new BackpackUpgradeRecipe.Serializer().codec().codec().parse(ops, json).getOrThrow();
        }

        var diamond = new ItemStack(ModItems.DIAMOND_BACKPACK);
        var colors = new BackpackColors(1, 6, 0x6eecd2);
        colors.write(diamond);
        BackpackLantern.attach(diamond, Items.SOUL_LANTERN);
        BackpackLantern.toggle(diamond);
        var diamondItem = (BackpackItem) diamond.getItem();
        var inventory = new BackpackInventory(diamond, diamondItem.getTier().getSlotCount());
        var name = Text.literal("Trail Pack");
        diamond.set(DataComponentTypes.CUSTOM_NAME, name);
        inventory.setStack(53, new ItemStack(Items.DIAMOND, 7));
        check(diamondItem.createScreenFactory(diamond, inventory).getDisplayName().equals(name),
                "Named backpack item lost its inventory title");

        var input = CraftingRecipeInput.create(3, 3, List.of(
                new ItemStack(Items.NETHERITE_INGOT), new ItemStack(Items.NETHER_STAR), new ItemStack(Items.NETHERITE_INGOT),
                new ItemStack(Items.ECHO_SHARD), diamond, new ItemStack(Items.ECHO_SHARD),
                new ItemStack(Items.CRYING_OBSIDIAN), new ItemStack(Items.SHULKER_BOX), new ItemStack(Items.CRYING_OBSIDIAN)));
        check(recipe.matches(input, null), "Netherite recipe did not match the filled backpack and empty shulker box");
        var upgraded = recipe.craft(input, registries);
        check(BackpackLantern.item(upgraded) == BackpackLantern.item(diamond), "Lost upgraded lantern");
        check(upgraded.isOf(ModItems.NETHERITE_BACKPACK), "Upgrade did not produce a Netherite backpack");
        check(name.equals(upgraded.get(DataComponentTypes.CUSTOM_NAME)), "Upgrade dropped the custom name");
        var netheriteItem = (BackpackItem) upgraded.getItem();
        var upgradedInventory = new BackpackInventory(upgraded, netheriteItem.getTier().getSlotCount());
        check(upgradedInventory.getStack(53).isOf(Items.DIAMOND) && upgradedInventory.getStack(53).getCount() == 7,
                "Upgrade changed backpack contents or slot position");

        var state = ModBlocks.BACKPACK_BLOCK.getDefaultState();
        var placed = new BackpackBlockEntity(BlockPos.ORIGIN, state);
        placed.setBackpack(upgraded);
        var restored = new BackpackBlockEntity(BlockPos.ORIGIN, state);
        restored.read(NbtReadView.create(ErrorReporter.EMPTY, registries,
                placed.toInitialChunkDataNbt(registries)));
        check(netheriteItem.createScreenFactory(restored.getBackpack(), restored).getDisplayName().equals(name),
                "Placed and reloaded backpack lost its custom inventory title");
        check(colors.equals(BackpackColors.read(restored.getBackpack())) && !BackpackLantern.isEnabled(restored.getBackpack()), "Upgrade or reload lost dyes or lantern state");
        check(restored.getStack(53).isOf(Items.DIAMOND) && restored.getStack(53).getCount() == 7,
                "Placed and reloaded backpack lost its contents");

        diamond.remove(DataComponentTypes.CUSTOM_NAME);
        var unnamed = recipe.craft(input, registries);
        check(unnamed.get(DataComponentTypes.CUSTOM_NAME) == null, "Unnamed upgrade unexpectedly gained a custom name");
        var unnamedInventory = new BackpackInventory(unnamed, netheriteItem.getTier().getSlotCount());
        check(netheriteItem.createScreenFactory(unnamed, unnamedInventory).getDisplayName()
                        .equals(Text.translatable("item.limesbackpacks.netherite_backpack")),
                "Unnamed backpack lost its default tier title");
        System.out.println("PASS: upgrades and placed saves retain names and contents; inventory titles fall back to the tier name.");
    }

    private static void checkBreakLifecycle() {
        var state = ModBlocks.BACKPACK_BLOCK.getDefaultState();
        check(state.getSoundGroup().getBreakSound() == net.minecraft.sound.SoundEvents.ITEM_BUNDLE_REMOVE_ONE,
                "Breaking still uses the default block sound");
        check(state.getSoundGroup().getPlaceSound() == net.minecraft.sound.SoundEvents.ITEM_BUNDLE_INSERT,
                "Placement does not use the backpack sound");
        for (var item : new net.minecraft.item.Item[]{ModItems.LEATHER_BACKPACK, ModItems.COPPER_BACKPACK,
                ModItems.IRON_BACKPACK, ModItems.GOLD_BACKPACK, ModItems.DIAMOND_BACKPACK, ModItems.NETHERITE_BACKPACK}) {
            var entity = new BackpackBlockEntity(BlockPos.ORIGIN, state);
            var stack = new ItemStack(item);
            stack.set(net.minecraft.component.DataComponentTypes.CUSTOM_NAME, net.minecraft.text.Text.literal("My pack"));
            if (BackpackLantern.hasLantern(stack)) BackpackLantern.toggle(stack);
            entity.setBackpack(stack);
            entity.setStack(0, new ItemStack(Items.DIAMOND, 3));
            entity.setStack(entity.size() - 1, new ItemStack(Items.ARROW, 64));
            // A live slot mutation must be flushed before the block is removed.
            entity.getStack(0).decrement(1);
            entity.onBlockReplaced(BlockPos.ORIGIN, state);
            var context = new net.minecraft.loot.context.LootWorldContext.Builder(null)
                    .add(net.minecraft.loot.context.LootContextParameters.BLOCK_ENTITY, entity);
            var drops = ((BackpackBlock) ModBlocks.BACKPACK_BLOCK).getDroppedStacks(state, context);
            check(drops.size() == 1, "Breaking must return one complete backpack");
            var dropped = drops.getFirst();
            var inventory = new BackpackInventory(dropped, entity.size());
            check(inventory.getStack(0).getCount() == 2
                    && inventory.getStack(entity.size() - 1).getCount() == 64,
                    "Breaking lost contents at the first or last slot");
            check(ItemStack.areItemsAndComponentsEqual(dropped, entity.getBackpack()),
                    "Breaking lost name, lantern state or other components");
        }
        System.out.println("PASS: six tiers retain contents/metadata across removal and loot; block sounds use bundle events.");
    }

    private static void checkShapesAndParticles() {
        for (var tier : BackpackTier.values()) {
            for (int rotation = 0; rotation < 8; rotation++) {
                var box = BackpackShapes.get(tier, rotation).getBoundingBox();
                check(Math.abs(box.minY) < .000001, "Hitbox floats above floor");
                check(box.maxY > .3 && box.maxY < 1.1, "Unexpected tier height");
                // Asymmetric attachments can shift diagonal bounds; opposite
                // rotations must mirror them around the same block-center pivot.
                var opposite = BackpackShapes.get(tier, (rotation + 4) % 8).getBoundingBox();
                check(Math.abs(box.minX + opposite.maxX - 1) < .000001
                        && Math.abs(box.minZ + opposite.maxZ - 1) < .000001, "Hitbox rotation pivot is wrong");
                check(box.getLengthX() < 1 && box.getLengthZ() < 1, "Hitbox larger than block");
            }
            String root = "/assets/limesbackpacks/";
            try (var stream = PlacedBackpackChecks.class.getResourceAsStream(root + "textures/block/" + tier.getId() + "_fabric.png");
                 var model = PlacedBackpackChecks.class.getResourceAsStream(root + "models/block/placed_backpack_" + tier.getId() + ".json")) {
                check(stream != null && model != null, "Missing tier particle assets");
                var image = javax.imageio.ImageIO.read(stream);
                check(image != null && image.getWidth() == 16 && image.getHeight() == 16, "Invalid fabric sprite");
                for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++)
                    check((image.getRGB(x,y) >>> 24) == 255, "Transparent fabric particle");
            } catch (java.io.IOException e) { throw new AssertionError(e); }
        }
        check(BackpackShapes.get(BackpackTier.LEATHER, 0).getBoundingBox().maxY
                < BackpackShapes.get(BackpackTier.NETHERITE, 0).getBoundingBox().maxY, "Tier sizes are identical");
        System.out.println("PASS: 48 grounded, centered tier/rotation hitboxes and six opaque fabric sprites.");
    }

    private static void checkClientSync() {
        var registries = net.minecraft.registry.DynamicRegistryManager.of(net.minecraft.registry.Registries.REGISTRIES);
        for (var item : new net.minecraft.item.Item[]{ModItems.LEATHER_BACKPACK, ModItems.COPPER_BACKPACK,
                ModItems.IRON_BACKPACK, ModItems.GOLD_BACKPACK, ModItems.DIAMOND_BACKPACK, ModItems.NETHERITE_BACKPACK}) {
            var state = ModBlocks.BACKPACK_BLOCK.getDefaultState();
            var server = new BackpackBlockEntity(BlockPos.ORIGIN, state);
            var client = new BackpackBlockEntity(BlockPos.ORIGIN, state);
            var stack = new ItemStack(item);
            if (BackpackLantern.hasLantern(stack)) BackpackLantern.toggle(stack);
            BackpackLantern.attach(stack, Items.SOUL_LANTERN);
            server.setBackpack(stack);
            server.setStack(0, new ItemStack(Items.ARROW, 12));
            var data = server.toInitialChunkDataNbt(registries);
            check(data.contains("Backpack"), "Client receives no backpack model data");
            client.read(net.minecraft.storage.NbtReadView.create(net.minecraft.util.ErrorReporter.EMPTY, registries, data));
            check(!client.getBackpack().isEmpty(), "Renderer receives empty backpack");
            check(ItemStack.areItemsAndComponentsEqual(server.getBackpack(), client.getBackpack()),
                    "Client lost tier, contents or lantern state");
            server.getStack(0).decrement(1);
            server.markDirty();
            client.read(net.minecraft.storage.NbtReadView.create(net.minecraft.util.ErrorReporter.EMPTY, registries,
                    server.toInitialChunkDataNbt(registries)));
            check(client.getStack(0).getCount() == 11, "Direct slot mutation was not synchronized");
            server.takeBackpack();
            client.read(net.minecraft.storage.NbtReadView.create(net.minecraft.util.ErrorReporter.EMPTY, registries,
                    server.toInitialChunkDataNbt(registries)));
            check(client.getBackpack().isEmpty(), "Client retained removed backpack");
        }
        System.out.println("PASS: all six placed backpack tiers synchronize model data, contents, lantern state and removal.");
    }

    private static void checkLanternVariants() throws IOException {
        var registries = DynamicRegistryManager.of(Registries.REGISTRIES);
        var ops = RegistryOps.of(JsonOps.INSTANCE, registries);
        try (var recipeStream = PlacedBackpackChecks.class.getResourceAsStream(
                     "/data/limesbackpacks/recipe/diamond_backpack_upgrade.json");
             var tagStream = PlacedBackpackChecks.class.getResourceAsStream("/data/minecraft/tags/item/lanterns.json")) {
            var json = JsonParser.parseReader(new InputStreamReader(recipeStream, StandardCharsets.UTF_8));
            var key = json.getAsJsonObject().getAsJsonObject("key");
            check(key.get("L").getAsString().equals("#minecraft:lanterns"), "Recipe ignores vanilla lanterns");
            var ids = JsonParser.parseReader(new InputStreamReader(tagStream, StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonArray("values");
            check(ids.size() == 10, "Unexpected vanilla lantern count");
            for (var entry : ids) {
                String id = entry.getAsString();
                var item = Registries.ITEM.get(net.minecraft.util.Identifier.of(id));
                check(BackpackLantern.accepts(item), "Unsupported " + id);
                // No world is running to bind tags. Exercise each actual tag member separately.
                key.addProperty("L", id);
                var recipe = new BackpackUpgradeRecipe.Serializer().codec().codec().parse(ops, json).getOrThrow();
                var d = new ItemStack(Items.DIAMOND);
                var e = new ItemStack(Items.EMERALD);
                var input = CraftingRecipeInput.create(3, 3, List.of(d, e, d, e, new ItemStack(ModItems.GOLD_BACKPACK),
                        e, d, new ItemStack(item), d));
                check(recipe.matches(input, null), "Recipe rejected " + id);
                var pack = recipe.craft(input, registries);
                check(BackpackLantern.item(pack) == item && BackpackLantern.isEnabled(pack), "Lost " + id);
                var block = net.minecraft.block.Block.getBlockFromItem(item);
                var placed = BackpackLantern.placedLight(ModBlocks.BACKPACK_BLOCK.getDefaultState(), pack);
                check(placed.getLuminance() == block.getDefaultState().getLuminance(), "Wrong light " + id);
                BackpackLantern.toggle(pack);
                BackpackLantern.attach(pack, Items.LANTERN);
                check(!BackpackLantern.isEnabled(pack) && BackpackLantern.item(pack) == Items.LANTERN,
                        "Swap changed the switch");
                if (id.contains("copper") && !id.contains("waxed")) {
                    var waxed = LanternInteraction.treatment(block, true);
                    check(waxed != null && LanternInteraction.treatment(waxed, false) == block, "Wax failed " + id);
                    check(LanternInteraction.treatment(waxed, true) == null, "Double wax " + id);
                    check(net.minecraft.block.Oxidizable.getIncreasedOxidationBlock(waxed).isEmpty(), "Wax can age");
                    var next = net.minecraft.block.Oxidizable.getIncreasedOxidationBlock(block);
                    check(next.isEmpty() == id.contains("oxidized"), "Wrong oxidation limit");
                    next.ifPresent(n -> check(LanternInteraction.treatment(n, false) == block, "Scrape failed " + id));
                }
            }
        }
        for (var tier : List.of(BackpackTier.DIAMOND, BackpackTier.NETHERITE)) {
            var state = ModBlocks.BACKPACK_BLOCK.getDefaultState().with(BackpackBlock.TIER, tier.ordinal());
            check(state.hasRandomTicks(), "Placed lantern does not receive random ticks");
            for (int r = 0; r < 8; r++) {
                var center = BackpackShapes.lanternPoint(tier, r, 0, 0, 0);
                var rim = BackpackShapes.lanternPoint(tier, r, 1.4f, 1.45f, 0);
                check(Math.abs(center.y - .248f) < .001f && center.distance(.5f, center.y, .5f) > .3f,
                        "Lantern center misplaced");
                check(Math.abs(rim.distance(center) - .126f) < .001f, "Particle outside lantern");
            }
        }
        System.out.println("PASS: ten lantern recipes, placed light, waxing, scraping and rotated lantern rims.");
    }
}
