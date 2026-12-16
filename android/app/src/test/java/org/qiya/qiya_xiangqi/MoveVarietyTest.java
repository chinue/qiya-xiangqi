package org.qiya.qiya_xiangqi;

import org.junit.Test;

import java.util.Arrays;
import java.util.Random;

import static org.junit.Assert.*;

public class MoveVarietyTest {
    private static final Random REFLECT = new Random() {
        @Override public boolean nextBoolean() { return true; }
    };

    private static int select(Xiangqi.Position p, int best, int candidate, int gap, int level) {
        int[] choices = {best, candidate};
        Arrays.sort(choices);
        int[] alternate = MoveVariety.canCompare(p, () -> false) ? new int[]{candidate, gap} : null;
        return MoveVariety.select(new Xiangqi.Position[]{p}, choices, best, alternate, level, REFLECT, () -> false);
    }

    @Test public void symmetricOpeningCanVaryButCannotBypassTheAllowedList() {
        Xiangqi.Position start = Xiangqi.Position.fromFen(Xiangqi.INITIAL_FEN);
        int left = 82 * 90 + 65, right = 88 * 90 + 69;
        assertEquals(right, select(start, left, right, 0, 1));
        assertEquals(left, MoveVariety.select(new Xiangqi.Position[]{start}, new int[]{left}, left, null, 1, REFLECT, () -> false));
        assertEquals(left, MoveVariety.select(new Xiangqi.Position[]{start}, new int[]{left,right}, left, null, 1, REFLECT, () -> true));
    }

    @Test public void symmetricBoardDoesNotMakeTheHistorySymmetric() {
        Xiangqi.Position initial = Xiangqi.Position.fromFen(Xiangqi.INITIAL_FEN);
        Xiangqi.Game game = new Xiangqi.Game(initial.play(88, 69).fen(), true);
        int[][] line = {{1,20}, {69,88}, {20,1}, {88,69}};
        for (int i = 0; i < 11; i++) assertTrue(game.play(line[i % 4][0], line[i % 4][1]));
        assertEquals(1, game.graceRemaining());
        assertEquals(initial.searchKey, game.position().searchKey);
        int left = 82 * 90 + 65, right = 88 * 90 + 69;
        Xiangqi.Position[] history = game.searchHistory(11);
        int[] options = {left, right};
        assertEquals(left, MoveVariety.select(history, options, left, null, 1, REFLECT, () -> false));
        // The same move can also arrive via MultiPV without a mirror coin flip.
        assertEquals(left, MoveVariety.select(history, options, left, new int[]{right, 0}, 1,
                new Random() { @Override public boolean nextBoolean() { return false; } }, () -> false));
        assertTrue(game.play(88, 69));
        assertEquals(Xiangqi.Outcome.REPETITION, game.outcome());
        assertTrue(game.playAt(11, 82, 65));
        assertEquals(Xiangqi.Outcome.PLAYING, game.outcome());
    }

    @Test public void exchangeScanStopsWithoutAuthorizingAComparison() {
        Xiangqi.Position initial = Xiangqi.Position.fromFen(Xiangqi.INITIAL_FEN);
        int[] polls = {0};
        assertFalse(MoveVariety.canCompare(initial, () -> ++polls[0] >= 12));
        assertTrue(polls[0] >= 12 && polls[0] <= 14);
        assertTrue(MoveVariety.canCompare(initial, () -> false));
        Xiangqi.Position capture = Xiangqi.Position.fromFen("4k4/9/9/9/r4R3/9/9/9/9/3K5 w");
        assertFalse(MoveVariety.canCompare(capture, () -> false));
    }

    @Test public void quietAlternativeNeedsACloseScoreAndTheGradeMatters() {
        Xiangqi.Position black = Xiangqi.Position.fromFen(Xiangqi.INITIAL_FEN).play(54,45);
        int left = 1 * 90 + 20, right = 7 * 90 + 24;
        assertEquals(right, select(black, left, right, 25, 1));
        assertEquals(left, select(black, left, right, 26, 1));
        assertEquals(left, select(black, left, right, 13, 6));
        assertEquals(right, select(black, left, right, 12, 6));
        assertEquals(left, select(black, left, right, -1, 6));
    }

    @Test public void checksCapturesAndGivingAwayARookKeepTheEngineChoice() {
        Xiangqi.Position p = Xiangqi.Position.fromFen("4k4/9/9/9/r8/5R3/9/9/9/3K5 w");
        int quiet = 50 * 90 + 51, hanging = 50 * 90 + 41;
        assertEquals(quiet, select(p, quiet, hanging, 0, 1));
        int check = 50 * 90 + 49;
        assertTrue(p.play(50,49).inCheck(false));
        assertEquals(check, select(p, check, 50 * 90 + 51, 0, 1));
        Xiangqi.Position capture = Xiangqi.Position.fromFen("4k4/9/9/9/r4R3/9/9/9/9/3K5 w");
        assertEquals(41 * 90 + 36, select(capture, 41 * 90 + 36, 41 * 90 + 42, 0, 1));
        assertEquals(41 * 90 + 42, select(capture, 41 * 90 + 42, 41 * 90 + 43, 0, 1));
    }
}
