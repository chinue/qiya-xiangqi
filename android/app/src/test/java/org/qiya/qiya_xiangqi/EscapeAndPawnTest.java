package org.qiya.qiya_xiangqi;

import org.junit.Test;

import static org.junit.Assert.*;
import static org.qiya.qiya_xiangqi.Xiangqi.cell;

public class EscapeAndPawnTest {
    @Test public void dangerExercisesAcceptEveryLegalResponseAndRejectMovesThatLeaveCheck() {
        int exercises = 0;
        boolean multiple = false;
        for (Lesson lesson : new BeginnerCourse().group(BeginnerCourse.Topic.ESCAPES)) {
            if (!lesson.title.equals("看清危险")) continue;
            exercises++;
            assertEquals(Lesson.Goal.ESCAPE_CHECK, lesson.goal);
            Xiangqi.Position position = Xiangqi.Position.fromFen(lesson.fen);
            assertTrue(position.inCheck(true));
            int legal = 0;
            for (int from = 0; from < Xiangqi.CELLS; from++) {
                for (int to = 0; to < Xiangqi.CELLS; to++) {
                    boolean valid = position.error(from, to) == Xiangqi.Error.OK;
                    assertEquals(lesson.id + " " + from + "→" + to, valid, lesson.accepts(position, from, to));
                    if (valid) legal++;
                }
            }
            multiple |= legal > 1;
        }
        assertEquals(5, exercises);
        assertTrue(multiple);
    }

    @Test public void everyAuthoredAndMirroredExerciseHasReachablePawnPlacements() {
        BeginnerCourse course = new BeginnerCourse();
        for (BeginnerCourse.Topic topic : BeginnerCourse.Topic.values()) {
            for (Lesson lesson : course.group(topic)) {
                assertTrue(lesson.id, Xiangqi.Position.fromFen(lesson.fen).hasValidPawns());
                assertTrue(lesson.id, Xiangqi.Position.fromFen(BeginnerCourse.mirrored(lesson).fen).hasValidPawns());
            }
        }
    }

    @Test public void editorRejectsPawnsBehindTheirStartingRankOrStackedBeforeTheRiver() {
        PositionEditor editor = new PositionEditor();
        assertFalse(editor.put('P', cell(4, 7)));
        assertFalse(editor.put('P', cell(1, 6)));
        assertTrue(editor.put('P', cell(4, 6)));
        assertFalse(editor.put('P', cell(4, 5)));
        assertTrue(editor.put('P', cell(1, 4)));
        assertFalse(editor.move(cell(1, 4), cell(4, 5)));
        assertEquals('P', editor.position().at(cell(1, 4)));
        assertTrue(editor.position().hasValidPawns());
    }
}
