package org.qiya.qiya_xiangqi;

import org.junit.Test;

import java.util.Collections;
import java.util.Random;

import static org.junit.Assert.*;

public class PracticeSequenceTest {
    @Test public void protectionCaptureAndMateUseVerifiedRoutesAtEveryLevel() {
        BeginnerCourse course = new BeginnerCourse();
        for (BeginnerCourse.Topic topic : new BeginnerCourse.Topic[]{BeginnerCourse.Topic.PROTECTION,
                BeginnerCourse.Topic.SAFE_CAPTURES, BeginnerCourse.Topic.MATES}) {
            for (PracticeGroup group : PracticeGroup.of(course, topic)) {
                for (int limit = 1; limit <= group.maxSteps(); limit++) {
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
                        assertEquals(description, limit, session.used);
                    }
                }
            }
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
}
