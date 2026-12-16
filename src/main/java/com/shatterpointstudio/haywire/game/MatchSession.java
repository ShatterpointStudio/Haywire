package com.shatterpointstudio.haywire.game;

import java.util.List;

// MatchSession — one match, from countdown finish to cleanup.
// ===========================================================
// BEGINNER NOTE: a session is the record of ONE match: who is
// playing, which farm layout snapshot it uses, and a generation
// number. The generation matters because instance spawning is
// asynchronous: a late callback from an old match must never
// teleport players into a new match's farm copy. Every delayed
// or async step checks its generation against the live session.
//
// One match at a time for now (Alayna, 2026-12-13); concurrent
// matches later means several sessions, each with its own farm
// copy — this class is the seam that makes that possible.
public final class MatchSession {

    // Farm layout snapshot taken when the match was prepared, so
    // editing the template mid-match cannot move this match's
    // spawns/stations/pen under the players.
    public record LayoutSnapshot(boolean animalSpawnSet, boolean farmerSpawnSet,
                                 int stationsDefined, int stationsNeeded,
                                 boolean penSet, boolean lobbyReturnSet, int exitGatesDefined) {
        public boolean complete() {
            return animalSpawnSet && farmerSpawnSet && penSet && lobbyReturnSet
                    && stationsDefined >= stationsNeeded && exitGatesDefined >= 2;
        }
    }

    private final long generation;
    private final String farmerId;
    private final List<String> animalIds;
    private final List<String> dummyIds;
    private final boolean testMatch;
    private final LayoutSnapshot layout;

    public MatchSession(long generation, String farmerId, List<String> animalIds,
                        List<String> dummyIds, boolean testMatch, LayoutSnapshot layout) {
        this.generation = generation;
        this.farmerId = farmerId;
        this.animalIds = List.copyOf(animalIds);
        this.dummyIds = List.copyOf(dummyIds);
        this.testMatch = testMatch;
        this.layout = layout;
    }

    public long generation() { return generation; }
    public String farmerId() { return farmerId; }
    public List<String> animalIds() { return animalIds; }
    public List<String> dummyIds() { return dummyIds; }
    public boolean isTestMatch() { return testMatch; }
    public LayoutSnapshot layout() { return layout; }

    public boolean includes(String playerId) {
        return playerId != null && (playerId.equals(farmerId) || animalIds.contains(playerId));
    }

    public boolean isDummy(String playerId) {
        return playerId != null && dummyIds.contains(playerId);
    }

    // Spawn-failure policy (Alayna, 2026-12-13): first failure
    // requeues everyone with an explanation; second failure
    // unqueues everyone with an explanation. Pure logic so the
    // harness can prove it without a server.
    public enum FailureAction { REQUEUE, UNQUEUE }

    public static FailureAction failureAction(int consecutiveFailures) {
        return consecutiveFailures <= 1 ? FailureAction.REQUEUE : FailureAction.UNQUEUE;
    }
}
