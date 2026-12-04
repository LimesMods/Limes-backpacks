package com.lime.backpacks.client;

import com.lime.backpacks.ModItems;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

public final class LanternSwing {
    private static final Identifier DIAMOND_GLOW =
            Identifier.fromNamespaceAndPath("limesbackpacks", "diamond_backpack_lantern_glow");
    private static final Identifier NETHERITE_GLOW =
            Identifier.fromNamespaceAndPath("limesbackpacks", "netherite_backpack_lantern_glow");
    private static final Map<Player, Motion> MOTION = new WeakHashMap<>();

    private LanternSwing() {}

    static void tick(Minecraft client) {
        if (client.level == null || !BackpackClientOptions.lanternPhysics()) {
            MOTION.clear();
            return;
        }
        if (client.isPaused()) return;
        for (Player player : client.level.players()) {
            Motion motion = MOTION.computeIfAbsent(player, ignored -> new Motion());
            motion.tick(player.position(), player.getYRot(), player.onGround());
        }
    }

    public static Pose forItem(ItemStack stack, ItemDisplayContext display, ItemOwner owner) {
        if (display != ItemDisplayContext.NONE && !display.firstPerson()
                && display != ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                && display != ItemDisplayContext.THIRD_PERSON_RIGHT_HAND) return null;
        if (!BackpackClientOptions.lanternPhysics() || MOTION.isEmpty()) return null;

        Identifier model = stack.get(DataComponents.ITEM_MODEL);
        boolean netherite = stack.is(ModItems.NETHERITE_BACKPACK) || NETHERITE_GLOW.equals(model);
        if (!netherite && !stack.is(ModItems.DIAMOND_BACKPACK) && !DIAMOND_GLOW.equals(model)) return null;

        Minecraft client = Minecraft.getInstance();
        Player player = owner instanceof Player p ? p : display.firstPerson() ? client.player : null;
        Motion motion = MOTION.get(player);
        if (motion == null) return null;

        float partialTick = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        float pitch = Mth.lerp(partialTick, motion.previousPitch, motion.pitch);
        float roll = Mth.lerp(partialTick, motion.previousRoll, motion.roll);
        if (Math.abs(pitch) < 0.02f && Math.abs(roll) < 0.02f) return null;
        return new Pose(netherite, pitch, roll);
    }

    public record Pose(boolean netherite, float pitch, float roll) {}

    static final class Motion {
        private Vec3 previousPosition;
        private Vec3 previousVelocity = Vec3.ZERO;
        private float previousYaw;
        private float stride;
        private float previousPitch;
        private float previousRoll;
        private float pitch;
        private float roll;
        private float pitchVelocity;
        private float rollVelocity;

        void tick(Vec3 position, float yaw, boolean onGround) {
            if (previousPosition == null) {
                previousPosition = position;
                previousYaw = yaw;
                return;
            }
            Vec3 velocity = position.subtract(previousPosition);
            previousPosition = position;
            float turn = Mth.wrapDegrees(yaw - previousYaw);
            previousYaw = yaw;
            previousPitch = pitch;
            previousRoll = roll;
            // Do not turn a teleport or a newly tracked player into a large impulse.
            if (velocity.horizontalDistanceSqr() > 2.25 || Math.abs(velocity.y) > 4.5) {
                previousVelocity = Vec3.ZERO;
                pitch = roll = pitchVelocity = rollVelocity = 0;
                previousPitch = previousRoll = 0;
                return;
            }

            Vec3 acceleration = velocity.subtract(previousVelocity);
            previousVelocity = velocity;
            float yawRadians = yaw * Mth.DEG_TO_RAD;
            double sin = Math.sin(yawRadians);
            double cos = Math.cos(yawRadians);
            float forward = (float) (-sin * acceleration.x + cos * acceleration.z);
            float sideways = (float) (cos * acceleration.x + sin * acceleration.z);
            float speed = Math.min(0.45f, (float) velocity.horizontalDistance());
            stride += speed * 7.0f;

            // Ground steps drive the lantern gently. Changes in movement, turning,
            // jumping and landing add impulses, then the spring settles on its own.
            float step = onGround ? speed * (float) Math.sin(stride) : 0;
            float rise = Mth.clamp((float) acceleration.y, -0.65f, 0.65f);
            float fallSpeed = onGround ? 0 : Mth.clamp((float) -velocity.y, 0, 0.85f);
            float pitchDrive = 14 * forward + 5 * rise + 4 * step;
            // Positive roll lifts the side-mounted lantern away from the pack.
            float rollDrive = -16 * sideways + 0.08f * Mth.clamp(turn, -45, 45) + 7 * step + 4 * fallSpeed;
            pitchVelocity = 0.72f * (pitchVelocity - 0.22f * pitch + 2.0f * pitchDrive);
            rollVelocity = 0.72f * (rollVelocity - 0.22f * roll + 2.0f * rollDrive);
            pitch = Mth.clamp(pitch + pitchVelocity, -28, 28);
            roll = Mth.clamp(roll + rollVelocity, -24, 24);
        }
    }
}
