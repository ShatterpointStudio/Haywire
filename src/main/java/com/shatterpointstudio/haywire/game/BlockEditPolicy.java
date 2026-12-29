package com.shatterpointstudio.haywire.game;

// BlockEditPolicy — who may break / damage / place blocks.
// ==========================================================
// Alayna (2026-12-28): adventure mode, block breaking disabled
// for everything except specific tasks that need it; unless
// otherwise specified, no block breaking. Operators still
// build in the lobby and the farm template editor.
//
// The rule, in one place so every block-edit event (damage,
// break, place) judges it the same way:
//   - A specific task that explicitly allows this exact edit
//     wins. No current task does (the timed-press station is
//     worked with F, never by breaking its sign), so today
//     taskAllows is always false; a future break-a-block task
//     must pass true only for its own player, target block and
//     active window — never for a whole match.
//   - A player locked by a match (roster from launch until
//     they are back in the lobby) may never edit blocks, even
//     an operator playing the farmer.
//   - Outside a match, only operators may edit blocks (lobby
//     building, template instance edit, setup placement).
//     Everyone else is adventure with no block edits.
public final class BlockEditPolicy {

    private BlockEditPolicy() {
    }

    public static boolean mayEditBlocks(boolean operator,
                                        boolean matchLocked,
                                        boolean taskAllows) {
        if (taskAllows) {
            return true;
        }
        if (matchLocked) {
            return false;
        }
        return operator;
    }
}
