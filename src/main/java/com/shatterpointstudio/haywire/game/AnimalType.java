package com.shatterpointstudio.haywire.game;

import java.util.List;
import java.util.Locale;

// AnimalType — the registry of playable farm animals.
// ====================================================
// BEGINNER NOTE — what is this file?
// One row per animal Haywire knows about. Everything that used to
// hard-code "chicken" (morph effect, dummy NPC role, pen gate item,
// config file) now reads its ids from here, so adding a sixth
// animal later is: one new row below, its asset files (morph
// effect, dummy + selector NPC roles, pen gate items), its config
// file, and a pen + selector spot placed in game. No abilities yet
// (Alayna, 2026-12-24): animals differ only in look, size, speed
// and carry feel, all tuned per animal in its config file.
//
// MODEL IDS — verified, not guessed: "Chicken", "Pig", "Cow",
// "Sheep" and "Goat" are all listed as entity/model asset ids on
// hytalemodding.dev's Entities page (checked 2026-12-24), and the
// Pig model file path Models/Livestock/Pig.json is documented in
// Hylterium's model catalog, the same catalog that lists
// Models/Livestock/Chicken.json. Chicken is also proven live
// (every match morphs into it). The other four still need their
// first live check — if an id were wrong, that animal's morph
// would silently stay human and its dummy/selector NPC would fail
// to spawn (logged), but the match would still run.
//
// VARIATION — framework field only: later, an animal may have
// cosmetic variations (for example a desert chicken). The field
// exists now so saved preferences/configs can grow into it; it is
// always null in this version and nothing reads it yet.
public record AnimalType(
        String id,              // "chicken" — config/command spelling
        String displayName,     // "Chicken" — chat/HUD wording
        String modelId,         // vanilla model asset id, e.g. "Chicken"
        String morphEffectId,   // Haywire entity effect that morphs a player
        String configFile,      // live JSON config base name, e.g. "chicken"
        String penGateItemId,   // setup gate item that registers this pen
        String penGateOpenItemId, // walk-through open variant of that gate
        String dummyRoleId,     // NPC role for test-dummy bodies
        String selectorRoleId,  // NPC role for the lobby selector body
        String variation) {     // cosmetic variation id, or null (framework only)

    // The five animals, in selector/setup order. Chicken first:
    // it is the default when a player picks nothing (predictable,
    // and its coop already exists on Alayna's farm template).
    public static final AnimalType CHICKEN = new AnimalType(
            "chicken", "Chicken", "Chicken", "Haywire_Chicken", "chicken",
            "Haywire_PenGate", "Haywire_PenGate_Open",
            "Haywire_Dummy_Chicken", "Haywire_Selector_Chicken", null);
    public static final AnimalType PIG = new AnimalType(
            "pig", "Pig", "Pig", "Haywire_Pig", "pig",
            "Haywire_PenGate_Pig", "Haywire_PenGate_Pig_Open",
            "Haywire_Dummy_Pig", "Haywire_Selector_Pig", null);
    public static final AnimalType COW = new AnimalType(
            "cow", "Cow", "Cow", "Haywire_Cow", "cow",
            "Haywire_PenGate_Cow", "Haywire_PenGate_Cow_Open",
            "Haywire_Dummy_Cow", "Haywire_Selector_Cow", null);
    public static final AnimalType SHEEP = new AnimalType(
            "sheep", "Sheep", "Sheep", "Haywire_Sheep", "sheep",
            "Haywire_PenGate_Sheep", "Haywire_PenGate_Sheep_Open",
            "Haywire_Dummy_Sheep", "Haywire_Selector_Sheep", null);
    public static final AnimalType GOAT = new AnimalType(
            "goat", "Goat", "Goat", "Haywire_Goat", "goat",
            "Haywire_PenGate_Goat", "Haywire_PenGate_Goat_Open",
            "Haywire_Dummy_Goat", "Haywire_Selector_Goat", null);

    public static final List<AnimalType> ALL = List.of(CHICKEN, PIG, COW, SHEEP, GOAT);

    // No preference picked in the lobby = chicken. Deliberately
    // NOT random: a player who never touches a selector animal
    // should get the same animal every match, so nothing about
    // their game changes without them choosing it.
    public static final AnimalType DEFAULT = CHICKEN;

    // Look an animal up by its id ("pig"), case-insensitive.
    // Null for null/blank/unknown — callers decide the fallback
    // (commands refuse with the list; game logic uses DEFAULT).
    public static AnimalType byId(String id) {
        if (id == null || id.isBlank()) {
            return null;
        }
        String wanted = id.trim().toLowerCase(Locale.ROOT);
        for (AnimalType type : ALL) {
            if (type.id.equals(wanted)) {
                return type;
            }
        }
        return null;
    }

    // byId with the game-logic fallback: unknown means chicken,
    // never a crash and never a missing animal.
    public static AnimalType byIdOrDefault(String id) {
        AnimalType type = byId(id);
        return type == null ? DEFAULT : type;
    }

    // Which animal's pen gate is this item/block id? Null when it
    // is not a Haywire pen gate (vanilla gates included — only the
    // exact Haywire copies register a pen, Alayna 2026-12-12).
    public static AnimalType byPenGateItemId(String itemId) {
        if (itemId == null) {
            return null;
        }
        for (AnimalType type : ALL) {
            if (type.penGateItemId.equals(itemId)) {
                return type;
            }
        }
        return null;
    }

    // "chicken, pig, cow, sheep, goat" — for usage/refusal text.
    public static String idList() {
        StringBuilder out = new StringBuilder();
        for (AnimalType type : ALL) {
            if (out.length() > 0) {
                out.append(", ");
            }
            out.append(type.id);
        }
        return out.toString();
    }
}
