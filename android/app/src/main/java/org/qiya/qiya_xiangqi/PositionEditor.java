package org.qiya.qiya_xiangqi;

import java.util.Arrays;

final class PositionEditor {
    static final String TRAY = "RNBACPrnbacp";
    private final char[] pieces = new char[Xiangqi.CELLS];
    boolean redTurn = true;

    PositionEditor() { clear(); }

    void clear() {
        Arrays.fill(pieces, (char) 0);
        redTurn = true;
        pieces[Xiangqi.cell(3, 0)] = 'k';
        pieces[Xiangqi.cell(4, 9)] = 'K';
    }

    // Check the draft before replacing the user's board. The side to move
    // may still need adjustment, so defer check/turn validation until save.
    static PositionEditor fromRecognition(String fen) {
        if (fen == null) return null;
        Xiangqi.Position board = Xiangqi.Position.fromFen(fen);
        return board.hasValidPawns() ? new PositionEditor(board) : null;
    }

    PositionEditor(String fen) { this(Xiangqi.Position.fromFen(fen)); }

    PositionEditor(Xiangqi.Position board) { load(board); }

    void standardOpening() { load(Xiangqi.Position.fromFen(Xiangqi.INITIAL_FEN)); }

    private void load(Xiangqi.Position board) {
        for (int at = 0; at < pieces.length; at++) pieces[at] = board.at(at);
        redTurn = board.redTurn;
    }

    Xiangqi.Position position() { return Xiangqi.Position.fromBoard(pieces, redTurn); }

    int remaining(char piece) {
        int left = Character.toLowerCase(piece) == 'p' ? 5 : 2;
        for (char placed : pieces) if (placed == piece) left--;
        return left;
    }

    boolean put(char piece, int to) {
        if (TRAY.indexOf(piece) < 0 || remaining(piece) <= 0 || !Xiangqi.inBoard(to)) return false;
        if (Character.toLowerCase(pieces[to]) == 'k') return false;
        if (!allowed(piece, to)) return false;
        char previous = pieces[to];
        pieces[to] = piece;
        if (position().hasValidPawns()) return true;
        pieces[to] = previous;
        return false;
    }

    boolean move(int from, int to) {
        if (!Xiangqi.inBoard(from) || !Xiangqi.inBoard(to) || from == to || pieces[from] == 0) return false;
        if (Character.toLowerCase(pieces[to]) == 'k' || !allowed(pieces[from], to)) return false;
        char moving = pieces[from];
        char previous = pieces[to];
        pieces[to] = moving;
        pieces[from] = 0;
        if (position().hasValidPawns()) return true;
        pieces[from] = moving;
        pieces[to] = previous;
        return false;
    }

    boolean remove(int at) {
        if (!Xiangqi.inBoard(at) || pieces[at] == 0 || Character.toLowerCase(pieces[at]) == 'k') return false;
        pieces[at] = 0;
        return true;
    }

    static boolean allowed(char piece, int to) {
        int file = to % Xiangqi.WIDTH;
        int rank = to / Xiangqi.WIDTH;
        boolean red = Xiangqi.isRed(piece);
        int homeRank = red ? Xiangqi.HEIGHT - 1 - rank : rank;
        switch (Character.toLowerCase(piece)) {
            case 'k':
                return file >= 3 && file <= 5 && homeRank <= 2;
            case 'a':
                return (homeRank == 1 && file == 4) ||
                        ((homeRank == 0 || homeRank == 2) && (file == 3 || file == 5));
            case 'b':
                return (homeRank == 0 || homeRank == 4) && (file == 2 || file == 6) ||
                        homeRank == 2 && (file == 0 || file == 4 || file == 8);
            case 'p':
                return Xiangqi.pawnCanOccupy(piece, to);
            default:
                return true;
        }
    }

    String warning() {
        Xiangqi.Position board = position();
        for (char piece : TRAY.toCharArray()) {
            if (remaining(piece) < 0) return "棋子数量过多，请移回棋盒。";
        }
        for (int at = 0; at < pieces.length; at++) {
            if (pieces[at] != 0 && !allowed(pieces[at], at)) return "请检查棋子的位置。";
        }
        if (!board.hasValidPawns()) return "请检查兵卒的位置。";
        if (board.inCheck(!redTurn)) return "请检查将帅照面，或切换先走的一方。";
        return null;
    }
}
