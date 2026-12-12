package com.shatterpointstudio.haywire.game;

// AimMath — "is the player pointing at that thing?"
// ===================================================
// BEGINNER NOTE — what is this file?
// Alayna (2026-12-11): "all activatable prompts should only
// happen when pointing at the thing that the user will
// interact with. Remember though that you need to find a way
// to make it work with our third person gameplay."
//
// The vanilla block hover prompt is drawn by the CLIENT from
// its crosshair ray, and a morphed chicken in locked third
// person could not reliably put that ray on a sign/gate (the
// farmer saw prompts, chickens did not — live, 2026-12-11).
// So Haywire checks aiming on the SERVER: take the player's
// head position and look direction (both known server-side,
// camera mode does not matter), cast a ray, and test it
// against a generous box around the sign / gate / chicken.
// Pointing at the thing = ray hits its box within range.
// Standing near it is NOT enough any more.
//
// Boxes are deliberately generous (a bit bigger than the
// model) so aiming in third person feels fair, and the ray
// starts at the head — in third person the crosshair sits
// over what the head ray hits closely enough for a sign-sized
// target, which the live test will confirm or tune.
//
// Pure maths, no Hytale types: the harness tests it directly.
public final class AimMath {

    private AimMath() {
    }

    // Distance along the ray where it first enters the box
    // (centre cx/cy/cz, half-extents hx/hy/hz), or -1 when the
    // ray misses, the box is behind, or the hit is past
    // maxRange. Classic slab test: clip the ray against each
    // axis pair of planes and see if any segment survives.
    public static double rayBoxHit(double ox, double oy, double oz,
                                   double dx, double dy, double dz,
                                   double cx, double cy, double cz,
                                   double hx, double hy, double hz,
                                   double maxRange) {
        double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (length < 1e-9 || maxRange <= 0) {
            return -1;
        }
        dx /= length;
        dy /= length;
        dz /= length;
        double near = 0.0;
        double far = maxRange;
        double[] origin = {ox, oy, oz};
        double[] dir = {dx, dy, dz};
        double[] centre = {cx, cy, cz};
        double[] half = {hx, hy, hz};
        for (int axis = 0; axis < 3; axis++) {
            double min = centre[axis] - half[axis];
            double max = centre[axis] + half[axis];
            if (Math.abs(dir[axis]) < 1e-9) {
                // Ray parallel to this axis: inside the slab or miss.
                if (origin[axis] < min || origin[axis] > max) {
                    return -1;
                }
                continue;
            }
            double t1 = (min - origin[axis]) / dir[axis];
            double t2 = (max - origin[axis]) / dir[axis];
            if (t1 > t2) {
                double swap = t1;
                t1 = t2;
                t2 = swap;
            }
            near = Math.max(near, t1);
            far = Math.min(far, t2);
            if (near > far) {
                return -1;
            }
        }
        return near;
    }

    // Convenience boolean form.
    public static boolean isAimingAt(double ox, double oy, double oz,
                                     double dx, double dy, double dz,
                                     double cx, double cy, double cz,
                                     double hx, double hy, double hz,
                                     double maxRange) {
        return rayBoxHit(ox, oy, oz, dx, dy, dz, cx, cy, cz, hx, hy, hz, maxRange) >= 0;
    }

    // Look direction from head pitch/yaw (radians), matching
    // the engine's HeadRotation.getDirection convention
    // (verified in the 0.8.1 JAR bytecode):
    //   x = -cos(pitch) * sin(yaw)
    //   y =  sin(pitch)
    //   z = -cos(pitch) * cos(yaw)  (yaw 0 faces -z; the
    //   engine negates z — a +z here mirrored the grab ray
    //   behind the farmer, live bug 2026-12-11)
    // WorldBridge prefers the engine's own getDirection() when
    // it has the component; this is the harness-tested fallback
    // and the documented convention.
    public static double[] lookDirection(double pitch, double yaw) {
        double cosPitch = Math.cos(pitch);
        return new double[]{
                -cosPitch * Math.sin(yaw),
                Math.sin(pitch),
                -cosPitch * Math.cos(yaw)
        };
    }

    // Block-breaking guard (Alayna, 2026-12-11): is this break
    // target implausibly far from the player? The offset bug
    // broke blocks several blocks away around the pad while
    // the chicken faced the ground. Normal reach is well under
    // the default limit, so a far target is never a legit
    // break the player aimed at.
    public static boolean isBreakTooFar(double playerX, double playerY, double playerZ,
                                        int blockX, int blockY, int blockZ,
                                        double maxReach) {
        double dx = blockX + 0.5 - playerX;
        double dy = blockY + 0.5 - (playerY + 1.0);
        double dz = blockZ + 0.5 - playerZ;
        return dx * dx + dy * dy + dz * dz > maxReach * maxReach;
    }
}
