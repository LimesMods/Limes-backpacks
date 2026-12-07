package com.lime.backpacks.client;

import net.minecraft.util.math.Vec3d;
import org.joml.Intersectionf;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public enum LanternMount {
    // Boxes are in model pixels and omit the metal loop so it can turn on its mount.
    DIAMOND(13.58f, 12.45f, 6.031f, 0.28f,
            new Box[]{box(12.197f, 7.39f, 4.648f, 14.963f, 10.61f, 7.414f),
                    box(12.66f, 10.61f, 5.111f, 14.5f, 11.53f, 6.951f)},
            box(3.52f, 5.29f, 7.781f, 12.48f, 16, 12.037f),
            box(3.8f, 7.177f, 5.824f, 12.18f, 10.403f, 7.965f),
            box(3.8f, 10.403f, 5.199f, 12.18f, 13.451f, 7.965f),
            box(12.38f, 5.79f, 7.981f, 14.08f, 9.89f, 11.8f),
            box(14.05f, 8.54f, 8.231f, 14.26f, 9.14f, 11.55f),
            box(14.22f, 8.34f, 9.49f, 14.38f, 9.24f, 10.291f),
            box(2.56f, 13.65f, 5.9f, 13.48f, 16.9f, 9.7f)),
    NETHERITE(13.8f, 12.082f, 5.949f, 0,
            new Box[]{box(12.417f, 7.022f, 4.566f, 15.183f, 10.242f, 7.332f),
                    box(12.88f, 10.242f, 5.029f, 14.72f, 11.162f, 6.869f)},
            box(3.3f, 4.922f, 7.699f, 12.7f, 16, 12.033f),
            box(3.594f, 6.874f, 5.706f, 12.40f, 10.211f, 7.886f),
            box(3.594f, 10.211f, 5.069f, 12.40f, 13.363f, 7.886f),
            box(12.48f, 5.272f, 8.68f, 15.16f, 13.972f, 11.32f),
            box(2.34f, 13.55f, 5.4f, 13.7f, 16.81f, 9.21f));

    private static final Vector3f X_AXIS = new Vector3f(1, 0, 0);
    private static final Vector3f Y_AXIS = new Vector3f(0, 1, 0);
    private static final Vector3f Z_AXIS = new Vector3f(0, 0, 1);
    private final Vector3f pivot;
    private final float outwardClearance;
    private final Box[] lantern;
    private final Box[] backpack;

    LanternMount(float x, float y, float z, float outwardClearance, Box[] lantern, Box... backpack) {
        this.pivot = new Vector3f(x, y, z);
        this.outwardClearance = outwardClearance;
        this.lantern = lantern;
        this.backpack = backpack;
    }

    private static Box box(float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
        return new Box(new Vector3f((minX + maxX) / 2, (minY + maxY) / 2, (minZ + maxZ) / 2),
                new Vector3f((maxX - minX) / 2, (maxY - minY) / 2, (maxZ - minZ) / 2));
    }

    private record Box(Vector3f center, Vector3f halfSize) {}

    private static Quaternionf rotation(Vec3d direction) {
        return new Quaternionf().rotationTo(0, -1, 0,
                (float) direction.x, (float) direction.y, (float) direction.z);
    }

    boolean hasClearanceOffset() {
        return outwardClearance != 0;
    }

    public Matrix4f transform(Vec3d direction) {
        float x = pivot.x / 16;
        float y = pivot.y / 16;
        float z = pivot.z / 16;
        // Move the hanging loop a fraction outward on the mount bar. Apply
        // the same offset to the housing hitbox and every rendered lantern layer.
        return new Matrix4f().translate(x + outwardClearance / 16, y, z)
                .rotate(rotation(direction)).translate(-x, -y, -z);
    }

    boolean intersects(Vec3d direction) {
        Quaternionf rotation = rotation(direction);
        Vector3f x = rotation.transformUnitPositiveX(new Vector3f());
        Vector3f y = rotation.transformUnitPositiveY(new Vector3f());
        Vector3f z = rotation.transformUnitPositiveZ(new Vector3f());
        Vector3f center = new Vector3f();
        for (Box moving : lantern) {
            moving.center.sub(pivot, center);
            rotation.transform(center).add(pivot).add(outwardClearance, 0, 0);
            for (Box fixed : backpack) {
                if (Intersectionf.testObOb(center, x, y, z, moving.halfSize,
                        fixed.center, X_AXIS, Y_AXIS, Z_AXIS, fixed.halfSize)) return true;
            }
        }
        return false;
    }

    Vec3d slideAtContact(Vec3d from, Vec3d to) {
        Vec3d contact = stopAtContact(from, to);
        if (contact == to) return to;

        // A cloth pocket can block one direction without blocking the whole swing.
        // Resolve the remaining move along the two axes tangent to the hinge.
        Quaternionf rotation = rotation(contact);
        Vector3f x = rotation.transformUnitPositiveX(new Vector3f());
        Vector3f z = rotation.transformUnitPositiveZ(new Vector3f());
        Vec3d across = new Vec3d(x.x, x.y, x.z);
        Vec3d along = new Vec3d(z.x, z.y, z.z);
        Vec3d remaining = to.subtract(contact);
        Vec3d acrossStep = across.multiply(remaining.dotProduct(across));
        Vec3d alongStep = along.multiply(remaining.dotProduct(along));
        if (acrossStep.lengthSquared() >= alongStep.lengthSquared()) {
            return moveAlong(moveAlong(contact, acrossStep), alongStep);
        }
        return moveAlong(moveAlong(contact, alongStep), acrossStep);
    }

    private Vec3d moveAlong(Vec3d from, Vec3d step) {
        if (step.lengthSquared() < 1.0e-10) return from;
        return stopAtContact(from, from.add(step).normalize());
    }

    // Check halfway on longer swings to catch contact before the end of the step.
    Vec3d stopAtContact(Vec3d from, Vec3d to) {
        if (from.equals(to)) return to;
        Vec3d blocked = to;
        if (from.dotProduct(to) < 0.99) {
            Vec3d middle = from.lerp(to, 0.5).normalize();
            if (intersects(middle)) blocked = middle;
        }
        if (blocked == to && !intersects(to)) return to;
        Vec3d clear = from;
        for (int i = 0; i < 8; i++) {
            Vec3d middle = clear.lerp(blocked, 0.5).normalize();
            if (intersects(middle)) blocked = middle;
            else clear = middle;
        }
        return clear;
    }
}
