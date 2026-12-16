package org.qiya.qiya_xiangqi;

import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class AdvancedTest {
    private AdvancedExam.State recreate(AdvancedExam.State state) {
        AdvancedExam.State restored = AdvancedExam.State.restore(state.save());
        assertEquals(state, restored);
        return restored;
    }

    @Test public void restoreAnswersBeforeMovingOnAndDoNotGradeTwice() {
        AdvancedExam.State state = AdvancedExam.State.question(2, 0, 0, false);
        for (int index = 0; index < 10; index++) {
            assertEquals(index, recreate(state).index());
            boolean right = index != 3;
            state = recreate(state.grade(right));
            assertEquals(index, state.index());
            assertEquals(right ? AdvancedExam.Stage.CORRECT : AdvancedExam.Stage.WRONG, state.stage());
            assertThrows(IllegalStateException.class, () -> AdvancedExam.State.question(0, 0, 0, true)
                    .grade(true).grade(true));
            state = recreate(state.next());
        }
        assertEquals(9, state.score());
        assertEquals(AdvancedExam.Stage.REFLECTION, state.stage());
        state = recreate(state.check(0, true).check(2, true));
        assertEquals(5, state.checks());
        assertThrows(IllegalStateException.class, state::complete);
        state = recreate(state.check(1, true).check(2, false));
        assertEquals(3, state.checks());
        assertEquals(AdvancedExam.Stage.COMPLETE, recreate(state.check(2, true).complete()).stage());
    }

    @Test public void retryResultRemainsARetryAndLegacyMaskedStateStillRestores() {
        AdvancedExam.State retry = AdvancedExam.State.restore(new int[]{6, 2, -1, 1});
        assertEquals(AdvancedExam.Stage.MASKED, retry.stage());
        for (boolean correct : new boolean[]{true, false}) {
            AdvancedExam.State result = recreate(retry.grade(correct));
            assertEquals(-1, result.score());
            assertThrows(IllegalStateException.class, result::next);
        }
        assertEquals(AdvancedExam.Stage.REFLECTION, AdvancedExam.State.restore(new int[]{0,10,9,0}).stage());
        assertNull(AdvancedExam.State.restore(new int[]{0,11,9,0}));
    }

    private PracticeGroup group(int theme) {
        return PracticeGroup.of(new BeginnerCourse(), AdvancedLines.TOPICS[theme]).stream()
                .filter(g -> g.iconPiece - '0' == theme).findFirst().orElseThrow();
    }

    @Test public void linesMirrorsAndShorterLimitsHaveForcingReplies() {
        for (int t = 0; t < AdvancedData.LINES.length; t++) {
            PracticeGroup group = group(t);
            for (int i = 0; i < AdvancedData.LINES[t].length; i++) {
                for (int depth = 1; depth <= 5; depth++) for (boolean flip : new boolean[]{false, true}) {
                    MiddleMate mate = AdvancedLines.seed(t, i, depth, flip);
                    assertTrue(mate.id + " depth " + depth, mate.valid());
                    assertTrue(mate.limit <= depth);
                    if (!flip && mate.limit > 1)
                        assertFalse(mate.id + " shorter checking line", mate.canFinish(mate.opening, mate.limit - 1));
                    ExerciseReview saved = ExerciseReview.sequence(group, mate);
                    PracticeSequence.Session play = ExerciseReview.restore(saved.stored()).openSequence(group).new Session();
                    for (int j = 1; j <= mate.limit; j++) {
                        int[] hint = play.hint();
                        assertNotNull(mate.id, hint);
                        assertEquals(mate.id, j == mate.limit ? PracticeSequence.Result.SUCCESS :
                                PracticeSequence.Result.CONTINUE, play.play(hint[0], hint[1]).result);
                    }
                }
            }
        }
    }

    @Test public void progressAndReviewsAreSeparateAcrossLevels() {
        MiddleStudy.load();
        Map<String,Object> saved = new HashMap<>();
        CourseProgress progress = new CourseProgress(CourseProgressTest.preferences(saved));
        BeginnerCourse course = new BeginnerCourse();
        assertFalse(progress.canEnterAdvanced(course));
        for (BeginnerCourse.Topic topic : BeginnerCourse.Topic.values()) {
            if (topic.advanced()) {
                assertFalse(BeginnerCourse.topics(false).contains(topic));
                assertFalse(BeginnerCourse.topics(true).contains(topic));
            }
        }
        progress.passMiddle();
        assertTrue(progress.canEnterAdvanced(course));
        Random random = new Random(95);
        for (int t = 0; t < 5; t++) {
            PracticeGroup group = group(t);
            Set<String> solved = new HashSet<>();
            for (int i = 0; i < 99; i++) {
                List<String> recent = progress.recentTemplates(group);
                MiddleMate mate = AdvancedLines.choose(group, i % 2 == 0 ? 1 : 5, solved, List.of(), recent, random);
                assertFalse(recent.contains(mate.id));
                assertTrue(mate.id + " " + i, solved.add(mate.opening.fen()));
                progress.rememberTemplate(group, mate.id);
            }
        }
    }

    @Test public void defenderCanRefuteIncorrectAttacks() {
        for (int theme = 0; theme < 5; theme++) {
            boolean refuted = false;
            for (int index = 0; index < 10 && !refuted; index++) {
                MiddleMate mate = AdvancedLines.seed(theme, index, 2, false);
                for (int from = 0; from < 90 && !refuted; from++) {
                    if (!mate.opening.canSelect(from)) continue;
                    for (int to : mate.opening.destinations(from)) {
                        Xiangqi.Position check = mate.opening.play(from, to);
                        if (!check.inCheck(false) || !check.hasLegalMove()) continue;
                        PracticeSequence.Session session = mate.new Session();
                        PracticeSequence.Reply reply = session.play(from, to);
                        if (reply.result == PracticeSequence.Result.CONTINUE) {
                            assertNotNull(check.play(reply.from, reply.to));
                            if (session.hint() == null) {
                                refuted = true;
                                break;
                            }
                        }
                    }
                }
            }
            assertTrue("Expected a refutable check for theme " + theme, refuted);
        }
    }

    @Test public void tenExamQuestionsContainLegalBoardsAndDistinctChoices() {
        for (int attempt = 0; attempt < 80; attempt++) for (int i = 0; i < 10; i++) {
            AdvancedExam.Question item = AdvancedExam.question(attempt, i);
            assertNotEquals(item.correct(), item.other());
            assertNotNull(item.board().play(item.from(), item.to()));
            assertFalse(item.masked().inCheck(true) || item.masked().inCheck(false));
            assertEquals(0, item.masked().at(item.hidden()));
            assertNotEquals(0, item.board().at(item.hidden()));
        }
    }
}
