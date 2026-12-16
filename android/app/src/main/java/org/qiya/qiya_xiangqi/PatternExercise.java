package org.qiya.qiya_xiangqi;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.ArrayList;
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
                limit == 1 ? lesson.prompt.display : lesson.goal == Lesson.Goal.ESCAPE_CHECK || replies[0] < 0
                ? "应对黑方的连续将军。" : "先调整棋子，再找出" + lesson.title + "的走法。");
        this.lesson = lesson;
        this.replies = replies;
        this.plan = plan;
    }

    @Override Reply reply(Xiangqi.Position before, Xiangqi.Position after, int from, int to, int used) {
        return reply(before, after, from, to, used, new long[limit]);
    }

    @Override Reply reply(Xiangqi.Position before, Xiangqi.Position after, int from, int to, int used, long[] history) {
        if (evasionPractice()) return evasionReply(before, after, to, used, history);
        boolean atGoalStep = used == limit || (used > 1 && lesson.tactic != null);
        if (atGoalStep && lesson.accepts(before, from, to, setupCost(before))) {
            return finish(Result.SUCCESS, "走对了！");
        }
        if (used == limit) return finish(Result.FAILED, "还没有完成题目，请重来。");
        int[] response = new Search().response(after, used);
        if (response == null && lesson.tactic != null) {
            PracticeExchange.Capture capture = PracticeExchange.bestCapture(after);
            if (capture != null) return new Reply(Result.FAILED, capture.from(), capture.to(), "黑方吃子了，请重来。");
        }
        return response == null ? finish(Result.FAILED, "这条路线走不通，请重来。") :
                new Reply(Result.CONTINUE, response[0], response[1], "黑方已走，继续找下一步。");
    }

    @Override int[] hint(Xiangqi.Position position, int piece, int used) {
        return hint(position, piece, used, new long[limit]);
    }

    @Override int[] hint(Xiangqi.Position position, int piece, int used, long[] history) {
        if (!evasionPractice()) return new Search().find(position, used);
        EvasionRules.Move move = EvasionRules.best(position, lesson.title);
        return move == null ? null : move.squares();
    }

    private boolean evasionPractice() {
        return opening.inCheck(true) && (lesson.goal == Lesson.Goal.ESCAPE_CHECK || lesson.id.startsWith("beginner-escapes-"));
    }

    private Reply evasionReply(Xiangqi.Position before, Xiangqi.Position after, int to, int used, long[] history) {
        PracticeExchange.Capture capture = PracticeExchange.bestCapture(after);
        int balance = EvasionRules.balance(before, to, capture);
        if (!before.inCheck(true) || !EvasionRules.adequate(before, balance)) {
            return capture == null ? finish(Result.FAILED, "还没有完成题目，请重来。") :
                    new Reply(Result.FAILED, capture.from(), capture.to(), "黑方可以赢子，请重来。");
        }
        if (capture != null) {
            Xiangqi.Position next = after.play(capture.from(), capture.to());
            boolean continues = used < limit && renewsCheck(next, history, used);
            return new Reply(continues ? Result.CONTINUE : Result.SUCCESS, capture.from(), capture.to(),
                    continues ? "黑方吃子并将军，继续应将。" : "应将成功。");
        }
        if (used < limit) {
            int[] check = nextCheck(after, history, used);
            if (check != null) return new Reply(Result.CONTINUE, check[0], check[1], "黑方再次将军。");
        }
        return finish(Result.SUCCESS, "应将成功。");
    }

    private static boolean renewsCheck(Xiangqi.Position next, long[] history, int used) {
        if (!next.inCheck(true) || !next.hasLegalMove()) return false;
        for (int i = 0; i < used; i++) if (history[i] == next.searchKey) return false;
        return true;
    }

    private int[] nextCheck(Xiangqi.Position after, long[] history, int used) {
        for (int from = 0; from < Xiangqi.CELLS; from++) {
            if (!after.canSelect(from)) continue;
            for (int to : after.candidateSquares(from)) {
                Xiangqi.Position next = after.play(from, to);
                if (next == null || !renewsCheck(next, history, used)) continue;
                EvasionRules.Move defense = EvasionRules.best(next, lesson.title);
                if (defense != null && defense.balance() == 0) return new int[]{from, to};
            }
        }
        return null;
    }

    private record SearchKey(long position, int used) {}

    private final class Search {
        private final Map<SearchKey, int[]> tried = new HashMap<>();
        private final long deadline = System.nanoTime() + 30_000_000L;
        private int nodes = 4000;

        int[] find(Xiangqi.Position position, int used) {
            if (--nodes < 0 || System.nanoTime() - deadline >= 0) return null;
            SearchKey key = new SearchKey(position.searchKey, used);
            if (tried.containsKey(key)) return tried.get(key);
            int[] result = search(position, used);
            tried.put(key, result);
            return result;
        }

        private int[] search(Xiangqi.Position position, int used) {
            if (used + 1 == limit) return finalMove(position, lesson, setupCost(position));
            if (used > 0 && lesson.tactic != null) {
                int[] finishing = finalMove(position, lesson, setupCost(position));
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
                    if (nodes < 0 || System.nanoTime() - deadline >= 0) return null;
                }
            }
            return null;
        }

        int[] response(Xiangqi.Position after, int used) {
            int offset = (used - 1) * 2;
            int[] move = lesson.tactic == null ? new int[]{replies[offset], replies[offset + 1]} : tacticalReply(after, offset);
            if (move == null) return null;
            Xiangqi.Position next = after.play(move[0], move[1]);
            return next != null && find(next, used) != null ? move : null;
        }
    }

    private int[] tacticalReply(Xiangqi.Position after, int offset) {
        PracticeExchange.Capture capture = PracticeExchange.bestCapture(after);
        if (capture != null) return new int[]{capture.from(), capture.to()};
        // In a discovery a quiet scripted move would require guessing the opponent's plan.
        if (!lesson.tactic.fork() && !after.inCheck(false)) return null;
        int from = replies[offset], to = replies[offset + 1];
        Xiangqi.Position scripted = after.play(from, to);
        if (scripted != null && PracticeExchange.winningGainOn(scripted, to) == 0) return new int[]{from, to};
        for (int alternative = 0; alternative < Xiangqi.CELLS; alternative++) {
            if (!after.canSelect(alternative)) continue;
            for (int target : after.candidateSquares(alternative)) {
                Xiangqi.Position next = after.play(alternative, target);
                if (next != null && PracticeExchange.winningGainOn(next, target) == 0) return new int[]{alternative, target};
            }
        }
        return scripted == null ? null : new int[]{from, to};
    }

    private int setupCost(Xiangqi.Position ready) {
        if (lesson.tactic == null || lesson.tactic.fork() || ready == opening) return 0;
        return balance(opening) - balance(ready);
    }

    private static int balance(Xiangqi.Position position) {
        int net = 0;
        for (int at = 0; at < Xiangqi.CELLS; at++) {
            char piece = position.at(at);
            if (piece != 0) net += (Xiangqi.isRed(piece) ? 1 : -1) * TacticalThreats.value(piece);
        }
        return net;
    }

    private static int[] finalMove(Xiangqi.Position position, Lesson lesson, int cost) {
        if (lesson.accepts(position, lesson.from, lesson.to, cost)) return new int[]{lesson.from, lesson.to};
        for (int from = 0; from < Xiangqi.CELLS; from++) {
            if (!position.canSelect(from)) continue;
            if (lesson.tactic != null && position.at(from) != lesson.tactic.first && position.at(from) != lesson.tactic.second) continue;
            for (int to : position.candidateSquares(from)) {
                if (lesson.accepts(position, from, to, cost)) return new int[]{from, to};
            }
        }
        return null;
    }

    static PatternExercise generate(PracticeGroup group, int limit, Set<String> solved, String previous, Random random) {
        return generate(group, limit, solved, previous, random, java.util.Collections.emptyList());
    }

    static PatternExercise generate(PracticeGroup group, int limit, Set<String> solved, String previous,
                                    Random random, List<String> recentIds) {
        limit = Math.min(limit, CourseProgress.MultiStep.forTopic(group.topic).maximum);
        TacticalPattern tactic = group.templates.get(0).tactic;
        boolean combination = tactic != null && !tactic.singlePiece();
        if (combination) limit = Math.min(2, limit);
        List<Lesson> fresh = new ArrayList<>();
        for (Lesson template : group.templates) {
            if (!recentIds.contains(template.id)) fresh.add(template);
        }
        List<Lesson> preferred = combination ? variedShapes(group.templates, fresh, recentIds) : fresh;
        Set<String> recent = new HashSet<>();
        recent.add(previous);
        PatternExercise repeated = null;
        PatternExercise shortEvasion = null;
        long deadline = System.nanoTime() + 110_000_000L;
        for (int attempt = 0; attempt < 40; attempt++) {
            Lesson lesson;
            try {
                List<Lesson> pool = attempt < 24 && !preferred.isEmpty() ? preferred : fresh;
                if (pool.isEmpty()) pool = group.templates;
                lesson = LessonVariants.generate(pool, solved, recent, random);
            } catch (IllegalStateException exhausted) {
                break;
            }
            Xiangqi.Position base = Xiangqi.Position.fromFen(lesson.fen);
            if (group.topic == BeginnerCourse.Topic.ESCAPES) {
                recent.add(lesson.fen);
                EvasionRules.Move best = EvasionRules.best(base, lesson.title);
                if (best == null || best.balance() < 0 || !best.themed()) continue;
                PatternExercise candidate = new PatternExercise(base, lesson, limit, -1, -1);
                if (limit > 1 && candidate.evasionReply(base, base.play(best.from(), best.to()), best.to(),
                        1, new long[]{base.searchKey}).result != Result.CONTINUE) {
                    if (shortEvasion == null && !solved.contains(lesson.fen)) shortEvasion = candidate;
                    if (repeated == null) repeated = candidate;
                    continue;
                }
                if (!solved.contains(lesson.fen)) return candidate;
                if (repeated == null) repeated = candidate;
                continue;
            }
            if (limit == 1) return new PatternExercise(base, lesson, 1, -1, -1);
            recent.add(lesson.fen);
            int steps = attempt < 8 && System.nanoTime() - deadline < 0 ? limit : 2;
            PatternExercise candidate = tactic == TacticalPattern.ROOK_CANNON && base.at(lesson.from) == 'R'
                    ? prepareCannon(base, lesson, random) : prepare(base, lesson, steps, random);
            if (candidate == null) continue;
            if (!candidate.matchesCurrentTheme()) continue;
            if (candidate.new Search().find(candidate.opening, 0) == null) continue;
            String fen = candidate.opening.fen();
            if (fen.equals(previous)) continue;
            if (!solved.contains(fen)) return candidate;
            if (repeated == null) repeated = candidate;
        }
        if (shortEvasion != null) return shortEvasion;
        if (repeated != null) return repeated;
        throw new IllegalStateException("No verified practice for " + group.title);
    }

    // Old saved positions retain their original coordinates even after a seed changes.
    // Replay the short line with the real reply policy before offering it for review.
    boolean matchesCurrentTheme() {
        TacticalPattern tactic = lesson.tactic;
        if (tactic == null || (tactic.fork() && !tactic.lineFork())) return true;
        if (tactic.hasShortcut(opening)) return false;
        if (limit == 1) return lesson.accepts(opening, lesson.from, lesson.to);
        if (tactic.lineFork() && limit != 2) return false;
        if (plan.length != 2 * (limit - 1) || replies.length != plan.length) return false;
        Xiangqi.Position ready = opening;
        for (int i = 0; i < plan.length; i += 2) {
            Xiangqi.Position after = ready.play(plan[i], plan[i + 1]);
            if (after == null) return false;
            if (!tactic.fork() && !after.inCheck(false) && PracticeExchange.uniqueBestCapture(after) == null) return false;
            int[] reply = tacticalReply(after, i);
            if (reply == null || reply[0] != replies[i] || reply[1] != replies[i + 1]) return false;
            ready = after.play(reply[0], reply[1]);
            if (ready == null || tactic.hasShortcut(ready)) return false;
        }
        return lesson.accepts(ready, lesson.from, lesson.to, setupCost(ready));
    }

    // Shape names guide sampling only. The judge evaluates the actual move and all replies.
    enum Shape {
        CENTRAL_ADVISOR, BACK_ADVISOR, HORSE_SCREEN, CANNON_SCREEN, CANNON_LEAVES_ROOK,
        ROOK_FREES_HORSE, HORSE_LEAVES_ROOK, CANNON_FREES_HORSE, HORSE_LEAVES_CANNON,
        HORSE_CHECKS, HORSE_SUPPLIES_SCREEN, OTHER
    }

    static Shape shape(Lesson seed) {
        Xiangqi.Position p = Xiangqi.Position.fromFen(seed.fen);
        char moving = p.at(seed.from);
        if (seed.tactic == TacticalPattern.ROOK_HORSE) {
            return moving == 'R' ? Shape.ROOK_FREES_HORSE : Shape.HORSE_LEAVES_ROOK;
        }
        if (seed.tactic == TacticalPattern.ROOK_CANNON) {
            if (moving == 'C') return Shape.CANNON_LEAVES_ROOK;
            int screen = interposition(p, seed.from);
            if (screen < 0) return Shape.OTHER;
            return switch (p.at(screen)) {
                case 'a' -> seed.from < 9 ? Shape.BACK_ADVISOR : Shape.CENTRAL_ADVISOR;
                case 'n' -> Shape.HORSE_SCREEN;
                case 'c' -> Shape.CANNON_SCREEN;
                default -> Shape.OTHER;
            };
        }
        if (moving == 'C') return Shape.CANNON_FREES_HORSE;
        Xiangqi.Position after = p.play(seed.from, seed.to);
        if (after.givesCheckFrom(seed.to, true)) return Shape.HORSE_CHECKS;
        for (int at = 0; at < 90; at++) {
            if (after.at(at) == 'C' && after.givesCheckFrom(at, true)) {
                return interposition(after, at) == seed.to ? Shape.HORSE_SUPPLIES_SCREEN : Shape.HORSE_LEAVES_CANNON;
            }
        }
        return Shape.OTHER;
    }

    private static List<Lesson> variedShapes(List<Lesson> all, List<Lesson> fresh, List<String> ids) {
        Map<Shape, Integer> age = new EnumMap<>(Shape.class);
        for (Lesson seed : all) {
            int index = ids.indexOf(seed.id);
            if (index >= 0) age.merge(shape(seed), index, Math::min);
        }
        List<Lesson> preferred = new ArrayList<>();
        int oldest = -1;
        for (Lesson seed : fresh) {
            int distance = age.getOrDefault(shape(seed), ids.size());
            if (distance > oldest) preferred.clear();
            if (distance >= oldest) {
                oldest = distance;
                preferred.add(seed);
            }
        }
        return preferred;
    }

    private static int interposition(Xiangqi.Position p, int from) {
        int king = p.king(false);
        if (from == king || (king / 9 != from / 9 && king % 9 != from % 9)) return -1;
        int step = Integer.signum(from - king) * (king / 9 == from / 9 ? 1 : 9);
        for (int at = king + step; at != from; at += step) if (p.at(at) != 0) return at;
        return -1;
    }

    // Reverse a legal block of the rook check, whether by advisor, horse or cannon.
    private static PatternExercise prepareCannon(Xiangqi.Position base, Lesson lesson, Random random) {
        int end = interposition(base, lesson.from);
        if (end < 0) return null;
        long[] seen = {base.searchKey, 0};
        int[] sources = base.candidateSquares(end);
        int offset = random.nextInt(sources.length);
        char[] pieces = MateExercises.copy(base);
        for (int i = 0; i < sources.length; i++) {
            int start = sources[(offset + i) % sources.length];
            Xiangqi.Position check = MateRetrograde.undo(base, pieces, start, end, (char) 0, seen, 1, true, false);
            if (check == null || !check.givesCheckFrom(lesson.from, true)) continue;
            PatternExercise exercise = prepareRookCheck(check, lesson, start, end, seen, random);
            if (exercise != null && exercise.matchesCurrentTheme()) return exercise;
        }
        return null;
    }

    private static PatternExercise prepareRookCheck(Xiangqi.Position check, Lesson lesson, int start,
                                                     int end, long[] seen, Random random) {
        seen[1] = check.searchKey;
        int[] origins = check.candidateSquares(lesson.from);
        int first = random.nextInt(origins.length);
        char[] board = MateExercises.copy(check);
        for (int i = 0; i < origins.length; i++) {
            int origin = origins[(first + i) % origins.length];
            Xiangqi.Position opening = MateRetrograde.undo(check, board, origin, lesson.from,
                    (char) 0, seen, 2, false, true);
            if (opening == null || lesson.tactic.hasShortcut(opening) || finalMove(opening, lesson, 0) != null) continue;
            return new PatternExercise(opening, lesson, 2,
                    new int[]{start, end}, new int[]{origin, lesson.from});
        }
        return null;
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

    // Undo a real capture onto a square in the tactical position. Prefer a pawn
    // or another low-value lure, and require the live exchange policy to choose it.
    private static Xiangqi.Position beforeCapture(Xiangqi.Position base, long[] seen, int count, Random random) {
        char[] board = MateExercises.copy(base);
        int first = random.nextInt(Xiangqi.CELLS);
        for (char bait : new char[]{'P', 'A', 'B', 'N', 'C'}) {
            for (int i = 0; i < Xiangqi.CELLS; i++) {
                int to = (first + i) % Xiangqi.CELLS;
                if (board[to] == 0 || Xiangqi.isRed(board[to]) || !PositionEditor.allowed(bait, to)) continue;
                int[] origins = base.candidateSquares(to);
                int start = random.nextInt(origins.length);
                for (int j = 0; j < origins.length; j++) {
                    int from = origins[(start + j) % origins.length];
                    Xiangqi.Position black = MateRetrograde.undo(base, board, from, to, bait,
                            seen, count, false, false);
                    if (black == null) continue;
                    PracticeExchange.Capture capture = PracticeExchange.uniqueBestCapture(black);
                    if (capture != null && capture.from() == from && capture.to() == to) return black;
                }
            }
        }
        return null;
    }

    private static Xiangqi.Position prepend(Xiangqi.Position base, Lesson lesson, long[] seen, int count,
                                             int[] replies, int[] plan, int offset, Random random) {
        boolean discovery = lesson.tactic != null && !lesson.tactic.fork();
        for (int attempt = 0; attempt < 10; attempt++) {
            Xiangqi.Position black = discovery ? beforeCapture(base, seen, count, random)
                    : MateRetrograde.predecessor(base, seen, count, false, false, random);
            if (black == null) {
                if (discovery) return null;
                continue;
            }
            if (!discovery && black.inCheck(false)) continue;
            int blackFrom = -1, blackTo = -1;
            for (int at = 0; at < Xiangqi.CELLS; at++) {
                if (black.canSelect(at) && base.at(at) == 0) blackFrom = at;
                if (base.at(at) != 0 && !Xiangqi.isRed(base.at(at)) && black.at(at) != base.at(at)) blackTo = at;
            }
            if (blackFrom < 0 || blackTo < 0) continue;
            seen[count] = black.searchKey;
            int first = discovery ? blackTo : count == 1 ? lesson.from : random.nextInt(Xiangqi.CELLS);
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
                    if (red == null || (lesson.tactic != null && lesson.tactic.hasShortcut(red)) ||
                            finalMove(red, lesson, 0) != null) continue;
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
