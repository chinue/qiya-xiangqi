package org.qiya.qiya_xiangqi;

import org.junit.Test;

import static org.junit.Assert.*;
import static org.qiya.qiya_xiangqi.Xiangqi.cell;

public class ComputerTacticsTest {
    @Test public void strongerEngineAvoidsThePoisonedPawn() {
        Xiangqi.Position position = Xiangqi.Position.fromFen("3k5/9/pr7/9/9/9/9/R6p1/9/4K4 w");
        Xiangqi.Position poisoned = position.play(cell(0, 7), cell(0, 2));
        assertNotNull(poisoned);
        assertNotNull(poisoned.play(cell(1, 2), cell(0, 2)));
        int[] move = new ComputerPlayer().choose(position, ComputerPlayer.HIGHEST);
        assertNotNull(move);
        assertEquals(cell(0, 7), move[0]);
        for (int from = 0; from < Xiangqi.CELLS; from++) {
            assertNotEquals(Xiangqi.Error.OK, position.play(move[0], move[1]).error(from, move[1]));
        }
    }

    @Test public void strongerEngineFinishesAnAvailableMateInOne() {
        Xiangqi.Position position = Xiangqi.Position.fromFen("4k4/R8/9/9/1R7/9/9/9/9/3K5 w");
        int[] move = new ComputerPlayer().choose(position, ComputerPlayer.HIGHEST);
        assertNotNull(move);
        Xiangqi.Position next = position.play(move[0], move[1]);
        assertNotNull(next);
        assertTrue(next.inCheck(false));
        assertFalse(next.hasLegalMove());
    }

    @Test public void compactMoveGenerationAgreesWithTheRuleValidatorAfterOpeningMoves() {
        Xiangqi.Position position = Xiangqi.Position.fromFen(Xiangqi.INITIAL_FEN)
                .play(cell(7, 7), cell(4, 7))
                .play(cell(7, 0), cell(6, 2));
        for (int from = 0; from < Xiangqi.CELLS; from++) {
            java.util.List<Integer> fast = position.destinations(from);
            for (int to = 0; to < Xiangqi.CELLS; to++) {
                assertEquals(position.error(from, to) == Xiangqi.Error.OK, fast.contains(to));
            }
        }
    }
}
