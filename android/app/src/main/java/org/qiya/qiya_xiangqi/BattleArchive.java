package org.qiya.qiya_xiangqi;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Completed battles, stored as an initial position and a sequence of encoded moves. */
final class BattleArchive {
    enum Mode {
        TWO_PLAYER("双人对战", "two-player"),
        HUMAN_COMPUTER("人机对战", "human-computer"),
        COMPUTER_COMPUTER("双机对战", "computer-computer");

        final String label;
        final String folder;

        Mode(String label, String folder) {
            this.label = label;
            this.folder = folder;
        }

        String settingKey() { return "auto-save-" + folder; }
    }

    private static final int LEGACY_FORMAT = 0x51594231;
    private static final int FORMAT = 0x51594232;
    private static final String EXTENSION = ".qyg";
    private static final Pattern NAME = Pattern.compile("\\d{4}(?:-\\d{2}){5}-\\d{3}");
    private final File directory;

    BattleArchive(File directory) { this.directory = directory; }

    List<String> names(Mode mode) {
        File[] files = folder(mode).listFiles();
        List<String> names = new ArrayList<>();
        if (files != null) {
            for (File file : files) {
                String name = file.getName();
                if (file.isFile() && name.endsWith(EXTENSION)) {
                    String stem = name.substring(0, name.length() - EXTENSION.length());
                    if (NAME.matcher(stem).matches()) names.add(stem);
                }
            }
        }
        names.sort(Collections.reverseOrder());
        return names;
    }

    synchronized String save(Mode mode, Xiangqi.Game game, long finishedAt) throws IOException {
        if (game.outcome() == Xiangqi.Outcome.PLAYING || game.plyCount() == 0) {
            throw new IllegalArgumentException("Expected a completed battle");
        }
        File folder = folder(mode);
        if (!folder.isDirectory() && !folder.mkdirs() && !folder.isDirectory()) {
            throw new IOException("Cannot create archive folder");
        }
        SimpleDateFormat date = new SimpleDateFormat("yyyy-MM-dd-HH-mm-ss-SSS", Locale.ROOT);
        String name;
        File file;
        do {
            name = date.format(new Date(finishedAt++));
            file = new File(folder, name + EXTENSION);
        } while (file.exists());

        File pending = File.createTempFile("battle-", ".tmp", folder);
        try {
            try (FileOutputStream stream = new FileOutputStream(pending);
                 DataOutputStream out = new DataOutputStream(new BufferedOutputStream(stream))) {
                out.writeInt(game.legacyRepetition() ? LEGACY_FORMAT : FORMAT);
                out.writeUTF(PositionCodec.store(game.positionAt(0).fen()));
                out.writeUTF(game.outcome().name());
                out.writeInt(game.plyCount());
                for (int i = 1; i <= game.plyCount(); i++) {
                    Xiangqi.Game.Ply move = game.moveAt(i);
                    out.writeShort(move.from * Xiangqi.CELLS + move.to);
                }
                out.flush();
                stream.getFD().sync();
            }
            if (!pending.renameTo(file)) throw new IOException("Cannot commit battle record");
            return name;
        } finally {
            pending.delete();
        }
    }

    Xiangqi.Game open(Mode mode, String name) throws IOException {
        if (!NAME.matcher(name).matches()) throw new IOException("Invalid record name");
        File file = new File(folder(mode), name + EXTENSION);
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(file)))) {
            int format = in.readInt();
            if (format != FORMAT && format != LEGACY_FORMAT) throw new IOException("Unknown battle record format");
            String fen = PositionCodec.restoreFen(in.readUTF());
            Xiangqi.Outcome expected = Xiangqi.Outcome.valueOf(in.readUTF());
            Xiangqi.Game game = new Xiangqi.Game(fen,
                    expected == Xiangqi.Outcome.NO_CAPTURE_DRAW || expected == Xiangqi.Outcome.MOVE_LIMIT,
                    format == LEGACY_FORMAT);
            int moves = in.readInt();
            if (moves <= 0 || moves > file.length() / 2 || expected == Xiangqi.Outcome.PLAYING) {
                throw new IOException("Invalid completed battle");
            }
            for (int i = 0; i < moves; i++) {
                int move = in.readUnsignedShort();
                if (move >= Xiangqi.CELLS * Xiangqi.CELLS
                        || !game.play(move / Xiangqi.CELLS, move % Xiangqi.CELLS)) {
                    throw new IOException("Invalid recorded move");
                }
            }
            if (expected == Xiangqi.Outcome.REPETITION_LOSS && game.outcome() == Xiangqi.Outcome.PLAYING) {
                Repetition.Ruling blocked = game.blockedRepetition();
                if (blocked != null) game.forfeitRepetition(blocked);
            }
            if (game.outcome() != expected || in.read() != -1) throw new IOException("Invalid recorded outcome");
            return game;
        } catch (IllegalArgumentException invalid) {
            throw new IOException("Invalid battle record", invalid);
        }
    }

    private File folder(Mode mode) { return new File(directory, mode.folder); }
}
