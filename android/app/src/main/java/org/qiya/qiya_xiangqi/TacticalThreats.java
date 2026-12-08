package org.qiya.qiya_xiangqi;

import java.util.BitSet;

final class TacticalThreats {
    private TacticalThreats() {}

    static boolean evadedChase(Xiangqi.Position before, Xiangqi.Position after, Xiangqi.Position reply,
            int mover, int at, int escapedFrom, int escapedTo) {
        Xiangqi.Position ready = after.withTurn(before.redTurn);
        BitSet newTargets = new BitSet(Xiangqi.CELLS);
        BitSet stillThreatened = new BitSet(Xiangqi.CELLS);
        for (int from = 0; from < Xiangqi.CELLS; from++) {
            if (!ready.canSelect(from)) continue;
            char attacker = Character.toLowerCase(ready.at(from));
            if (attacker == 'k' || attacker == 'p') continue;
            int oldFrom = from == at ? mover : from;
            for (int target : ready.candidateSquares(from)) {
                char victim = ready.at(target);
                if (victim == 0 || Xiangqi.isRed(victim) == before.redTurn || Character.toLowerCase(victim) == 'k') continue;
                if (Character.toLowerCase(victim) == 'p' &&
                        (Xiangqi.isRed(victim) ? target / Xiangqi.WIDTH >= 5 : target / Xiangqi.WIDTH < 5)) continue;
                if (!winsMaterial(ready, from, target) || winsMaterial(before, oldFrom, target)) continue;
                newTargets.set(target);
                if (winsMaterial(reply, from, target == escapedFrom ? escapedTo : target)) {
                    stillThreatened.set(target);
                }
            }
        }
        newTargets.andNot(stillThreatened);
        return !newTargets.isEmpty();
    }

    static boolean hasWinningCapture(Xiangqi.Position position, int target) {
        for (int from = 0; from < Xiangqi.CELLS; from++) {
            if (winsMaterial(position, from, target)) return true;
        }
        return false;
    }

    static boolean winsMaterial(Xiangqi.Position ready, int from, int target) {
        if (ready.at(target) == 0 || !ready.followsMovement(from, target)) return false;
        Xiangqi.Position captured = ready.playCandidate(from, target);
        if (captured == null) return false;
        if (value(ready.at(target)) > value(ready.at(from))) return true;
        for (int defender = 0; defender < Xiangqi.CELLS; defender++) {
            if (captured.error(defender, target) == Xiangqi.Error.OK) return false;
        }
        return true;
    }

    static int captureGain(Xiangqi.Position ready, int from, int target) {
        char victim = ready.at(target);
        if (victim == 0) return 0;
        Xiangqi.Position captured = ready.play(from, target);
        if (captured == null) return 0;
        for (int defender = 0; defender < Xiangqi.CELLS; defender++) {
            if (captured.error(defender, target) == Xiangqi.Error.OK) {
                return value(victim) - value(ready.at(from));
            }
        }
        return value(victim);
    }

    static int value(char piece) {
        switch (Character.toLowerCase(piece)) {
            case 'r': return 9;
            case 'n':
            case 'c': return 4;
            case 'a':
            case 'b': return 2;
            case 'p': return 1;
            case 0: return 0;
            default: return 100;
        }
    }
}
