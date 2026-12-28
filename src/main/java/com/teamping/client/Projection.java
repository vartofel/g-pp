package com.teamping.client;

import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector4f;

/** The exact camera matrices of the current frame (FOV effects and view bobbing included). */
public final class Projection {
    private static final Matrix4f VIEW_PROJECTION = new Matrix4f();
    private static Vec3d camera = Vec3d.ZERO;

    private Projection() {}

    public static void capture(Vec3d cameraPos, Matrix4fc view, Matrix4fc projection) {
        camera = cameraPos;
        VIEW_PROJECTION.set(projection).mul(view);
    }

    static double distanceTo(Vec3d world) {
        return camera.distanceTo(world);
    }

    /** Screen position in GUI pixels, or null if the point is behind the camera. */
    static float[] toScreen(Vec3d world, int width, int height) {
        Vector4f clip = new Vector4f(
                (float) (world.x - camera.x),
                (float) (world.y - camera.y),
                (float) (world.z - camera.z),
                1.0f).mul(VIEW_PROJECTION);
        if (clip.w <= 0.05f) return null;
        return new float[] {
                (clip.x / clip.w * 0.5f + 0.5f) * width,
                (0.5f - clip.y / clip.w * 0.5f) * height
        };
    }
}
