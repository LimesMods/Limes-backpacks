package com.lime.backpacks;

import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.network.PacketDecoder;
import net.minecraft.network.PacketEncoder;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.GameProtocols;
import java.nio.file.Files;
import java.util.Properties;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;

final class VisibilityChecks {
    static void run() throws Exception {
        var field = BackpackVisibility.class.getDeclaredField("HIDDEN");
        field.setAccessible(true);
        var type = (AttachmentType<?>) field.get(null);
        if (!type.isSynced() || !type.copyOnDeath() || type.isPersistent()) {
            throw new AssertionError("Visibility should sync and survive respawn without modifying saves");
        }
        BackpackVisibility.register();
        var play = GameProtocols.SERVERBOUND_TEMPLATE.bind(
                bytes -> new RegistryFriendlyByteBuf(bytes, RegistryAccess.EMPTY), new GameProtocols.Context() {
                    public boolean hasInfiniteMaterials() { return false; }
                    public boolean canUseCommandBlocks() { return false; }
                });
        var channel = new EmbeddedChannel(new PacketEncoder<>(play), new PacketDecoder<>(play));
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            for (boolean hidden : new boolean[]{true, false}) {
                var value = new BackpackVisibility.Preference(hidden);
                var packet = new ServerboundCustomPayloadPacket(value);
                channel.writeOutbound(packet);
                channel.writeInbound((Object) channel.readOutbound());
                if (!packet.equals(channel.readInbound())) throw new AssertionError("Visibility play packet lost");
                BackpackVisibility.Preference.CODEC.encode(buffer, value);
                if (buffer.readableBytes() != 1 || !value.equals(BackpackVisibility.Preference.CODEC.decode(buffer))) {
                    throw new AssertionError("Visibility packet must contain only the sender's choice");
                }
            }
        } finally {
            buffer.release();
            channel.finishAndReleaseAll();
        }
        System.out.println("PASS: visibility packet and synced player attachment configuration.");

        // Only exercise file writes in an empty verification config.
        var file = FabricLoader.getInstance().getConfigDir().resolve("limesbackpacks-client.properties");
        if (Files.exists(file)) return;
        var options = Class.forName("com.lime.backpacks.client.BackpackClientOptions");
        var read = options.getDeclaredMethod("hideWornBackpack");
        var write = options.getDeclaredMethod("setHideWornBackpack", boolean.class);
        read.setAccessible(true);
        write.setAccessible(true);
        if (!Boolean.FALSE.equals(read.invoke(null))) throw new AssertionError("Expected visible by default");
        try {
            for (boolean hidden : new boolean[]{true, false}) {
                write.invoke(null, hidden);
                var saved = new Properties();
                try (var reader = Files.newBufferedReader(file)) {
                    saved.load(reader);
                }
                if (!read.invoke(null).equals(hidden)
                        || !Boolean.toString(hidden).equals(saved.getProperty("hideWornBackpack"))) {
                    throw new AssertionError("Visibility choice was not saved");
                }
            }
        } finally {
            Files.deleteIfExists(file);
        }
        System.out.println("PASS: worn backpacks default to visible and both choices are saved.");
    }
}
