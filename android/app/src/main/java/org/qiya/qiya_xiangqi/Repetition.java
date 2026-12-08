package org.qiya.qiya_xiangqi;

import java.util.function.IntFunction;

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

    // A warning uses one completed cycle, a result uses two.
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
