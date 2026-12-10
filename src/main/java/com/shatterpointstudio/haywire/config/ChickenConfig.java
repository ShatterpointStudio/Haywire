package com.shatterpointstudio.haywire.config;

// ChickenConfig — the chicken's settings, in code form.
// =====================================================
// BEGINNER NOTE — what is this file?
// Same idea as GameConfig, but for one animal only. The chicken's
// numbers live in animals/chicken.yml, and this class mirrors them
// in Java so the game code can read them.
//
// WHY one file per animal? The plan says each animal gets its own
// config file. That way, when we add the pig later, we add a
// animals/pig.yml and a PigConfig class, and we never have to untangle
// one giant file with every animal's numbers mixed together.
//
// STATUS: scaffold only. The numbers below are the plan's defaults.
// Nothing loads animals/chicken.yml into them yet — that loading step
// comes later, using Hytale's config API once verified in 0.7.7.
public final class ChickenConfig {

    // How fast the chicken moves, compared to normal walking speed.
    // 1.0 means "normal speed". Higher is faster, lower is slower.
    // From animals/chicken.yml: speed. Default: 1.0.
    public double speed = 1.0;

    // NOTE: task scaling (how many stations there are, and how many
    // tasks must be finished) does NOT live here. It depends on the
    // whole lobby, not on one animal, so it lives in config.yml and
    // in GameConfig. Do not add a copy of it here — two copies of the
    // same number will drift out of sync.
}
