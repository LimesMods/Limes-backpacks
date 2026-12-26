package com.lime.backpacks;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;
import net.minecraft.entity.player.PlayerEntity;

public final class BackpackVisibility {
    private BackpackVisibility() {}

    // Fabric sends the current value to new observers and copies it on respawn.
    // The preference lives in the client's config, not the world or the item.
    private static final AttachmentType<Boolean> HIDDEN = AttachmentRegistry.create(
            Identifier.of("limesbackpacks", "hidden_backpack"),
            builder -> builder.copyOnDeath().syncWith(PacketCodecs.BOOLEAN, AttachmentSyncPredicate.all()));

    public record Preference(boolean hidden) implements CustomPayload {
        public static final Id<Preference> ID = new Id<>(
                Identifier.of("limesbackpacks", "backpack_visibility"));
        public static final PacketCodec<RegistryByteBuf, Preference> CODEC =
                PacketCodec.tuple(PacketCodecs.BOOLEAN, Preference::hidden, Preference::new);

        @Override
        public Id<Preference> getId() { return ID; }
    }

    public static boolean isHidden(PlayerEntity player) {
        return player.getAttachedOrElse(HIDDEN, false);
    }

    static void register() {
        PayloadTypeRegistry.playC2S().register(Preference.ID, Preference.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Preference.ID, (preference, context) -> {
            // The sender can only change their own appearance.
            var player = context.player();
            if (isHidden(player) == preference.hidden()) return;
            if (preference.hidden()) player.setAttached(HIDDEN, true);
            else player.removeAttached(HIDDEN);
        });
    }
}
