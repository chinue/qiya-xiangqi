package org.qiya.qiya_xiangqi;

import org.junit.Test;

import static org.junit.Assert.*;
import static org.qiya.qiya_xiangqi.Xiangqi.cell;

public class EscapeAndPawnTest {
    @Test public void mixedEvasionExercisesAcceptSoundResponsesAndRejectMovesThatLeaveCheck() {
        int exercises = 0;
        boolean multiple = false;
        for (Lesson lesson : new BeginnerCourse().group(BeginnerCourse.Topic.ESCAPES)) {
            if (!lesson.title.equals("应將集合")) continue;
            exercises++;
            assertEquals(Lesson.Goal.ESCAPE_CHECK, lesson.goal);
            Xiangqi.Position position = Xiangqi.Position.fromFen(lesson.fen);
            assertTrue(position.inCheck(true));
            int legal = 0;
            for (int from = 0; from < Xiangqi.CELLS; from++) {
                for (int to = 0; to < Xiangqi.CELLS; to++) {
                    Xiangqi.Position next = position.play(from, to);
                    boolean valid = next != null && EvasionRules.adequate(position,
                            EvasionRules.balance(position, to, PracticeExchange.bestCapture(next)));
                    assertEquals(lesson.id + " " + from + "→" + to, valid, lesson.accepts(position, from, to));
                    if (valid) legal++;
                }
            }
            multiple |= legal > 1;
        }
        assertEquals(5, exercises);
        assertTrue(multiple);
    }

    @Test public void safeCapturesBeatQuietEvasionsRegardlessOfTheTheme() {
        Xiangqi.Position board = Xiangqi.Position.fromFen("4k4/9/9/9/4p4/9/9/9/4r4/4K4 w");
        PatternExercise exercise = evasion(board, "避將", 2);
        int[] capture = {cell(4, 9), cell(4, 8)};
        assertArrayEquals(capture, exercise.new Session().hint());
        assertEquals(PracticeSequence.Result.SUCCESS, exercise.new Session().play(capture[0], capture[1]).result);

        Xiangqi.Position pawnCheck = Xiangqi.Position.fromFen("3k5/9/9/9/9/9/9/9/1R2p4/4K4 w");
        PatternExercise block = evasion(pawnCheck, "隔將", 1);
        int[] takePawn = {cell(1, 8), cell(4, 8)};
        assertArrayEquals(takePawn, block.new Session().hint());
        assertEquals(PracticeSequence.Result.SUCCESS, block.new Session().play(takePawn[0], takePawn[1]).result);
    }

    @Test public void hangingInterpositionIsRefutedByTheRookRatherThanAnotherCheck() {
        Xiangqi.Position board = Xiangqi.Position.fromFen("3k5/9/4r4/9/9/3R5/9/9/9/4K4 w");
        PatternExercise exercise = evasion(board, "隔將", 3);
        PracticeSequence.Session play = exercise.new Session();
        assertEquals(PracticeSequence.Result.FAILED, play.play(cell(3, 5), cell(4, 5)).result);
        assertEquals(cell(4, 2), play.replyFrom);
        assertEquals(cell(4, 5), play.replyTo);
        assertEquals('r', play.position.at(cell(4, 5)));
    }

    @Test public void rookCaptureIsTheHintForAnUnprotectedCheckingRook() {
        Xiangqi.Position board = Xiangqi.Position.fromFen("4k4/9/9/1R2r4/9/9/9/9/9/4K4 w");
        PatternExercise exercise = evasion(board, "吃將", 2);
        assertArrayEquals(new int[]{cell(1, 3), cell(4, 3)}, exercise.new Session().hint());
        assertEquals(PracticeSequence.Result.SUCCESS, exercise.new Session().play(cell(1, 3), cell(4, 3)).result);
    }

    private static PatternExercise evasion(Xiangqi.Position board, String title, int limit) {
        Lesson lesson = new Lesson("beginner-escapes-test", title, 'K', VoiceCopy.START, board.fen(), -1, -1,
                Lesson.Goal.ESCAPE_CHECK);
        return new PatternExercise(board, lesson, limit, -1, -1);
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

    @Test public void recognitionRejectsStackedHomePawnsBeforeReplacingDraft() {
        assertNull(PositionEditor.fromRecognition(null));
        assertNull(PositionEditor.fromRecognition("3k5/9/9/p8/p8/9/9/9/9/4K4 w - - 0 1"));
        assertNull(PositionEditor.fromRecognition("3k5/9/9/9/9/2P6/2P6/9/9/4K4 b - - 0 1"));
    }

    @Test public void recognitionAllowsSharedFilesAfterCrossingAndPreservesTurn() {
        String fen = "3k5/9/9/9/p1P6/p1P6/9/9/9/4K4 b - - 0 1";
        PositionEditor editor = PositionEditor.fromRecognition(fen);
        assertNotNull(editor);
        assertFalse(editor.redTurn);
        assertEquals("3k5/9/9/9/p1P6/p1P6/9/9/9/4K4 b", editor.position().fen());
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
