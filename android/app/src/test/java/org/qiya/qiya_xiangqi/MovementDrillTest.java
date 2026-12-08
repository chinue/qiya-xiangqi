package org.qiya.qiya_xiangqi;

import org.junit.Test;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;

import static org.junit.Assert.*;

public class MovementDrillTest {
    @Test public void everyPieceHasMultiStepTravelAndCaptureRoutes() {
        for (MovementDrill drill : MovementDrill.values()) {
            for (boolean capture : new boolean[]{false, true}) {
                RoutePuzzle puzzle = RoutePuzzle.generate(drill.piece, capture, 3, new Random(23));
                assertTrue(drill.title, puzzle.canForce(puzzle.start, puzzle.defender, 3));
                assertTrue(drill.title, puzzle.forcedSteps(puzzle.start, puzzle.defender, 3) >= 2);
            }
        }
    }

    @Test public void aFreshRouteAvoidsThePreviousBoardAndSolvedBoards() {
        Set<String> solved = new HashSet<>();
        String previous = "";
        for (int index = 0; index < 8; index++) {
            RoutePuzzle puzzle = RoutePuzzle.generate('R', false, 1, new Random(42), previous, solved);
            String fen = puzzle.position(puzzle.start, puzzle.defender, true).fen();
            assertNotEquals(previous, fen);
            assertTrue(solved.add(fen));
            assertTrue(puzzle.canForce(puzzle.start, puzzle.defender, 1));
            previous = fen;
        }
    }
}
