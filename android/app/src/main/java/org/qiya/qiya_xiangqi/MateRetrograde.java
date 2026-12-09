package org.qiya.qiya_xiangqi;

import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.qiya.qiya_xiangqi.Xiangqi.CELLS;
import static org.qiya.qiya_xiangqi.Xiangqi.WIDTH;

final class MateRetrograde {
    private static final int ATTEMPTS = 36;
    private static final long SEARCH_NANOS = 35_000_000L;
    private static final String GUARDS = "aabbnrcp";
    private static final String MATERIAL = "aabbnnrrccpp";
    // Black advisor and elephant points.
    private static final int[] DEFENSE_SQUARES = {3, 5, 13, 21, 23, 2, 6, 18, 22, 26, 38, 42};

    static final class Terminal {
        final Xiangqi.Position position;
        final int[] line;

        Terminal(Xiangqi.Position position, int... line) {
            this.position = position;
            this.line = line;
        }
    }

    private MateRetrograde() {}

    static Xiangqi.Position replayGuide(Terminal guide) {
        Xiangqi.Position position = guide.position;
        for (int i = guide.line.length - 3; i >= 0; i -= 3) {
            position = undo(position, MateExercises.copy(position), guide.line[i], guide.line[i + 1],
                    (char) guide.line[i + 2], new long[0], 0, false, i == 0);
            if (position == null) return null;
        }
        return position;
    }

    static MateSequence generate(MateSequence exercise, List<Terminal> terminals, List<Terminal> guides, Set<String> solved,
                                 String previous, Random random) {
        long deadline = System.nanoTime() + (exercise.limit == 3 && !exercise.continuous ? 18_000_000L : SEARCH_NANOS);
        for (int attempt = 0; attempt < ATTEMPTS && System.nanoTime() - deadline < 0; attempt++) {
            Terminal guide = guides.isEmpty() || attempt % 4 == 3 ? null : guides.get(random.nextInt(guides.size()));
            Xiangqi.Position terminal;
            if (guide != null) terminal = guide.position;
            else if (attempt % 3 == 0 && exercise.checker == 0) terminal = MateExercises.sampleTerminal(exercise.pattern, random);
            else terminal = terminals.get(random.nextInt(terminals.size())).position;
            if (terminal == null || terminal.inCheck(true) || !terminal.hasValidPawns() || !exercise.isMate(terminal)) continue;
            terminal = vary(terminal, exercise, random);
            Xiangqi.Position opening = retreat(terminal, guide, exercise, random);
            if (opening == null) continue;
            String fen = opening.fen();
            if (fen.equals(previous) || solved.contains(fen)) continue;
            MateSequence candidate = new MateSequence(opening, exercise.limit, exercise.pattern, exercise.checker,
                    exercise.continuous, exercise.instruction);
            if (candidate.verifyWithin(3500, deadline)) return candidate;
        }
        return null;
    }

    private static Xiangqi.Position vary(Xiangqi.Position terminal, MateSequence exercise, Random random) {
        char[] board = MateExercises.copy(terminal);
        int king = terminal.king(false);
        for (int attempt = 0; attempt < 6; attempt++) {
            boolean defense = random.nextBoolean();
            int at;
            if (defense) at = DEFENSE_SQUARES[random.nextInt(DEFENSE_SQUARES.length)];
            else if (random.nextInt(4) == 0) at = random.nextInt(CELLS);
            else at = random.nextInt(5) * WIDTH + Math.max(0, Math.min(WIDTH - 5, king % WIDTH - 2)) + random.nextInt(5);
            char original = board[at];
            // The kings and the attacking pieces define the motif. Only vary the surrounding material.
            boolean red = Xiangqi.isRed(original);
            if (original == 'k' || (red && ("ABP".indexOf(original) < 0 || terminal.givesCheckFrom(at, true)))) continue;
            int choice = random.nextInt(5);
            if (choice == 0) continue;
            char changed;
            if (original != 0 && choice == 1) changed = 0;
            else if (red || (!defense && original == 0 && choice == 4)) changed = randomPiece("AABBNPP", random);
            else if (defense) changed = PositionEditor.allowed('a', at) ? 'a' : 'b';
            else changed = randomPiece(GUARDS, random);
            board[at] = 0;
            if (changed != 0 && !canPlace(board, changed, at)) {
                board[at] = original;
                continue;
            }
            board[at] = changed;
            Xiangqi.Position variant = Xiangqi.Position.fromBoard(board, false);
            if (!variant.inCheck(true) && variant.hasValidPawns() && exercise.isMate(variant)) terminal = variant;
            else board[at] = original;
        }
        return terminal;
    }

    private static Xiangqi.Position retreat(Xiangqi.Position terminal, Terminal guide, MateSequence exercise, Random random) {
        Xiangqi.Position position = terminal;
        int plies = 2 * exercise.limit - 1;
        long[] seen = new long[plies + 1];
        seen[0] = terminal.searchKey;
        for (int i = 0; i < plies; i++) {
            boolean opening = i + 1 == plies;
            Xiangqi.Position before = null;
            boolean useGuide = guide != null && (!opening || random.nextInt(3) != 0);
            if (useGuide) {
                int offset = (plies - 1 - i) * 3;
                before = undo(position, MateExercises.copy(position), guide.line[offset], guide.line[offset + 1],
                        (char) guide.line[offset + 2], seen, i + 1, exercise.continuous, opening);
            }
            position = before != null ? before : predecessor(position, seen, i + 1, exercise.continuous, opening, random);
            if (position == null) return null;
            seen[i + 1] = position.searchKey;
        }
        return position;
    }

    static Xiangqi.Position predecessor(Xiangqi.Position after, long[] seen, int count,
                                        boolean continuous, boolean opening, Random random) {
        boolean red = !after.redTurn;
        char[] board = MateExercises.copy(after);
        int offset = random.nextInt(CELLS);
        for (int i = 0; i < CELLS; i++) {
            int to = (i + offset) % CELLS;
            char moved = board[to];
            if (moved == 0 || Xiangqi.isRed(moved) != red) continue;
            int[] origins = after.candidateSquares(to);
            int start = random.nextInt(origins.length);
            char restored = random.nextInt(4) == 0 ? randomPiece(MATERIAL, random) : 0;
            if (!red) restored = Character.toUpperCase(restored);
            for (int j = 0; j < origins.length; j++) {
                int from = origins[(j + start) % origins.length];
                Xiangqi.Position before = undo(after, board, from, to, restored, seen, count, continuous, opening);
                if (before != null) return before;
            }
        }
        return null;
    }

    static Xiangqi.Position undo(Xiangqi.Position after, char[] board, int from, int to, char restored,
                                 long[] seen, int count, boolean continuous, boolean opening) {
        char moved = board[to];
        boolean red = !after.redTurn;
        if (moved == 0 || Xiangqi.isRed(moved) != red || board[from] != 0 || !PositionEditor.allowed(moved, from) ||
                (restored != 0 && !canPlace(board, restored, to))) return null;
        board[from] = moved;
        board[to] = restored;
        Xiangqi.Position before = Xiangqi.Position.fromBoard(board, red);
        board[from] = 0;
        board[to] = moved;
        if (!before.hasValidPawns() || before.inCheck(!red) || (opening && before.inCheck(red)) ||
                (!red && continuous && !before.inCheck(false)) || contains(seen, count, before.searchKey)) return null;
        return before.play(from, to) == null ? null : before;
    }

    private static boolean canPlace(char[] board, char piece, int at) {
        if (!PositionEditor.allowed(piece, at)) return false;
        int remaining = Character.toLowerCase(piece) == 'p' ? 5 : 2;
        for (char present : board) if (present == piece && --remaining == 0) return false;
        return true;
    }

    private static boolean contains(long[] seen, int count, long key) {
        for (int i = 0; i < count; i++) if (seen[i] == key) return true;
        return false;
    }

    private static char randomPiece(String pieces, Random random) {
        return pieces.charAt(random.nextInt(pieces.length()));
    }
}
