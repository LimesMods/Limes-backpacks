package com.lime.backpacks.client;

import com.lime.backpacks.ModItems;
import java.util.Arrays;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.MinecraftClient;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.HeldItemContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemDisplayContext;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.Vec3d;

public final class LanternSwing {
    private static final Identifier DIAMOND_GLOW =
            Identifier.of("limesbackpacks", "diamond_backpack_lantern_glow");
    private static final Identifier NETHERITE_GLOW =
            Identifier.of("limesbackpacks", "netherite_backpack_lantern_glow");
    private static final Map<PlayerEntity, PlayerMotion> MOTION = new WeakHashMap<>();
    private static final Vec3d HANGING_DOWN = new Vec3d(0, -1, 0);

    private LanternSwing() {}

    static void tick(MinecraftClient client) {
        if (client.world == null || !BackpackClientOptions.lanternPhysics()) {
            MOTION.clear();
            return;
        }
        if (client.isPaused()) return;
        for (PlayerEntity player : client.world.getPlayers()) {
            PlayerMotion motion = MOTION.get(player);
            if (motion != null) motion.tick(player);
        }
    }

    public static Pose forItem(ItemStack stack, ItemDisplayContext display, HeldItemContext owner) {
        if (display != ItemDisplayContext.NONE && !display.isFirstPerson()
                && display != ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                && display != ItemDisplayContext.THIRD_PERSON_RIGHT_HAND) return null;
        if (!BackpackClientOptions.lanternPhysics()) return null;

        Identifier model = stack.get(DataComponentTypes.ITEM_MODEL);
        boolean netherite = stack.isOf(ModItems.NETHERITE_BACKPACK) || NETHERITE_GLOW.equals(model);
        if (!netherite && !stack.isOf(ModItems.DIAMOND_BACKPACK) && !DIAMOND_GLOW.equals(model)) return null;

        MinecraftClient client = MinecraftClient.getInstance();
        PlayerEntity player = owner != null && owner.getEntity() instanceof PlayerEntity p ? p : display.isFirstPerson() ? client.player : null;
        if (player == null) return null;
        LanternMount mount = netherite ? LanternMount.NETHERITE : LanternMount.DIAMOND;
        Motion motion = MOTION.computeIfAbsent(player, ignored -> new PlayerMotion()).forMount(mount);

        float partialTick = client.getRenderTickCounter().getTickProgress(false);
        Vec3d direction = motion.sample(partialTick);
        if (direction.y < 0 && direction.horizontalLengthSquared() < 1.0e-7 && !mount.hasClearanceOffset()) return null;
        return new Pose(mount, direction);
    }

    public record Pose(LanternMount mount, Vec3d direction) {}

    private static final class PlayerMotion {
        private final Motion[] motions = new Motion[LanternMount.values().length];

        Motion forMount(LanternMount mount) {
            int index = mount.ordinal();
            if (motions[index] == null) motions[index] = new Motion(mount);
            return motions[index];
        }

        void tick(PlayerEntity player) {
            for (Motion motion : motions) {
                if (motion != null) motion.tick(player.getEntityPos(), player.getYaw(), player.isOnGround());
            }
        }
    }

    static final class Motion {
        private static final int SUBSTEPS = 3;
        private final LanternMount mount;
        private final Vec3d[] poses = new Vec3d[SUBSTEPS + 1];
        private Vec3d previousPosition;
        private Vec3d previousVelocity = Vec3d.ZERO;
        private float previousYaw;
        private float stride;

        private Vec3d direction = HANGING_DOWN;
        private Vec3d bobVelocity = Vec3d.ZERO;

        Motion(LanternMount mount) {
            this.mount = mount;
            Arrays.fill(poses, HANGING_DOWN);
        }

        Vec3d sample(float partialTick) {
            float frame = MathHelper.clamp(partialTick, 0, 1) * SUBSTEPS;
            int index = Math.min((int) frame, SUBSTEPS - 1);
            Vec3d from = poses[index];
            Vec3d next = poses[index + 1];
            float progress = frame - index;
            if (progress == 0 || from.equals(next)) return from;
            if (progress == 1) return next;
            Vec3d to = from.lerp(next, progress).normalize();
            return mount.slideAtContact(from, to);
        }

        void tick(Vec3d position, float yaw, boolean onGround) {
            if (previousPosition == null) {
                previousPosition = position;
                previousYaw = yaw;
                return;
            }
            Vec3d velocity = position.subtract(previousPosition);
            previousPosition = position;
            float turn = MathHelper.wrapDegrees(yaw - previousYaw);
            previousYaw = yaw;
            poses[0] = direction;
            // Teleports change the sample position without moving the hinge through the world.
            if (velocity.horizontalLengthSquared() > 2.25 || Math.abs(velocity.y) > 4.5) {
                previousVelocity = Vec3d.ZERO;
                direction = HANGING_DOWN;
                Arrays.fill(poses, HANGING_DOWN);
                bobVelocity = Vec3d.ZERO;
                return;
            }

            Vec3d acceleration = velocity.subtract(previousVelocity);
            previousVelocity = velocity;
            float yawRadians = (float) Math.toRadians(yaw);
            double sin = Math.sin(yawRadians);
            double cos = Math.cos(yawRadians);
            float forward = (float) (-sin * acceleration.x + cos * acceleration.z);
            float sideways = (float) (cos * acceleration.x + sin * acceleration.z);
            float speed = Math.min(0.45f, (float) velocity.horizontalLength());
            stride += speed * 3.8f;

            float step = onGround ? speed * (float) Math.sin(stride) : 0;
            // Keep the Diamond swing visible now that the pocket no longer bumps it on each step.
            if (mount == LanternMount.DIAMOND) step *= 1.65f;
            float verticalAcceleration = MathHelper.clamp((float) acceleration.y, -0.65f, 0.65f);
            float fallSpeed = onGround ? 0 : MathHelper.clamp((float) -velocity.y, 0, 1.05f);
            // Approximate airflow past the back of the pack. Faster descent lifts the
            // lantern and pushes it toward the pocket side, which is model north (-Z).
            float airflow = fallSpeed * fallSpeed;
            Vec3d force = new Vec3d(
                    -1.42f * sideways + 0.0115f * MathHelper.clamp(turn, -45, 45) + 0.14f * step,
                    -0.25f - 0.25f * verticalAcceleration + 0.055f * airflow,
                    -1.20f * forward - 0.30f * verticalAcceleration - 0.095f * step - 0.59f * airflow);
            integrate(force);
        }

        private void integrate(Vec3d force) {
            // Simulate a bob on a fixed-length hinge. Only force along the swing
            // accelerates it, and damping gradually removes its momentum.
            // Slow the swing without changing where it balances under a steady load.
            double dt = 0.72 / SUBSTEPS;
            for (int i = 0; i < SUBSTEPS; i++) {
                // Add a soft restoring force near horizontal to model the short mount.
                Vec3d loaded = force.add(0, -0.8 * Math.max(0, direction.y + 0.20), 0);
                Vec3d tangentForce = loaded.subtract(direction.multiply(loaded.dotProduct(direction)));
                bobVelocity = bobVelocity.add(tangentForce.multiply(dt)).multiply(0.91);
                Vec3d next = direction.add(bobVelocity.multiply(dt)).normalize();
                direction = mount.slideAtContact(direction, next);
                if (direction != next) {
                    // Remove the blocked part of the velocity, keeping the glide along the cloth.
                    bobVelocity = bobVelocity.subtract(next.subtract(direction).multiply(1.05 / dt));
                }
                bobVelocity = bobVelocity.subtract(direction.multiply(bobVelocity.dotProduct(direction)));
                poses[i + 1] = direction;
            }
        }
    }
}
