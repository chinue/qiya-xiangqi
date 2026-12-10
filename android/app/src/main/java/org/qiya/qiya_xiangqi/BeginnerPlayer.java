package org.qiya.qiya_xiangqi;

import java.util.Arrays;
import java.util.function.BooleanSupplier;

/** Introductory one-ply evaluation with progressively more attention to the reply. */
final class BeginnerPlayer {
    private record Evaluation(int captureWeight, int movingPieceRisk, int otherPieceRisk, int checkBonus,
                              int recaptureCredit, int recapturePlies) {
        boolean evaluatesReply() {
            return movingPieceRisk != 0 || otherPieceRisk != 0 || checkBonus != 0;
        }
    }

    private static final int[] SMALL_CAPTURE_WEIGHTS = {0, 0, 1, 1, 5};
    private static final int[] PAWN_FORWARD_WEIGHTS = {0, 1, 3};
    private static final int[] CANNON_CENTER_WEIGHTS = {0, 2, 3};
    private static final Evaluation IMMEDIATE = new Evaluation(10, 0, 0, 0, 0, 0);
    private static final Evaluation[] EVALUATIONS = {
            IMMEDIATE, new Evaluation(2, 0, 0, 0, 0, 0), IMMEDIATE, IMMEDIATE, IMMEDIATE,
            new Evaluation(100, 78, 58, 12, 100, 1)
    };
    static final int LEVELS = EVALUATIONS.length;

    private BeginnerPlayer() {}

    static int choose(Xiangqi.Position position, int[] legal, int level, BooleanSupplier cancelled) {
        int[] ranked = shortlist(position, legal, level, 1, cancelled);
        return ranked.length == 0 ? -1 : ranked[0];
    }

    static int[] shortlist(Xiangqi.Position position, int[] legal, int level, int limit, BooleanSupplier cancelled) {
        return shortlist(position, legal, level, limit, Integer.MAX_VALUE, cancelled);
    }

    static int[] shortlist(Xiangqi.Position position, int[] legal, int level, int limit, int maxScoreGap,
                           BooleanSupplier cancelled) {
        Evaluation evaluation = EVALUATIONS[level];
        boolean introductory = level < SMALL_CAPTURE_WEIGHTS.length;
        int[] ranked = new int[Math.min(limit, legal.length)];
        int[] scores = new int[ranked.length];
        boolean evaluatesReply = evaluation.evaluatesReply();
        boolean firstGrade = level == 0;
        boolean checksMajorThreats = level == 2;
        int rookValue = TacticalThreats.value('r');
        int count = 0;
        for (int move : legal) {
            if (cancelled.getAsBoolean()) return new int[0];
            int from = move / Xiangqi.CELLS, to = move % Xiangqi.CELLS;
            char piece = position.at(from);
            char captured = position.at(to);
            int capturedValue = TacticalThreats.value(captured);
            boolean openingTrade = introductory && isOpeningCannonTrade(piece, captured, to);
            boolean rookStep = level == 1 && capturedValue == 0 && Character.toLowerCase(piece) == 'r';
            boolean simpleExchange = introductory && checksSimpleExchange(level, TacticalThreats.value(piece), capturedValue);
            boolean movingRook = firstGrade && Character.toLowerCase(piece) == 'r';
            boolean checkRookThreat = level <= 1 && capturedValue < rookValue;
            int captureWeight = evaluation.captureWeight;
            if (introductory && capturedValue <= 2) captureWeight = SMALL_CAPTURE_WEIGHTS[level];
            int score = captureWeight * capturedValue +
                    activity(piece, to, level) - activity(piece, from, level);
            Xiangqi.Position next = rookStep || openingTrade || simpleExchange || evaluatesReply
                    || checkRookThreat || checksMajorThreats
                    ? position.play(from, to) : null;
            int penalty = 0;
            if (rookStep || openingTrade || simpleExchange) {
                int loss = PracticeExchange.winningGainOn(next, to, level == 4 ? 4 : 2);
                if (rookStep) {
                    penalty = IMMEDIATE.captureWeight * loss;
                } else if (openingTrade || level > 0 || loss > capturedValue) {
                    penalty = evaluation.captureWeight * loss;
                }
                if (openingTrade && loss >= capturedValue) score -= evaluation.captureWeight;
            } else if (evaluatesReply) {
                if (evaluation.checkBonus != 0 && next.inCheck(next.redTurn)) score += evaluation.checkBonus;
                penalty = replyLoss(next, to, piece, evaluation);
            }
            if (checkRookThreat) {
                int loss = movingRook ? PracticeExchange.winningGainOn(next, to, 2) : 0;
                int netLoss = Math.max(loss, worstPawnRookExchange(next)) - capturedValue;
                if (netLoss >= TacticalThreats.value('n')) {
                    penalty = Math.max(penalty, IMMEDIATE.captureWeight * netLoss);
                }
            }
            if (checksMajorThreats) {
                PracticeExchange.Capture threat = PracticeExchange.bestCapture(next, 2, "rc");
                if (threat != null && threat.gain() - capturedValue >= TacticalThreats.value('n')) {
                    penalty = Math.max(penalty, 8 * threat.gain());
                }
            }
            score -= penalty;
            int index = 0;
            while (index < count && scores[index] >= score) index++;
            if (index == ranked.length) continue;
            int shifted = Math.min(count, ranked.length - 1) - index;
            System.arraycopy(ranked, index, ranked, index + 1, shifted);
            System.arraycopy(scores, index, scores, index + 1, shifted);
            ranked[index] = move;
            scores[index] = score;
            count = Math.min(count + 1, ranked.length);
        }
        while (count > 1 && (long) scores[0] - scores[count - 1] > maxScoreGap) count--;
        return Arrays.copyOf(ranked, count);
    }

    private static int worstPawnRookExchange(Xiangqi.Position reply) {
        int rookValue = TacticalThreats.value('r');
        int loss = 0;
        for (int from = 0; from < Xiangqi.CELLS; from++) {
            if (Character.toLowerCase(reply.at(from)) != 'p' || !reply.canSelect(from)) continue;
            for (int to : reply.candidateSquares(from)) {
                if (Character.toLowerCase(reply.at(to)) != 'r') continue;
                Xiangqi.Position taken = reply.play(from, to);
                if (taken == null) continue;
                if (!canCapture(taken, to)) return rookValue;
                loss = rookValue - TacticalThreats.value('p');
            }
        }
        return loss;
    }

    private static boolean checksSimpleExchange(int level, int movingValue, int capturedValue) {
        return ((movingValue == 4 || movingValue == 9) && capturedValue > 0 && capturedValue <= 2)
                || (level > 0 && movingValue == 9 && capturedValue == 4);
    }

    private static boolean isOpeningCannonTrade(char piece, char captured, int target) {
        if (Character.toLowerCase(piece) != 'c' || Character.toLowerCase(captured) != 'n') return false;
        int file = target % Xiangqi.WIDTH;
        int homeRank = Xiangqi.isRed(captured) ? Xiangqi.HEIGHT - 1 : 0;
        return (file == 1 || file == 7) && target / Xiangqi.WIDTH == homeRank;
    }

    private static int activity(char piece, int square, int level) {
        int rank = square / Xiangqi.WIDTH, file = square % Xiangqi.WIDTH;
        int forward = Xiangqi.isRed(piece) ? Xiangqi.HEIGHT - 1 - rank : rank;
        int center = 4 - Math.abs(file - 4);
        boolean firstGrade = level == 0;
        int activityLevel = Math.min(level, 2);
        return switch (Character.toLowerCase(piece)) {
            case 'p' -> PAWN_FORWARD_WEIGHTS[activityLevel] * forward + center;
            case 'n' -> firstGrade ? 2 * center : 3 * center + Math.min(forward, 5) * 2;
            case 'r' -> (firstGrade ? center : 2 * center) + Math.min(forward, 5);
            case 'c' -> CANNON_CENTER_WEIGHTS[activityLevel] * center + Math.min(forward, 4);
            case 'k' -> center - 4 * forward;
            default -> center;
        };
    }

    private static boolean canCapture(Xiangqi.Position reply, int square) {
        for (int from = 0; from < Xiangqi.CELLS; from++) {
            if (reply.canSelect(from) && reply.play(from, square) != null) return true;
        }
        return false;
    }

    private static int replyLoss(Xiangqi.Position reply, int movedSquare, char movedPiece, Evaluation evaluation) {
        if (evaluation.otherPieceRisk == 0 && evaluation.recapturePlies == 0) {
            return canCapture(reply, movedSquare) ? evaluation.movingPieceRisk * TacticalThreats.value(movedPiece) : 0;
        }
        int worst = 0;
        int[] movedTarget = evaluation.otherPieceRisk == 0 ? new int[]{movedSquare} : null;
        for (int from = 0; from < Xiangqi.CELLS; from++) {
            if (!reply.canSelect(from)) continue;
            int[] targets = movedTarget == null ? reply.candidateSquares(from) : movedTarget;
            for (int to : targets) {
                char piece = reply.at(to);
                if (piece == 0 || Xiangqi.isRed(piece) == reply.redTurn || Character.toLowerCase(piece) == 'k') continue;
                int value = 100 * TacticalThreats.value(piece);
                int weight = to == movedSquare ? evaluation.movingPieceRisk : evaluation.otherPieceRisk;
                if (value * weight <= worst) continue;
                Xiangqi.Position captured = reply.play(from, to);
                if (captured == null) continue;
                if (evaluation.recapturePlies > 0) {
                    value -= evaluation.recaptureCredit *
                            PracticeExchange.winningGainOn(captured, to, evaluation.recapturePlies);
                }
                worst = Math.max(worst, value * weight);
            }
        }
        return worst / 100;
    }
}
