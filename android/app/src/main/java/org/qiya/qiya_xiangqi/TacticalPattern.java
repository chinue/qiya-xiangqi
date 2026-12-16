package org.qiya.qiya_xiangqi;

import java.util.ArrayList;
import java.util.List;

enum TacticalPattern {
    ROOK_FORK("車捉双", 'R'), HORSE_FORK("馬捉双", 'N'), CANNON_FORK("炮捉双", 'C'),
    ELEPHANT_FORK("象捉双", 'B'), ADVISOR_FORK("士捉双", 'A'), PAWN_FORK("兵捉双", 'P'),
    ROOK_CHECK("車抽將", 'R', 'R'), HORSE_CHECK("馬抽將", 'N', 'N'), CANNON_CHECK("炮抽將", 'C', 'C'),
    ROOK_CANNON("車炮抽將", 'R', 'C'), ROOK_HORSE("車馬抽將", 'R', 'N'),
    CANNON_HORSE("炮馬抽將", 'C', 'N');

    final String title;
    final char first, second;

    TacticalPattern(String title, char first) { this(title, first, (char) 0); }

    TacticalPattern(String title, char first, char second) {
        this.title = title;
        this.first = first;
        this.second = second;
    }

    boolean fork() { return second == 0; }
    boolean lineFork() { return this == ROOK_FORK || this == CANNON_FORK; }
    boolean singlePiece() { return fork() || first == second; }

    boolean accepts(Xiangqi.Position before, Xiangqi.Position after, int from, int to) {
        return accepts(before, after, from, to, 0);
    }

    boolean accepts(Xiangqi.Position before, Xiangqi.Position after, int from, int to, int setupCost) {
        char moving = before.at(from);
        if (moving != first && moving != second) return false;
        if (fork()) {
            if (TacticalThreats.hasWinningCapture(after, to)) return false;
            if (lineFork()) {
                List<Integer> fresh = targets(before, after, from, to, true);
                for (int a : fresh) {
                    for (int b : fresh) {
                        if (a >= to || b <= to) continue;
                        if ((a / 9 == to / 9 && b / 9 == to / 9) ||
                                (a % 9 == to % 9 && b % 9 == to % 9)) return true;
                    }
                }
                return false;
            }
            List<Integer> targets = targets(before, after, from, to, false);
            return targets.size() >= 2 && targets.stream()
                    .anyMatch(target -> !TacticalThreats.winsMaterial(before, from, target));
        }
        if (!after.inCheck(false) || !after.hasLegalMove()) return false;
        int firstGain = TacticalThreats.value(before.at(to)) - setupCost;
        if (singlePiece()) return after.givesCheckFrom(to, true) && collects(before, after, from, to, firstGain);
        char partner = moving == first ? second : first;
        for (int at = 0; at < Xiangqi.CELLS; at++) {
            if (after.at(at) != partner) continue;
            if ((after.givesCheckFrom(at, true) && collects(before, after, from, to, firstGain)) ||
                    (after.givesCheckFrom(to, true) && collects(before, after, at, at, firstGain))) return true;
        }
        return false;
    }

    private static List<Integer> targets(Xiangqi.Position before, Xiangqi.Position after,
            int from, int to, boolean onlyNew) {
        Xiangqi.Position red = after.withTurn(true);
        List<Integer> targets = new ArrayList<>();
        for (int target : red.candidateSquares(to)) {
            if (TacticalThreats.winsMaterial(red, to, target) &&
                    (!onlyNew || !TacticalThreats.winsMaterial(before, from, target))) targets.add(target);
        }
        return targets;
    }

    private static boolean directlyAvailable(Xiangqi.Position p, int target) {
        for (int from = 0; from < Xiangqi.CELLS; from++) {
            if (p.canSelect(from) && p.error(from, target) == Xiangqi.Error.OK) return true;
        }
        return false;
    }

    // A black screen in a cannon discovery is part of the check, not its prize.
    // Never exempt a rook or the actual victim (checked independently in collects).
    private boolean cannonScreen(Xiangqi.Position p, int target) {
        if ((this != ROOK_CANNON && this != CANNON_HORSE) ||
                "anc".indexOf(p.at(target)) < 0) return false;
        int king = p.king(false);
        if (target / 9 != king / 9 && target % 9 != king % 9) return false;
        int step = Integer.signum(target - king) * (target / 9 == king / 9 ? 1 : 9);
        boolean screen = false, partner = false;
        for (int at = king + step; at >= 0 && at < Xiangqi.CELLS; at += step) {
            if (Math.abs(step) == 1 && at / 9 != king / 9) break;
            char piece = p.at(at);
            if (piece == 0) continue;
            if (at == target) screen = true;
            else if (!partner && piece == (this == ROOK_CANNON ? 'R' : 'N')) partner = true;
            else return piece == 'C' && screen && partner;
        }
        return false;
    }

    boolean hasShortcut(Xiangqi.Position p) {
        if (fork()) return false;
        for (int target = 0; target < Xiangqi.CELLS; target++) {
            char victim = p.at(target);
            if (victim == 0 || Xiangqi.isRed(victim) || victim == 'k') continue;
            if (directlyAvailable(p, target) && !cannonScreen(p, target)) return true;
        }
        return false;
    }

    private static boolean collects(Xiangqi.Position before, Xiangqi.Position after, int from, int at, int firstGain) {
        for (int target : targets(before, after, from, at, true)) {
            // A check must create the opportunity for the whole side, even if a
            // different red piece could take the victim at an unfavorable price.
            if (directlyAvailable(before, target)) continue;
            boolean forced = true;
            for (int black = 0; black < Xiangqi.CELLS && forced; black++) {
                if (!after.canSelect(black)) continue;
                for (int reply : after.destinations(black)) {
                    Xiangqi.Position next = after.play(black, reply);
                    int victim = black == target ? reply : target;
                    int loss = TacticalThreats.value(after.at(reply));
                    int gain = TacticalThreats.captureGain(next, at, victim);
                    if (gain <= 0 || firstGain + gain <= loss) {
                        forced = false;
                        break;
                    }
                }
            }
            if (forced) return true;
        }
        return false;
    }
}
