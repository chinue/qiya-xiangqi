package org.qiya.qiya_xiangqi;

import java.util.HashSet;
import java.util.Set;

final class TargetExercise extends PracticeSequence {
    private static final String PROTECTED = "护住了，黑方无法白吃这枚棋子。";
    final int victim;
    final int[] attack;
    final int preparedGuard;

    TargetExercise(Xiangqi.Position opening, int limit, int start, int goal, int victim, int[] attack) {
        this(opening, limit, start, goal, victim, attack, -1);
    }

    TargetExercise(Xiangqi.Position opening, int limit, int start, int goal, int victim, int[] attack, int preparedGuard) {
        super(opening, limit, start, attack == null ? goal : -1, attack == null ?
                "吃掉红星标记的黑棋。留意它有没有保护。" :
                preparedGuard >= 0 ? "先腾出位置，再用紅仕护住可能被吃的棋子。" : "保护好可能被吃的棋子。");
        this.victim = victim;
        this.attack = attack;
        this.preparedGuard = preparedGuard;
    }

    @Override int runnerAfterMove(int runner, int to, int used) {
        return preparedGuard >= 0 && used == 1 ? preparedGuard : super.runnerAfterMove(runner, to, used);
    }

    boolean advisorRecapture() {
        int guard = preparedGuard >= 0 ? preparedGuard : start;
        return attack != null && opening.at(guard) == 'A' && PositionEditor.allowed('A', victim);
    }

    @Override Reply reply(Xiangqi.Position before, Xiangqi.Position after, int from, int to, int used) {
        if (attack == null) {
            int capturer = recapturer(after, to);
            if (capturer >= 0) return new Reply(Result.FAILED, capturer, to,
                    to == goal ? "这枚棋有保护，黑方回吃了。请重来。" : "练习棋子被吃了，请重来。");
            if (to == goal) return finish(Result.SUCCESS, "安全吃到目标棋子。");
            Reply loss = materialLoss(after);
            if (loss != null) return loss;
            if (used >= limit || after.inCheck(false)) return finish(Result.FAILED, "这次没吃到目标，请重来。");
            return finish(Result.CONTINUE, "再找一条安全的吃子线路。");
        }

        Reply loss = materialLoss(after);
        if (loss != null) return loss;
        if (preparedGuard >= 0 && used == 1) return preparationReply(after);
        int step = used - 1;
        boolean capturedAttacker = !advisorRecapture() && disarmed(before, to, step);
        if (after.inCheck(false)) {
            Reply evasion = checkingReply(after, to, capturedAttacker, used == limit);
            if (evasion != null) return evasion;
            return capturedAttacker ? protectedPiece() : unprotected();
        }
        if (capturedAttacker) return protectedPiece();
        if (covered(after, to)) return protectedPiece();
        if (!advisorRecapture() && removedThreat(before, after, to, step)) {
            Reply alternative = threateningAdvance(after);
            if (alternative == null) return protectedPiece();
            return used < limit ? alternative : new Reply(Result.FAILED, alternative.from, alternative.to,
                    "步数用完了，目标仍有危险，请重来。");
        }
        if (used < limit) {
            Reply alternative = threateningAdvance(after);
            if (alternative != null) return alternative;
            Xiangqi.Position advance = scheduledAdvance(after, step);
            if (advance != null && plannedThreat(advance.withTurn(false), step + 1)) {
                return new Reply(Result.CONTINUE, attack[step], attack[used], "黑棋逼近了，继续保护。");
            }
        }
        return unprotected();
    }

    private Reply preparationReply(Xiangqi.Position after) {
        Xiangqi.Position advance = scheduledAdvance(after, 0);
        if (advance != null && plannedThreat(advance.withTurn(false), 1)) {
            return new Reply(Result.CONTINUE, attack[0], attack[1], "黑棋逼近了，继续保护。");
        }
        Reply alternative = threateningAdvance(after);
        return alternative == null ? unprotected() : alternative;
    }

    private static Reply protectedPiece() {
        return finish(Result.SUCCESS, PROTECTED);
    }

    private static Reply unprotected() {
        return finish(Result.FAILED, "还没有护住目标棋子，请重来。");
    }

    private static Reply materialLoss(Xiangqi.Position after) {
        PracticeExchange.Capture capture = PracticeExchange.bestCapture(after);
        return capture == null ? null : new Reply(Result.FAILED, capture.from(), capture.to(),
                "黑方吃掉了没护住的棋子，请重来。");
    }

    boolean plannedThreat(Xiangqi.Position after, int step) {
        Xiangqi.Position forecast = after;
        for (int i = step; i < attack.length; i++) {
            if (PracticeExchange.winningGainOn(forecast, victim) > 0) return true;
            if (i + 1 == attack.length) break;
            Xiangqi.Position reply = scheduledAdvance(forecast, i);
            if (reply == null) break;
            forecast = reply.withTurn(false);
        }
        return false;
    }

    private Xiangqi.Position scheduledAdvance(Xiangqi.Position after, int step) {
        int to = attack[step + 1];
        Xiangqi.Position next = after.play(attack[step], to);
        return next != null && PracticeExchange.winningGainOn(next, to) == 0 ? next : null;
    }

    private boolean disarmed(Xiangqi.Position before, int square, int step) {
        char piece = before.at(square);
        if (piece == 0 || Xiangqi.isRed(piece)) return false;
        Xiangqi.Position forecast = before.withTurn(false);
        if (winsVictimFrom(forecast, square)) return true;
        if (square != attack[step] || piece != opening.at(attack[0])) return false;
        for (int i = step; i + 1 < attack.length; i++) {
            Xiangqi.Position advance = scheduledAdvance(forecast, i);
            if (advance == null) break;
            forecast = advance.withTurn(false);
            if (winsVictimFrom(forecast, attack[i + 1])) return true;
        }
        return false;
    }

    private boolean winsVictimFrom(Xiangqi.Position forecast, int from) {
        Xiangqi.Position capture = forecast.play(from, victim);
        return capture != null && TacticalThreats.value(forecast.at(victim)) > PracticeExchange.winningGainOn(capture, victim);
    }

    boolean covered(Xiangqi.Position after, int guard) {
        int value = TacticalThreats.value(after.at(victim));
        for (int from = 0; from < Xiangqi.CELLS; from++) {
            Xiangqi.Position taken = after.play(from, victim);
            if (taken == null) continue;
            if (canRecover(taken, guard, value)) return true;
        }
        return false;
    }

    private boolean canRecover(Xiangqi.Position taken, int guard, int value) {
        Xiangqi.Position recaptured = taken.play(guard, victim);
        return recaptured != null && TacticalThreats.value(taken.at(victim)) -
                PracticeExchange.winningGainOn(recaptured, victim) >= value;
    }

    private boolean removedThreat(Xiangqi.Position before, Xiangqi.Position after, int guard, int step) {
        if (plannedThreat(after, step)) return false;
        if (plannedThreat(before.withTurn(false), step)) return true;
        if (after.at(guard) == 'K') return false;
        char[] withoutGuard = MateExercises.copy(after);
        withoutGuard[guard] = 0;
        return plannedThreat(Xiangqi.Position.fromBoard(withoutGuard, false), step);
    }

    private Reply checkingReply(Xiangqi.Position after, int guard, boolean capturedAttacker, boolean last) {
        Reply best = null;
        Reply forcedCapture = null;
        int strongest = -2;
        for (int from = 0; from < Xiangqi.CELLS; from++) {
            if (!after.canSelect(from)) continue;
            for (int to : after.candidateSquares(from)) {
                Xiangqi.Position next = after.play(from, to);
                if (next == null) continue;
                if (to == victim) {
                    boolean protectedCapture = canRecover(next, guard, TacticalThreats.value(after.at(victim)));
                    if (forcedCapture == null || !protectedCapture) {
                        forcedCapture = new Reply(protectedCapture ? Result.SUCCESS : Result.FAILED, from, to,
                                protectedCapture ? PROTECTED : "黑方应将时吃掉了目标棋子，请重来。");
                    }
                    continue;
                }
                Xiangqi.Position resumed = next.withTurn(false);
                int gain = PracticeExchange.winningGainOn(resumed, victim);
                boolean safe = gain == 0 && (capturedAttacker || covered(resumed, guard));
                int score = safe ? -1 : gain;
                if (score <= strongest) continue;
                strongest = score;
                best = safe ? new Reply(Result.SUCCESS, from, to, PROTECTED) :
                        new Reply(last ? Result.FAILED : Result.CONTINUE, from, to,
                                last ? "黑方应将后，还没有护住目标棋子。" : "黑方已应将，继续保护目标棋子。");
            }
        }
        return best != null ? best : forcedCapture;
    }

    private Reply threateningAdvance(Xiangqi.Position after) {
        for (int from = 0; from < Xiangqi.CELLS; from++) {
            if (!after.canSelect(from)) continue;
            for (int to : after.candidateSquares(from)) {
                if (to == victim) continue;
                Xiangqi.Position next = after.play(from, to);
                if (next != null && PracticeExchange.winningGainOn(next, to) == 0 &&
                        PracticeExchange.winningGainOn(next.withTurn(false), victim) > 0) {
                    return new Reply(Result.CONTINUE, from, to, "黑棋逼近了，继续保护。");
                }
            }
        }
        return null;
    }

    @Override int[] hint(Xiangqi.Position position, int piece, int used) {
        return new Search(12_000).find(position, piece, used, limit - used);
    }

    boolean canFinishWithin(int count) { return new Search(12_000).find(opening, start, 0, count) != null; }

    private record Visit(long position, int remaining) {}

    private final class Search {
        private final Set<Visit> tried = new HashSet<>();
        private int budget;

        Search(int budget) { this.budget = budget; }

        int[] find(Xiangqi.Position position, int piece, int used, int remaining) {
            if (remaining <= 0 || budget <= 0 || !tried.add(new Visit(position.searchKey, remaining))) return null;
            budget--;
            int[] candidates = position.candidateSquares(piece);
            Xiangqi.Position[] continuations = remaining > 1 ? new Xiangqi.Position[candidates.length] : null;
            boolean[] checks = attack != null && remaining > 1 ? new boolean[candidates.length] : null;
            for (int i = 0; i < candidates.length; i++) {
                int to = candidates[i];
                Xiangqi.Position after = position.play(piece, to);
                if (after == null) continue;
                Reply reply = reply(position, after, piece, to, used + 1);
                if (reply.result == Result.SUCCESS) return new int[]{piece, to};
                if (continuations != null && reply.result == Result.CONTINUE) {
                    continuations[i] = reply.from < 0 ? after.withTurn(true) : after.play(reply.from, reply.to);
                    if (checks != null) checks[i] = after.inCheck(false);
                }
            }
            if (continuations != null) {
                for (int phase = 0; phase < (checks == null ? 1 : 2); phase++) {
                    for (int i = 0; i < candidates.length; i++) {
                        if (checks != null && checks[i] != (phase == 1)) continue;
                        Xiangqi.Position next = continuations[i];
                        if (next != null && find(next, runnerAfterMove(piece, candidates[i], used + 1),
                                used + 1, remaining - 1) != null) {
                            return new int[]{piece, candidates[i]};
                        }
                    }
                }
            }
            return null;
        }
    }

    static int recapturer(Xiangqi.Position after, int square) {
        for (int from = 0; from < Xiangqi.CELLS; from++) {
            if (after.error(from, square) == Xiangqi.Error.OK) return from;
        }
        return -1;
    }
}
