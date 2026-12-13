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
// against a model-sized box around the sign / gate / chicken.
// Pointing at the thing = ray hits its box within range.
// Standing near it is NOT enough any more.
//
// Boxes match the MODEL, door-style (Alayna, 2026-12-11:
// prompt showed "about half a block before i hover" and the
// grab still worked missing the chicken by half its width).
// The first version used generous boxes (sign/gate 1.8 wide,
// chicken 1.2 cube). The model-exact second version then
// felt too tight live (2026-12-12: prompt only at really
// close range, gate boundary not lined up) — the server ray
// starts at the head, not the third-person crosshair, so a
// small tolerance around the sign/gate model is needed.
// Sign/gate boxes are now the model plus ~0.12 blocks.
// The CHICKEN box is unchanged: grab feel is perfect and
// locked (Alayna, 2026-12-12). The ray
// starts at the head; in third person the crosshair sits over
// what the head ray hits closely enough for these targets.
//
// Pure maths, no Hytale types: the harness tests it directly.
public final class AimMath {

    // Aim box half-extents, shared by prompt and grab so the
    // two can never drift apart (prompt showing must mean the
    // action works, and neither may be more generous).
    // Sign: its block cell (yaw is not stored, so no thin
    // panel yet — the cell is the door-like hover target).
    public static final double SIGN_HALF = 0.62;
    // Gate: panel across the cell, thin through it. Width
    // includes the posts at both ends; depth is the panel.
    public static final double GATE_HALF_WIDTH = 0.62;
    public static final double GATE_HALF_DEPTH = 0.34;
    public static final double GATE_HALF_HEIGHT = 0.72;
    // Chicken model: about 0.6 wide, 0.8 tall. Centre sits
    // 0.4 above the feet (see WorldBridge).
    public static final double CHICKEN_HALF_WIDTH = 0.32;
    public static final double CHICKEN_HALF_HEIGHT = 0.42;
    public static final double CHICKEN_CENTRE_HEIGHT = 0.4;
    // Hover tolerance around a block's real interaction
    // hitbox (sign/gate prompt): the server ray starts at
    // the head, the client crosshair at the third-person
    // camera, so the two rays diverge by a few centimetres
    // at prompt range. Without this the gate prompt only
    // fired in the very middle of the block (live,
    // 2026-12-12); with it the whole hitbox prompts, like
    // vanilla. Raised 0.12 -> 0.18 (2026-12-12, gate still
    // felt worse than vanilla): the camera crosshair ray is
    // offset up/back from the head ray in third person, and
    // at gate range that parallax is a few tenths. Still far
    // under the old half-block-early generous box. NOT
    // applied to the chicken grab box (perfect).
    public static final double HOVER_TOLERANCE = 0.18;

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
