package org.qiya.qiya_xiangqi;

import java.util.Random;

final class ShortGame {
    static final long DURATION_MS = 8 * 60 * 1000L;
    static final String START_FEN = "3ak4/9/1r4c2/p3p3p/9/9/P3P3P/2C4R1/9/4KA3 w";
    private final Random random = new Random();
    private boolean previousGift;
    private boolean consecutiveGifts;
    private int turns;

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
        int best = Integer.MIN_VALUE;
        for (int from = 0; from < Xiangqi.CELLS; from++) {
            if (!position.canSelect(from)) continue;
            for (int to : position.destinations(from)) {
                Xiangqi.Position next = position.play(from, to);
                if (Repetition.forbidden(history, next) != null) continue;
                int score = 4 * value(position.at(to)) + random.nextInt(5);
                if (next.inCheck(next.redTurn)) score += 2;
                if (to == playerDestination && position.at(to) != 0) score += 2;
                for (int reply = 0; reply < Xiangqi.CELLS; reply++) {
                    if (next.error(reply, to) == Xiangqi.Error.OK) {
                        score -= 3 * value(position.at(from));
                        break;
                    }
                }
                if (score > best) {
                    chosen = new int[]{from, to};
                    best = score;
                }
            }
        }
        return chosen;
    }

    private int value(char piece) {
        switch (Character.toLowerCase(piece)) {
            case 'r': return 9;
            case 'n': case 'c': return 4;
            case 'a': case 'b': return 2;
            case 'p': return 1;
            default: return 0;
        }
    }
}
