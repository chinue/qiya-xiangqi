package org.qiya.qiya_xiangqi;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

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

    private static Xiangqi.Game finishedGame() {
        Xiangqi.Game game = new Xiangqi.Game("4k4/R8/3a2R2/9/9/9/9/2p6/9/5K3 w");
        assertTrue(game.play(cell(0, 1), cell(1, 1)));
        assertTrue(game.play(cell(2, 7), cell(2, 8)));
        assertTrue(game.play(cell(6, 2), cell(6, 0)));
        assertEquals(Xiangqi.Outcome.CHECKMATE, game.outcome());
        return game;
    }
}
