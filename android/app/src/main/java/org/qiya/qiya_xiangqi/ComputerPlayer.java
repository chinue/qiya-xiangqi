package org.qiya.qiya_xiangqi;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.BooleanSupplier;

final class ComputerPlayer {
    private static final int MATE = 100000;
    private static final int INFINITY = MATE + 100;
    private static final int TABLE_SIZE = 1 << 15;
    private static final int ROOK_CANNON_DEPTH = 14;
    private static final int ROOK_CANNON_NODES = 1_400_000;
    private static final int MAX_POSITIONAL_BONUS = 80;
    static final int MAX_SKILL = 20;
    static final int MAX_DEPTH = 245;
    private static final int EXACT = 0, LOWER = 1, UPPER = 2;
    private static final String[] LABELS = {"一年级", "二年级", "三年级", "四年级", "五年级", "六年级",
            "初一", "初二", "初三", "高一", "高二", "高三", "大学"};
    private static final int[] DEPTHS = {1, 1, 2, 2, 3, 4, 4, 5, 6, 6, 7, 8, 9};
    private static final int[] TACTICAL_DEPTHS = {1, 2, 3, 3, 4, 5, 5, 6, 6, 6, 6, 6, 6};
    private static final int[] SKILLS = {0, 1, 4, 6, 8, 10, 12, 14, 16, 17, 18, 20, 20};
    private static final int[] NOISE_BY_SKILL = {150, 120, 100, 85, 70, 62, 55, 48, 42, 34, 25,
            21, 18, 15, 12, 9, 6, 4, 2, 1, 0};
    private static final int[] NODES = {450, 1000, 2600, 4000, 6000, 11000, 14500, 19000, 33000, 45000,
            58000, 112000, 260000};
    private static final int[] MILLIS = {20, 50, 90, 120, 150, 240, 300, 360, 550, 700, 850, 1400, 2400};
    // Map the original nine ratings to the grades with the same search settings.
    private static final int[] LEGACY_LEVELS = {1, 2, 4, 5, 7, 8, 10, 11, 12};
    static final int DEFAULT = 0;
    static final int HIGHEST = LABELS.length - 1;
    private final Random random = new Random();

    static String label(int level) { return LABELS[level]; }
    static String[] labels() { return LABELS.clone(); }
    static int timeBudgetMillis(int level) { return MILLIS[level]; }

    record Parameters(int skill, int depth, int nodes) {
        Parameters interpolateTo(Parameters highest, double fraction) {
            // A zero skill needs a positive value before applying geometric interpolation.
            int offset = skill == 0 || highest.skill == 0 ? 1 : 0;
            return new Parameters(
                    geometric(skill + offset, highest.skill + offset, fraction) - offset,
                    geometric(depth, highest.depth, fraction),
                    geometric(nodes, highest.nodes, fraction));
        }

        private static int geometric(int start, int end, double fraction) {
            return (int) Math.round(start * Math.pow((double) end / start, fraction));
        }
    }

    static Parameters defaults(int level) {
        return new Parameters(SKILLS[level], DEPTHS[level], NODES[level]);
    }

    static int fromLegacyLevel(int level) {
        return level >= 0 && level < LEGACY_LEVELS.length ? LEGACY_LEVELS[level] : DEFAULT;
    }

    int[] choose(Xiangqi.Position position, int level) {
        return choose(position, level, () -> false);
    }

    int[] choose(Xiangqi.Position position, int level, BooleanSupplier cancelled) {
        return choose(new Xiangqi.Position[]{position}, level, cancelled);
    }

    int[] choose(Xiangqi.Position[] timeline, int level, BooleanSupplier cancelled) {
        return choose(timeline, level, null, cancelled);
    }

    int[] choose(Xiangqi.Position[] timeline, int level, Parameters parameters, BooleanSupplier cancelled) {
        return choose(timeline, level, parameters, timeBudgetMillis(level), cancelled);
    }

    int[] choose(Xiangqi.Position[] timeline, int level, Parameters parameters, int timeoutMillis, BooleanSupplier cancelled) {
        if (cancelled.getAsBoolean()) return null;
        long deadline = System.nanoTime() + timeoutMillis * 1_000_000L;
        return new Search(level, parameters, deadline, cancelled, timeline).run(timeline[timeline.length - 1]);
    }

    private static final class Move {
        final int from, to, id;
        final int order;
        Xiangqi.Position rootPosition;
        int bonus;

        Move(int from, int to, int order) {
            this.from = from;
            this.to = to;
            this.order = order;
            id = from * Xiangqi.CELLS + to;
        }
    }

    private static final class Entry {
        final long key, context;
        final int depth, value, bound, move;

        Entry(long key, long context, int depth, int value, int bound, int move) {
            this.key = key;
            this.context = context;
            this.depth = depth;
            this.value = value;
            this.bound = bound;
            this.move = move;
        }
    }

    private static final class SearchExpired extends RuntimeException {
        static final SearchExpired INSTANCE = new SearchExpired();
        private SearchExpired() { super(null, null, false, false); }
    }

    private final class Search {
        final int level;
        final Parameters parameters;
        final boolean defaultBudget;
        final long deadline;
        final BooleanSupplier cancelled;
        final Entry[] table = new Entry[TABLE_SIZE];
        final Xiangqi.Position[] path;
        final long[] contexts;
        final Xiangqi.Position[] timeline;
        final Map<Long, Integer> priorOccurrences = new HashMap<>();
        final int[] killers;
        final int[][] history = new int[2][Xiangqi.CELLS * Xiangqi.CELLS];
        int remaining;
        boolean rookCannonEnding;

        Search(int level, Parameters parameters, long deadline, BooleanSupplier cancelled,
               Xiangqi.Position[] timeline) {
            this.level = level;
            defaultBudget = parameters == null;
            this.parameters = defaultBudget ? defaults(level) : parameters;
            this.deadline = deadline;
            this.cancelled = cancelled;
            this.timeline = timeline;
            int pathLength = Math.max(this.parameters.depth(), ROOK_CANNON_DEPTH) + TACTICAL_DEPTHS[level] + 1;
            path = new Xiangqi.Position[pathLength];
            contexts = new long[pathLength];
            killers = new int[pathLength];
            for (int at = 0; at < timeline.length - 1; at++) {
                priorOccurrences.merge(timeline[at].searchKey, 1, Integer::sum);
            }
            remaining = this.parameters.nodes();
            java.util.Arrays.fill(killers, -1);
        }

        int[] run(Xiangqi.Position position) {
            int startingPlan = level == HIGHEST ? RookCannonEndgame.score(position) : RookCannonEndgame.UNAVAILABLE;
            rookCannonEnding = startingPlan != RookCannonEndgame.UNAVAILABLE;
            if (rookCannonEnding && defaultBudget) remaining = ROOK_CANNON_NODES;
            int depthLimit = rookCannonEnding && defaultBudget ? ROOK_CANNON_DEPTH : parameters.depth();
            List<Move> legal = candidates(position, false, -1, 0);
            legal.removeIf(move -> {
                move.rootPosition = position.playCandidate(move.from, move.to);
                return move.rootPosition == null || Repetition.forbidden(timeline, move.rootPosition) != null;
            });
            if (legal.isEmpty()) return null;
            if (legal.size() > 1 && timeline.length >= 3 && Repetition.ahead(position)) {
                int[] moves = legal.stream().mapToInt(m -> m.from * Xiangqi.CELLS + m.to).toArray();
                int[] preferred = Repetition.preferProgress(position, timeline, moves,
                        () -> System.nanoTime() - deadline >= 0 || Thread.currentThread().isInterrupted() || cancelled.getAsBoolean());
                if (cancelled.getAsBoolean()) return null;
                if (preferred != moves) {
                    java.util.Arrays.sort(preferred);
                    // Losing material or returning to a previous board can still force mate.
                    for (Move m : legal)
                        if (java.util.Arrays.binarySearch(preferred, m.id) < 0)
                            m.bonus = -NOISE_BY_SKILL[parameters.skill()] - 12;
                    legal.sort(Comparator.comparingInt(m -> -m.bonus));
                }
            }
            if (legal.size() == 1) return new int[]{legal.get(0).from, legal.get(0).to};
            for (Move move : legal) {
                move.bonus += random.nextInt(NOISE_BY_SKILL[parameters.skill()] + 1);
                if (rookCannonEnding) {
                    int replyPlan = RookCannonEndgame.score(move.rootPosition);
                    if (replyPlan != RookCannonEndgame.UNAVAILABLE) {
                        int progress = (-replyPlan - startingPlan) / 2;
                        move.bonus += Math.max(-MAX_POSITIONAL_BONUS, Math.min(MAX_POSITIONAL_BONUS, progress));
                    }
                }
            }
            path[0] = position;
            Move best = legal.get(0);
            try {
                for (int depth = 1; depth <= depthLimit; depth++) {
                    Move leading = best;
                    int top = -INFINITY;
                    for (Move candidate : legal) {
                        int upper = Math.min(INFINITY, candidate.bonus - top);
                        int score = -search(candidate.rootPosition, depth - 1, -INFINITY, upper, 1);
                        if (Math.abs(score) < MATE - 1000) score += candidate.bonus;
                        if (score > top) {
                            top = score;
                            leading = candidate;
                        }
                    }
                    best = leading;
                    legal.remove(best);
                    legal.add(0, best);
                    if (top >= MATE - depth - 1) break;
                }
            } catch (SearchExpired expired) {
                // Keep the best move from the last completed depth.
            }
            return cancelled.getAsBoolean() ? null : new int[]{best.from, best.to};
        }

        int search(Xiangqi.Position position, int depth, int alpha, int beta, int ply) {
            if (depth == 0) return quiet(position, alpha, beta, ply, TACTICAL_DEPTHS[level]);
            visit();
            long key = position.searchKey;
            path[ply] = position;
            Integer terminal = historyScore(ply);
            if (terminal != null) return terminal;
            long context = contexts[ply] = Long.rotateLeft(contexts[ply - 1], 11) ^ path[ply - 1].searchKey;
            int slot = (int) key & (TABLE_SIZE - 1);
            Entry entry = table[slot];
            if (entry != null && entry.key != key) entry = null;
            if (entry != null && entry.context == context && entry.depth >= depth) {
                int score = unpackMate(entry.value, ply);
                if (entry.bound == EXACT || (entry.bound == LOWER && score >= beta) ||
                        (entry.bound == UPPER && score <= alpha)) return score;
            }
            List<Move> ordered = candidates(position, false, entry == null ? -1 : entry.move, ply);
            int originalAlpha = alpha;
            int best = -INFINITY;
            int bestMove = -1;
            int legalIndex = 0;
            boolean checked = position.inCheck(position.redTurn);
            for (Move move : ordered) {
                Xiangqi.Position next = position.playCandidate(move.from, move.to);
                if (next == null) continue;
                boolean quietMove = position.at(move.to) == 0;
                int score;
                int index = legalIndex++;
                if (index == 0) {
                    score = -search(next, depth - 1, -beta, -alpha, ply + 1);
                } else {
                    // Search the likely alternatives first. Recheck quiet late moves that beat alpha.
                    int reduction = depth >= 3 && index >= 4 && quietMove && !checked &&
                            killers[ply] != move.id && !next.inCheck(next.redTurn) ? 1 : 0;
                    score = -search(next, depth - 1 - reduction, -alpha - 1, -alpha, ply + 1);
                    if (reduction != 0 && score > alpha) {
                        score = -search(next, depth - 1, -alpha - 1, -alpha, ply + 1);
                    }
                    if (score > alpha && score < beta) {
                        score = -search(next, depth - 1, -beta, -alpha, ply + 1);
                    }
                }
                if (score > best) {
                    best = score;
                    bestMove = move.id;
                }
                alpha = Math.max(alpha, score);
                if (alpha >= beta) {
                    if (quietMove) {
                        killers[ply] = move.id;
                        int[] sideHistory = history[position.redTurn ? 0 : 1];
                        sideHistory[move.id] = Math.min(2000, sideHistory[move.id] + depth * depth * 12);
                    }
                    break;
                }
            }
            if (legalIndex == 0) return loss(checked, ply);
            int bound = best <= originalAlpha ? UPPER : best >= beta ? LOWER : EXACT;
            if (entry == null || entry.depth <= depth || bound == EXACT) {
                table[slot] = new Entry(key, context, depth, packMate(best, ply), bound, bestMove);
            }
            return best;
        }

        int quiet(Xiangqi.Position position, int alpha, int beta, int ply, int left) {
            visit();
            path[ply] = position;
            Integer terminal = historyScore(ply);
            if (terminal != null) return terminal;
            boolean checked = position.inCheck(position.redTurn);
            int estimate = evaluate(position);
            if (rookCannonEnding) {
                int endingScore = RookCannonEndgame.score(position);
                if (endingScore != RookCannonEndgame.UNAVAILABLE) estimate += endingScore;
            }
            if (left == 0 || (!checked && estimate >= beta)) {
                return position.hasLegalMove() ? estimate : loss(checked, ply);
            }
            List<Move> tactical = candidates(position, !checked, -1, ply);
            int best = checked ? -INFINITY : estimate;
            alpha = Math.max(alpha, best);
            boolean searched = false;
            for (Move move : tactical) {
                Xiangqi.Position next = position.playCandidate(move.from, move.to);
                if (next == null) continue;
                searched = true;
                int score = -quiet(next, -beta, -alpha, ply + 1, left - 1);
                best = Math.max(best, score);
                if (best >= beta) break;
                alpha = Math.max(alpha, best);
            }
            if (!searched) return checked || !position.hasLegalMove() ? loss(checked, ply) : estimate;
            return best;
        }

        List<Move> candidates(Xiangqi.Position position, boolean capturesOnly, int preferred, int ply) {
            List<Move> result = new ArrayList<>();
            int[] sideHistory = history[position.redTurn ? 0 : 1];
            for (int from = 0; from < Xiangqi.CELLS; from++) {
                if (!position.canSelect(from)) continue;
                char moving = position.at(from);
                for (int to : position.candidateSquares(from)) {
                    char captured = position.at(to);
                    if (capturesOnly && captured == 0) continue;
                    if (!position.followsMovement(from, to)) continue;
                    int id = from * Xiangqi.CELLS + to;
                    int order = captured != 0 ? 10000 + 12 * value(captured) - value(moving) :
                            id == killers[ply] ? 3500 : sideHistory[id] +
                                    placement(moving, to, false) - placement(moving, from, false);
                    if (id == preferred) order += 50000;
                    result.add(new Move(from, to, order));
                }
            }
            result.sort(Comparator.comparingInt((Move move) -> move.order).reversed());
            return result;
        }

        void visit() {
            if (--remaining < 0 || ((level == 0 || (remaining & 127) == 0) &&
                    (System.nanoTime() - deadline >= 0 || Thread.currentThread().isInterrupted() ||
                            cancelled.getAsBoolean()))) {
                throw SearchExpired.INSTANCE;
            }
        }

        private Xiangqi.Position timelineAt(int at) {
            return at < timeline.length ? timeline[at] : path[at - timeline.length + 1];
        }

        private Integer historyScore(int ply) {
            Integer repetition = repeatScore(ply);
            if (repetition != null) return repetition;
            int end = timeline.length - 1 + ply;
            if (end < Xiangqi.QUIET_LIMIT) return null;
            Xiangqi.Position here = path[ply];
            Xiangqi.Position earlier = timelineAt(end - Xiangqi.QUIET_LIMIT);
            // Captures are the only moves that change the number of pieces.
            int removed = 0;
            for (int i = 0; i < Xiangqi.CELLS; i++) {
                if (earlier.at(i) != 0) removed++;
                if (here.at(i) != 0) removed--;
            }
            if (removed != 0) return null;
            return here.hasLegalMove() ? 0 : loss(here.inCheck(here.redTurn), ply);
        }

        private Integer repeatScore(int ply) {
            long key = path[ply].searchKey;
            int previous = priorOccurrences.isEmpty() ? 0 : priorOccurrences.getOrDefault(key, 0);
            for (int at = ply - 2; at >= 0 && previous < 2; at -= 2) {
                if (path[at].searchKey == key) previous++;
            }
            if (previous < 2) return null;
            int end = timeline.length - 1 + ply;
            int start = Repetition.start(this::timelineAt, end, 2);
            if (start < 0) return null;
            Repetition.Ruling ruling = Repetition.assess(this::timelineAt, start, end);
            if (ruling.attack == Repetition.Attack.IDLE)
                return Repetition.repeatedLine(this::timelineAt, end, Repetition.GRACE_PLIES) ? 0 : null;
            return ruling.offenderRed == path[ply].redTurn ? -MATE + ply : MATE - ply;
        }

    }

    private static int loss(boolean checked, int ply) {
        // Both outcomes win. At the same distance prefer a checkmate to a stalemate.
        return -MATE + ply + (checked ? 0 : 1);
    }

    private static int packMate(int score, int ply) {
        return score > MATE - 1000 ? score + ply : score < -MATE + 1000 ? score - ply : score;
    }

    private static int unpackMate(int score, int ply) { return packMate(score, -ply); }

    private static int evaluate(Xiangqi.Position position) {
        int red = 0, black = 0;
        boolean ending = position.majorPieces <= 5;
        for (int at = 0; at < Xiangqi.CELLS; at++) {
            char piece = position.at(at);
            if (piece == 0) continue;
            int score = value(piece) + placement(piece, at, ending) + activity(position, at, piece);
            if (Xiangqi.isRed(piece)) red += score;
            else black += score;
        }
        return (position.redTurn ? red - black : black - red) + 7;
    }

    private static int activity(Xiangqi.Position position, int at, char piece) {
        int file = at % Xiangqi.WIDTH;
        int rank = at / Xiangqi.WIDTH;
        switch (Character.toLowerCase(piece)) {
            case 'n':
                int libre = 0;
                if (file >= 2 && position.at(at - 1) == 0) libre++;
                if (file <= 6 && position.at(at + 1) == 0) libre++;
                if (rank >= 2 && position.at(at - Xiangqi.WIDTH) == 0) libre++;
                if (rank <= 7 && position.at(at + Xiangqi.WIDTH) == 0) libre++;
                return 12 * libre - (libre == 0 ? 24 : 0);
            case 'r': case 'c':
                int reachable = rayMobility(position, file, rank, 1, 0) +
                        rayMobility(position, file, rank, -1, 0) +
                        rayMobility(position, file, rank, 0, 1) +
                        rayMobility(position, file, rank, 0, -1);
                return reachable * (Character.toLowerCase(piece) == 'r' ? 5 : 3);
            default:
                return 0;
        }
    }

    private static int rayMobility(Xiangqi.Position position, int file, int rank, int dx, int dy) {
        int steps = 0;
        int x = file + dx;
        int y = rank + dy;
        while (x >= 0 && x < Xiangqi.WIDTH && y >= 0 && y < Xiangqi.HEIGHT &&
                position.at(Xiangqi.cell(x, y)) == 0) {
            steps++;
            x += dx;
            y += dy;
        }
        return steps;
    }

    private static int placement(char piece, int at, boolean ending) {
        int file = at % Xiangqi.WIDTH;
        int rank = at / Xiangqi.WIDTH;
        int advance = Xiangqi.isRed(piece) ? 9 - rank : rank;
        int center = 4 - Math.abs(file - 4);
        switch (Character.toLowerCase(piece)) {
            case 'k': return ending ? center * 4 : (file == 4 ? 12 : 0) - advance * 9;
            case 'n': return center * 10 + (4 - Math.min(4, Math.abs(advance - 5))) * 12;
            case 'r': return center * 6 + advance * 4 - (advance == 0 ? 12 : 0);
            case 'c': return center * 8 + (4 - Math.min(4, Math.abs(advance - 3))) * 5 - (ending ? 15 : 0);
            case 'p': return advance * 10 + (advance >= 5 ? 30 + center * 8 : 0) - (advance == 9 ? 20 : 0);
            default: return center * 3;
        }
    }

    private static int value(char piece) {
        switch (Character.toLowerCase(piece)) {
            case 'r': return 900;
            case 'n': return 420;
            case 'c': return 445;
            case 'a': case 'b': return 210;
            case 'p': return 100;
            default: return 0;
        }
    }
}
