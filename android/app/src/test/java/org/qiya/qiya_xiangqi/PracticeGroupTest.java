package org.qiya.qiya_xiangqi;

import org.junit.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.Assert.*;

public class PracticeGroupTest {
    @Test public void repeatedTitlesAppearOnceAndKeepAllOriginalQuestions() {
        BeginnerCourse course = new BeginnerCourse();
        assertGroups(course, BeginnerCourse.Topic.CAPTURES, 6, 30);
        assertGroups(course, BeginnerCourse.Topic.ESCAPES, 4, 20);
        assertGroups(course, BeginnerCourse.Topic.MATES, 3, 20);
        assertGroups(course, BeginnerCourse.Topic.FORKS, 6, 36);
        assertGroups(course, BeginnerCourse.Topic.DISCOVERIES, 6, 34);
        PracticeGroup rooks = PracticeGroup.of(course, BeginnerCourse.Topic.CAPTURES).get(0);
        assertEquals("車走直", rooks.title);
        assertEquals(5, rooks.templates.size());
    }

    @Test public void eachGroupGeneratesFreshSolvableLayoutsUpToTheParentQuotaLimit() {
        BeginnerCourse course = new BeginnerCourse();
        for (BeginnerCourse.Topic topic : BeginnerCourse.Topic.values()) {
            if (topic == BeginnerCourse.Topic.MOVES || topic == BeginnerCourse.Topic.PROTECTION ||
                    topic == BeginnerCourse.Topic.SAFE_CAPTURES) continue;
            for (PracticeGroup group : PracticeGroup.of(course, topic)) {
                Set<String> solved = new HashSet<>();
                Set<String> recent = new HashSet<>();
                for (int index = 0; index < CourseProgress.MAX_DRILL_TARGET; index++) {
                    Lesson exercise = LessonVariants.generate(group.templates, solved, recent, new Random(27));
                    assertFalse(group.title, recent.contains(exercise.fen));
                    assertTrue(group.title + " variant " + index, solved.add(exercise.fen));
                    Xiangqi.Position position = Xiangqi.Position.fromFen(exercise.fen);
                    assertTrue(group.title, position.hasValidPawns());
                    assertEquals(group.title, topic == BeginnerCourse.Topic.ESCAPES, position.inCheck(true));
                    assertTrue(group.title, exercise.accepts(position, exercise.from, exercise.to));
                    if (topic == BeginnerCourse.Topic.FORKS) {
                        assertFalse(group.title, TacticalThreats.hasWinningCapture(
                                position.play(exercise.from, exercise.to), exercise.to));
                    }
                    recent.clear();
                    recent.add(exercise.fen);
                    if (topic == BeginnerCourse.Topic.MATES) {
                        Lesson mirrored = BeginnerCourse.mirrored(exercise);
                        recent.add(mirrored.fen);
                        assertTrue(group.title, mirrored.accepts(Xiangqi.Position.fromFen(mirrored.fen),
                                mirrored.from, mirrored.to));
                    }
                }
            }
        }
    }

    @Test public void rookForkCannotGiveTheOpponentAWinningCaptureOfTheRook() {
        Xiangqi.Position position = Xiangqi.Position.fromFen("9/5k3/2r6/9/9/2R3P2/9/5n3/4p4/5K2c w");
        Xiangqi.Position after = position.play(47, 65);
        assertNotNull(after);
        assertTrue(TacticalThreats.winsMaterial(after, 20, 65));
        assertFalse(TacticalPattern.ROOK_FORK.accepts(position, after, 47, 65));
    }

    @Test public void discoveredCheckCannotTradeARookForACannon() {
        Xiangqi.Position start = Xiangqi.Position.fromFen("9/5k3/9/6r2/9/5N3/4pR3/9/2c6/5K3 w");
        Xiangqi.Position check = start.play(50, 57);
        assertNotNull(check);
        Xiangqi.Position escape = check.play(58, 59);
        assertNotNull(escape);
        assertEquals('R', check.at(59));
        assertEquals(4, TacticalThreats.captureGain(escape, 57, 74));
        assertFalse(TacticalPattern.ROOK_HORSE.accepts(start, check, 50, 57));
    }

    private void assertGroups(BeginnerCourse course, BeginnerCourse.Topic topic, int expectedGroups, int expectedSeeds) {
        List<PracticeGroup> groups = PracticeGroup.of(course, topic);
        assertEquals(expectedGroups, groups.size());
        Set<String> titles = new HashSet<>();
        int seeds = 0;
        for (PracticeGroup group : groups) {
            assertTrue(titles.add(group.title));
            seeds += group.templates.size();
        }
        assertEquals(expectedSeeds, seeds);
    }
}
