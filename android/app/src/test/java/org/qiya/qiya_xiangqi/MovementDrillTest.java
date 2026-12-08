package org.qiya.qiya_xiangqi;

import org.junit.Test;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;

import static org.junit.Assert.*;

public class MovementDrillTest {
    @Test public void guidedDrillsOfferDistinctSolvableBoardsBeyondTheirDefaultQuota() {
        BeginnerCourse course = new BeginnerCourse();
        for (MovementDrill drill : MovementDrill.values()) {
            if (drill.hasRouteOptions()) continue;
            Set<String> solved = new HashSet<>();
            String previous = "";
            for (int index = 0; index < CourseProgress.MAX_DRILL_TARGET; index++) {
                Lesson exercise = drill.generateGuided(course, solved, previous, new Random(42));
                assertNotEquals(drill.title, previous, exercise.fen);
                assertTrue(drill.title, solved.add(exercise.fen));
                Xiangqi.Position position = Xiangqi.Position.fromFen(exercise.fen);
                assertEquals(drill.piece, position.at(exercise.from));
                assertTrue(drill.title, exercise.accepts(position, exercise.from, exercise.to));
                previous = exercise.fen;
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
