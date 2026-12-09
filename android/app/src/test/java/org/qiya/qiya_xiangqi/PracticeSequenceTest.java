package org.qiya.qiya_xiangqi;

import org.junit.Test;

import java.util.Collections;
import java.util.Random;

import static org.junit.Assert.*;

public class PracticeSequenceTest {
    @Test public void capturingTheCheckerCanFinishEarlyWithoutAcceptingQuietEvasions() {
        String fen = "3k5/9/9/9/9/6p2/4rR3/9/9/4K4 w";
        Xiangqi.Position opening = Xiangqi.Position.fromFen(fen);
        Lesson capture = new Lesson("capture-checker", "吃將", 'K', VoiceCopy.START, fen, 59, 58, Lesson.Goal.MOVE);
        PatternExercise exercise = new PatternExercise(opening, capture, 5, -1, -1);
        assertEquals(PracticeSequence.Result.SUCCESS, exercise.new Session().play(59, 58).result);
        Xiangqi.Position quiet = opening.play(85, 86);
        assertNotNull(quiet);
        assertEquals(PracticeSequence.Result.FAILED, exercise.reply(opening, quiet, 85, 86, 5).result);
    }

    @Test public void mateDefenseAvoidsAnImmediateWinEvenWhenTheThemedDistanceTies() {
        Xiangqi.Position board = Xiangqi.Position.fromFen("3c1a3/3k2C2/3r3Nb/9/6b2/4c1B2/9/2n1K4/9/7C1 w");
        MateExercises.Pattern pattern = MateExercises.Pattern.DOUBLE_CANNON;
        MateSequence exercise = new MateSequence(board, 3, pattern, (char) 0, true, "");
        Xiangqi.Position after = board.play(25, 14);
        assertTrue(new MateSequence(after.play(5, 13), 2, pattern, (char) 0, true, "").hasImmediateWin());
        assertFalse(new MateSequence(after.play(49, 13), 2, pattern, (char) 0, true, "").hasImmediateWin());
        PracticeSequence.Session session = exercise.new Session();
        assertEquals(PracticeSequence.Result.CONTINUE, session.play(25, 14).result);
        assertFalse(new MateSequence(session.position, 2, pattern, (char) 0, true, "").hasImmediateWin());
    }

    @Test public void protectionCaptureAndMateUseVerifiedRoutesAtEveryLevel() {
        BeginnerCourse course = new BeginnerCourse();
        for (BeginnerCourse.Topic topic : new BeginnerCourse.Topic[]{BeginnerCourse.Topic.PROTECTION,
                BeginnerCourse.Topic.SAFE_CAPTURES, BeginnerCourse.Topic.MATES}) {
            for (PracticeGroup group : PracticeGroup.of(course, topic)) {
                for (int limit = 1; limit <= 3; limit++) {
                    for (char checker : (group.title.equals("白脸將") ? "RNCP" : "R").toCharArray()) {
                        String description = group.title + " / " + limit + " / " + checker;
                        PracticeSequence puzzle = SequenceExercises.create(group, limit, checker,
                                Collections.emptySet(), "", new Random(16));
                        PracticeSequence.Session session = puzzle.new Session();
                        PracticeSequence.Reply result = null;
                        while (session.used < limit) {
                            int[] hint = session.hint();
                            assertNotNull(description, hint);
                            assertEquals(description, Xiangqi.Error.OK, session.position.error(hint[0], hint[1]));
                            result = session.play(hint[0], hint[1]);
                            if (result.result != PracticeSequence.Result.CONTINUE) break;
                        }
                        assertNotNull(description, result);
                        assertEquals(description, PracticeSequence.Result.SUCCESS, result.result);
                        if (limit == 1) assertEquals(description, 1, session.used);
                        else assertTrue(description, session.used >= 2 && session.used <= limit);
                        if (puzzle instanceof MateSequence mate && limit > 1) {
                            assertFalse(description, mate.canFinish(mate.opening, 1));
                            assertTrue(description, session.used <= mate.limit);
                        }
                    }
                }
            }
        }
    }

    @Test public void tacticsAndEscapesHaveReplayableTwoStepQuestions() {
        BeginnerCourse course = new BeginnerCourse();
        for (BeginnerCourse.Topic topic : new BeginnerCourse.Topic[]{BeginnerCourse.Topic.ESCAPES,
                BeginnerCourse.Topic.FORKS, BeginnerCourse.Topic.DISCOVERIES}) {
            for (PracticeGroup group : PracticeGroup.of(course, topic)) {
                PracticeSequence puzzle = SequenceExercises.create(group, 2, 'R', Collections.emptySet(), "", new Random(21));
                ExerciseReview saved = ExerciseReview.sequence(group, puzzle);
                PracticeSequence restored = ExerciseReview.restore(saved.stored()).openSequence(group);
                assertEquals(saved, ExerciseReview.sequence(group, restored));
                PracticeSequence.Session session = restored.new Session();
                int[] first = session.hint();
                assertNotNull(group.title, first);
                assertEquals(group.title, PracticeSequence.Result.CONTINUE, session.play(first[0], first[1]).result);
                assertTrue(group.title, session.replyFrom >= 0);
                int[] second = session.hint();
                assertNotNull(group.title, second);
                assertEquals(group.title, PracticeSequence.Result.SUCCESS, session.play(second[0], second[1]).result);
            }
        }
    }

    @Test public void longerTacticsAndEscapesCanBeReplayedFromReview() {
        BeginnerCourse course = new BeginnerCourse();
        for (BeginnerCourse.Topic topic : new BeginnerCourse.Topic[]{BeginnerCourse.Topic.ESCAPES,
                BeginnerCourse.Topic.FORKS, BeginnerCourse.Topic.DISCOVERIES}) {
            PracticeGroup group = PracticeGroup.of(course, topic).get(0);
            PatternExercise puzzle = (PatternExercise) SequenceExercises.create(group, 5, 'R',
                    Collections.emptySet(), "", new Random(19));
            assertEquals(group.title, 5, puzzle.limit);
            ExerciseReview saved = ExerciseReview.sequence(group, puzzle);
            ExerciseReview review = ExerciseReview.restore(saved.stored());
            PracticeSequence.Session session = review.openSequence(group).new Session();
            PracticeSequence.Reply answer;
            do {
                int[] move = session.hint();
                assertNotNull(group.title, move);
                answer = session.play(move[0], move[1]);
                if (topic == BeginnerCourse.Topic.ESCAPES && answer.result == PracticeSequence.Result.CONTINUE) {
                    assertTrue(session.position.inCheck(true));
                }
            } while (!session.finished);
            assertEquals(group.title, PracticeSequence.Result.SUCCESS, answer.result);
            assertTrue(group.title, session.used <= 5);
        }
    }

    @Test public void aProtectedCaptureTriggersALegalRecaptureAndFailure() {
        Xiangqi.Position initial = Xiangqi.Position.fromFen("3k5/9/9/9/p8/1r7/9/Rp7/9/4K4 w");
        TargetExercise puzzle = new TargetExercise(initial, 1, 63, 36, -1, null);
        PracticeSequence.Session session = puzzle.new Session();
        assertEquals(PracticeSequence.Result.FAILED, session.play(63, 64).result);
        assertEquals('r', session.position.at(64));
        assertEquals(46, session.replyFrom);
    }

    @Test public void theScheduledAttackerTakesTheUndefendedPieceAtTheDeadline() {
        Xiangqi.Position initial = Xiangqi.Position.fromFen("3k5/9/2r6/9/P1N6/9/9/9/9/4K4 w");
        TargetExercise puzzle = new TargetExercise(initial, 1, 36, 37, 38, new int[]{20});
        PracticeSequence.Session session = puzzle.new Session();
        assertEquals(PracticeSequence.Result.FAILED, session.play(36, 27).result);
        assertEquals('r', session.position.at(38));
        assertEquals(20, session.replyFrom);
    }

    @Test public void protectionAcceptsDifferentSafeSquaresAndFinishesEarly() {
        Xiangqi.Position initial = Xiangqi.Position.fromFen("3k5/9/9/9/9/4N3r/9/2R6/9/5K3 w");
        TargetExercise puzzle = new TargetExercise(initial, 3, 65, 67, 49, new int[]{53, 44, 35});
        assertEquals(-1, puzzle.goal);
        assertEquals("保护好可能被吃的棋子。", VoiceCopy.forSynthesis(puzzle.instruction));
        assertEquals(PracticeSequence.Result.SUCCESS, puzzle.new Session().play(65, 67).result);
        assertEquals(PracticeSequence.Result.SUCCESS, puzzle.new Session().play(65, 47).result);
        PracticeSequence.Session missed = puzzle.new Session();
        assertEquals(PracticeSequence.Result.FAILED, missed.play(65, 56).result);
        assertEquals('r', missed.position.at(49));
    }

    @Test public void blockingTheScheduledAttackerDoesNotIgnoreAnotherCapture() {
        Xiangqi.Position initial = Xiangqi.Position.fromFen("3k5/4r4/9/9/9/4N2Pr/9/R8/9/5K3 w");
        TargetExercise puzzle = new TargetExercise(initial, 1, 63, -1, 49, new int[]{53});
        PracticeSequence.Session session = puzzle.new Session();
        assertEquals(PracticeSequence.Result.FAILED, session.play(63, 64).result);
        assertEquals(13, session.replyFrom);
        assertEquals('r', session.position.at(49));
    }

    @Test public void cannonPreparationMayCaptureAndDoubleRookCanKeepChecking() {
        BeginnerCourse course = new BeginnerCourse();
        for (int groupNumber = 0; groupNumber <= 1; groupNumber++) {
            PracticeGroup group = PracticeGroup.of(course, BeginnerCourse.Topic.MATES).get(groupNumber);
            boolean witnessed = false;
            Random random = new Random(17);
            for (int attempt = 0; attempt < 18 && !witnessed; attempt++) {
                MateSequence puzzle = (MateSequence) SequenceExercises.create(group, 3, 'R',
                        Collections.emptySet(), "", random);
                int[] move = puzzle.hint(puzzle.opening, -1, 0);
                witnessed = groupNumber == 0 ? puzzle.opening.at(move[1]) != 0 : puzzle.continuous;
            }
            assertTrue(group.title, witnessed);
        }
    }

    @Test public void eachCannonGuideReconstructsAnExactForcedMate() {
        for (int steps = 2; steps <= 3; steps++) {
            for (MateSequence puzzle : SequenceExercises.cannonGuidePuzzles(steps)) {
                assertFalse(puzzle.opening.inCheck(true));
                assertFalse(puzzle.opening.inCheck(false));
                assertFalse(puzzle.opening.fen(), puzzle.canFinish(puzzle.opening, steps - 1));
                assertTrue(puzzle.opening.fen(), puzzle.canFinish(puzzle.opening, steps));
            }
        }
    }

    @Test public void everyMatePatternCanGenerateVerifiedFourAndFiveMoveLessons() {
        for (PracticeGroup group : PracticeGroup.of(new BeginnerCourse(), BeginnerCourse.Topic.MATES)) {
            char[] checkers = group.title.equals("白脸將") ? "RNCP".toCharArray() : new char[]{0};
            for (char checker : checkers) {
                for (int steps = 4; steps <= 5; steps++) {
                    MateSequence mate = (MateSequence) SequenceExercises.create(group, steps, checker,
                            Collections.emptySet(), "", new Random(737));
                    assertEquals(group.title, steps, mate.limit);
                    assertFalse(group.title, mate.hasImmediateWin());
                    assertFalse(group.title, mate.canFinish(mate.opening, steps - 1));
                    assertTrue(group.title, mate.canFinish(mate.opening, steps));
                }
            }
        }
    }

    @Test public void matePracticeAcceptsAnAlternativeMateAndAllowsQuietPreparations() {
        Xiangqi.Position position = Xiangqi.Position.fromFen("4k4/R8/9/9/1R7/9/9/9/9/3K5 w");
        MateSequence exercise = new MateSequence(position, 3, MateExercises.Pattern.DOUBLE_CANNON, (char) 0, true, "");
        int from = Xiangqi.cell(1, 4), to = Xiangqi.cell(1, 0);
        assertFalse(exercise.isMate(position.play(from, to)));
        assertEquals(PracticeSequence.Result.SUCCESS, exercise.new Session().play(from, to).result);
        assertNotNull(exercise.new Session().hint());

        Xiangqi.Position stalemate = Xiangqi.Position.fromFen("4k4/9/4PR3/3R5/9/9/9/9/9/4K4 w");
        MateSequence trap = new MateSequence(stalemate, 1, MateExercises.Pattern.DOUBLE_ROOK, (char) 0, false, "");
        assertFalse(stalemate.play(Xiangqi.cell(3, 3), Xiangqi.cell(3, 2)).inCheck(false));
        assertEquals(PracticeSequence.Result.SUCCESS, trap.new Session().play(Xiangqi.cell(3, 3), Xiangqi.cell(3, 2)).result);

        Xiangqi.Position opening = Xiangqi.Position.fromFen(Xiangqi.INITIAL_FEN);
        MateSequence quiet = new MateSequence(opening, 2, MateExercises.Pattern.DOUBLE_ROOK, (char) 0, true, "");
        PracticeSequence.Session play = quiet.new Session();
        int pawn = Xiangqi.cell(2, 6), advance = Xiangqi.cell(2, 5);
        assertFalse(opening.play(pawn, advance).inCheck(false));
        assertEquals(PracticeSequence.Result.CONTINUE, play.play(pawn, advance).result);
        assertTrue(play.replyFrom >= 0);
        assertEquals(PracticeSequence.Result.FAILED, play.play(advance, Xiangqi.cell(2, 4)).result);
    }
}
