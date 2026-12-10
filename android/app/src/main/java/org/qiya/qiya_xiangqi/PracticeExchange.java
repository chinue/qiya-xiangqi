package org.qiya.qiya_xiangqi;

/** Material exchanges on a single square, using legal moves after each capture. */
final class PracticeExchange {
    private static final int MAX_RECAPTURES = 6;

    record Capture(int from, int to, int gain) {}

    private PracticeExchange() {}

    static Capture bestCapture(Xiangqi.Position position) {
        return bestCapture(position, MAX_RECAPTURES + 1);
    }

    static Capture bestCapture(Xiangqi.Position position, int plies) {
        return bestCapture(position, plies, "kabnrcp");
    }

    static Capture bestCapture(Xiangqi.Position position, int plies, String attackers) {
        Capture best = null;
        for (int from = 0; from < Xiangqi.CELLS; from++) {
            if (!position.canSelect(from) || attackers.indexOf(Character.toLowerCase(position.at(from))) < 0) continue;
            for (int to : position.candidateSquares(from)) {
                char piece = position.at(to);
                if (piece == 0 || Xiangqi.isRed(piece) == position.redTurn || Character.toLowerCase(piece) == 'k') continue;
                int value = TacticalThreats.value(piece);
                if (best != null && value <= best.gain()) continue;
                Xiangqi.Position captured = position.play(from, to);
                if (captured == null) continue;
                int gain = value - winningGainOn(captured, to, plies - 1);
                if (gain > 0 && (best == null || gain > best.gain())) best = new Capture(from, to, gain);
            }
        }
        return best;
    }

    static int winningGainOn(Xiangqi.Position position, int target) {
        return winningGainOn(position, target, MAX_RECAPTURES);
    }

    static int winningGainOn(Xiangqi.Position position, int target, int remaining) {
        char piece = position.at(target);
        if (remaining == 0 || piece == 0 || Xiangqi.isRed(piece) == position.redTurn || Character.toLowerCase(piece) == 'k') return 0;
        int value = TacticalThreats.value(piece);
        int best = 0;
        for (int from = 0; from < Xiangqi.CELLS; from++) {
            Xiangqi.Position captured = position.play(from, target);
            if (captured == null) continue;
            best = Math.max(best, value - winningGainOn(captured, target, remaining - 1));
            if (best == value) return best;
        }
        return best;
    }
}
