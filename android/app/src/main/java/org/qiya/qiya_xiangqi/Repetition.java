package org.qiya.qiya_xiangqi;

import java.util.function.IntFunction;
import java.util.function.BooleanSupplier;

final class Repetition {
    enum Attack { IDLE, CHASE, CHECK }

    static final class Ruling {
        final Attack attack;
        final boolean offenderRed;
        final boolean bothChecking;

        Ruling(Attack attack, boolean offenderRed, boolean bothChecking) {
            this.attack = attack;
            this.offenderRed = offenderRed;
            this.bothChecking = bothChecking;
        }
    }

    static final int GRACE_PLIES = 4;

    // Match every position in two consecutive cycles and any extra grace plies.
    // Reading only the active line automatically resets this on a deviation or rewind.
    static boolean repeatedLine(IntFunction<Xiangqi.Position> positions, int end, int extra) {
        for (int period = 4; 2 * period + extra <= end; period += 2) {
            int first = end - 2 * period - extra;
            int i = end;
            while (i >= first + period &&
                    positions.apply(i).searchKey == positions.apply(i - period).searchKey) i--;
            if (i < first + period) return true;
        }
        return false;
    }

    static boolean ahead(Xiangqi.Position p) {
        int lead = 0;
        for (int at = 0; at < Xiangqi.CELLS; at++) {
            char piece = p.at(at);
            if (piece != 0) lead += (Xiangqi.isRed(piece) == p.redTurn ? 1 : -1) * TacticalThreats.value(piece);
        }
        return lead >= TacticalThreats.value('N');
    }

    // A new position can still give the opponent a one-move return to the old line.
    private static boolean returnsToHistory(Xiangqi.Position[] history, Xiangqi.Position next, BooleanSupplier stop) {
        for (int i = history.length - 2; i >= 0; i -= 2)
            if (next.searchKey == history[i].searchKey) return true;
        outer: for (int i = history.length - 3; i >= 0; i -= 2) {
            if (stop.getAsBoolean()) return false;
            Xiangqi.Position old = history[i];
            int from = -1, to = -1;
            for (int at = 0; at < Xiangqi.CELLS; at++) {
                if (next.at(at) == old.at(at)) continue;
                if (next.canSelect(at) && old.at(at) == 0 && from < 0) from = at;
                else if (next.at(at) == 0 && old.at(at) != 0 && to < 0) to = at;
                else continue outer;
            }
            if (from < 0 || to < 0 || next.at(from) != old.at(to)) continue;
            Xiangqi.Position reply = next.play(from, to);
            if (reply != null && reply.searchKey == old.searchKey) return true;
        }
        return false;
    }

    // Root preference shared by both engines. Never restrict the referee's legal moves.
    static int[] preferProgress(Xiangqi.Position current, Xiangqi.Position[] history, int[] moves) {
        return preferProgress(current, history, moves, () -> false);
    }

    static int[] preferProgress(Xiangqi.Position current, Xiangqi.Position[] history, int[] moves, BooleanSupplier stop) {
        if (history.length < 3 || moves.length < 2 || !ahead(current) || current.inCheck(current.redTurn)) return moves;
        int[] fresh = new int[moves.length];
        int count = 0;
        for (int move : moves) {
            if (stop.getAsBoolean()) return moves;
            int to = move % Xiangqi.CELLS;
            if (current.at(to) != 0 || !returnsToHistory(history, current.play(move / Xiangqi.CELLS, to), stop))
                fresh[count++] = move;
        }
        if (count == moves.length) return moves;
        // Safety determines whether to avoid loops, never which fresh moves
        // deserve a search. A sacrifice can be the only forced mate.
        for (int i = 0; i < count; i++) {
            if (stop.getAsBoolean()) return moves;
            int to = fresh[i] % Xiangqi.CELLS;
            Xiangqi.Position next = current.play(fresh[i] / Xiangqi.CELLS, to);
            if (safeAlternative(next, current.at(to), stop) && !stop.getAsBoolean())
                return java.util.Arrays.copyOf(fresh, count);
        }
        return moves;
    }

    static boolean safeAlternative(Xiangqi.Position next, char taken, BooleanSupplier stop) {
        if (!next.hasLegalMove()) return true;
        for (int at = 0; at < Xiangqi.CELLS; at++) {
            if (!next.canSelect(at)) continue;
            for (int to : next.candidateSquares(at)) {
                if (stop.getAsBoolean()) return false;
                Xiangqi.Position response = next.play(at, to);
                if (response == null) continue;
                if (!response.hasLegalMove()) return false;
                int gain = TacticalThreats.value(next.at(to)) - TacticalThreats.value(taken);
                if (gain > 0 && PracticeExchange.winningGainOn(response, to, PracticeExchange.MAX_RECAPTURES, stop) < gain) return false;
            }
        }
        return true;
    }

    static int start(IntFunction<Xiangqi.Position> positions, int ply, int matches) {
        long key = positions.apply(ply).searchKey;
        for (int earlier = ply - 2; earlier >= 0; earlier -= 2) {
            if (positions.apply(earlier).searchKey == key && --matches == 0) return earlier;
        }
        return -1;
    }

    static Ruling forbidden(Xiangqi.Position[] history, Xiangqi.Position next) {
        IntFunction<Xiangqi.Position> positions = ply -> ply == history.length ? next : history[ply];
        int first = start(positions, history.length, 2);
        if (first < 0) first = start(positions, history.length, 1);
        if (first < 0) return null;
        Ruling ruling = assess(positions, first, history.length);
        return ruling.attack != Attack.IDLE && ruling.offenderRed != next.redTurn ? ruling : null;
    }

    static Ruling assess(IntFunction<Xiangqi.Position> positions, int first, int last) {
        Attack red = attack(positions, first, last, true);
        Attack black = attack(positions, first, last, false);
        if (red == Attack.CHECK && black == Attack.CHECK) {
            return new Ruling(Attack.CHECK, !positions.apply(last).redTurn, true);
        }
        if (red == black) return new Ruling(Attack.IDLE, false, false);
        return red.ordinal() > black.ordinal() ? new Ruling(red, true, false) : new Ruling(black, false, false);
    }

    private static Attack attack(IntFunction<Xiangqi.Position> positions, int first, int last, boolean red) {
        int move = positions.apply(first).redTurn == red ? first + 1 : first + 2;
        boolean allChecks = true;
        boolean anyCheck = false;
        for (int ply = move; ply <= last; ply += 2) {
            boolean check = positions.apply(ply).inCheck(!red);
            allChecks &= check;
            anyCheck |= check;
        }
        if (allChecks) return Attack.CHECK;
        if (anyCheck) return Attack.IDLE;

        for (int ply = move; ply <= last; ply += 2) {
            Xiangqi.Position before = positions.apply(ply - 1);
            Xiangqi.Position after = positions.apply(ply);
            Xiangqi.Position reply = positions.apply(ply < last ? ply + 1 : first + 1);
            if (!isChase(before, after, reply)) return Attack.IDLE;
        }
        return Attack.CHASE;
    }

    private static boolean isChase(Xiangqi.Position before, Xiangqi.Position after, Xiangqi.Position reply) {
        return TacticalThreats.evadedChase(before, after, reply,
                changedSquare(before, after), changedSquare(after, before),
                changedSquare(after, reply), changedSquare(reply, after));
    }

    // A repeating cycle contains no captures, so each transition has exactly one vacated square.
    private static int changedSquare(Xiangqi.Position before, Xiangqi.Position after) {
        for (int at = 0; at < Xiangqi.CELLS; at++) {
            if (before.at(at) != 0 && after.at(at) == 0) return at;
        }
        throw new IllegalArgumentException("Expected a moving piece in repeated cycle");
    }

    static String name(Attack attack) {
        return attack == Attack.CHECK ? "长将" : "长捉";
    }

    private Repetition() {}
}
