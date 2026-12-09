package org.qiya.qiya_xiangqi;

import org.junit.Test;

import static org.junit.Assert.*;
import static org.qiya.qiya_xiangqi.Xiangqi.cell;

public class ComputerTacticsTest {
    @Test public void beginnerTimeEstimateUsesTypicalNodesAndRespectsTheConfiguredCap() {
        int[] typicalNodes = {798, 445, 302, 270, 204};
        for (int level = 0; level < typicalNodes.length; level++) {
            assertEquals(typicalNodes[level], HceComputerPlayer.estimatedNodes(level, HceComputerPlayer.defaults(level)));
        }
        assertEquals(250, HceComputerPlayer.estimatedNodes(0, new ComputerPlayer.Parameters(0, 1, 250)));
        assertEquals(2500, HceComputerPlayer.estimatedNodes(0, new ComputerPlayer.Parameters(0, 2, 2500)));
    }

    @Test public void ratedTimeEstimateUsesTypicalNodesAcrossTheGradeTransition() {
        assertEquals(603, HceComputerPlayer.estimatedNodes(5, HceComputerPlayer.defaults(5)));
        assertEquals(1359, HceComputerPlayer.estimatedNodes(6, HceComputerPlayer.defaults(6)));
        assertEquals(500, HceComputerPlayer.estimatedNodes(5, new ComputerPlayer.Parameters(0, 2, 500)));
        assertEquals(9210, HceComputerPlayer.estimatedNodes(5, new ComputerPlayer.Parameters(0, 3, 9210)));
        int provincial = HceComputerPlayer.PROVINCIAL;
        assertEquals(125000, HceComputerPlayer.estimatedNodes(provincial, HceComputerPlayer.defaults(provincial)));
    }

    @Test public void hceGradeLadderPreservesTheAnchorsAndInterpolatesTheDoctorate() {
        int provincial = HceComputerPlayer.PROVINCIAL;
        int world = HceComputerPlayer.WORLD;
        int top = HceComputerPlayer.HIGHEST;
        assertEquals(18, HceComputerPlayer.labels().length);
        assertEquals("博士", HceComputerPlayer.label(provincial - 1));
        assertEquals(new ComputerPlayer.Parameters(0, 1, 2500), HceComputerPlayer.defaults(0));
        for (int level = 0; level <= provincial; level++) {
            int rating = 1000 + level * 80;
            assertEquals(rating, HceComputerPlayer.ratedElo(level));
            assertEquals(rating < 1350 ? 0 : rating, HceComputerPlayer.targetElo(level));
        }
        assertEquals(28, HceComputerPlayer.multiPv(0));
        for (int level = 0; level < 5; level++) {
            assertEquals(0, HceComputerPlayer.defaults(level).skill());
        }
        assertEquals(12, HceComputerPlayer.multiPv(1));
        assertEquals(8, HceComputerPlayer.multiPv(2));
        assertEquals(7, HceComputerPlayer.multiPv(3));
        assertEquals(new ComputerPlayer.Parameters(0, 1, 2500), HceComputerPlayer.defaults(4));
        assertEquals(5, HceComputerPlayer.multiPv(4));
        assertEquals(1, HceComputerPlayer.multiPv(5));
        assertEquals(20, HceComputerPlayer.baseTimeoutMillis(4));
        assertEquals(new ComputerPlayer.Parameters(8, 10, 96_304), HceComputerPlayer.defaults(provincial - 1));
        assertEquals(new ComputerPlayer.Parameters(9, 12, 125_000), HceComputerPlayer.defaults(provincial));
        assertEquals(2200, HceComputerPlayer.targetElo(provincial));
        assertEquals(2700, HceComputerPlayer.targetElo(world));
        assertEquals(0, HceComputerPlayer.targetElo(top));
        assertEquals(new ComputerPlayer.Parameters(20, 60, 5_500_000), HceComputerPlayer.defaults(top));
        assertEquals(3080, HceComputerPlayer.estimatedElo(top, HceComputerPlayer.defaults(top)));
        assertEquals(250, HceComputerPlayer.baseTimeoutMillis(provincial - 1));
        assertEquals(10_000, HceComputerPlayer.baseTimeoutMillis(top));
    }

    @Test public void hceOpeningWhitelistContainsOnlyLegalMoves() {
        Xiangqi.Position opening = Xiangqi.Position.fromFen(Xiangqi.INITIAL_FEN);
        int[] moves = HceComputerPlayer.legalMoves(opening, new Xiangqi.Position[]{opening});
        assertEquals(44, moves.length);
        for (int move : moves) {
            assertEquals(Xiangqi.Error.OK, opening.error(move / Xiangqi.CELLS, move % Xiangqi.CELLS));
        }
    }

    @Test public void gradeParametersInterpolateGeometricallyAndAcceptZeroSkill() {
        ComputerPlayer.Parameters low = new ComputerPlayer.Parameters(0, 1, 100);
        ComputerPlayer.Parameters high = new ComputerPlayer.Parameters(15, 16, 10_000);
        ComputerPlayer.Parameters middle = new ComputerPlayer.Parameters(3, 4, 1_000);
        assertEquals(middle, low.interpolateTo(high, 0.5));
        assertEquals(middle, high.interpolateTo(low, 0.5));
        assertEquals(low, low.interpolateTo(high, 0));
        assertEquals(high, low.interpolateTo(high, 1));
        assertEquals(low, low.interpolateTo(low, 0.5));
    }

    @Test public void strongerEngineAvoidsThePoisonedPawn() {
        Xiangqi.Position position = Xiangqi.Position.fromFen("3k5/9/pr7/9/9/9/9/R6p1/9/4K4 w");
        Xiangqi.Position poisoned = position.play(cell(0, 7), cell(0, 2));
        assertNotNull(poisoned);
        assertNotNull(poisoned.play(cell(1, 2), cell(0, 2)));
        int[] move = new ComputerPlayer().choose(position, ComputerPlayer.HIGHEST);
        assertNotNull(move);
        assertEquals(cell(0, 7), move[0]);
        for (int from = 0; from < Xiangqi.CELLS; from++) {
            assertNotEquals(Xiangqi.Error.OK, position.play(move[0], move[1]).error(from, move[1]));
        }
    }

    @Test public void strongerEngineFinishesAnAvailableMateInOne() {
        Xiangqi.Position position = Xiangqi.Position.fromFen("4k4/R8/9/9/1R7/9/9/9/9/3K5 w");
        int[] move = new ComputerPlayer().choose(position, ComputerPlayer.HIGHEST);
        assertNotNull(move);
        Xiangqi.Position next = position.play(move[0], move[1]);
        assertNotNull(next);
        assertTrue(next.inCheck(false));
        assertFalse(next.hasLegalMove());
    }

    @Test public void universityDevelopsTheCannonInTheSavedRookCannonEnding() {
        assertCannonDevelopsOnFlank("3k5/9/3r5/9/9/9/6C2/4R4/9/4K4 w", 6, 0, 2);
        assertCannonDevelopsOnFlank("5k3/9/5r3/9/9/9/2C6/4R4/9/4K4 w", 2, 6, 8);
    }

    private void assertCannonDevelopsOnFlank(String fen, int fromFile, int firstFile, int lastFile) {
        Xiangqi.Position position = Xiangqi.Position.fromFen(fen);
        int[] move = new ComputerPlayer().choose(position, ComputerPlayer.HIGHEST);
        assertNotNull(move);
        assertEquals(cell(fromFile, 6), move[0]);
        assertEquals(6, move[1] / Xiangqi.WIDTH);
        int file = move[1] % Xiangqi.WIDTH;
        assertTrue("The cannon should develop onto the defending general's flank", file >= firstFile && file <= lastFile);
        assertEquals(Xiangqi.Error.OK, position.error(move[0], move[1]));
    }

    @Test public void endgamePlacementCannotOutweighImmediateCheckmate() {
        Xiangqi.Position position = Xiangqi.Position.fromFen("3k5/9/9/R2r5/9/9/6C2/9/9/4K4 w");
        assertNotEquals(RookCannonEndgame.UNAVAILABLE, RookCannonEndgame.score(position));
        int[] move = new ComputerPlayer().choose(position, ComputerPlayer.HIGHEST);
        assertNotNull(move);
        Xiangqi.Position next = position.play(move[0], move[1]);
        assertNotNull(next);
        assertTrue(next.inCheck(false));
        assertFalse(next.hasLegalMove());
    }

    @Test public void compactMoveGenerationAgreesWithTheRuleValidatorAfterOpeningMoves() {
        Xiangqi.Position position = Xiangqi.Position.fromFen(Xiangqi.INITIAL_FEN)
                .play(cell(7, 7), cell(4, 7))
                .play(cell(7, 0), cell(6, 2));
        for (int from = 0; from < Xiangqi.CELLS; from++) {
            java.util.List<Integer> fast = position.destinations(from);
            for (int to = 0; to < Xiangqi.CELLS; to++) {
                assertEquals(position.error(from, to) == Xiangqi.Error.OK, fast.contains(to));
            }
        }
    }
}
