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
        int[] counts = {30, 0, 0, 30, 20, 20, 36, 34};
        Set<String> ids = new HashSet<>();
        Set<String> positions = new HashSet<>();
        List<String> failures = new ArrayList<>();
        for (BeginnerCourse.Topic topic : BeginnerCourse.Topic.values()) {
            assertEquals(topic.title, counts[topic.ordinal()], course.group(topic).size());
            for (Lesson lesson : course.group(topic)) {
                Xiangqi.Position position = Xiangqi.Position.fromFen(lesson.fen);
                String context = lesson.id + " " + lesson.fen + " " + lesson.from + "→" + lesson.to;
                if (!ids.add(lesson.id) || !positions.add(lesson.fen)) failures.add("Duplicate: " + context);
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
        assertEquals(List.of(BeginnerCourse.Topic.MOVES, BeginnerCourse.Topic.PROTECTION,
                BeginnerCourse.Topic.SAFE_CAPTURES, BeginnerCourse.Topic.CAPTURES,
                BeginnerCourse.Topic.ESCAPES, BeginnerCourse.Topic.MATES), BeginnerCourse.topics(false));
        assertEquals(List.of(BeginnerCourse.Topic.FORKS, BeginnerCourse.Topic.DISCOVERIES), BeginnerCourse.topics(true));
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
        ShortGame game = new ShortGame();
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
}
