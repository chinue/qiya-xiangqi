package org.qiya.qiya_xiangqi;

import java.util.Arrays;
import java.util.Random;
import java.util.function.BooleanSupplier;

/** Vary only the move actually played in an automatic computer match. */
final class MoveVariety {
    private MoveVariety() {}

    static boolean canCompare(Xiangqi.Position position, BooleanSupplier stop) {
        return !stop.getAsBoolean() && !position.inCheck(position.redTurn)
                && PracticeExchange.bestCapture(position, stop) == null && !stop.getAsBoolean();
    }

    // A non-null alternate is only requested after canCompare succeeds.
    static int select(Xiangqi.Position[] timeline, int[] preferred, int best, int[] alternate,
                      int level, Random random, BooleanSupplier stop) {
        Xiangqi.Position position = timeline[timeline.length - 1];
        int from = best / 90, to = best % 90;
        if (position.inCheck(position.redTurn) || position.at(to) != 0 || stop.getAsBoolean()) return best;
        Xiangqi.Position next = position.play(from, to);
        if (next == null || next.inCheck(next.redTurn) || !next.hasLegalMove() || seen(timeline, next)) return best;
        // A symmetric board can have an asymmetric repetition history.
        int reflected = reflect(from) * 90 + reflect(to);
        if (reflected != best && Arrays.binarySearch(preferred, reflected) >= 0 &&
                symmetric(position) && random.nextBoolean()) {
            Xiangqi.Position mirror = position.play(reflect(from), reflect(to));
            if (mirror != null && !seen(timeline, mirror) && !stop.getAsBoolean()) return reflected;
        }
        if (alternate == null || alternate[0] < 0 || alternate[1] < 0 ||
                alternate[1] > (level < 6 ? 25 : 12) ||
                Arrays.binarySearch(preferred, alternate[0]) < 0 || stop.getAsBoolean()) return best;
        int target = alternate[0] % 90;
        if (position.at(target) != 0) return best;
        Xiangqi.Position other = position.play(alternate[0] / 90, target);
        if (other == null || other.inCheck(other.redTurn) || !other.hasLegalMove() || seen(timeline, other)) return best;
        // Avoid conceding material or allowing a one-move mate/stalemate.
        if (!Repetition.safeAlternative(other, (char) 0, stop) || stop.getAsBoolean()) return best;
        return alternate[0];
    }

    private static boolean seen(Xiangqi.Position[] timeline, Xiangqi.Position next) {
        for (int i = timeline.length - 2; i >= 0; i -= 2)
            if (timeline[i].searchKey == next.searchKey) return true;
        return false;
    }

    private static int reflect(int cell) { return cell + 8 - 2 * (cell % 9); }

    private static boolean symmetric(Xiangqi.Position p) {
        for (int i = 0; i < 90; i++) if (p.at(i) != p.at(reflect(i))) return false;
        return true;
    }
}
