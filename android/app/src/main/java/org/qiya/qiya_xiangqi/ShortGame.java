package org.qiya.qiya_xiangqi;

final class ShortGame {
    static final long DURATION_MS = 8 * 60 * 1000L;
    private static final String[] OPENINGS = {
            "3ak4/9/1r4c2/p3p3p/9/9/P3P3P/2C4R1/9/4KA3 w",
            "3ak4/9/2r2c3/p3p3p/9/9/P3P3P/3C2R2/9/4KA3 w",
            "4ka3/5c3/1r7/2p1p1p2/9/9/2P1P1P2/7R1/3C5/3AK4 w",
            "3ak4/2r6/5c3/1p2p2p1/9/9/1P2P2P1/3C5/6R2/4KA3 w"
    };
    final String openingFen;
    private boolean previousGift;
    private boolean consecutiveGifts;
    private int turns;

    ShortGame(int openingIndex) {
        openingFen = OPENINGS[Math.floorMod(openingIndex, OPENINGS.length)];
    }

    record Snapshot(String fen, int turns, boolean previousGift, boolean consecutiveGifts) {}

    Snapshot snapshot() { return new Snapshot(openingFen, turns, previousGift, consecutiveGifts); }

    ShortGame(Snapshot saved) {
        openingFen = saved.fen();
        turns = saved.turns();
        previousGift = saved.previousGift();
        consecutiveGifts = saved.consecutiveGifts();
    }

    int playerTurns() { return turns; }
    boolean consecutiveGifts() { return consecutiveGifts; }

    void recordPlayerTurn() { turns++; }

    static boolean enoughAnswers(int answers, int count) {
        return answers * 5 >= count * 4;
    }

    boolean qualifies(int answers, int count) {
        return turns > 0 && !consecutiveGifts && enoughAnswers(answers, count);
    }

    void recordReply(Xiangqi.Position before, int from, int to, int playerDestination) {
        // Count a moved piece lost for free on the computer's immediate reply.
        boolean gift = to == playerDestination && before.at(to) != 0;
        if (gift) {
            Xiangqi.Position next = before.play(from, to);
            for (int reply = 0; reply < Xiangqi.CELLS; reply++) {
                if (next.error(reply, to) == Xiangqi.Error.OK) {
                    gift = false;
                    break;
                }
            }
        }
        consecutiveGifts |= previousGift && gift;
        previousGift = gift;
    }

    int[] reply(Xiangqi.Position position, int playerDestination) {
        return reply(new Xiangqi.Position[]{position}, playerDestination);
    }

    int[] reply(Xiangqi.Position[] history, int playerDestination) {
        Xiangqi.Position position = history[history.length - 1];
        int[] chosen = null;
        int[] stalemate = null;
        int best = Integer.MIN_VALUE;
        for (int from = 0; from < Xiangqi.CELLS; from++) {
            if (!position.canSelect(from)) continue;
            for (int to : position.destinations(from)) {
                Xiangqi.Position next = position.play(from, to);
                if (Repetition.forbidden(history, next) != null) continue;
                boolean check = next.inCheck(next.redTurn);
                if (!next.hasLegalMove()) {
                    if (check) return new int[]{from, to};
                    if (stalemate == null) stalemate = new int[]{from, to};
                    continue;
                }
                int score = 4 * TacticalThreats.value(position.at(to));
                if (check) score += 2;
                if (to == playerDestination && position.at(to) != 0) score += 2;
                for (int reply = 0; reply < Xiangqi.CELLS; reply++) {
                    if (next.error(reply, to) == Xiangqi.Error.OK) {
                        score -= 3 * TacticalThreats.value(position.at(from));
                        break;
                    }
                }
                if (score > best) {
                    chosen = new int[]{from, to};
                    best = score;
                }
            }
        }
        return stalemate == null ? chosen : stalemate;
    }
}
