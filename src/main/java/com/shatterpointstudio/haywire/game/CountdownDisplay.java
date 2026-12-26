package com.shatterpointstudio.haywire.game;

// CountdownDisplay — when the big centre-screen countdown shows.
// ==============================================================
// BEGINNER NOTE — what is this file?
// Two countdowns get a big number in the middle of the screen:
//   - the lobby countdown, for its final few seconds while
//     queued players are still standing on the pads, and
//   - the scramble (the animals' head start), while the farmer
//     is held back and about to be released.
// This class is the pure rule both share, with no Hytale code:
// "show the number when the seconds remaining are inside the
// display window". Keeping it separate means the harness can
// test the threshold exactly, and LobbyManager / HaywireGame
// cannot drift apart on what "inside the window" means.
//
// The window itself comes from config (see GameConfig):
// LobbyCountdownDisplaySeconds (default 5) and
// ScrambleCountdownDisplaySeconds (default 0 = the whole
// scramble). A window of 0 here means "never show".
public final class CountdownDisplay {

    private CountdownDisplay() {
    }

    // True when a countdown with this many seconds remaining
    // should be on screen, given a display window. The number
    // shows for the whole final stretch: remaining == window
    // is the first number shown (5 with the lobby default),
    // remaining == 1 is the last, and 0 never shows — at 0 the
    // stage has already moved on (match preparing / farmer
    // released), so the countdown hides instead.
    public static boolean shouldShow(int secondsRemaining, int displayWindowSeconds) {
        return displayWindowSeconds > 0
                && secondsRemaining >= 1
                && secondsRemaining <= displayWindowSeconds;
    }

    // The small line above the big lobby number.
    public static String lobbyDetail() {
        return "Match starting in";
    }

    // The small line above the big scramble number. The two
    // sides get different words for the same seconds: animals
    // are hiding, the farmer is waiting to be let loose.
    public static String scrambleDetail(boolean isFarmer) {
        return isFarmer ? "Farmer released in" : "Hide! Farmer released in";
    }
}
