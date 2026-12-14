package com.shatterpointstudio.haywire.world;

import com.hypixel.hytale.builtin.instances.InstancesPlugin;
import com.hypixel.hytale.builtin.instances.config.InstanceWorldConfig;
import com.hypixel.hytale.server.core.universe.world.World;
import com.shatterpointstudio.haywire.config.GameConfig;

// WorldIdentity — which kind of world is this? (Slice 1)
// ========================================================
// BEGINNER NOTE — why this file exists:
// Separate worlds means Haywire now has to care WHERE a setup
// command runs. Setting lobby pads inside the farm template
// would bake template coordinates into the lobby, and placing
// a task sign in a live match copy would register a station
// in a world that gets deleted. Before Slice 1 every setup
// command trusted wherever the operator happened to stand —
// and even overwrote the saved world name with it.
//
// Every world Haywire meets is exactly one of these kinds:
//   LOBBY          the persistent lobby world (config
//                  LobbyPadWorld, default "default"): pads,
//                  lobby return, dummies, and — until matches
//                  move into instances — the LEGACY farm layout
//                  the current match still runs on.
//   TEMPLATE_EDIT  the farm template open for building
//                  (/haywireinstance edit). Farm setup here
//                  writes the separate TEMPLATE layout, never
//                  the legacy one, so building the new farm
//                  cannot clobber the working game.
//   LIVE_INSTANCE  a fresh copy of the template (the spike
//                  copy today, match copies in Slice 3).
//                  Setup NEVER registers here: the copy is
//                  deleted, so anything set in it is a lie.
//   OTHER          any other world (another template's edit
//                  world, a random world). Setup refuses.
//
// HOW WE TELL (verified in the 0.8.1 JAR, Slice 0):
//   - Edit worlds carry InstanceWorldConfig editMode=true and
//     NO instanceName; their world name is
//     "instance-edit-" + safeName(template).
//   - Live copies carry instanceName = template name and
//     editMode=false.
//   - The lobby is simply the configured lobby world name.
// Anything that does not match cleanly is OTHER — fail closed,
// never guess "probably the lobby".
public final class WorldIdentity {

    public enum Kind { LOBBY, TEMPLATE_EDIT, LIVE_INSTANCE, OTHER }

    // Which farm layout a setup action writes: the legacy
    // layout the current match runs on (lobby world), the
    // template layout being built for instance matches
    // (template edit world), or none (refuse).
    public enum Layout { LEGACY, TEMPLATE, NONE }

    private WorldIdentity() {
        // Static helper only.
    }

    // Pure classification from plain facts, so the harness can
    // test every combination without a server. editWorldName
    // is "instance-edit-" + safeName(templateName).
    public static Kind classify(String worldName, boolean editMode, String instanceName,
                                String lobbyWorldName, String templateName, String editWorldName) {
        if (worldName == null) {
            return Kind.OTHER;
        }
        if (editMode && editWorldName != null && editWorldName.equals(worldName)) {
            return Kind.TEMPLATE_EDIT;
        }
        if (!editMode && instanceName != null && templateName != null
                && instanceName.equals(templateName)) {
            return Kind.LIVE_INSTANCE;
        }
        if (!editMode && instanceName == null && lobbyWorldName != null
                && lobbyWorldName.equals(worldName)) {
            return Kind.LOBBY;
        }
        return Kind.OTHER;
    }

    // Classify a live World object against the config.
    public static Kind of(World world, GameConfig config) {
        if (world == null) {
            return Kind.OTHER;
        }
        InstanceWorldConfig instance = InstanceWorldConfig.get(world.getWorldConfig());
        boolean editMode = instance != null && instance.isEditMode();
        String instanceName = instance == null ? null : instance.getInstanceName();
        return classify(world.getName(), editMode, instanceName,
                config.lobbyWorldName(), config.farmTemplateName(),
                "instance-edit-" + InstancesPlugin.safeName(config.farmTemplateName()));
    }

    // Which layout setup in this world writes.
    public static Layout layoutFor(Kind kind) {
        return switch (kind) {
            case LOBBY -> Layout.LEGACY;
            case TEMPLATE_EDIT -> Layout.TEMPLATE;
            case LIVE_INSTANCE, OTHER -> Layout.NONE;
        };
    }

    // Human words for a kind, for chat and logs.
    public static String describe(Kind kind, GameConfig config) {
        return switch (kind) {
            case LOBBY -> "the lobby world ('" + config.lobbyWorldName() + "')";
            case TEMPLATE_EDIT -> "the '" + config.farmTemplateName() + "' template EDIT world";
            case LIVE_INSTANCE -> "a live copy of template '" + config.farmTemplateName()
                    + "' (setup never registers in a copy — it gets deleted)";
            case OTHER -> "some other world (not the lobby, not the '"
                    + config.farmTemplateName() + "' template)";
        };
    }

    // Wrong-world refusal text: what was expected, where the
    // operator actually is. Null when the world is right.
    // action reads like "Setting lobby pads".
    public static String requireLobby(World world, GameConfig config, String action) {
        Kind kind = of(world, config);
        if (kind == Kind.LOBBY) {
            return null;
        }
        return "Haywire: " + action + " only works in " + describe(Kind.LOBBY, config)
                + ". You are in '" + (world == null ? "?" : world.getName()) + "' — "
                + describe(kind, config) + ". Nothing was changed.";
    }

    // Farm setup (spawns, task signs, pen gate) may run in the
    // lobby (legacy layout, the match still runs there) or the
    // template edit world (template layout). Anywhere else it
    // refuses. Returns the layout to write, or NONE + the
    // caller sends refusalForFarmSetup.
    public static Layout farmLayout(World world, GameConfig config) {
        return layoutFor(of(world, config));
    }

    public static String refusalForFarmSetup(World world, GameConfig config, String action) {
        Kind kind = of(world, config);
        return "Haywire: " + action + " only works in " + describe(Kind.LOBBY, config)
                + " (legacy farm layout) or " + describe(Kind.TEMPLATE_EDIT, config)
                + " (template layout, via /haywireinstance edit). You are in '"
                + (world == null ? "?" : world.getName()) + "' — " + describe(kind, config)
                + ". Nothing was changed.";
    }
}
