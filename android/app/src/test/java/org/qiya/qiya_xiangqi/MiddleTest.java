package org.qiya.qiya_xiangqi;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class MiddleTest {
    @Test public void equalTradeIsAnOpportunityAndNotAutomaticallyALoss() {
        Xiangqi.Game game = new Xiangqi.Game("4k4/9/9/2n6/r8/R8/9/9/9/3K5 w");
        assertTrue(game.play(45, 47));
        List<ReviewCoach.Finding> notes = ReviewCoach.inspect(game, true);
        assertEquals(1, notes.size());
        assertEquals("兑子机会", notes.get(0).title());
        assertEquals(0, notes.get(0).ply());
        assertEquals(45, notes.get(0).from());
        assertEquals(36, notes.get(0).to());
    }

    @Test public void everyAlternativeImmediateMateAlsoPasses() {
        int alternatives = 0;
        for (int theme = 0; theme < MiddleMate.NAMES.length; theme++) {
            for (int i = 0; i < MiddleMateLines.DATA[theme].length; i++) {
                MiddleMate mate = MiddleMate.seed(theme, i, false, false);
                int[] hint = mate.openingHint();
                for (int from = 0; from < 90; from++) {
                    if (!mate.opening.canSelect(from)) continue;
                    for (int to : mate.opening.destinations(from)) {
                        if (from == hint[0] && to == hint[1]) continue;
                        boolean wins = !mate.opening.play(from, to).hasLegalMove();
                        if (wins) alternatives++;
                        assertEquals(mate.id, wins, mate.new Session().play(from, to).result == PracticeSequence.Result.SUCCESS);
                    }
                }
            }
        }
        assertTrue(alternatives > 0);
    }

    @Test public void demonstrationsAreLegalMoveByMove() {
        int count = 0;
        for (MiddleStudy.Unit unit : MiddleStudy.Unit.values()) {
            for (MiddleDemo demo : MiddleDemo.examples(unit)) {
                count++;
                Xiangqi.Position p = demo.start();
                assertTrue(demo.title(), p.hasValidPawns());
                assertFalse(demo.title(), p.inCheck(false) || p.inCheck(true));
                for (MiddleDemo.Step step : demo.steps()) {
                    assertTrue(demo.title(), p.hasLegalMove());
                    assertEquals(demo.title() + " " + step.note(), Xiangqi.Error.OK, p.error(step.from(), step.to()));
                    p = p.play(step.from(), step.to());
                }
                if (demo.title().equals("单车借帅") || demo.title().equals("堵塞"))
                    assertFalse(demo.title(), p.hasLegalMove());
            }
        }
        assertEquals(30, count);
    }

    @Test public void newMatesRotateAndReachFullPracticeQuota() {
        BeginnerCourse course = new BeginnerCourse();
        Random random = new Random(94);
        for (PracticeGroup group : PracticeGroup.of(course, BeginnerCourse.Topic.FINISHES)) {
            Set<String> done = new HashSet<>();
            List<String> recent = new ArrayList<>(), ids = new ArrayList<>();
            for (int i = 0; i < 99; i++) {
                MiddleMate mate = MiddleMate.choose(group, i % 2 + 1, done, recent, ids, random);
                assertFalse(mate.id, ids.contains(mate.id));
                assertTrue(mate.id + " " + i, done.add(mate.opening.fen()));
                recent.clear();
                recent.add(mate.opening.fen());
                ids.add(mate.id);
                if (ids.size() > 4) ids.remove(0);
            }
        }
    }

    @Test public void studyQuestionsAndProgressRemainIndependent() {
        MiddleStudy.load();
        int[] sizes = {30, 20, 20, 10, 30, 30, 20, 10};
        Set<String> all = new HashSet<>();
        Map<String,Object> saved = new HashMap<>();
        Random r = new Random(94);
        CourseProgress progress = new CourseProgress(CourseProgressTest.preferences(saved));
        for (MiddleStudy.Unit unit : MiddleStudy.Unit.values()) {
            assertEquals(sizes[unit.ordinal()], unit.cards.size());
            for (MiddleStudy.Card card : unit.cards) {
                assertTrue(all.add(card.id()));
                assertNotEquals(card.answer(), card.other());
                assertNotEquals(card.reason(), card.misconception());
            }
            List<String> history = new ArrayList<>();
            for (int i = 0; i < 10; i++) {
                boolean multi = i % 2 == 1;
                MiddleStudy.Card card = progress.nextCard(unit, multi, r);
                assertFalse(history.contains(card.id()));
                history.add(card.id());
                if (history.size() > 4) history.remove(0);
                progress.studyResult(card, multi, false);
                progress = new CourseProgress(CourseProgressTest.preferences(saved));
                assertTrue(progress.studyMissed(card, multi));
                progress.studyResult(card, multi, true);
                assertFalse(progress.studyMissed(card, multi));
            }
            assertEquals(5, progress.studyCount(unit, true));
            assertEquals(5, progress.studyCount(unit, false));
        }
        assertEquals(170, all.size());
        progress.passMiddle();
        assertTrue(progress.middlePassed());
        assertFalse(progress.passed());
    }

    @Test public void assessmentHasOneOfEachTacticalTheme() {
        BeginnerCourse course = new BeginnerCourse();
        for (int i = 0; i < 20; i++) {
            Set<TacticalPattern> patterns = new HashSet<>();
            for (Lesson lesson : MiddleStudy.assessment(course, i)) {
                assertTrue(patterns.add(lesson.tactic));
                assertTrue(lesson.accepts(Xiangqi.Position.fromFen(lesson.fen), lesson.from, lesson.to));
            }
            assertEquals(12, patterns.size());
        }
        assertTrue(ShortGame.enoughAnswers(10, 12));
        assertFalse(ShortGame.enoughAnswers(9, 12));
        assertEquals("请在限步内完成绝杀。", VoiceCopy.forSynthesis(MiddleMate.seed(0, 0, false, false).instruction));
    }

    @Test public void realReviewFindsMissedMateAndUnprotectedMove() {
        MiddleMate mate = MiddleMate.seed(7, 0, false, false);
        Xiangqi.Game game = new Xiangqi.Game(mate.opening.fen());
        outer: for (int from = 0; from < 90; from++) {
            if (!mate.opening.canSelect(from)) continue;
            for (int to : mate.opening.destinations(from)) {
                if (mate.opening.play(from, to).hasLegalMove()) {
                    assertTrue(game.play(from, to));
                    break outer;
                }
            }
        }
        assertEquals("漏杀", ReviewCoach.inspect(game, true).get(0).title());
        Xiangqi.Game loss = new Xiangqi.Game("4k4/9/9/9/r8/5R3/9/9/9/3K5 w");
        assertTrue(loss.play(50, 41));
        assertTrue(ReviewCoach.inspect(loss, true).stream().anyMatch(note -> note.title().equals("丢子")));
    }

    @Test public void allMateLinesAndMirrorsArePlayableAndRestorable() {
        List<PracticeGroup> groups = PracticeGroup.of(new BeginnerCourse(), BeginnerCourse.Topic.FINISHES);
        assertEquals(10, groups.size());
        for (int t = 0; t < groups.size(); t++) {
            PracticeGroup group = groups.get(t);
            for (int n = 0; n < MiddleMateLines.DATA[t].length; n++) {
                for (int variant = 0; variant < 4; variant++) {
                    MiddleMate mate = MiddleMate.seed(t, n, variant >= 2, variant % 2 == 1);
                    assertTrue(mate.id, mate.valid());
                    ExerciseReview saved = ExerciseReview.sequence(group, mate);
                    PracticeSequence.Session session = ExerciseReview.restore(saved.stored()).openSequence(group).new Session();
                    for (int i = 1; i <= mate.limit; i++) {
                        int[] move = session.hint();
                        assertEquals(mate.id, i == mate.limit ? PracticeSequence.Result.SUCCESS :
                                PracticeSequence.Result.CONTINUE, session.play(move[0], move[1]).result);
                    }
                }
            }
        }
    }
}
