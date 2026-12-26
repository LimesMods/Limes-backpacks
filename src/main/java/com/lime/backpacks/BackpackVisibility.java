package com.lime.backpacks;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;

public final class BackpackVisibility {
    private BackpackVisibility() {}

    // Fabric sends the current value to new observers and copies it on respawn.
    // The preference lives in the client's config, not the world or the item.
    private static final AttachmentType<Boolean> HIDDEN = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath("limesbackpacks", "hidden_backpack"),
            builder -> builder.copyOnDeath().syncWith(ByteBufCodecs.BOOL, AttachmentSyncPredicate.all()));

    public record Preference(boolean hidden) implements CustomPacketPayload {
        public static final Type<Preference> ID = new Type<>(
                Identifier.fromNamespaceAndPath("limesbackpacks", "backpack_visibility"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Preference> CODEC =
                StreamCodec.composite(ByteBufCodecs.BOOL, Preference::hidden, Preference::new);

        @Override
        public Type<Preference> type() { return ID; }
    }

    public static boolean isHidden(Player player) {
        return player.getAttachedOrElse(HIDDEN, false);
    }

    static void register() {
        PayloadTypeRegistry.serverboundPlay().register(Preference.ID, Preference.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Preference.ID, (preference, context) -> {
            // The sender can only change their own appearance.
            var player = context.player();
            if (isHidden(player) == preference.hidden()) return;
            if (preference.hidden()) player.setAttached(HIDDEN, true);
            else player.removeAttached(HIDDEN);
        });
    }
}
