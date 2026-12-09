package org.qiya.qiya_xiangqi;

import java.util.HashSet;
import java.util.Set;

final class TargetExercise extends PracticeSequence {
    final int victim;
    final int[] attack;

    TargetExercise(Xiangqi.Position opening, int limit, int start, int goal, int victim, int[] attack) {
        super(opening, limit, start, attack == null ? goal : -1, attack == null ?
                "吃掉红星标记的黑棋。留意它有没有保护。" :
                "保护好可能被吃的棋子。");
        this.victim = victim;
        this.attack = attack;
    }

    @Override Reply reply(Xiangqi.Position before, Xiangqi.Position after, int from, int to, int used) {
        int capturer = recapturer(after, to);
        if (capturer >= 0) return new Reply(Result.FAILED, capturer, to,
                attack == null && to == goal ? "这枚棋有保护，黑方回吃了。请重来。" : "练习棋子被吃了，请重来。");
        if (attack == null) {
            if (to == goal) return finish(Result.SUCCESS, "安全吃到目标棋子。");
            if (used >= limit || after.inCheck(false)) return finish(Result.FAILED, "这次没吃到目标，请重来。");
            return finish(Result.CONTINUE, "再找一条安全的吃子线路。");
        }

        int step = used - 1;
        int fromBlack = attack[step];
        if (protects(after, to, step)) return finish(Result.SUCCESS, "护住了，黑方无法白吃这枚棋子。");
        int attacker = unguardedCapture(after, to);
        if (attacker >= 0) {
            return new Reply(Result.FAILED, attacker, victim, "黑方吃掉了目标棋子，请重来。");
        }
        return new Reply(Result.CONTINUE, fromBlack, attack[used], "黑棋逼近了，继续保护。");
    }

    boolean protects(Xiangqi.Position after, int guard, int step) {
        Xiangqi.Position forecast = after;
        for (int i = step; i < attack.length; i++) {
            if (unguardedCapture(forecast, guard) >= 0) return false;
            if (forecast.play(attack[i], victim) != null) return true;
            if (i + 1 == attack.length) return true;
            Xiangqi.Position reply = forecast.play(attack[i], attack[i + 1]);
            if (reply == null) return true;
            forecast = reply.withTurn(false);
        }
        return true;
    }

    private int unguardedCapture(Xiangqi.Position position, int guard) {
        for (int attacker = 0; attacker < Xiangqi.CELLS; attacker++) {
            Xiangqi.Position taken = position.play(attacker, victim);
            if (taken != null && taken.error(guard, victim) != Xiangqi.Error.OK) return attacker;
        }
        return -1;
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
            for (int i = 0; i < candidates.length; i++) {
                int to = candidates[i];
                Xiangqi.Position after = position.play(piece, to);
                if (after == null) continue;
                Reply reply = reply(position, after, piece, to, used + 1);
                if (reply.result == Result.SUCCESS) return new int[]{piece, to};
                if (continuations != null && reply.result == Result.CONTINUE) {
                    continuations[i] = reply.from < 0 ? after.withTurn(true) : after.play(reply.from, reply.to);
                }
            }
            if (continuations != null) {
                for (int i = 0; i < candidates.length; i++) {
                    Xiangqi.Position next = continuations[i];
                    if (next != null && find(next, candidates[i], used + 1, remaining - 1) != null) {
                        return new int[]{piece, candidates[i]};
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
