package com.shatterpointstudio.haywire.game;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// PointsLedger — points earned this match, by category.
// ======================================================
// The end screen shows everyone's total ranked, plus your
// own full breakdown, so a single running total is not
// enough: every award remembers WHY it was earned.
// Categories grow with the game (animal-kit points, e.g.
// a cow stun, join here in the points phase). Dummies
// never bank: callers already guard that, and bank()
// refuses dummy-shaped ids as a second line of defence.
public final class PointsLedger {

    public enum Category {
        TASK("Tasks"),
        PEN("Pens"),
        ESCAPE("Escape"),
        ESCAPE_BONUS("Escape bonus"),
        RESCUE("Rescue"),
        CONSOLATION("Consolation");

        public final String label;
        Category(String label) { this.label = label; }
    }

    // One player's breakdown: points per category + total.
    public record Breakdown(String playerId, Map<Category, Integer> byCategory, int total) {
        public int of(Category category) {
            return byCategory.getOrDefault(category, 0);
        }
    }

    private final Map<String, EnumMap<Category, Integer>> points = new LinkedHashMap<>();

    public synchronized void bank(String playerId, Category category, int amount) {
        if (playerId == null || category == null || amount == 0
                || playerId.startsWith("dummy-")) {
            return;
        }
        points.computeIfAbsent(playerId, id -> new EnumMap<>(Category.class))
                .merge(category, amount, Integer::sum);
    }

    public synchronized int totalFor(String playerId) {
        EnumMap<Category, Integer> mine = points.get(playerId);
        if (mine == null) return 0;
        int total = 0;
        for (int value : mine.values()) total += value;
        return total;
    }

    public synchronized Breakdown breakdownFor(String playerId) {
        EnumMap<Category, Integer> mine = points.get(playerId);
        Map<Category, Integer> copy = new EnumMap<>(Category.class);
        if (mine != null) copy.putAll(mine);
        return new Breakdown(playerId, copy, totalFor(playerId));
    }

    // Everyone in the roster, most points first. Ties keep
    // roster order (farmer first, then animals as queued),
    // so the ranking is stable and explainable. Roster
    // members with no points still appear (0), dummies
    // included — the caller labels them; they earn nothing.
    public synchronized List<Breakdown> ranked(List<String> rosterIds) {
        List<Breakdown> rows = new ArrayList<>();
        if (rosterIds != null) {
            for (String id : rosterIds) {
                if (id != null && rows.stream().noneMatch(r -> r.playerId().equals(id))) {
                    rows.add(breakdownFor(id));
                }
            }
        }
        rows.sort(Comparator.comparingInt(Breakdown::total).reversed());
        return rows;
    }

    public synchronized Map<String, Integer> totalsSnapshot() {
        Map<String, Integer> totals = new LinkedHashMap<>();
        for (String id : points.keySet()) totals.put(id, totalFor(id));
        return totals;
    }

    public synchronized void clear() {
        points.clear();
    }
}
