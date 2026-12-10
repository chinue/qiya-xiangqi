package org.qiya.qiya_xiangqi;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/** A one-piece route exercise with a moving pawn and stationary capture threats. */
final class RoutePuzzle {
    static final int MAX_STEPS = 9;
    private static final int NONE = -1;
    private static final int LOST = -2;
    private static final int STATE_WIDTH = Xiangqi.CELLS + 1;

    final char runner;
    final boolean capture;
    final int limit;
    final int goal;
    final int start;
    final int defender;
    private final char[] scenery;
    private final int[] sceneryBits = new int[Xiangqi.CELLS];
    private final Map<Integer, Map<Integer, State>> states = new HashMap<>();

    private static final class State {
        final byte[] memo = new byte[MAX_STEPS + 1];
        Turn[] choices;
    }

    private static final class Turn {
        final int destination;
        final int removed;
        final int[] replies;
        Turn(int destination, int removed, int[] replies) {
            this.destination = destination;
            this.removed = removed;
            this.replies = replies;
        }
    }

    enum Result { CONTINUE, SUCCESS, FAILED }

    RoutePuzzle(char runner, boolean capture, int limit, int goal, int start, int defender, char[] scenery) {
        this.runner = runner;
        this.capture = capture;
        this.limit = limit;
        this.goal = goal;
        this.start = start;
        this.defender = defender;
        this.scenery = scenery.clone();
        int count = 0;
        for (int at = 0; at < scenery.length; at++) {
            char piece = scenery[at];
            if (piece != 0 && piece != 'K' && piece != 'k') sceneryBits[at] = 1 << count++;
        }
    }

    Xiangqi.Position position(int at, int blocker, boolean redTurn) {
        return position(at, blocker, redTurn, 0);
    }

    private Xiangqi.Position position(int at, int blocker, boolean redTurn, int removed) {
        char[] board = scenery.clone();
        if (removed != 0) {
            for (int square = 0; square < sceneryBits.length; square++) {
                if ((removed & sceneryBits[square]) != 0) board[square] = 0;
            }
        }
        if (at >= 0) board[at] = runner;
        if (blocker >= 0) board[blocker] = 'p';
        if (at == goal && capture) board[goal] = runner;
        return Xiangqi.Position.fromBoard(board, redTurn);
    }

    private int key(int at, int blocker) { return at * STATE_WIDTH + blocker + 1; }

    private State state(int at, int blocker, int removed) {
        return states.computeIfAbsent(removed, ignored -> new HashMap<>())
                .computeIfAbsent(key(at, blocker), ignored -> new State());
    }

    private Turn[] turns(int at, int blocker, int removed, State state) {
        if (state.choices != null) return state.choices;
        Xiangqi.Position position = position(at, blocker, true, removed);
        List<Turn> turns = new ArrayList<>();
        for (int to : position.destinations(at)) {
            int nextRemoved = removed | sceneryBits[to];
            Xiangqi.Position after = position.play(at, to);
            int nextBlocker = to == blocker ? NONE : blocker;
            if (captureRunner(after, to, nextBlocker) >= 0) {
                turns.add(new Turn(to, nextRemoved, new int[]{LOST}));
                continue;
            }
            if (to == goal) {
                turns.add(new Turn(to, nextRemoved, new int[0]));
                continue;
            }
            List<Integer> moves = new ArrayList<>();
            for (int reply : after.destinations(nextBlocker)) {
                if (nonCheckingMove(after, nextBlocker, reply) != null) moves.add(reply);
            }
            if (moves.isEmpty()) moves.add(after.inCheck(false) ? LOST : nextBlocker);
            turns.add(new Turn(to, nextRemoved, moves.stream().mapToInt(Integer::intValue).toArray()));
        }
        state.choices = turns.toArray(new Turn[0]);
        return state.choices;
    }

    boolean canForce(int at, int blocker, int left) {
        return canForce(at, blocker, left, 0);
    }

    private boolean canForce(int at, int blocker, int left, int removed) {
        if (blocker == LOST || at < 0) return false;
        if (at == goal) return true;
        if (left <= 0) return false;
        State data = state(at, blocker, removed);
        if (data.memo[left] != 0) return data.memo[left] == 1;
        for (Turn turn : turns(at, blocker, removed, data)) {
            if (canFollow(turn, blocker, left)) {
                data.memo[left] = 1;
                return true;
            }
        }
        data.memo[left] = -1;
        return false;
    }

    private boolean canFollow(Turn turn, int blocker, int left) {
        for (int reply : turn.replies) {
            if (!canForce(turn.destination, reply, left - 1, afterReply(turn.removed, blocker, reply))) return false;
        }
        return true;
    }

    private int afterReply(int removed, int blocker, int reply) {
        return reply >= 0 && reply != blocker ? removed | sceneryBits[reply] : removed;
    }

    int forcedSteps(int at, int blocker, int maximum) {
        return forcedSteps(at, blocker, maximum, 0);
    }

    private int forcedSteps(int at, int blocker, int maximum, int removed) {
        for (int steps = 0; steps <= maximum; steps++) {
            if (canForce(at, blocker, steps, removed)) return steps;
        }
        return maximum + 1;
    }

    record Snapshot(int at, int blocker, int used, int removed, Xiangqi.Position position,
                    int replyFrom, int replyTo, Xiangqi.Position beforeReply) {}

    final class Session {
        int at = start;
        int blocker = defender;
        int used;
        private int removed;
        Xiangqi.Position position = position(start, defender, true);
        int replyFrom = NONE;
        int replyTo = NONE;
        Xiangqi.Position beforeReply;

        Snapshot snapshot() {
            return new Snapshot(at, blocker, used, removed, position, replyFrom, replyTo, beforeReply);
        }

        void restore(Snapshot snapshot) {
            at = snapshot.at;
            blocker = snapshot.blocker;
            used = snapshot.used;
            removed = snapshot.removed;
            position = snapshot.position;
            replyFrom = snapshot.replyFrom;
            replyTo = snapshot.replyTo;
            beforeReply = snapshot.beforeReply;
        }

        int hint() {
            Turn[] choices = turns(at, blocker, removed, state(at, blocker, removed));
            for (int left = 1; left <= limit - used; left++) {
                for (Turn choice : choices) if (canFollow(choice, blocker, left)) return choice.destination;
            }
            return NONE;
        }

        Result step(int to) {
            Turn move = null;
            for (Turn turn : turns(at, blocker, removed, state(at, blocker, removed))) {
                if (turn.destination == to) {
                    move = turn;
                    break;
                }
            }
            if (move == null) throw new IllegalArgumentException("Illegal training move");
            int source = at;
            at = to;
            used++;
            position = position.play(source, to);
            removed = move.removed;
            replyFrom = replyTo = NONE;
            beforeReply = null;
            if (to == blocker) blocker = NONE;
            int capturer = captureRunner(position, to, blocker);
            if (capturer >= 0) {
                playReply(capturer, to);
                return Result.FAILED;
            }
            if (to == goal) return Result.SUCCESS;
            if (used == limit) return Result.FAILED;
            int hardest = -1;
            int reply = blocker;
            for (int candidate : move.replies) {
                int distance = candidate == LOST ? Integer.MAX_VALUE :
                        forcedSteps(at, candidate, limit - used, afterReply(removed, blocker, candidate));
                if (distance > hardest) {
                    hardest = distance;
                    reply = candidate;
                }
            }
            if (reply == LOST) return Result.FAILED;
            if (reply != blocker) {
                playReply(blocker, reply);
            }
            removed = afterReply(removed, blocker, reply);
            blocker = reply;
            position = position.withTurn(true);
            return Result.CONTINUE;
        }

        private void playReply(int from, int to) {
            beforeReply = position;
            replyFrom = from;
            replyTo = to;
            position = position.play(from, to);
        }
    }

    private static Xiangqi.Position nonCheckingMove(Xiangqi.Position before, int from, int to) {
        Xiangqi.Position after = before.play(from, to);
        return after != null && !after.inCheck(true) ? after : null;
    }

    private static int captureRunner(Xiangqi.Position after, int target, int pawn) {
        if (pawn >= 0 && after.play(pawn, target) != null) return pawn;
        for (int from = 0; from < Xiangqi.CELLS; from++) {
            if (after.play(from, target) != null) return from;
        }
        return NONE;
    }

    static RoutePuzzle generate(char piece, boolean capture, int limit, Random random) {
        return generate(piece, capture, limit, random, "");
    }

    static RoutePuzzle generate(char piece, boolean capture, int limit, Random random, String previousFen) {
        return generate(piece, capture, limit, random, previousFen, Collections.emptySet());
    }

    static RoutePuzzle generate(char piece, boolean capture, int limit, Random random, String previousFen,
            Set<String> solvedBoards) {
        Set<String> exclusions = new HashSet<>(solvedBoards);
        exclusions.add(previousFen);
        if (!capture && limit == 2 && random.nextInt(4) == 0) {
            RoutePuzzle shortcut = captureShortcut(piece, random.nextBoolean());
            if (shortcut != null && !exclusions.contains(shortcut.initialFen()) &&
                    shortcut.forcedSteps(shortcut.start, shortcut.defender, limit) == limit) return shortcut;
        }
        RoutePuzzle generated = search(piece, capture, limit, random, exclusions);
        if (piece == 'N' && (generated == null || generated.forcedSteps(generated.start, generated.defender, limit) < limit)) {
            for (long seed : new long[]{1024, 1701, 2601, 3245, 5710, 8192}) {
                RoutePuzzle example = search(piece, capture, limit, new Random(seed + limit), Collections.emptySet());
                if (example != null && example.forcedSteps(example.start, example.defender, limit) == limit) {
                    if (!exclusions.contains(example.initialFen())) return example;
                    RoutePuzzle mirrored = example.reflected();
                    if (!exclusions.contains(mirrored.initialFen())) return mirrored;
                }
            }
        }
        if (generated != null) return generated;
        if (!solvedBoards.isEmpty()) {
            generated = search(piece, capture, limit, random, Collections.singleton(previousFen));
            if (generated != null) return generated;
        }
        if ("BPAK".indexOf(piece) >= 0) {
            generated = search(piece, capture, limit, new Random(256 + limit), Collections.singleton(previousFen));
            if (generated != null) return generated;
        }
        return verifiedFallback(piece, capture, limit, previousFen);
    }

    private static RoutePuzzle captureShortcut(char runner, boolean mirror) {
        char[] pieces = new char[Xiangqi.CELLS];
        pieces[Xiangqi.cell(4, 9)] = 'K';
        pieces[Xiangqi.cell(3, 0)] = 'k';
        int start, target;
        switch (runner) {
            case 'R':
                start = Xiangqi.cell(0, 6);
                target = Xiangqi.cell(0, 3);
                pieces[Xiangqi.cell(0, 5)] = 'n';
                break;
            case 'C':
                start = Xiangqi.cell(0, 6);
                target = Xiangqi.cell(0, 2);
                pieces[Xiangqi.cell(0, 5)] = 'P';
                pieces[Xiangqi.cell(0, 4)] = 'n';
                break;
            case 'N':
                start = Xiangqi.cell(1, 8);
                target = Xiangqi.cell(4, 5);
                pieces[Xiangqi.cell(2, 8)] = 'R';
                pieces[Xiangqi.cell(2, 6)] = 'r';
                break;
            default:
                return null;
        }
        RoutePuzzle puzzle = new RoutePuzzle(runner, false, 2, target, start, Xiangqi.cell(8, 5), pieces);
        return mirror ? puzzle.reflected() : puzzle;
    }

    private String initialFen() { return position(start, defender, true).fen(); }

    private RoutePuzzle reflected() {
        char[] mirror = new char[Xiangqi.CELLS];
        for (int at = 0; at < mirror.length; at++) mirror[reflect(at)] = scenery[at];
        return new RoutePuzzle(runner, capture, limit, reflect(goal), reflect(start), reflect(defender), mirror);
    }

    private static int reflect(int at) {
        return at < 0 ? at : Xiangqi.cell(Xiangqi.WIDTH - 1 - at % Xiangqi.WIDTH, at / Xiangqi.WIDTH);
    }

    private static RoutePuzzle search(char piece, boolean capture, int limit, Random random, Set<String> exclusions) {
        RoutePuzzle best = null;
        int bestDistance = Math.min(2, limit) - 1;
        for (int layout = 0; layout < (piece == 'N' ? 96 : 48); layout++) {
            char[] fixed = scenery(piece, limit, random);
            int goal = routeGoal(fixed, piece, capture, random);
            if (goal < 0) continue;
            if (capture) fixed[goal] = 'p';
            int guard = limit > 1 ? blackPawnSquare(fixed, 4, 7, goal, random) : NONE;
            int[] candidates = startOrder(fixed, goal, piece, random);
            for (int i = 0; i < Math.min(4, candidates.length); i++) {
                int start = candidates[i];
                if (start == guard) continue;
                RoutePuzzle candidate = new RoutePuzzle(piece, capture, limit, goal, start, guard, fixed);
                Xiangqi.Position position = candidate.position(start, guard, true);
                if (!position.hasValidPawns() || position.inCheck(true) || position.inCheck(false) || exclusions.contains(position.fen()) ||
                        (guard >= 0 && position.withTurn(false).destinations(guard).isEmpty())) continue;
                int distance = candidate.forcedSteps(start, guard, limit);
                if (distance == limit) return candidate;
                if (distance <= limit && distance > bestDistance) {
                    best = candidate;
                    bestDistance = distance;
                }
            }
            if (piece != 'N' && layout >= 12 && bestDistance >= limit - 1 && best != null) return best;
        }
        return best;
    }

    private static RoutePuzzle verifiedFallback(char piece, boolean capture, int limit, String previousFen) {
        for (int file = 0; file <= 6; file++) {
            char[] board = new char[Xiangqi.CELLS];
            if (piece != 'K') board[Xiangqi.cell(4, 9)] = 'K';
            board[Xiangqi.cell(3, 0)] = 'k';
            int from = Xiangqi.cell(file, 8);
            int goal = Xiangqi.cell(file + (piece == 'N' ? 1 : 0), 6);
            if (!PositionEditor.allowed(piece, from) || !PositionEditor.allowed(piece, goal)) continue;
            if (capture) {
                board[goal] = 'p';
                if (piece == 'C') board[Xiangqi.cell(file, 7)] = 'N';
            }
            int guard = limit > 1 ? Xiangqi.cell(8, 5) : NONE;
            RoutePuzzle puzzle = new RoutePuzzle(piece, capture, limit, goal, from, guard, board);
            Xiangqi.Position initial = puzzle.position(from, guard, true);
            if (!initial.hasValidPawns() || initial.inCheck(true) || initial.inCheck(false) || initial.fen().equals(previousFen)) continue;
            int distance = puzzle.forcedSteps(from, guard, limit);
            if (distance >= Math.min(2, limit) && distance <= limit) return puzzle;
        }
        throw new IllegalStateException("No playable practice position");
    }

    private static char[] scenery(char runner, int limit, Random random) {
        char[] board = new char[Xiangqi.CELLS];
        if (runner != 'K') board[Xiangqi.cell(4, 9)] = 'K';
        board[Xiangqi.cell(random.nextBoolean() ? 3 : 5, 0)] = 'k';
        String obstacles = limit <= 2 ? "PP" : limit <= 5 ? "PPPPNN" : "PPPPPNNCCR";
        int runnerCount = 1;
        for (char obstacle : obstacles.toCharArray()) {
            if (obstacle == 'P' && runner == 'P' && ++runnerCount > 5) continue;
            char piece = obstacle == runner && runner != 'P' && ++runnerCount > 2 ? 'R' : obstacle;
            int at;
            do {
                at = free(board, 1, piece == 'P' ? 6 : 9, random);
            } while (piece == 'P' && !redPawnAllowed(board, at));
            board[at] = piece;
        }
        if (limit >= 2 && random.nextBoolean()) {
            int at = free(board, 1, 8, random);
            board[at] = "rnc".charAt(random.nextInt(3));
        }
        return board;
    }

    private static int routeGoal(char[] board, char piece, boolean capture, Random random) {
        int selected = NONE, count = 0;
        for (int at = 0; at < board.length; at++) {
            if (board[at] != 0 || !PositionEditor.allowed(piece, at)) continue;
            if (capture && !Xiangqi.pawnCanOccupy('p', at)) continue;
            if (random.nextInt(++count) == 0) selected = at;
        }
        return selected;
    }

    private static int free(char[] board, int firstRank, int lastRank, Random random) {
        int at;
        do {
            at = Xiangqi.cell(random.nextInt(Xiangqi.WIDTH), firstRank + random.nextInt(lastRank - firstRank + 1));
        } while (board[at] != 0);
        return at;
    }

    private static boolean redPawnAllowed(char[] board, int at) {
        if (at / Xiangqi.WIDTH < 5) return true;
        int file = at % Xiangqi.WIDTH;
        return file % 2 == 0 && board[Xiangqi.cell(file, 5)] != 'P' && board[Xiangqi.cell(file, 6)] != 'P';
    }

    private static int blackPawnSquare(char[] board, int firstRank, int lastRank, int goal, Random random) {
        int at;
        do {
            at = free(board, firstRank, lastRank, random);
        } while (at == goal || (at / Xiangqi.WIDTH < 5 &&
                (at % Xiangqi.WIDTH % 2 != 0 ||
                        (goal >= 0 && goal / Xiangqi.WIDTH < 5 && at % Xiangqi.WIDTH == goal % Xiangqi.WIDTH))));
        return at;
    }

    private static int[] startOrder(char[] fixed, int goal, char piece, Random random) {
        int[] shuffled = new int[Xiangqi.CELLS];
        int count = 0;
        for (int at = 0; at < fixed.length; at++) {
            if (at != goal && fixed[at] == 0 && PositionEditor.allowed(piece, at)) {
                shuffled[count++] = at;
            }
        }
        for (int i = count - 1; i > 0; i--) {
            int next = random.nextInt(i + 1);
            int at = shuffled[next];
            shuffled[next] = shuffled[i];
            shuffled[i] = at;
        }
        return Arrays.copyOf(shuffled, count);
    }
}
