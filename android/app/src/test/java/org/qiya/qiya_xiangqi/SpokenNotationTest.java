package org.qiya.qiya_xiangqi;

import org.junit.Test;

import static org.junit.Assert.*;
import static org.qiya.qiya_xiangqi.Xiangqi.cell;

public class SpokenNotationTest {
    @Test public void repetitionWarningAndFinalDrawUseChessPronunciation() {
        assertEquals("双方崇复走棋，请在两个回合内变招。", VoiceCopy.forSynthesis(VoiceCopy.DRAW_WARNING));
        assertEquals("双方继续崇复走棋，判为平局。", VoiceCopy.forSynthesis(VoiceCopy.LOOP_DRAW.speech));
    }

    @Test public void captureAndCheckUseTheSameSpeechAsTheDeviceTrial() {
        Xiangqi.Position before = Xiangqi.Position.fromFen(Xiangqi.INITIAL_FEN)
                .play(cell(1, 7), cell(4, 7)).play(cell(1, 0), cell(2, 2))
                .play(cell(4, 6), cell(4, 5)).play(cell(4, 3), cell(4, 4));
        assertTrue(before.play(cell(4, 5), cell(4, 4)).inCheck(false));
        VoiceCopy move = VoiceCopy.battleMove(before, cell(4, 5), cell(4, 4));
        VoiceCopy prompt = VoiceCopy.check(false).withMove(move, Xiangqi.Outcome.PLAYING, false);
        assertEquals("将军，黑方应将。", prompt.display);
        assertEquals("吃黑族。红兵五进一。姜军，黑方映江。", VoiceCopy.forSynthesis(prompt.speech));
    }

    @Test public void nonCaptureCheckAnnouncesCheckBeforeTheMove() {
        Xiangqi.Position before = Xiangqi.Position.fromFen("4k4/9/9/9/R8/9/9/9/9/3K5 w");
        assertTrue(before.play(cell(0, 4), cell(4, 4)).inCheck(false));
        VoiceCopy move = VoiceCopy.battleMove(before, cell(0, 4), cell(4, 4));
        VoiceCopy prompt = VoiceCopy.check(false).withMove(move, Xiangqi.Outcome.PLAYING, true);
        assertEquals("将军，黑方应将。", prompt.display);
        assertEquals("姜军，黑方映江。红驹九平五。", VoiceCopy.forSynthesis(prompt.speech));
    }

    @Test public void checkAnnouncementChangesOnlySynthesizedText() {
        assertEquals("将军，黑方应将。", VoiceCopy.check(false).display);
        assertEquals("姜军，黑方映江。", VoiceCopy.forSynthesis(VoiceCopy.check(false).speech));
        assertEquals("姜军，红方映江。", VoiceCopy.forSynthesis(VoiceCopy.check(true).speech));
        assertEquals("姜军。", VoiceCopy.forSynthesis("將軍。"));
        assertEquals("红驹姜军，黑方映江。", VoiceCopy.forSynthesis("紅車将军，黑方应将。"));
        assertEquals("黑方吃子并姜军，继续映江。", VoiceCopy.forSynthesis("黑方吃子并将军，继续应将。"));
    }

    @Test public void speechEngineReceivesUnambiguousChessWordsWithoutChangingTheCaption() {
        VoiceCopy lesson = new VoiceCopy("用双炮形成重炮杀，料到对方应将。");
        assertEquals("用双炮形成重炮杀，料到对方应将。", lesson.display);
        assertEquals("用双炮形成崇炮杀，料到对方映江。", VoiceCopy.forSynthesis(lesson.speech));
        assertEquals("崇炮。双驹连江。红象飞田，注意腮象眼。黑族会拦截。",
                VoiceCopy.forSynthesis("重炮。双車连将。紅相飞田，注意塞象眼。黑卒会拦截。"));
        assertEquals("红方常江，请变招。继续循环会判负。",
                VoiceCopy.forSynthesis("红方长将，请变着。继续循环将判负。"));
        assertEquals("三次崇复局面，判为平局。", VoiceCopy.forSynthesis(VoiceCopy.REPETITION_DRAW.speech));
        assertEquals("棋盘已崇摆。可以崇来。", VoiceCopy.forSynthesis(VoiceCopy.RESET_BOARD.speech + "可以重来。"));
    }

    @Test public void speechOverridesKeepOrdinaryWordsAndRecognizeAmbiguousPiecesBySide() {
        assertEquals("还没有姜军。两枚棋子相同。这个目标很重要。",
                VoiceCopy.forSynthesis("还没有将军。两枚棋子相同。这个目标很重要。"));
        assertEquals("象", VoiceCopy.spokenPieceName('B'));
        assertEquals("族", VoiceCopy.spokenPieceName('p'));
        assertEquals("驹", VoiceCopy.spokenPieceName('R'));
        assertEquals("驹", VoiceCopy.spokenPieceName('r'));
        assertEquals("红驹和黑驹，双驹错。", VoiceCopy.forSynthesis("紅車和黑车，双車错。"));
        assertTrue(VoiceCopy.select('B').display.startsWith("这是紅相"));
        assertTrue(VoiceCopy.select('p').display.startsWith("这是黑卒"));
    }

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
        assertEquals("红前驹平四。", VoiceCopy.move(rooks, cell(4, 4), cell(5, 4)).speech);
        Xiangqi.Position general = Xiangqi.Position.fromFen("3k5/9/9/9/9/9/9/9/9/4K4 b");
        assertEquals("黑江四进一。", VoiceCopy.move(general, cell(3, 0), cell(3, 1)).speech);
    }

    @Test public void checkmateSpeaksTheResultWithoutTheLastMove() {
        VoiceCopy move = new VoiceCopy("紅車九平六，吃黑車。", "吃黑驹。红驹九平六。");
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
