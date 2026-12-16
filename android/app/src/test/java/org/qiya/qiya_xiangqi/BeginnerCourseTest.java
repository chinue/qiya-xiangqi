package org.qiya.qiya_xiangqi;

import org.junit.Test;

import java.util.HashSet;
import java.util.Set;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.*;

public class BeginnerCourseTest {
    @Test public void allCoursePositionsHaveLegalAndRelevantSolutions() {
        BeginnerCourse course = new BeginnerCourse();
        int[] counts = {30, 0, 0, 30, 20, 20, 56, 96, 0, 0, 0, 0};
        Set<String> ids = new HashSet<>();
        Set<String> positions = new HashSet<>();
        List<String> failures = new ArrayList<>();
        for (BeginnerCourse.Topic topic : BeginnerCourse.Topic.values()) {
            assertEquals(topic.title, counts[topic.ordinal()], course.group(topic).size());
            for (Lesson lesson : course.group(topic)) {
                Xiangqi.Position position = Xiangqi.Position.fromFen(lesson.fen);
                String context = lesson.id + " " + lesson.fen + " " + lesson.from + "→" + lesson.to;
                if (!ids.add(lesson.id) || !positions.add(lesson.fen)) failures.add("Duplicate: " + context);
                if (lesson.tactic != null && lesson.tactic.hasShortcut(position)) failures.add("Direct capture: " + context);
                if (position.inCheck(false)) failures.add("Black is already in check: " + context);
                if ((topic == BeginnerCourse.Topic.ESCAPES) != position.inCheck(true)) {
                    failures.add("Unexpected red check state: " + context);
                }
                if (!lesson.accepts(position, lesson.from, lesson.to)) {
                    failures.add("Invalid solution: " + context + " " + position.error(lesson.from, lesson.to));
                }
                if (topic == BeginnerCourse.Topic.MATES) {
                    Lesson mirrored = BeginnerCourse.mirrored(lesson);
                    assertNotEquals(context, lesson.fen, mirrored.fen);
                    assertTrue(context, mirrored.accepts(Xiangqi.Position.fromFen(mirrored.fen),
                            mirrored.from, mirrored.to));
                }
            }
        }
        assertTrue(String.join("\n", failures), failures.isEmpty());
    }

    @Test public void tacticalTopicsAreOnlyInTheIntermediateCourse() {
        BeginnerCourse course = new BeginnerCourse();
        assertEquals(List.of(BeginnerCourse.Topic.MOVES, BeginnerCourse.Topic.SAFE_CAPTURES,
                BeginnerCourse.Topic.PROTECTION, BeginnerCourse.Topic.CAPTURES,
                BeginnerCourse.Topic.ESCAPES, BeginnerCourse.Topic.MATES), BeginnerCourse.topics(false));
        assertEquals(List.of(BeginnerCourse.Topic.FORKS, BeginnerCourse.Topic.DISCOVERIES, BeginnerCourse.Topic.FINISHES), BeginnerCourse.topics(true));
        Lesson fork = course.group(BeginnerCourse.Topic.FORKS).get(0);
        assertSame(fork, course.find(fork.id, true));
        assertNull(course.find(fork.id, false));
    }

    @Test public void assessmentDrawsTenAppliedMovesAndFiveMatesFromTwentyQuestions() {
        BeginnerCourse course = new BeginnerCourse();
        Set<String> pool = new HashSet<>();
        assertEquals(15, course.assessment(0).size());
        assertEquals(15, course.assessment(1).size());
        long mates = course.assessment(0).stream().filter(lesson -> lesson.goal == Lesson.Goal.MATE).count();
        assertEquals(5, mates);
        for (int attempt = 0; attempt < 2; attempt++) {
            for (Lesson lesson : course.assessment(attempt)) {
                pool.add(lesson.id);
                assertTrue(lesson.id, lesson.accepts(Xiangqi.Position.fromFen(lesson.fen), lesson.from, lesson.to));
            }
        }
        assertEquals(20, pool.size());
    }

    @Test public void shortGameNeedsTwelveCorrectAnswersAndRejectsConsecutiveFreeLosses() {
        ShortGame game = new ShortGame(0);
        assertFalse(game.qualifies(15, 15));
        game.recordPlayerTurn();
        assertFalse(game.qualifies(11, 15));
        assertTrue(game.qualifies(12, 15));
        Xiangqi.Position exposed = Xiangqi.Position.fromFen("3k5/9/9/r8/9/P8/9/9/9/4K4 b");
        int from = Xiangqi.cell(0, 3);
        int to = Xiangqi.cell(0, 5);
        game.recordReply(exposed, from, to, to);
        assertTrue(game.qualifies(12, 15));
        game.recordPlayerTurn();
        game.recordReply(exposed, from, to, to);
        assertFalse(game.qualifies(15, 15));
    }

    @Test public void shortGameOpeningsCycleThroughBalancedPositions() {
        Set<String> openings = new HashSet<>();
        int fewestMoves = Integer.MAX_VALUE;
        int mostMoves = 0;
        for (int opening = 0; opening < 4; opening++) {
            String fen = new ShortGame(opening).openingFen;
            assertTrue(openings.add(fen));
            assertEquals(fen, new ShortGame(opening + 4).openingFen);
            Xiangqi.Position start = Xiangqi.Position.fromFen(fen);
            assertTrue(start.redTurn);
            for (int square = 0; square < Xiangqi.CELLS; square++) {
                char piece = start.at(square);
                if (piece == 0) continue;
                char opposite = start.at(Xiangqi.CELLS - 1 - square);
                assertEquals(Character.toLowerCase(piece), Character.toLowerCase(opposite));
                assertNotEquals(Xiangqi.isRed(piece), Xiangqi.isRed(opposite));
            }
            for (boolean red : new boolean[]{true, false}) {
                Xiangqi.Position position = start.withTurn(red);
                assertFalse(position.inCheck(red));
                assertNull(PracticeExchange.bestCapture(position));
                int[] legal = HceComputerPlayer.legalMoves(position, new Xiangqi.Position[]{position});
                assertTrue(legal.length > 0);
                for (int move : legal) {
                    assertTrue(position.play(move / Xiangqi.CELLS, move % Xiangqi.CELLS).hasLegalMove());
                }
                fewestMoves = Math.min(fewestMoves, legal.length);
                mostMoves = Math.max(mostMoves, legal.length);
            }
        }
        assertTrue("Similar number of opening choices", mostMoves - fewestMoves <= 8);
    }

    @Test public void shortGameReplyIsStableAndTakesAFreePiece() {
        Xiangqi.Position quiet = Xiangqi.Position.fromFen(new ShortGame(0).openingFen).withTurn(false);
        int[] expected = new ShortGame(0).reply(quiet, -1);
        assertNotNull(expected);
        assertNotNull(quiet.play(expected[0], expected[1]));
        Xiangqi.Position gift = Xiangqi.Position.fromFen("3k5/9/9/r8/9/P8/9/9/9/4K4 b");
        int target = Xiangqi.cell(0, 5);
        for (int trial = 0; trial < 8; trial++) {
            ShortGame game = new ShortGame(trial);
            assertArrayEquals(expected, game.reply(quiet, -1));
            assertArrayEquals(new int[]{Xiangqi.cell(0, 3), target}, game.reply(gift, target));
        }
    }

    @Test public void shortGameTakesOneMoveCheckmateAndStalemate() {
        ShortGame game = new ShortGame(0);
        Xiangqi.Position mate = Xiangqi.Position.fromFen("4k4/R8/3a2R2/9/9/9/9/2p6/9/5K3 w");
        assertArrayEquals(new int[]{Xiangqi.cell(6, 2), Xiangqi.cell(6, 0)}, game.reply(mate, -1));
        Xiangqi.Position trap = Xiangqi.Position.fromFen("4k4/3R5/4P4/4R4/9/9/9/9/9/4K4 w");
        int[] move = game.reply(trap, -1);
        assertNotNull(move);
        Xiangqi.Position won = trap.play(move[0], move[1]);
        assertNotNull(won);
        assertFalse(won.hasLegalMove());
        assertFalse(won.inCheck(won.redTurn));
    }
}
