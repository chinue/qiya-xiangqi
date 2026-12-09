package org.qiya.qiya_xiangqi;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Random;
import java.util.Set;

final class PatternExercise extends PracticeSequence {
    final Lesson lesson;
    final int[] replies;
    final int[] plan;

    PatternExercise(Xiangqi.Position opening, Lesson lesson, int limit, int replyFrom, int replyTo) {
        this(opening, lesson, limit, new int[]{replyFrom, replyTo}, new int[0]);
    }

    PatternExercise(Xiangqi.Position opening, Lesson lesson, int limit, int[] replies, int[] plan) {
        super(opening, limit, -1, limit == 1 && lesson.goal == Lesson.Goal.MOVE ? lesson.to : -1,
                limit == 1 ? lesson.prompt.display : replies[0] < 0
                ? "应对黑方的连续将军。" : "先调整棋子，再找出" + lesson.title + "的走法。");
        this.lesson = lesson;
        this.replies = replies;
        this.plan = plan;
    }

    @Override Reply reply(Xiangqi.Position before, Xiangqi.Position after, int from, int to, int used) {
        return reply(before, after, from, to, used, new long[limit]);
    }

    @Override Reply reply(Xiangqi.Position before, Xiangqi.Position after, int from, int to, int used, long[] history) {
        boolean atGoalStep = used == limit || (used > 1 && lesson.tactic != null);
        boolean evaded = continuousChecks() && meetsEvasionGoal(before, from, to);
        if (atGoalStep && (continuousChecks() ? evaded : lesson.accepts(before, from, to))) {
            return finish(Result.SUCCESS, "走对了！");
        }
        if (used == limit) return finish(Result.FAILED, "还没有完成题目，请重来。");
        int[] response = new Search(history).response(after, used);
        if (response == null && evaded) return finish(Result.SUCCESS, "走对了！");
        return response == null ? finish(Result.FAILED, "这条路线走不通，请重来。") :
                new Reply(Result.CONTINUE, response[0], response[1], "黑方已走，继续找下一步。");
    }

    @Override int[] hint(Xiangqi.Position position, int piece, int used) {
        return hint(position, piece, used, new long[limit]);
    }

    @Override int[] hint(Xiangqi.Position position, int piece, int used, long[] history) {
        int[] move = new Search(history).find(position, used);
        return move == null && continuousChecks() ? evasion(position) : move;
    }

    private boolean continuousChecks() { return limit > 1 && replies[0] < 0; }

    private boolean meetsEvasionGoal(Xiangqi.Position before, int from, int to) {
        if (!before.inCheck(true)) return false;
        boolean takesChecker = before.givesCheckFrom(to, false);
        return switch (lesson.title) {
            case "吃將" -> takesChecker;
            case "避將" -> before.at(from) == 'K' && !takesChecker;
            case "隔將" -> before.at(from) != 'K' && !takesChecker;
            default -> true;
        };
    }

    private record SearchKey(long position, int used) {}

    private final class Search {
        private final Map<SearchKey, int[]> tried = new HashMap<>();
        private final long deadline = System.nanoTime() + 30_000_000L;
        private final long[] history;
        private int nodes = 4000;

        Search(long[] history) { this.history = continuousChecks() ? history.clone() : history; }

        int[] find(Xiangqi.Position position, int used) {
            if (--nodes < 0 || System.nanoTime() - deadline >= 0) return null;
            if (continuousChecks()) {
                for (int i = 0; i < used; i++) if (history[i] == position.searchKey) return null;
                history[used] = position.searchKey;
                return search(position, used);
            }
            SearchKey key = new SearchKey(position.searchKey, used);
            if (tried.containsKey(key)) return tried.get(key);
            int[] result = search(position, used);
            tried.put(key, result);
            return result;
        }

        private int[] search(Xiangqi.Position position, int used) {
            if (used + 1 == limit) return continuousChecks() ? evasion(position) : finalMove(position, lesson);
            if (used > 0 && lesson.tactic != null) {
                int[] finishing = finalMove(position, lesson);
                if (finishing != null) return finishing;
            }
            if (used * 2 < plan.length) {
                int from = plan[used * 2], to = plan[used * 2 + 1];
                Xiangqi.Position after = position.play(from, to);
                if (after != null && response(after, used + 1) != null) return new int[]{from, to};
            }
            for (int from = 0; from < Xiangqi.CELLS; from++) {
                if (!position.canSelect(from)) continue;
                for (int to : position.candidateSquares(from)) {
                    Xiangqi.Position after = position.play(from, to);
                    if (after != null && response(after, used + 1) != null) return new int[]{from, to};
                    if (nodes < 0 || System.nanoTime() - deadline >= 0) {
                        return continuousChecks() && used > 0 ? evasion(position) : null;
                    }
                }
            }
            return continuousChecks() && used > 0 ? evasion(position) : null;
        }

        int[] response(Xiangqi.Position after, int used) {
            if (!continuousChecks()) {
                int from = replies[(used - 1) * 2], to = replies[(used - 1) * 2 + 1];
                Xiangqi.Position next = after.play(from, to);
                return next != null && find(next, used) != null ? new int[]{from, to} : null;
            }
            for (int from = 0; from < Xiangqi.CELLS; from++) {
                if (!after.canSelect(from)) continue;
                for (int to : after.candidateSquares(from)) {
                    Xiangqi.Position next = after.play(from, to);
                    if (next != null && next.inCheck(true) && find(next, used) != null) return new int[]{from, to};
                    if (nodes < 0 || System.nanoTime() - deadline >= 0) return null;
                }
            }
            return null;
        }
    }

    private int[] evasion(Xiangqi.Position position) {
        if (!position.inCheck(true)) return null;
        for (int from = 0; from < Xiangqi.CELLS; from++) {
            if (!position.canSelect(from)) continue;
            for (int to : position.candidateSquares(from)) {
                if (meetsEvasionGoal(position, from, to) && position.play(from, to) != null) return new int[]{from, to};
            }
        }
        return null;
    }

    private static int[] finalMove(Xiangqi.Position position, Lesson lesson) {
        if (lesson.accepts(position, lesson.from, lesson.to)) return new int[]{lesson.from, lesson.to};
        for (int from = 0; from < Xiangqi.CELLS; from++) {
            if (!position.canSelect(from)) continue;
            if (lesson.tactic != null && position.at(from) != lesson.tactic.first && position.at(from) != lesson.tactic.second) continue;
            for (int to : position.candidateSquares(from)) {
                if (lesson.accepts(position, from, to)) return new int[]{from, to};
            }
        }
        return null;
    }

    static PatternExercise generate(PracticeGroup group, int limit, Set<String> solved, String previous, Random random) {
        Set<String> recent = new HashSet<>();
        recent.add(previous);
        PatternExercise repeated = null;
        long deadline = System.nanoTime() + 110_000_000L;
        for (int attempt = 0; attempt < 40; attempt++) {
            Lesson lesson;
            try {
                lesson = LessonVariants.generate(group.templates, solved, recent, random);
            } catch (IllegalStateException exhausted) {
                break;
            }
            Xiangqi.Position base = Xiangqi.Position.fromFen(lesson.fen);
            if (limit == 1) return new PatternExercise(base, lesson, 1, -1, -1);
            recent.add(lesson.fen);
            int steps = attempt < 8 && System.nanoTime() - deadline < 0 ? limit : 2;
            PatternExercise candidate = group.topic == BeginnerCourse.Topic.ESCAPES
                    ? new PatternExercise(base, lesson, steps, -1, -1) : prepare(base, lesson, steps, random);
            if (candidate == null || candidate.new Search(new long[steps]).find(candidate.opening, 0) == null) continue;
            String fen = candidate.opening.fen();
            if (fen.equals(previous)) continue;
            if (!solved.contains(fen)) return candidate;
            if (repeated == null) repeated = candidate;
        }
        if (repeated != null) return repeated;
        throw new IllegalStateException("No verified practice for " + group.title);
    }

    private static PatternExercise prepare(Xiangqi.Position base, Lesson lesson, int limit, Random random) {
        int[] replies = new int[2 * (limit - 1)];
        int[] plan = new int[replies.length];
        Xiangqi.Position position = base;
        long[] seen = new long[2 * limit - 1];
        int count = 1;
        seen[0] = base.searchKey;
        for (int offset = replies.length - 2; offset >= 0; offset -= 2) {
            position = prepend(position, lesson, seen, count, replies, plan, offset, random);
            if (position == null) return null;
            seen[count + 1] = position.searchKey;
            count += 2;
        }
        return new PatternExercise(position, lesson, limit, replies, plan);
    }

    private static Xiangqi.Position prepend(Xiangqi.Position base, Lesson lesson, long[] seen, int count,
                                             int[] replies, int[] plan, int offset, Random random) {
        for (int attempt = 0; attempt < 10; attempt++) {
            Xiangqi.Position black = MateRetrograde.predecessor(base, seen, count, false, false, random);
            if (black == null || black.inCheck(false)) continue;
            int blackFrom = -1, blackTo = -1;
            for (int at = 0; at < Xiangqi.CELLS; at++) {
                if (black.canSelect(at) && base.at(at) == 0) blackFrom = at;
                if (base.at(at) != 0 && !Xiangqi.isRed(base.at(at)) && black.at(at) != base.at(at)) blackTo = at;
            }
            if (blackFrom < 0 || blackTo < 0) continue;
            seen[count] = black.searchKey;
            int first = count == 1 ? lesson.from : random.nextInt(Xiangqi.CELLS);
            char[] board = MateExercises.copy(black);
            for (int i = 0; i < Xiangqi.CELLS; i++) {
                int destination = (first + i) % Xiangqi.CELLS;
                if (!Xiangqi.isRed(black.at(destination))) continue;
                int[] origins = black.candidateSquares(destination);
                int start = random.nextInt(origins.length);
                for (int j = 0; j < origins.length; j++) {
                    int origin = origins[(start + j) % origins.length];
                    Xiangqi.Position red = MateRetrograde.undo(black, board, origin, destination,
                            (char) 0, seen, count + 1, false, true);
                    if (red == null || finalMove(red, lesson) != null) continue;
                    replies[offset] = blackFrom;
                    replies[offset + 1] = blackTo;
                    plan[offset] = origin;
                    plan[offset + 1] = destination;
                    return red;
                }
            }
        }
        return null;
    }
}
