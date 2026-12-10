package org.qiya.qiya_xiangqi;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class MateSequence extends PracticeSequence {
    final MateExercises.Pattern pattern;
    final char checker;
    final boolean continuous;
    final boolean screenLesson;
    private final List<Map<Long, Boolean>> memo = new ArrayList<>();
    private final Map<SearchDepth, Boolean> openMemo = new HashMap<>();
    private int[] openingHint;
    private int validationPositions;
    private long validationDeadline;

    MateSequence(Xiangqi.Position opening, int limit, MateExercises.Pattern pattern, char checker,
            boolean continuous, String instruction) {
        this(opening, limit, pattern, checker, continuous, instruction, false);
    }

    MateSequence(Xiangqi.Position opening, int limit, MateExercises.Pattern pattern, char checker,
                 boolean continuous, String instruction, boolean screenLesson) {
        super(opening, limit, -1, -1, instruction);
        this.pattern = pattern;
        this.checker = checker;
        this.continuous = continuous;
        this.screenLesson = screenLesson;
        for (int i = 0; i <= limit; i++) memo.add(new HashMap<>());
    }

    boolean isMate(Xiangqi.Position after) {
        if (!after.inCheck(false) || after.hasLegalMove() || !pattern.matches(after)) return false;
        if (screenLesson && MateExercises.cannonInterposer(after) == 0) return false;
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
        return canFinish(position, remaining, false);
    }

    private record SearchDepth(long position, int remaining) {}

    private boolean canFinish(Xiangqi.Position position, int remaining, boolean open) {
        if (remaining == 0) return false;
        if (open) {
            SearchDepth key = new SearchDepth(position.searchKey, remaining);
            Boolean prior = openMemo.get(key);
            if (prior != null) return prior;
            boolean result = find(position, remaining, true) != null;
            openMemo.put(key, result);
            return result;
        }
        Map<Long, Boolean> entries = memo.get(remaining);
        Boolean prior = entries.get(position.searchKey);
        if (prior != null) return prior;
        boolean result = find(position, remaining, false) != null;
        entries.put(position.searchKey, result);
        return result;
    }

    boolean verifyWithin(int maxPositions, long deadline) {
        validationPositions = maxPositions;
        validationDeadline = deadline;
        try {
            if (limit > 1 && canFinish(opening, limit - 1)) return false;
            openingHint = themeHint(opening);
            return openingHint != null;
        } catch (ValidationLimit reached) {
            for (Map<Long, Boolean> entries : memo) entries.clear();
            return false;
        } finally {
            validationPositions = 0;
        }
    }

    private static final class ValidationLimit extends RuntimeException {
        private ValidationLimit() { super(null, null, false, false); }
    }

    private int[] find(Xiangqi.Position position, int remaining, boolean open) {
        if (remaining <= 0) return null;
        if (validationPositions != 0 && (--validationPositions == 0 || System.nanoTime() - validationDeadline >= 0)) {
            throw new ValidationLimit();
        }
        // Check for the requested one-move mate before exploring preparations.
        for (int depth = 1; depth <= remaining; depth += Math.max(1, remaining - 1)) {
            for (int from = 0; from < Xiangqi.CELLS; from++) {
                if (!position.canSelect(from)) continue;
                for (int target : position.candidateSquares(from)) {
                    Xiangqi.Position after = position.play(from, target);
                    if (after == null || (!open && !eligible(after))) continue;
                    boolean finished = open ? !after.hasLegalMove() : isMate(after);
                    if (finished || (depth > 1 && after.hasLegalMove() &&
                            survivingReply(after, depth - 1, open) == null)) return new int[]{from, target};
                }
            }
        }
        return null;
    }

    private int[] survivingReply(Xiangqi.Position after, int remaining, boolean open) {
        for (int from = 0; from < Xiangqi.CELLS; from++) {
            if (!after.canSelect(from)) continue;
            for (int to : after.candidateSquares(from)) {
                Xiangqi.Position next = after.play(from, to);
                if (next != null && !canFinish(next, remaining, open)) return new int[]{from, to};
            }
        }
        return null;
    }

    @Override Reply reply(Xiangqi.Position before, Xiangqi.Position after, int from, int to, int used) {
        if (used <= limit && !after.hasLegalMove()) {
            if (screenLesson && after.inCheck(false)) {
                char blocker = MateExercises.cannonInterposer(after);
                if (blocker != 0) return finish(Result.SUCCESS, "完成了这题的绝杀。黑方垫" +
                        VoiceCopy.piece(blocker) + "能挡住单炮。重炮的前炮能借它作炮架，继续将军。");
            }
            return finish(Result.SUCCESS, "完成了这题的绝杀。");
        }
        if (used >= limit) return finish(Result.FAILED, "这次没在限步内完成绝杀，请重来。");
        int[] defense = chooseDefense(after, limit - used);
        if (!after.play(defense[0], defense[1]).hasLegalMove()) {
            return new Reply(Result.FAILED, defense[0], defense[1], "红方已无棋可走，请重来。");
        }
        return new Reply(Result.CONTINUE, defense[0], defense[1], "黑方已应手，继续寻找绝杀。");
    }

    private record Defense(int from, int to, Xiangqi.Position next) {
        int[] move() { return new int[]{from, to}; }
    }

    private int[] chooseDefense(Xiangqi.Position after, int remaining) {
        List<Defense> candidates = new ArrayList<>();
        for (int black = 0; black < Xiangqi.CELLS; black++) {
            if (!after.canSelect(black)) continue;
            for (int target : after.candidateSquares(black)) {
                Xiangqi.Position next = after.play(black, target);
                if (next == null) continue;
                Defense reply = new Defense(black, target, next);
                if (!next.hasLegalMove()) return reply.move();
                candidates.add(reply);
            }
        }
        Defense best = candidates.get(0);
        validationPositions = 3500;
        validationDeadline = System.nanoTime() + 20_000_000L;
        try {
            for (int depth = 1; depth <= remaining && candidates.size() > 1; depth++) {
                List<Defense> survivors = new ArrayList<>();
                for (Defense reply : candidates) {
                    if (canFinish(reply.next(), depth, true)) continue;
                    if (survivors.isEmpty()) best = reply;
                    survivors.add(reply);
                }
                candidates = survivors;
            }
        } catch (ValidationLimit reached) {
            // Keep a move from the deepest round with a proven defense.
        } finally {
            validationPositions = 0;
        }
        return best.move();
    }

    int[] themeHint(Xiangqi.Position position) { return find(position, limit, false); }

    boolean hasImmediateWin() { return find(opening, 1, true) != null; }

    MateSequence withOpeningHint(int from, int to) {
        openingHint = new int[]{from, to};
        return this;
    }

    int[] openingHint() { return openingHint == null ? null : openingHint.clone(); }

    @Override int[] hint(Xiangqi.Position position, int piece, int used) {
        if (used == 0 && openingHint != null) return openingHint.clone();
        int remaining = limit - used;
        for (boolean open : new boolean[]{false, true}) {
            validationPositions = screenLesson ? 12_000 : 3500;
            validationDeadline = System.nanoTime() + (screenLesson ? 50_000_000L : 20_000_000L);
            try {
                int[] move = find(position, remaining, open);
                if (move != null) return move;
            } catch (ValidationLimit reached) {
                // A later hint can reuse the positions already solved.
            } finally {
                validationPositions = 0;
            }
        }
        return null;
    }
}
