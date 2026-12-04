package com.lime.backpacks.client;

import com.lime.backpacks.ModItems;
import java.util.Arrays;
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
    private static final Map<Player, PlayerMotion> MOTION = new WeakHashMap<>();
    private static final Vec3 HANGING_DOWN = new Vec3(0, -1, 0);

    private LanternSwing() {}

    static void tick(Minecraft client) {
        if (client.level == null || !BackpackClientOptions.lanternPhysics()) {
            MOTION.clear();
            return;
        }
        if (client.isPaused()) return;
        for (Player player : client.level.players()) {
            PlayerMotion motion = MOTION.get(player);
            if (motion != null) motion.tick(player);
        }
    }

    public static Pose forItem(ItemStack stack, ItemDisplayContext display, ItemOwner owner) {
        if (display != ItemDisplayContext.NONE && !display.firstPerson()
                && display != ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                && display != ItemDisplayContext.THIRD_PERSON_RIGHT_HAND) return null;
        if (!BackpackClientOptions.lanternPhysics()) return null;

        Identifier model = stack.get(DataComponents.ITEM_MODEL);
        boolean netherite = stack.is(ModItems.NETHERITE_BACKPACK) || NETHERITE_GLOW.equals(model);
        if (!netherite && !stack.is(ModItems.DIAMOND_BACKPACK) && !DIAMOND_GLOW.equals(model)) return null;

        Minecraft client = Minecraft.getInstance();
        Player player = owner instanceof Player p ? p : display.firstPerson() ? client.player : null;
        if (player == null) return null;
        LanternMount mount = netherite ? LanternMount.NETHERITE : LanternMount.DIAMOND;
        Motion motion = MOTION.computeIfAbsent(player, ignored -> new PlayerMotion()).forMount(mount);

        float partialTick = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        Vec3 direction = motion.sample(partialTick);
        if (direction.y < 0 && direction.horizontalDistanceSqr() < 1.0e-7 && !mount.hasClearanceOffset()) return null;
        return new Pose(mount, direction);
    }

    public record Pose(LanternMount mount, Vec3 direction) {}

    private static final class PlayerMotion {
        private final Motion[] motions = new Motion[LanternMount.values().length];

        Motion forMount(LanternMount mount) {
            int index = mount.ordinal();
            if (motions[index] == null) motions[index] = new Motion(mount);
            return motions[index];
        }

        void tick(Player player) {
            for (Motion motion : motions) {
                if (motion != null) motion.tick(player.position(), player.getYRot(), player.onGround());
            }
        }
    }

    static final class Motion {
        private static final int SUBSTEPS = 3;
        private final LanternMount mount;
        private final Vec3[] poses = new Vec3[SUBSTEPS + 1];
        private Vec3 previousPosition;
        private Vec3 previousVelocity = Vec3.ZERO;
        private float previousYaw;
        private float stride;

        private Vec3 direction = HANGING_DOWN;
        private Vec3 bobVelocity = Vec3.ZERO;

        Motion(LanternMount mount) {
            this.mount = mount;
            Arrays.fill(poses, HANGING_DOWN);
        }

        Vec3 sample(float partialTick) {
            float frame = Mth.clamp(partialTick, 0, 1) * SUBSTEPS;
            int index = Math.min((int) frame, SUBSTEPS - 1);
            Vec3 from = poses[index];
            Vec3 next = poses[index + 1];
            float progress = frame - index;
            if (progress == 0 || from.equals(next)) return from;
            if (progress == 1) return next;
            Vec3 to = from.lerp(next, progress).normalize();
            return mount.slideAtContact(from, to);
        }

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
            poses[0] = direction;
            // Teleports change the sample position without moving the hinge through the world.
            if (velocity.horizontalDistanceSqr() > 2.25 || Math.abs(velocity.y) > 4.5) {
                previousVelocity = Vec3.ZERO;
                direction = HANGING_DOWN;
                Arrays.fill(poses, HANGING_DOWN);
                bobVelocity = Vec3.ZERO;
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
            stride += speed * 3.8f;

            float step = onGround ? speed * (float) Math.sin(stride) : 0;
            // Keep the Diamond swing visible now that the pocket no longer bumps it on each step.
            if (mount == LanternMount.DIAMOND) step *= 1.65f;
            float verticalAcceleration = Mth.clamp((float) acceleration.y, -0.65f, 0.65f);
            float fallSpeed = onGround ? 0 : Mth.clamp((float) -velocity.y, 0, 1.05f);
            // Approximate airflow past the back of the pack. Faster descent lifts the
            // lantern and pushes it toward the pocket side, which is model north (-Z).
            float airflow = fallSpeed * fallSpeed;
            Vec3 force = new Vec3(
                    -1.42f * sideways + 0.0115f * Mth.clamp(turn, -45, 45) + 0.14f * step,
                    -0.25f - 0.25f * verticalAcceleration + 0.055f * airflow,
                    -1.20f * forward - 0.30f * verticalAcceleration - 0.095f * step - 0.59f * airflow);
            integrate(force);
        }

        private void integrate(Vec3 force) {
            // Simulate a bob on a fixed-length hinge. Only force along the swing
            // accelerates it, and damping gradually removes its momentum.
            // Slow the swing without changing where it balances under a steady load.
            double dt = 0.72 / SUBSTEPS;
            for (int i = 0; i < SUBSTEPS; i++) {
                // Add a soft restoring force near horizontal to model the short mount.
                Vec3 loaded = force.add(0, -0.8 * Math.max(0, direction.y + 0.20), 0);
                Vec3 tangentForce = loaded.subtract(direction.scale(loaded.dot(direction)));
                bobVelocity = bobVelocity.add(tangentForce.scale(dt)).scale(0.91);
                Vec3 next = direction.add(bobVelocity.scale(dt)).normalize();
                direction = mount.slideAtContact(direction, next);
                if (direction != next) {
                    // Remove the blocked part of the velocity, keeping the glide along the cloth.
                    bobVelocity = bobVelocity.subtract(next.subtract(direction).scale(1.05 / dt));
                }
                bobVelocity = bobVelocity.subtract(direction.scale(bobVelocity.dot(direction)));
                poses[i + 1] = direction;
            }
        }
    }
}
