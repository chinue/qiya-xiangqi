package org.qiya.qiya_xiangqi;

import org.junit.Test;

import static org.junit.Assert.*;
import static org.qiya.qiya_xiangqi.Xiangqi.cell;

public class SpokenNotationTest {
    @Test public void blackCannonSpeechUsesTheOwnersFileAndReadsBothNumbersInChinese() {
        Xiangqi.Position position = Xiangqi.Position.fromFen("3k5/9/1c7/9/9/9/9/9/9/4K4 b");
        assertEquals(Xiangqi.Error.OK, position.error(cell(1, 2), cell(1, 7)));
        VoiceCopy move = VoiceCopy.move(position, cell(1, 2), cell(1, 7));
        assertEquals("黑炮2进5。", move.display);
        assertEquals("黑炮二进五。", move.speech);
    }

    @Test public void captureAndDisambiguationRetainNotationAndPronunciation() {
        Xiangqi.Position capture = Xiangqi.Position.fromFen("3k5/9/1n7/9/9/1N7/9/1C7/9/4K4 w");
        assertEquals("红炮八进五，吃黑马。", VoiceCopy.move(capture, cell(1, 7), cell(1, 2)).speech);
        assertEquals("吃黑马。红炮八进五。", VoiceCopy.battleMove(capture, cell(1, 7), cell(1, 2)).speech);
        Xiangqi.Position rooks = Xiangqi.Position.fromFen("3k5/9/9/9/4R4/9/4R4/9/9/4K4 w");
        assertEquals("紅前車平四。", VoiceCopy.move(rooks, cell(4, 4), cell(5, 4)).display);
        assertEquals("红前居平四。", VoiceCopy.move(rooks, cell(4, 4), cell(5, 4)).speech);
        Xiangqi.Position general = Xiangqi.Position.fromFen("3k5/9/9/9/9/9/9/9/9/4K4 b");
        assertEquals("黑江四进一。", VoiceCopy.move(general, cell(3, 0), cell(3, 1)).speech);
    }

    @Test public void checkmateSpeaksTheResultWithoutTheLastMove() {
        VoiceCopy move = new VoiceCopy("紅車九平六，吃黑車。", "吃黑居。红居九平六。");
        VoiceCopy mate = VoiceCopy.checkmate(true).withMove(move, Xiangqi.Outcome.CHECKMATE, true);
        assertEquals("将死，红方赢了！", mate.display);
        assertEquals("绝杀，红方赢了！", mate.speech);
        assertEquals(mate.speech, VoiceCopy.checkmate(true).withMove(move, Xiangqi.Outcome.CHECKMATE, false).speech);
        assertEquals("棋盘已重摆。", VoiceCopy.RESET_BOARD.display);
        assertEquals("棋盘已崇摆。", VoiceCopy.RESET_BOARD.speech);
    }

    @Test public void boardFileLabelsMatchNotationAndFeedbackUsesChessTerms() {
        assertEquals("九", MoveNotation.fileLabel(0, true));
        assertEquals("一", MoveNotation.fileLabel(8, true));
        assertEquals("1", MoveNotation.fileLabel(0, false));
        assertEquals("9", MoveNotation.fileLabel(8, false));
        assertTrue(VoiceCopy.check(true).speech.contains("应将"));
        assertTrue(VoiceCopy.illegal(Xiangqi.Error.HORSE_LEG).speech.contains("蹩马腿"));
        assertTrue(VoiceCopy.illegal(Xiangqi.Error.ELEPHANT_EYE).speech.contains("塞象眼"));
        assertTrue(VoiceCopy.illegal(Xiangqi.Error.CANNON_SCREEN).speech.contains("炮架"));
    }
}
