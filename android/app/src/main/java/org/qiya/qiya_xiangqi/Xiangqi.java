package org.qiya.qiya_xiangqi;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class Xiangqi {
    static final int WIDTH = 9;
    static final int HEIGHT = 10;
    static final int CELLS = WIDTH * HEIGHT;
    static final String INITIAL_FEN =
            "rnbakabnr/9/1c5c1/p1p1p1p1p/9/9/P1P1P1P1P/1C5C1/9/RNBAKABNR w";

    enum Error { OK, UNAVAILABLE, OCCUPIED, PATTERN, BLOCKED, HORSE_LEG,
        ELEPHANT_EYE, CANNON_SCREEN, KING_EXPOSED }
    enum Outcome { PLAYING, CHECKMATE, STALEMATE, REPETITION }

    static int cell(int file, int rank) { return rank * WIDTH + file; }
    static boolean inBoard(int at) { return at >= 0 && at < CELLS; }
    static boolean isRed(char piece) { return Character.isUpperCase(piece); }

    static final class Position {
        private final char[] pieces;
        final boolean redTurn;

        private Position(char[] pieces, boolean redTurn) {
            this.pieces = pieces;
            this.redTurn = redTurn;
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

        boolean canSelect(int cell) {
            return inBoard(cell) && at(cell) != 0 && isRed(at(cell)) == redTurn;
        }

        int king(boolean red) {
            char king = red ? 'K' : 'k';
            for (int at = 0; at < CELLS; at++) {
                if (pieces[at] == king) return at;
            }
            throw new IllegalStateException("Missing general");
        }

        boolean inCheck(boolean red) {
            int king = king(red);
            for (int from = 0; from < CELLS; from++) {
                char piece = pieces[from];
                if (piece != 0 && isRed(piece) != red && pattern(piece, from, king, true) == Error.OK) {
                    return true;
                }
            }
            return false;
        }

        Error error(int from, int to) {
            if (!canSelect(from) || !inBoard(to) || from == to) return Error.UNAVAILABLE;
            char target = at(to);
            if (target != 0 && (isRed(target) == redTurn || Character.toLowerCase(target) == 'k')) {
                return Error.OCCUPIED;
            }
            Error error = pattern(at(from), from, to, false);
            if (error != Error.OK) return error;
            return after(from, to).inCheck(redTurn) ? Error.KING_EXPOSED : Error.OK;
        }

        Position play(int from, int to) {
            return error(from, to) == Error.OK ? after(from, to) : null;
        }

        List<Integer> destinations(int from) {
            List<Integer> moves = new ArrayList<>();
            if (!canSelect(from)) return moves;
            for (int to = 0; to < CELLS; to++) {
                if (error(from, to) == Error.OK) moves.add(to);
            }
            return moves;
        }

        boolean hasLegalMove() {
            for (int from = 0; from < CELLS; from++) {
                if (!canSelect(from)) continue;
                for (int to = 0; to < CELLS; to++) {
                    if (error(from, to) == Error.OK) return true;
                }
            }
            return false;
        }

        private Position after(int from, int to) {
            char[] next = pieces.clone();
            next[to] = next[from];
            next[from] = 0;
            return new Position(next, !redTurn);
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
        private final Map<String, Integer> repetitions = new HashMap<>();
        private Position position;
        private Outcome outcome = Outcome.PLAYING;

        Game(String fen) {
            update(Position.fromFen(fen));
        }

        Position position() { return position; }
        Outcome outcome() { return outcome; }

        boolean play(int from, int to) {
            if (outcome != Outcome.PLAYING) return false;
            Position next = position.play(from, to);
            if (next == null) return false;
            update(next);
            return true;
        }

        private void update(Position next) {
            position = next;
            int count = repetitions.merge(next.fen(), 1, Integer::sum);
            if (!next.hasLegalMove()) {
                outcome = next.inCheck(next.redTurn) ? Outcome.CHECKMATE : Outcome.STALEMATE;
            } else if (count >= 3) {
                outcome = Outcome.REPETITION;
            }
        }
    }
}
