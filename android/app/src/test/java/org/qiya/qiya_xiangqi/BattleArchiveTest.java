package org.qiya.qiya_xiangqi;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;

import static org.junit.Assert.*;
import static org.qiya.qiya_xiangqi.Xiangqi.cell;

public class BattleArchiveTest {
    @Rule public final TemporaryFolder temporary = new TemporaryFolder();

    @Test public void archivesStartMovesAndResultInSeparateFolders() throws IOException {
        BattleArchive archive = new BattleArchive(temporary.getRoot());
        Xiangqi.Game game = finishedGame();
        for (BattleArchive.Mode mode : BattleArchive.Mode.values()) {
            assertTrue(archive.names(mode).isEmpty());
            String name = archive.save(mode, game, 1_800_000_000_000L);
            assertTrue(name.matches("\\d{4}(?:-\\d{2}){5}-\\d{3}"));
            assertEquals(List.of(name), archive.names(mode));
            Xiangqi.Game loaded = archive.open(mode, name);
            assertEquals(game.outcome(), loaded.outcome());
            assertEquals(game.plyCount(), loaded.plyCount());
            for (int ply = 0; ply <= game.plyCount(); ply++) {
                assertEquals(game.positionAt(ply).fen(), loaded.positionAt(ply).fen());
                if (ply > 0) {
                    assertEquals(game.moveAt(ply).from, loaded.moveAt(ply).from);
                    assertEquals(game.moveAt(ply).to, loaded.moveAt(ply).to);
                }
            }
        }
    }

    @Test public void keepsBothRecordsWithTheSameFinishTimeAndRejectsTruncation() throws IOException {
        BattleArchive archive = new BattleArchive(temporary.getRoot());
        BattleArchive.Mode mode = BattleArchive.Mode.COMPUTER_COMPUTER;
        Xiangqi.Game game = finishedGame();
        String first = archive.save(mode, game, 1_800_000_000_000L);
        String second = archive.save(mode, game, 1_800_000_000_000L);
        assertNotEquals(first, second);
        assertEquals(List.of(second, first), archive.names(mode));
        Path file = temporary.getRoot().toPath().resolve(mode.folder).resolve(second + ".qyg");
        byte[] data = Files.readAllBytes(file);
        Files.write(file, java.util.Arrays.copyOf(data, data.length - 1));
        assertThrows(IOException.class, () -> archive.open(mode, second));
        assertEquals(game.outcome(), archive.open(mode, first).outcome());
    }

    @Test public void noCaptureDrawResetsOnCaptureAndSurvivesArchiveReplay() throws IOException {
        Xiangqi.Game game = new Xiangqi.Game(Xiangqi.INITIAL_FEN, true);
        assertTrue(game.play(cell(0, 6), cell(0, 5)));
        assertTrue(game.play(cell(0, 3), cell(0, 4)));
        assertTrue(game.play(cell(0, 5), cell(0, 4)));
        assertEquals(0, game.moveAt(3).quietPlies);

        Random random = new Random(77);
        HashSet<Long> seen = new HashSet<>();
        seen.add(game.position().searchKey);
        for (int quiet = 1; quiet <= 120; quiet++) {
            var pos = game.position();
            var choices = new ArrayList<int[]>();
            for (int from = 0; from < Xiangqi.CELLS; from++) {
                if (!pos.canSelect(from)) continue;
                for (int to : pos.candidateSquares(from)) {
                    if (pos.at(to) != 0) continue;
                    var next = pos.play(from, to);
                    if (next != null && !next.inCheck(next.redTurn) && next.hasLegalMove()
                            && !seen.contains(next.searchKey)) {
                        choices.add(new int[]{from, to});
                    }
                }
            }
            assertFalse(choices.isEmpty());
            int[] move = choices.get(random.nextInt(choices.size()));
            assertTrue(game.play(move[0], move[1]));
            seen.add(game.position().searchKey);
            assertEquals(quiet < 120 ? Xiangqi.Outcome.PLAYING : Xiangqi.Outcome.NO_CAPTURE_DRAW, game.outcome());
        }
        BattleArchive archive = new BattleArchive(temporary.getRoot());
        var mode = BattleArchive.Mode.COMPUTER_COMPUTER;
        String name = archive.save(mode, game, 1_800_000_000_000L);
        assertEquals(Xiangqi.Outcome.NO_CAPTURE_DRAW, archive.open(mode, name).outcome());
        assertEquals("本局判为平局。", VoiceCopy.forSynthesis(VoiceCopy.NO_CAPTURE_DRAW.speech));
        assertEquals("本局结束。", VoiceCopy.forSynthesis(VoiceCopy.MOVE_LIMIT.speech));
    }

    @Test public void replaysBothLegacyAndCurrentRepetitionRules() throws IOException {
        BattleArchive archive = new BattleArchive(temporary.getRoot());
        for (boolean legacy : new boolean[]{true, false}) {
            Xiangqi.Game game = new Xiangqi.Game(Xiangqi.INITIAL_FEN, true, legacy);
            for (int i = 0; i < (legacy ? 2 : 3); i++) {
                assertTrue(game.play(82, 65));
                assertTrue(game.play(1, 20));
                assertTrue(game.play(65, 82));
                assertTrue(game.play(20, 1));
            }
            var mode = BattleArchive.Mode.COMPUTER_COMPUTER;
            Xiangqi.Game copy = archive.open(mode, archive.save(mode, game, 1800000000000L));
            assertEquals(legacy ? 8 : 12, copy.plyCount());
            assertEquals(legacy, copy.legacyRepetition());
            assertEquals(Xiangqi.Outcome.REPETITION, copy.outcome());
        }
    }

    @Test public void restoredLegacyEndpointCanBeArchivedAndReopened() throws IOException {
        var game = new Xiangqi.Game(Xiangqi.INITIAL_FEN, true);
        for (int i = 0; i < 2; i++) {
            assertTrue(game.play(82,65));
            assertTrue(game.play(1,20));
            assertTrue(game.play(65,82));
            assertTrue(game.play(20,1));
        }
        game.restoreDraw(true);
        assertTrue(game.legacyRepetition());
        var archive = new BattleArchive(temporary.getRoot());
        var mode = BattleArchive.Mode.TWO_PLAYER;
        var restored = archive.open(mode, archive.save(mode, game, 1800000000000L));
        assertTrue(restored.legacyRepetition());
        assertEquals(Xiangqi.Outcome.REPETITION, restored.outcome());
        assertTrue(game.playAt(7, 27, 36));
        assertFalse(game.legacyRepetition());
        assertEquals(Xiangqi.Outcome.PLAYING, game.outcome());
    }

    private static Xiangqi.Game finishedGame() {
        Xiangqi.Game game = new Xiangqi.Game("4k4/R8/3a2R2/9/9/9/9/2p6/9/5K3 w");
        assertTrue(game.play(cell(0, 1), cell(1, 1)));
        assertTrue(game.play(cell(2, 7), cell(2, 8)));
        assertTrue(game.play(cell(6, 2), cell(6, 0)));
        assertEquals(Xiangqi.Outcome.CHECKMATE, game.outcome());
        return game;
    }
}
