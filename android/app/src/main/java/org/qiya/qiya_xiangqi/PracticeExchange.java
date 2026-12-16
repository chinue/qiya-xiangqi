package org.qiya.qiya_xiangqi;

import java.util.function.BooleanSupplier;

/** Material exchanges on a single square, using legal moves after each capture. */
final class PracticeExchange {
    static final int MAX_RECAPTURES = 6;

    record Capture(int from, int to, int gain) {}

    private PracticeExchange() {}

    static Capture bestCapture(Xiangqi.Position position) {
        return bestCapture(position, MAX_RECAPTURES + 1);
    }

    static Capture bestCapture(Xiangqi.Position position, BooleanSupplier stop) {
        return bestCapture(position, MAX_RECAPTURES + 1, "kabnrcp", false, stop);
    }

    static Capture bestCapture(Xiangqi.Position position, int plies) {
        return bestCapture(position, plies, "kabnrcp");
    }

    static Capture bestCapture(Xiangqi.Position position, int plies, String attackers) {
        return bestCapture(position, plies, attackers, false, null);
    }

    // Tied material gains cannot explain why a particular lure was chosen.
    static Capture uniqueBestCapture(Xiangqi.Position position) {
        return bestCapture(position, MAX_RECAPTURES + 1, "kabnrcp", true, null);
    }

    private static Capture bestCapture(Xiangqi.Position position, int plies, String attackers, boolean unique,
                                       BooleanSupplier stop) {
        boolean tied = false;
        Capture best = null;
        for (int from = 0; from < Xiangqi.CELLS; from++) {
            if (stop != null && stop.getAsBoolean()) return null;
            if (!position.canSelect(from) || attackers.indexOf(Character.toLowerCase(position.at(from))) < 0) continue;
            for (int to : position.candidateSquares(from)) {
                if (stop != null && stop.getAsBoolean()) return null;
                char piece = position.at(to);
                if (piece == 0 || Xiangqi.isRed(piece) == position.redTurn || Character.toLowerCase(piece) == 'k') continue;
                int value = TacticalThreats.value(piece);
                if (best != null && (value < best.gain() || (!unique && value == best.gain()))) continue;
                Xiangqi.Position captured = position.play(from, to);
                if (captured == null) continue;
                int gain = value - winningGainOn(captured, to, plies - 1, stop);
                if (stop != null && stop.getAsBoolean()) return null;
                if (gain <= 0) continue;
                if (best == null || gain > best.gain()) {
                    best = new Capture(from, to, gain);
                    tied = false;
                } else if (gain == best.gain()) {
                    tied = true;
                }
            }
        }
        return unique && tied ? null : best;
    }

    static int winningGainOn(Xiangqi.Position position, int target) {
        return winningGainOn(position, target, MAX_RECAPTURES);
    }

    static int winningGainOn(Xiangqi.Position position, int target, int remaining) {
        return winningGainOn(position, target, remaining, null);
    }

    static int winningGainOn(Xiangqi.Position position, int target, int remaining,
                             BooleanSupplier stop) {
        char piece = position.at(target);
        if (remaining == 0 || piece == 0 || Xiangqi.isRed(piece) == position.redTurn || Character.toLowerCase(piece) == 'k') return 0;
        int value = TacticalThreats.value(piece);
        int best = 0;
        for (int from = 0; from < Xiangqi.CELLS; from++) {
            if (stop != null && stop.getAsBoolean()) return 0;
            Xiangqi.Position captured = position.play(from, target);
            if (captured == null) continue;
            best = Math.max(best, value - winningGainOn(captured, target, remaining - 1, stop));
            if (best == value) return best;
        }
        return best;
    }
}
