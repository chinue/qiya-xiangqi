package org.qiya.qiya_xiangqi;

import java.util.ArrayList;
import java.util.List;

final class Xiangqi {
    static final int QUIET_LIMIT = 120;
    static final int WIDTH = 9;
    static final int HEIGHT = 10;
    static final int CELLS = WIDTH * HEIGHT;
    static final String INITIAL_FEN =
            "rnbakabnr/9/1c5c1/p1p1p1p1p/9/9/P1P1P1P1P/1C5C1/9/RNBAKABNR w";

    enum Error { OK, UNAVAILABLE, OCCUPIED, PATTERN, BLOCKED, HORSE_LEG,
        ELEPHANT_EYE, CANNON_SCREEN, KING_EXPOSED }
    enum Outcome { PLAYING, CHECKMATE, STALEMATE, REPETITION, REPETITION_LOSS, NO_CAPTURE_DRAW, MOVE_LIMIT }

    static int cell(int file, int rank) { return rank * WIDTH + file; }
    static boolean inBoard(int at) { return at >= 0 && at < CELLS; }
    static boolean isRed(char piece) { return Character.isUpperCase(piece); }

    static boolean pawnCanOccupy(char pawn, int at) {
        if (!inBoard(at)) return false;
        int rank = at / WIDTH;
        int advance = isRed(pawn) ? HEIGHT - 1 - rank : rank;
        return advance >= 5 || (advance >= 3 && at % WIDTH % 2 == 0);
    }

    private static final String KINDS = "kabnrcp";
    private static final int[][][] CANDIDATES = buildCandidates();
    private static final int[] CLOSE_ATTACKERS = {0, 1, 2, 3, 6};
    private static final long[][] PIECE_KEYS = new long[128][];
    private static final long BLACK_KEY;

    static {
        java.util.Random keys = new java.util.Random(0x51697961);
        for (char piece : "KABNRCPkabnrcp".toCharArray()) {
            long[] squares = new long[CELLS];
            for (int at = 0; at < CELLS; at++) squares[at] = keys.nextLong();
            PIECE_KEYS[piece] = squares;
        }
        BLACK_KEY = keys.nextLong();
    }

    private static boolean isMajor(char piece) {
        char kind = Character.toLowerCase(piece);
        return kind == 'r' || kind == 'n' || kind == 'c';
    }

    private static int[][][] buildCandidates() {
        int[][][] result = new int[KINDS.length()][CELLS][];
        for (int kind = 0; kind < KINDS.length(); kind++) {
            for (int from = 0; from < CELLS; from++) {
                int[] squares = new int[CELLS];
                int count = 0;
                for (int to = 0; to < CELLS; to++) {
                    if (to == from) continue;
                    int dx = Math.abs(to % WIDTH - from % WIDTH);
                    int dy = Math.abs(to / WIDTH - from / WIDTH);
                    boolean possible;
                    switch (KINDS.charAt(kind)) {
                        case 'k': case 'p': possible = dx + dy == 1; break;
                        case 'a': possible = dx == 1 && dy == 1; break;
                        case 'b': possible = dx == 2 && dy == 2; break;
                        case 'n': possible = dx * dy == 2; break;
                        default: possible = dx == 0 || dy == 0;
                    }
                    if (possible) squares[count++] = to;
                }
                result[kind][from] = java.util.Arrays.copyOf(squares, count);
            }
        }
        return result;
    }

    static final class Position {
        private final char[] pieces;
        final boolean redTurn;
        final long searchKey;
        final int majorPieces;
        private final int redKing;
        private final int blackKing;
        private byte redCheck;
        private byte blackCheck;
        private byte legal;

        private Position(char[] pieces, boolean redTurn) {
            this.pieces = pieces;
            this.redTurn = redTurn;
            long key = redTurn ? 0 : BLACK_KEY;
            int majors = 0, red = -1, black = -1;
            for (int at = 0; at < CELLS; at++) {
                char piece = pieces[at];
                if (piece == 0) continue;
                key ^= PIECE_KEYS[piece][at];
                if (isMajor(piece)) majors++;
                if (piece == 'K') red = at;
                if (piece == 'k') black = at;
            }
            searchKey = key;
            majorPieces = majors;
            redKing = red;
            blackKing = black;
        }

        private Position(char[] pieces, boolean redTurn, long searchKey, int majorPieces,
                int redKing, int blackKing) {
            this.pieces = pieces;
            this.redTurn = redTurn;
            this.searchKey = searchKey;
            this.majorPieces = majorPieces;
            this.redKing = redKing;
            this.blackKing = blackKing;
        }

        static Position fromBoard(char[] board, boolean redTurn) {
            return new Position(board.clone(), redTurn);
        }

        Position withTurn(boolean red) {
            return red == redTurn ? this :
                    new Position(pieces, red, searchKey ^ BLACK_KEY, majorPieces, redKing, blackKing);
        }

        static Position fromFen(String fen) {
            String[] fields = fen.trim().split("\\s+");
            String[] ranks = fields[0].split("/", -1);
            if (fields.length < 2 || ranks.length != HEIGHT || !fields[1].matches("[wrb]")) {
                throw new IllegalArgumentException("Invalid FEN: " + fen);
            }
            char[] pieces = new char[CELLS];
            int redKings = 0;
            int blackKings = 0;
            for (int rank = 0; rank < HEIGHT; rank++) {
                int file = 0;
                for (char symbol : ranks[rank].toCharArray()) {
                    if (symbol >= '1' && symbol <= '9') {
                        file += symbol - '0';
                        continue;
                    }
                    switch (symbol) {
                        case 'H': symbol = 'N'; break;
                        case 'h': symbol = 'n'; break;
                        case 'E': symbol = 'B'; break;
                        case 'e': symbol = 'b'; break;
                        default: break;
                    }
                    if (file >= WIDTH || "KABNRCPkabnrcp".indexOf(symbol) < 0) {
                        throw new IllegalArgumentException("Invalid FEN piece: " + fen);
                    }
                    pieces[cell(file++, rank)] = symbol;
                    if (symbol == 'K') redKings++;
                    if (symbol == 'k') blackKings++;
                }
                if (file != WIDTH) throw new IllegalArgumentException("Invalid FEN rank: " + fen);
            }
            if (redKings != 1 || blackKings != 1) {
                throw new IllegalArgumentException("Expected one general per side: " + fen);
            }
            return new Position(pieces, !fields[1].equals("b"));
        }

        String fen() {
            StringBuilder fen = new StringBuilder();
            for (int rank = 0; rank < HEIGHT; rank++) {
                if (rank > 0) fen.append('/');
                int empty = 0;
                for (int file = 0; file < WIDTH; file++) {
                    char piece = at(cell(file, rank));
                    if (piece == 0) {
                        empty++;
                    } else {
                        if (empty > 0) fen.append(empty);
                        empty = 0;
                        fen.append(piece);
                    }
                }
                if (empty > 0) fen.append(empty);
            }
            return fen.append(redTurn ? " w" : " b").toString();
        }

        char at(int cell) { return pieces[cell]; }

        boolean hasValidPawns() {
            int red = 0, black = 0, redFiles = 0, blackFiles = 0;
            for (int at = 0; at < CELLS; at++) {
                char pawn = pieces[at];
                if (pawn != 'P' && pawn != 'p') continue;
                if (!pawnCanOccupy(pawn, at)) return false;
                int rank = at / WIDTH;
                int file = 1 << (at % WIDTH);
                if (pawn == 'P') {
                    if (++red > 5 || (rank >= 5 && (redFiles & file) != 0)) return false;
                    if (rank >= 5) redFiles |= file;
                } else {
                    if (++black > 5 || (rank < 5 && (blackFiles & file) != 0)) return false;
                    if (rank < 5) blackFiles |= file;
                }
            }
            return true;
        }

        boolean canSelect(int cell) {
            return inBoard(cell) && at(cell) != 0 && isRed(at(cell)) == redTurn;
        }

        int king(boolean red) {
            int at = red ? redKing : blackKing;
            if (at < 0) throw new IllegalStateException("Missing general");
            return at;
        }

        boolean givesCheckFrom(int from, boolean red) {
            char attacker = at(from);
            return attacker != 0 && isRed(attacker) == red &&
                    pattern(attacker, from, king(!red), true) == Error.OK;
        }

        boolean inCheck(boolean red) {
            byte remembered = red ? redCheck : blackCheck;
            if (remembered != 0) return remembered == 1;
            boolean checked = attacked(red);
            if (red) redCheck = checked ? (byte) 1 : (byte) -1;
            else blackCheck = checked ? (byte) 1 : (byte) -1;
            return checked;
        }

        private boolean attacked(boolean red) {
            int king = king(red);
            int file = king % WIDTH, rank = king / WIDTH;
            if (rayAttack(file, rank, 1, 0, red) || rayAttack(file, rank, -1, 0, red) ||
                    rayAttack(file, rank, 0, 1, red) || rayAttack(file, rank, 0, -1, red)) {
                return true;
            }
            for (int kind : CLOSE_ATTACKERS) {
                char attacker = red ? KINDS.charAt(kind) : Character.toUpperCase(KINDS.charAt(kind));
                for (int from : CANDIDATES[kind][king]) {
                    if (pieces[from] == attacker && pattern(attacker, from, king, true) == Error.OK) return true;
                }
            }
            return false;
        }

        private boolean rayAttack(int file, int rank, int dx, int dy, boolean red) {
            char rook = red ? 'r' : 'R';
            char cannon = red ? 'c' : 'C';
            char general = red ? 'k' : 'K';
            boolean screen = false;
            for (int x = file + dx, y = rank + dy; x >= 0 && x < WIDTH && y >= 0 && y < HEIGHT; x += dx, y += dy) {
                char piece = pieces[cell(x, y)];
                if (piece == 0) continue;
                if (screen) return piece == cannon;
                if (piece == rook || (dx == 0 && piece == general)) return true;
                screen = true;
            }
            return false;
        }

        private Error movementError(int from, int to) {
            if (!canSelect(from) || !inBoard(to) || from == to) return Error.UNAVAILABLE;
            char target = at(to);
            if (target != 0 && (isRed(target) == redTurn || Character.toLowerCase(target) == 'k')) {
                return Error.OCCUPIED;
            }
            return pattern(at(from), from, to, false);
        }

        Error error(int from, int to) {
            Error error = movementError(from, to);
            if (error != Error.OK) return error;
            return after(from, to).inCheck(redTurn) ? Error.KING_EXPOSED : Error.OK;
        }

        Position play(int from, int to) {
            if (movementError(from, to) != Error.OK) return null;
            return playCandidate(from, to);
        }

        // Search has checked the movement and occupancy for this position before ranking it.
        Position playCandidate(int from, int to) {
            Position child = after(from, to);
            return child.inCheck(redTurn) ? null : child;
        }

        boolean followsMovement(int from, int to) { return movementError(from, to) == Error.OK; }

        int[] candidateSquares(int from) {
            return candidateSquares(at(from), from);
        }

        static int[] candidateSquares(char piece, int from) {
            return CANDIDATES[KINDS.indexOf(Character.toLowerCase(piece))][from];
        }

        List<Integer> destinations(int from) {
            List<Integer> moves = new ArrayList<>();
            if (!canSelect(from)) return moves;
            for (int to : candidateSquares(from)) {
                if (error(from, to) == Error.OK) moves.add(to);
            }
            return moves;
        }

        boolean hasLegalMove() {
            if (legal != 0) return legal == 1;
            for (int from = 0; from < CELLS; from++) {
                if (!canSelect(from)) continue;
                for (int to : candidateSquares(from)) {
                    if (error(from, to) == Error.OK) {
                        legal = 1;
                        return true;
                    }
                }
            }
            legal = -1;
            return false;
        }

        private Position after(int from, int to) {
            char[] next = pieces.clone();
            char moving = next[from];
            char captured = next[to];
            next[to] = moving;
            next[from] = 0;
            long key = searchKey ^ BLACK_KEY ^ PIECE_KEYS[moving][from] ^ PIECE_KEYS[moving][to];
            if (captured != 0) key ^= PIECE_KEYS[captured][to];
            return new Position(next, !redTurn, key, majorPieces - (isMajor(captured) ? 1 : 0),
                    moving == 'K' ? to : redKing, moving == 'k' ? to : blackKing);
        }

        private Error pattern(char piece, int from, int to, boolean attacking) {
            int file = from % WIDTH;
            int rank = from / WIDTH;
            int toFile = to % WIDTH;
            int toRank = to / WIDTH;
            int dx = toFile - file;
            int dy = toRank - rank;
            int x = Math.abs(dx);
            int y = Math.abs(dy);
            boolean red = isRed(piece);
            boolean inPalace = toFile >= 3 && toFile <= 5 && (red ? toRank >= 7 : toRank <= 2);
            if (x + y == 0) return Error.PATTERN;
            switch (Character.toLowerCase(piece)) {
                case 'k':
                    if (attacking && dx == 0 && screens(from, to) == 0) return Error.OK;
                    return x + y == 1 && inPalace ? Error.OK : Error.PATTERN;
                case 'a':
                    return x == 1 && y == 1 && inPalace ? Error.OK : Error.PATTERN;
                case 'b':
                    if (x != 2 || y != 2 || !home(red, toRank)) return Error.PATTERN;
                    return at(cell(file + dx / 2, rank + dy / 2)) != 0 ? Error.ELEPHANT_EYE : Error.OK;
                case 'n':
                    if (x * y != 2) return Error.PATTERN;
                    return at(cell(file + dx / 2, rank + dy / 2)) != 0 ? Error.HORSE_LEG : Error.OK;
                case 'r':
                    if (x != 0 && y != 0) return Error.PATTERN;
                    return screens(from, to) == 0 ? Error.OK : Error.BLOCKED;
                case 'c':
                    if (x != 0 && y != 0) return Error.PATTERN;
                    boolean capture = at(to) != 0;
                    if (screens(from, to) == (capture ? 1 : 0)) return Error.OK;
                    return capture ? Error.CANNON_SCREEN : Error.BLOCKED;
                case 'p':
                    return (dx == 0 && dy == (red ? -1 : 1)) ||
                            (x == 1 && dy == 0 && !home(red, rank)) ? Error.OK : Error.PATTERN;
                default:
                    return Error.PATTERN;
            }
        }

        private boolean home(boolean red, int rank) { return red ? rank >= 5 : rank <= 4; }

        private int screens(int from, int to) {
            int step = Integer.signum(to % WIDTH - from % WIDTH) +
                    WIDTH * Integer.signum(to / WIDTH - from / WIDTH);
            int count = 0;
            for (int at = from + step; at != to; at += step) {
                if (pieces[at] != 0) count++;
            }
            return count;
        }
    }

    static final class Game {
        static final class Ply {
            final int from;
            final int to;
            final boolean red;
            final String notation;
            final Position after;
            final int quietPlies;

            Ply(Position before, int from, int to, Position after, int quietPlies) {
                this.from = from;
                this.to = to;
                this.red = before.redTurn;
                this.notation = MoveNotation.format(before, from, to);
                this.after = after;
                this.quietPlies = quietPlies;
            }
        }

        private final List<Ply> moves = new ArrayList<>();
        private final Position initial;
        private final boolean battleLimits;
        private final boolean legacyRepetition;
        private int graceRemaining;
        private boolean restoredLegacyDraw;
        private Position position;
        private Outcome outcome = Outcome.PLAYING;
        private Repetition.Ruling ruling;

        Game(String fen) {
            this(fen, false);
        }

        Game(String fen, boolean battleLimits) {
            this(fen, battleLimits, false);
        }

        Game(String fen, boolean battleLimits, boolean legacyRepetition) {
            this.legacyRepetition = legacyRepetition;
            initial = Position.fromFen(fen);
            this.battleLimits = battleLimits;
            update(initial);
        }

        Position position() { return position; }
        Outcome outcome() { return outcome; }
        Repetition.Ruling ruling() { return ruling; }
        boolean drawWarning() { return graceRemaining() == Repetition.GRACE_PLIES; }
        int graceRemaining() { return outcome == Outcome.PLAYING ? graceRemaining : 0; }

        // An activity saved by the old referee may already have ended on
        // the third occurrence. Preserve that verdict only for this endpoint.
        void restoreDraw(boolean completed) {
            if (completed && outcome == Outcome.PLAYING && ruling != null && ruling.attack == Repetition.Attack.IDLE
                    && Repetition.start(this::positionAt, moves.size(), 2) >= 0) {
                restoredLegacyDraw = true;
                outcome = Outcome.REPETITION;
            }
        }
        boolean legacyRepetition() { return legacyRepetition || restoredLegacyDraw; }

        Position[] searchHistory(int ply) {
            int first = ply;
            while (first > 0 && positionAt(first - 1).at(moveAt(first).to) == 0) first--;
            Position[] positions = new Position[ply - first + 1];
            for (int i = 0; i < positions.length; i++) positions[i] = positionAt(first + i);
            return positions;
        }

        Repetition.Ruling blockedRepetition() {
            Position[] timeline = searchHistory(plyCount());
            Repetition.Ruling blocked = null;
            for (int from = 0; from < CELLS; from++) {
                if (!position.canSelect(from)) continue;
                for (int to : position.destinations(from)) {
                    blocked = Repetition.forbidden(timeline, position.play(from, to));
                    if (blocked == null) return null;
                }
            }
            return blocked;
        }

        void forfeitRepetition(Repetition.Ruling disallowed) {
            ruling = disallowed;
            outcome = Outcome.REPETITION_LOSS;
        }
        int plyCount() { return moves.size(); }
        Ply moveAt(int ply) { return moves.get(ply - 1); }
        Position positionAt(int ply) { return ply == 0 ? initial : moveAt(ply).after; }

        boolean play(int from, int to) {
            return playAt(moves.size(), from, to);
        }

        boolean playAt(int ply, int from, int to) {
            if (ply < 0 || ply > moves.size() || (ply == moves.size() && outcome != Outcome.PLAYING)) {
                return false;
            }
            Position before = positionAt(ply);
            Position next = before.play(from, to);
            if (next == null) return false;
            if (ply < moves.size()) {
                moves.subList(ply, moves.size()).clear();
            }
            int quiet = before.at(to) != 0 ? 0 : ply == 0 ? 1 : moveAt(ply).quietPlies + 1;
            moves.add(new Ply(before, from, to, next, quiet));
            update(next);
            return true;
        }

        private void update(Position next) {
            position = next;
            ruling = null;
            graceRemaining = 0;
            restoredLegacyDraw = false;
            outcome = Outcome.PLAYING;
            if (!next.hasLegalMove()) {
                outcome = next.inCheck(next.redTurn) ? Outcome.CHECKMATE : Outcome.STALEMATE;
                return;
            }
            int twice = Repetition.start(this::positionAt, moves.size(), 1);
            if (twice >= 0) {
                int third = Repetition.start(this::positionAt, moves.size(), 2);
                ruling = Repetition.assess(this::positionAt, third < 0 ? twice : third, moves.size());
                if (third >= 0) {
                    if (ruling.attack != Repetition.Attack.IDLE) {
                        outcome = Outcome.REPETITION_LOSS;
                        return;
                    }
                    if (legacyRepetition || Repetition.repeatedLine(this::positionAt, moves.size(), Repetition.GRACE_PLIES)) {
                        outcome = Outcome.REPETITION;
                        return;
                    }
                    for (int extra = Repetition.GRACE_PLIES - 1; extra >= 0; extra--) {
                        if (Repetition.repeatedLine(this::positionAt, moves.size(), extra)) {
                            graceRemaining = Repetition.GRACE_PLIES - extra;
                            break;
                        }
                    }
                }
            }
            if (battleLimits && plyCount() > 0) {
                if (moveAt(plyCount()).quietPlies >= QUIET_LIMIT) outcome = Outcome.NO_CAPTURE_DRAW;
                else if (plyCount() >= 500) outcome = Outcome.MOVE_LIMIT;
            }
        }
    }
}
