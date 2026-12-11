package com.shatterpointstudio.haywire.game;

// PadZone — the pure maths of "is this player standing on a pad?".
// ================================================================
// BEGINNER NOTE — what is this file?
// A lobby pad is a circle on the ground: a centre point (X and Z)
// and a radius. A player is "on the pad" when they are close enough
// to the centre. That check is just maths — no Hytale code — so it
// lives here, where the test harness can check it without a server.
//
// WHY only X and Z, not Y (height)? Because standing on a pad is
// about where you are on the ground, not how high up you are. A
// player jumping on the pad is still on the pad; a player on a
// balcony above the pad is not — but balconies above pads are a
// map-building problem, not a maths problem. (If a pad ever needs
// a height limit, add a Y check here and a test for it.)
//
// WHY compare squared distances instead of taking a square root?
// Math.sqrt() is slow-ish and this check runs for every player
// every second. Comparing (dx*dx + dz*dz) with (radius*radius)
// gives the exact same answer without the square root.
public final class PadZone {

    private PadZone() {
        // No instances — this class is just one static helper.
    }

    // Is the point (playerX, playerZ) inside the circle centred on
    // (padX, padZ) with the given radius? "Inside" includes the edge
    // itself (<=), so standing exactly on the rim still counts.
    public static boolean contains(double playerX, double playerZ,
                                   double padX, double padZ, double radius) {
        double dx = playerX - padX;
        double dz = playerZ - padZ;
        return dx * dx + dz * dz <= radius * radius;
    }
}
