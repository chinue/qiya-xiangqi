package org.qiya.qiya_xiangqi;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class MateSequence extends PracticeSequence {
    final MateExercises.Pattern pattern;
    final char checker;
    final boolean continuous;
    private final List<Map<Long, Boolean>> memo = new ArrayList<>();

    MateSequence(Xiangqi.Position opening, int limit, MateExercises.Pattern pattern, char checker,
            boolean continuous, String instruction) {
        super(opening, limit, -1, -1, instruction);
        this.pattern = pattern;
        this.checker = checker;
        this.continuous = continuous;
        for (int i = 0; i <= limit; i++) memo.add(new HashMap<>());
    }

    boolean isMate(Xiangqi.Position after) {
        if (!after.inCheck(false) || after.hasLegalMove() || !pattern.matches(after)) return false;
        if (checker == 0) return true;
        for (int at = 0; at < Xiangqi.CELLS; at++) {
            if (after.at(at) == checker && after.givesCheckFrom(at, true)) return true;
        }
        return false;
    }

    private boolean eligible(Xiangqi.Position after) {
        return !continuous || after.inCheck(false);
    }

    boolean canFinish(Xiangqi.Position position, int remaining) {
        if (remaining == 0) return false;
        Map<Long, Boolean> entries = memo.get(remaining);
        Boolean prior = entries.get(position.searchKey);
        if (prior != null) return prior;
        boolean result = find(position, remaining) != null;
        entries.put(position.searchKey, result);
        return result;
    }

    private int[] find(Xiangqi.Position position, int remaining) {
        if (remaining <= 0) return null;
        // Check for the requested one-move mate before exploring preparations.
        for (int depth = 1; depth <= remaining; depth += Math.max(1, remaining - 1)) {
            for (int from = 0; from < Xiangqi.CELLS; from++) {
                if (!position.canSelect(from)) continue;
                for (int target : position.candidateSquares(from)) {
                    Xiangqi.Position after = position.play(from, target);
                    if (after == null || !eligible(after)) continue;
                    if (isMate(after) || (depth > 1 && survivingReply(after, depth - 1) == null &&
                            after.hasLegalMove())) return new int[]{from, target};
                }
            }
        }
        return null;
    }

    private int[] survivingReply(Xiangqi.Position after, int remaining) {
        for (int from = 0; from < Xiangqi.CELLS; from++) {
            if (!after.canSelect(from)) continue;
            for (int to : after.candidateSquares(from)) {
                Xiangqi.Position next = after.play(from, to);
                if (next != null && !canFinish(next, remaining)) return new int[]{from, to};
            }
        }
        return null;
    }

    @Override Reply reply(Xiangqi.Position after, int from, int to, int used) {
        if (isMate(after)) return finish(Result.SUCCESS, "完成了这题的绝杀。");
        if (used >= limit || !eligible(after)) return finish(Result.FAILED, "这次没完成指定杀法，请重来。");
        int remaining = limit - used;
        int[] refutation = survivingReply(after, remaining);
        if (refutation != null) return new Reply(Result.FAILED, refutation[0], refutation[1],
                "黑方解开了杀势，请重来。");
        int longest = 0;
        int[] defense = null;
        for (int black = 0; black < Xiangqi.CELLS; black++) {
            if (!after.canSelect(black)) continue;
            for (int target : after.candidateSquares(black)) {
                Xiangqi.Position next = after.play(black, target);
                if (next == null) continue;
                int length = 1;
                while (length < remaining && !canFinish(next, length)) length++;
                if (length > longest) {
                    longest = length;
                    defense = new int[]{black, target};
                }
            }
        }
        return defense == null ? finish(Result.FAILED, "请试试本题的杀法。") :
                new Reply(Result.CONTINUE, defense[0], defense[1], "黑方已应手，继续完成杀法。");
    }

    @Override int[] hint(Xiangqi.Position position, int piece, int used) {
        return find(position, limit - used);
    }
}
