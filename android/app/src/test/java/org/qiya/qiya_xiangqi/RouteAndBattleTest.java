package org.qiya.qiya_xiangqi;

import org.junit.Test;

import java.util.Random;

import static org.junit.Assert.*;
import static org.qiya.qiya_xiangqi.Xiangqi.cell;

public class RouteAndBattleTest {
    @Test public void editingUsesSavedNameAndUnnamedBoardsKeepTheLocalTimestamp() {
        String automatic = "2026-12-16 08:30:00";
        assertEquals("残局 · 双车", SavedPositions.suggestedName("残局 · 双车", automatic));
        assertEquals("2026-12-10 10:12:34", SavedPositions.suggestedName("2026-12-10 10:12:34", automatic));
        assertEquals(automatic, SavedPositions.suggestedName(null, automatic));
        assertEquals(automatic, SavedPositions.suggestedName("  ", automatic));
        assertEquals(automatic, SavedPositions.suggestedName("", automatic));
    }

    @Test public void aLegalCaptureThatAlsoChecksDefeatsTheRoute() {
        char[] board = new char[Xiangqi.CELLS];
        board[cell(4, 9)] = 'K';
        board[cell(5, 0)] = 'k';
        board[cell(7, 6)] = 'r';
        RoutePuzzle route = new RoutePuzzle('R', false, 1, cell(4, 6), cell(0, 6), -1, board);
        RoutePuzzle.Session play = route.new Session();
        assertEquals(RoutePuzzle.Result.FAILED, play.step(cell(4, 6)));
        assertEquals(cell(7, 6), play.replyFrom);
        assertTrue(play.position.inCheck(true));
    }

    @Test public void allBudgetsAndObjectivesProduceFreshSolvableBoards() {
        for (char piece : "NRC".toCharArray()) {
            for (boolean capture : new boolean[]{false, true}) {
                for (int limit = 1; limit <= 9; limit++) {
                    RoutePuzzle first = RoutePuzzle.generate(piece, capture, limit, new Random(1024 + limit));
                    String description = piece + " capture=" + capture + " budget=" + limit;
                    assertTrue(description, first.canForce(first.start, first.defender, limit));
                    if (limit > 1) assertFalse(description, first.canForce(first.start, first.defender, 1));
                    assertEquals(description, limit > 1, first.defender >= 0);
                    assertEquals(description, capture, first.position(first.start, first.defender, true)
                            .at(first.goal) == 'p');
                    Xiangqi.Position board = first.position(first.start, first.defender, true);
                    assertTrue(description, board.hasValidPawns());
                    for (char kind : "NRCP".toCharArray()) {
                        int count = 0;
                        for (int at = 0; at < Xiangqi.CELLS; at++) if (board.at(at) == kind) count++;
                        assertTrue(description, count <= (kind == 'P' ? 5 : 2));
                    }
                    String original = first.position(first.start, first.defender, true).fen();
                    RoutePuzzle second = RoutePuzzle.generate(piece, capture, limit, new Random(1024 + limit), original);
                    assertNotEquals(description, original, second.position(second.start, second.defender, true).fen());
                    assertTrue(description, second.canForce(second.start, second.defender, limit));
                    if (limit > 1) assertFalse(description, second.canForce(second.start, second.defender, 1));
                    if (piece == 'N') assertEquals(description, limit,
                            second.forcedSteps(second.start, second.defender, limit));
                }
            }
        }
    }

    @Test public void routeSessionCompletesAnActualCapture() {
        assertTrue(MovementDrill.CANNON.requiresCapture());
        assertFalse(MovementDrill.HORSE.requiresCapture());
        for (int limit : new int[]{1, 2, 5}) {
            RoutePuzzle puzzle = RoutePuzzle.generate('C', true, limit, new Random(2026 + limit));
            RoutePuzzle.Session session = puzzle.new Session();
            RoutePuzzle.Result result;
            do {
                int from = session.at, to = session.hint();
                assertTrue(to >= 0);
                Xiangqi.Position before = session.position;
                result = session.step(to);
                if (result == RoutePuzzle.Result.SUCCESS) {
                    assertEquals(puzzle.goal, to);
                    assertEquals('p', before.at(to));
                    int step = Integer.signum(to % Xiangqi.WIDTH - from % Xiangqi.WIDTH) +
                            Xiangqi.WIDTH * Integer.signum(to / Xiangqi.WIDTH - from / Xiangqi.WIDTH);
                    int screens = 0;
                    for (int square = from + step; square != to; square += step) {
                        if (before.at(square) != 0) screens++;
                    }
                    assertEquals(1, screens);
                    assertEquals('C', session.position.at(to));
                }
            } while (result == RoutePuzzle.Result.CONTINUE);
            assertEquals(RoutePuzzle.Result.SUCCESS, result);
        }
    }

    @Test public void interceptingPawnCanTakeTheTrainingPiece() {
        char[] setup = new char[Xiangqi.CELLS];
        setup[cell(4, 9)] = 'K';
        setup[cell(3, 0)] = 'k';
        RoutePuzzle puzzle = new RoutePuzzle('N', false, 3, cell(0, 6), cell(1, 8),
                cell(2, 5), setup);
        assertTrue(puzzle.canForce(puzzle.start, puzzle.defender, puzzle.limit));
        RoutePuzzle.Session session = puzzle.new Session();
        assertEquals(RoutePuzzle.Result.FAILED, session.step(cell(2, 6)));
        assertEquals('p', session.position.at(cell(2, 6)));
    }

    @Test public void sceneryCapturedByTheInterceptorDoesNotReturnAfterItLeaves() {
        Xiangqi.Position initial = Xiangqi.Position.fromFen("5k3/2P4P1/9/9/5PP2/pN3N3/9/9/6R2/4K4 w");
        char[] scenery = new char[Xiangqi.CELLS];
        for (int at = 0; at < scenery.length; at++) scenery[at] = initial.at(at);
        scenery[45] = scenery[78] = 0;
        RoutePuzzle puzzle = new RoutePuzzle('R', false, 3, 27, 78, 45, scenery);
        RoutePuzzle.Session session = puzzle.new Session();
        assertEquals(78, session.at);
        assertEquals('N', session.position.at(46));
        RoutePuzzle.Snapshot start = session.snapshot();
        assertEquals(RoutePuzzle.Result.CONTINUE, session.step(76));
        assertEquals('p', session.position.at(46));
        RoutePuzzle.Snapshot afterCapture = session.snapshot();
        assertEquals(RoutePuzzle.Result.CONTINUE, session.step(49));
        assertEquals(0, session.position.at(46));
        assertEquals(Xiangqi.Error.OK, session.position.error(49, 46));
        session.restore(start);
        assertEquals('N', session.position.at(46));
        session.restore(afterCapture);
        assertEquals(1, session.used);
        assertEquals(46, session.replyTo);
        assertEquals(RoutePuzzle.Result.CONTINUE, session.step(49));
        assertEquals(0, session.position.at(46));
        assertEquals(RoutePuzzle.Result.FAILED, session.step(46));
        assertEquals('p', session.position.at(46));
    }

    @Test public void takingAStationaryPieceCanOpenTheShortestRoute() {
        char[] setup = new char[Xiangqi.CELLS];
        setup[cell(4, 9)] = 'K';
        setup[cell(3, 0)] = 'k';
        setup[cell(0, 5)] = 'n';
        RoutePuzzle puzzle = new RoutePuzzle('R', false, 2, cell(0, 3), cell(0, 6), -1, setup);
        assertEquals(2, puzzle.forcedSteps(puzzle.start, puzzle.defender, 2));
        RoutePuzzle.Session session = puzzle.new Session();
        assertEquals(RoutePuzzle.Result.CONTINUE, session.step(cell(0, 5)));
        assertEquals(RoutePuzzle.Result.SUCCESS, session.step(cell(0, 3)));
    }

    @Test public void theInterceptingPawnCannotMoveIntoAPrematureCheck() {
        char[] setup = new char[Xiangqi.CELLS];
        setup[cell(4, 9)] = 'K';
        setup[cell(3, 0)] = 'k';
        RoutePuzzle puzzle = new RoutePuzzle('R', false, 3, cell(1, 2), cell(0, 6), cell(4, 7), setup);
        RoutePuzzle.Session session = puzzle.new Session();
        assertEquals(RoutePuzzle.Result.CONTINUE, session.step(cell(0, 2)));
        assertNotEquals(cell(4, 8), session.replyTo);
        assertFalse(session.position.inCheck(true));
    }

    @Test public void editorStartsWithKingsAndTracksTrayAndTurn() {
        PositionEditor edit = new PositionEditor();
        assertEquals("3k5/9/9/9/9/9/9/9/9/4K4 w", edit.position().fen());
        assertEquals(2, edit.remaining('R'));
        assertTrue(edit.put('R', cell(1, 9)));
        assertTrue(edit.put('R', cell(2, 9)));
        assertFalse(edit.put('R', cell(0, 9)));
        assertFalse(edit.put('r', cell(4, 9)));
        assertFalse(edit.put('A', cell(4, 9)));
        assertFalse(edit.put('B', cell(1, 8)));
        assertFalse(edit.put('P', cell(1, 6)));
        assertTrue(edit.move(cell(1, 9), cell(1, 6)));
        assertTrue(edit.remove(cell(1, 6)));
        assertEquals(1, edit.remaining('R'));
        assertFalse(edit.remove(cell(4, 9)));
        assertTrue(edit.move(cell(3, 0), cell(4, 0)));
        assertNotNull(edit.warning());
        assertTrue(edit.put('P', cell(4, 6)));
        assertNull(edit.warning());
        edit.redTurn = false;
        assertFalse(Xiangqi.Position.fromFen(edit.position().fen()).redTurn);
    }

    @Test public void standardOpeningReplacesOnlyTheDraftAndEmptiesTheTray() {
        Xiangqi.Position source = Xiangqi.Position.fromFen("3k5/9/9/9/9/1R7/9/9/9/4K4 b");
        PositionEditor edit = new PositionEditor(source);
        edit.standardOpening();
        assertEquals(Xiangqi.INITIAL_FEN, edit.position().fen());
        assertTrue(edit.redTurn);
        assertNull(edit.warning());
        for (char piece : PositionEditor.TRAY.toCharArray()) assertEquals(0, edit.remaining(piece));
        assertEquals('R', source.at(cell(1, 5)));
        assertFalse(source.redTurn);
        edit.clear();
        assertEquals(5, edit.remaining('P'));
        edit.standardOpening();
        assertEquals(Xiangqi.INITIAL_FEN, edit.position().fen());
    }

    @Test public void editorCopiesThePositionAndClearsOnlyTheDraft() {
        Xiangqi.Position displayed = Xiangqi.Position.fromFen(Xiangqi.INITIAL_FEN)
                .play(cell(0, 6), cell(0, 5));
        PositionEditor edit = new PositionEditor(displayed);
        assertEquals(displayed.fen(), edit.position().fen());
        assertFalse(edit.redTurn);
        assertEquals(0, edit.remaining('R'));

        edit.clear();

        assertEquals("3k5/9/9/9/9/9/9/9/9/4K4 w", edit.position().fen());
        assertEquals(2, edit.remaining('R'));
        assertEquals(5, edit.remaining('p'));
        assertEquals('P', displayed.at(cell(0, 5)));
        assertFalse(displayed.redTurn);
    }

    @Test public void allThirteenComputerGradesChooseLegalMoves() {
        ComputerPlayer computer = new ComputerPlayer();
        Xiangqi.Position start = Xiangqi.Position.fromFen(Xiangqi.INITIAL_FEN);
        Xiangqi.Position black = start.play(cell(0, 6), cell(0, 5));
        assertEquals(13, ComputerPlayer.labels().length);
        assertEquals("大学", ComputerPlayer.label(ComputerPlayer.HIGHEST));
        for (int level = 0; level < ComputerPlayer.labels().length; level++) {
            int[] move = computer.choose(black, level);
            assertNotNull(ComputerPlayer.label(level), move);
            assertEquals(Xiangqi.Error.OK, black.error(move[0], move[1]));
        }
    }
}
