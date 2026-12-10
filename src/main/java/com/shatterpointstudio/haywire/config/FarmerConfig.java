package com.shatterpointstudio.haywire.config;

// FarmerConfig — the farmer's settings, in code form.
// ===================================================
// BEGINNER NOTE — what is this file?
// Same idea as GameConfig and ChickenConfig, but for the farmer.
// The farmer's numbers live in farmer.yml, and this class mirrors
// them in Java so the game code can read them.
//
// WHY is the farmer separate? Because the farmer is not an animal:
// different speed, different controls, and later different kits /
// abilities (a v2/v3 idea). Keeping the farmer's numbers in their
// own file means changing the farmer never risks breaking an animal.
//
// STATUS: scaffold only. The numbers below are the plan's drafts.
// Nothing loads farmer.yml into them yet — that loading step comes
// later, using Hytale's config API once verified in 0.7.7.
public final class FarmerConfig {

    // How fast the farmer moves, compared to normal walking speed.
    // 1.15 means "15% faster than normal walking". That is why the
    // farmer can catch a chicken, but only just — the chicken is
    // small and can slip away.
    // From farmer.yml: speed. Default: 1.15. Draft, revisit later.
    public double speed = 1.15;

    // How much slower the farmer moves while carrying an animal.
    // 0.75 means "75% of normal farmer speed while carrying".
    // From farmer.yml: carry_speed_multiplier. Default: 0.75.
    public double carrySpeedMultiplier = 0.75;

    // How long it takes the farmer to repair a damaged task, in seconds.
    // This is a POST-V1 feature (farmer repair is not in V1 at all),
    // but the number is already in farmer.yml so it is ready when we
    // get there. 20 seconds is deliberately long — repairing should be
    // a risky choice, not something the farmer does for free.
    // From farmer.yml: repair_seconds. Default: 20.
    public int repairSeconds = 20;
}
