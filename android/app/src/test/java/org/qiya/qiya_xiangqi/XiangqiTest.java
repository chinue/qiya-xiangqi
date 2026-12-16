package org.qiya.qiya_xiangqi;

import org.junit.Test;

import static org.junit.Assert.*;
import static org.qiya.qiya_xiangqi.Xiangqi.cell;

public class XiangqiTest {
    private Xiangqi.Position start() {
        return Xiangqi.Position.fromFen(Xiangqi.INITIAL_FEN);
    }

    @Test public void initialPositionRoundTripsAndAcceptsAlternateFenLetters() {
        assertEquals(Xiangqi.INITIAL_FEN, start().fen());
        assertEquals(Xiangqi.INITIAL_FEN,
                Xiangqi.Position.fromFen(Xiangqi.INITIAL_FEN.replace('n', 'h').replace('b', 'e')).fen());
        assertThrows(IllegalArgumentException.class,
                () -> Xiangqi.Position.fromFen("9/9/9/9/9/9/9/9/9/9 w"));
    }

    @Test public void openingMoveTreeMatchesReference() {
        Xiangqi.Position position = start();
        assertEquals(44, count(position, 1));
        assertEquals(1920, count(position, 2));
        assertEquals(79666, count(position, 3));
    }

    private int count(Xiangqi.Position position, int depth) {
        if (depth == 0) return 1;
        int nodes = 0;
        for (int from = 0; from < Xiangqi.CELLS; from++) {
            for (int to : position.destinations(from)) nodes += count(position.play(from, to), depth - 1);
        }
        return nodes;
    }

    @Test public void horseLegAndElephantEyeBlockTheCorrespondingMoves() {
        Xiangqi.Position horse = Xiangqi.Position.fromFen("4k4/9/9/9/9/4P4/4P4/4N4/9/4K4 w");
        assertEquals(Xiangqi.Error.HORSE_LEG, horse.error(cell(4, 7), cell(3, 5)));
        assertEquals(Xiangqi.Error.HORSE_LEG, horse.error(cell(4, 7), cell(5, 5)));
        Xiangqi.Position elephant = Xiangqi.Position.fromFen("4k4/9/9/9/9/4P4/1P7/2B6/9/4K4 w");
        assertEquals(Xiangqi.Error.ELEPHANT_EYE, elephant.error(cell(2, 7), cell(0, 5)));
        Xiangqi.Position river = Xiangqi.Position.fromFen("4k4/9/9/9/9/2B1P4/9/9/9/4K4 w");
        assertEquals(Xiangqi.Error.PATTERN, river.error(cell(2, 5), cell(0, 3)));
    }

    @Test public void cannonRequiresExactlyOneScreenForCapture() {
        int from = cell(0, 7);
        int to = cell(0, 4);
        Xiangqi.Position zero = Xiangqi.Position.fromFen("4k4/9/9/9/p8/4P4/9/C8/9/4K4 w");
        Xiangqi.Position one = Xiangqi.Position.fromFen("4k4/9/9/9/p8/4P4/P8/C8/9/4K4 w");
        Xiangqi.Position two = Xiangqi.Position.fromFen("4k4/9/9/9/p8/P3P4/P8/C8/9/4K4 w");
        assertEquals(Xiangqi.Error.CANNON_SCREEN, zero.error(from, to));
        assertEquals(Xiangqi.Error.OK, one.error(from, to));
        assertEquals(Xiangqi.Error.CANNON_SCREEN, two.error(from, to));
    }

    @Test public void generalsCannotFaceAndCheckMustBeAnswered() {
        Xiangqi.Position face = Xiangqi.Position.fromFen("4k4/9/9/9/9/4R4/9/9/9/4K4 w");
        assertEquals(Xiangqi.Error.KING_EXPOSED, face.error(cell(4, 5), cell(3, 5)));
        Lesson lesson = Lesson.BEGINNER[3];
        Xiangqi.Position checked = Xiangqi.Position.fromFen(lesson.fen);
        assertTrue(checked.inCheck(true));
        assertEquals(Xiangqi.Error.KING_EXPOSED, checked.error(lesson.from, cell(5, 7)));
        assertFalse(checked.play(lesson.from, lesson.to).inCheck(true));
    }

    @Test public void checkmateAndStalemateBothEndTheGame() {
        assertEquals(Xiangqi.Outcome.STALEMATE,
                new Xiangqi.Game("4k4/9/3RPR3/9/9/9/9/9/9/4K4 b").outcome());
        assertEquals(Xiangqi.Outcome.CHECKMATE,
                new Xiangqi.Game("4k4/4R4/3RRR3/9/9/9/9/9/9/4K4 b").outcome());
    }

    @Test public void repeatedLineDrawsOnlyAfterTwoExtraRoundsAndRejectsFurtherMoves() {
        Xiangqi.Game game = new Xiangqi.Game(Xiangqi.INITIAL_FEN);
        for (int repeat = 0; repeat < 3; repeat++) {
            assertEquals(repeat == 2, game.drawWarning());
            assertTrue(game.play(cell(1, 9), cell(2, 7)));
            assertTrue(game.play(cell(1, 0), cell(2, 2)));
            assertTrue(game.play(cell(2, 7), cell(1, 9)));
            assertTrue(game.play(cell(2, 2), cell(1, 0)));
        }
        assertEquals(Xiangqi.Outcome.REPETITION, game.outcome());
        assertFalse(game.play(cell(1, 9), cell(2, 7)));
    }

    @Test public void movingLeavesOriginalPositionIntactAndPassesTurn() {
        Xiangqi.Position original = start();
        int from = cell(0, 6);
        int to = cell(0, 5);
        Xiangqi.Position next = original.play(from, to);
        assertEquals('P', original.at(from));
        assertEquals((char) 0, next.at(from));
        assertEquals('P', next.at(to));
        assertFalse(next.redTurn);
    }

    @Test public void allPracticeSolutionsAreLegal() {
        for (Lesson lesson : Lesson.BEGINNER) {
            assertNotNull(lesson.title, Xiangqi.Position.fromFen(lesson.fen).play(lesson.from, lesson.to));
        }
    }

    @Test public void pieceFacesMatchTraditionalRedAndBlackEngravings() {
        String pieces = "KABNRCPkabnrcp";
        String glyphs = "帥仕相馬車炮兵將士象馬車炮卒";
        for (int index = 0; index < pieces.length(); index++) {
            assertEquals(String.valueOf(glyphs.charAt(index)), VoiceCopy.piece(pieces.charAt(index)));
        }
    }

    @Test public void voiceOverridesKeepTheDisplayedCharacters() {
        assertTrue(VoiceCopy.select('R').display.contains("紅車"));
        assertTrue(VoiceCopy.select('R').speech.contains("红驹"));
        assertTrue(VoiceCopy.select('N').speech.contains("红马"));
        assertTrue(VoiceCopy.select('c').speech.contains("黑炮"));
        assertTrue(VoiceCopy.select('k').display.contains("黑將"));
        assertTrue(VoiceCopy.select('k').speech.contains("黑江"));
        assertTrue(VoiceCopy.check(false).speech.contains("将军"));
    }
}
