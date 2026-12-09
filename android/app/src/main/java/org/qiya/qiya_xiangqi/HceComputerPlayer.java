package org.qiya.qiya_xiangqi;

import android.content.SharedPreferences;
import android.os.Build;
import android.util.Log;

import java.util.Arrays;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

final class HceComputerPlayer {
    private static final String TAG = "QiyaHCE";
    private static final String SPEED_KEY = "hce.speed.v1." + Build.FINGERPRINT;
    private static final int REFERENCE_NPS = 900_000;
    private static final AtomicBoolean CALIBRATING = new AtomicBoolean();
    private static final AtomicInteger ACTIVE_SEARCHES = new AtomicInteger();
    private static final AtomicBoolean LOGGED_NATIVE = new AtomicBoolean();
    static final int DEFAULT = ComputerPlayer.DEFAULT;
    static final int PROVINCIAL = ComputerPlayer.HIGHEST + 3;
    static final int WORLD = PROVINCIAL + 1;
    static final int HIGHEST = WORLD + 1;
    private static final int BEGINNER_ELO = 1000;
    private static final int ELO_STEP = 80;
    private static final int MIN_UCI_ELO = 1350;
    private static final int PROVINCIAL_ELO = 2200;
    private static final int WORLD_ELO = 2700;
    private static final int FULL_STRENGTH_ESTIMATE = 3080;
    private static final String[] LABELS = Arrays.copyOf(ComputerPlayer.labels(), HIGHEST + 1);
    // Calibrated at depth 1 against the HCE 1350 preset, in 80-point steps.
    private static final int[] LOW_MULTI_PV = {28, 12, 8, 7, 5};
    // Median nodes for the default searches on opening, middlegame and endgame positions.
    // From provincial champion onward, searches regularly use the full budget.
    private static final int[] TYPICAL_NODES = {
            798, 445, 302, 270, 204, 603, 1359, 1359, 1972, 1972, 4141, 9036, 13958, 44558, 77343
    };
    private static final ComputerPlayer.Parameters BEGINNER_PARAMETERS = new ComputerPlayer.Parameters(0, 1, 2500);
    private static final ComputerPlayer.Parameters PROVINCIAL_PARAMETERS =
            new ComputerPlayer.Parameters(skillForElo(PROVINCIAL_ELO), 12, 125_000);
    private static final ComputerPlayer.Parameters WORLD_PARAMETERS =
            new ComputerPlayer.Parameters(skillForElo(WORLD_ELO), 30, 1_060_000);
    private static final ComputerPlayer.Parameters FULL_STRENGTH_PARAMETERS =
            new ComputerPlayer.Parameters(20, 60, 5_500_000);
    private static final int BEGINNER_TIMEOUT = 20;
    private static final int PROVINCIAL_TIMEOUT = 300;
    private static final String PIECES = "kabnrcp";
    private static final int[] COUNTS = {1, 2, 2, 2, 2, 2, 5};

    static {
        LABELS[PROVINCIAL - 2] = "硕士";
        LABELS[PROVINCIAL - 1] = "博士";
        LABELS[PROVINCIAL] = "省冠军";
        LABELS[WORLD] = "世界冠军";
        LABELS[HIGHEST] = "超人类";
    }

    private final ComputerPlayer fallback = new ComputerPlayer();

    static String label(int level) { return LABELS[level]; }
    static String[] labels() { return LABELS.clone(); }

    static ComputerPlayer.Parameters defaults(int level) {
        if (level < LOW_MULTI_PV.length) return BEGINNER_PARAMETERS;
        if (level == WORLD) return WORLD_PARAMETERS;
        if (level == HIGHEST) return FULL_STRENGTH_PARAMETERS;
        return interpolateGrade(level, BEGINNER_PARAMETERS, PROVINCIAL_PARAMETERS);
    }

    static ComputerPlayer.Parameters interpolateGrade(int level, ComputerPlayer.Parameters first,
                                                     ComputerPlayer.Parameters provincial) {
        ComputerPlayer.Parameters p = first.interpolateTo(provincial, (double) (level - DEFAULT) / (PROVINCIAL - DEFAULT));
        int skill = level < LOW_MULTI_PV.length ? BEGINNER_PARAMETERS.skill() : skillForElo(ratedElo(level));
        return new ComputerPlayer.Parameters(skill, p.depth(), p.nodes());
    }

    private static int skillForElo(int elo) {
        return (int) Math.round(Math.pow((elo - 1346.6) / 143.4, 1 / 0.806));
    }

    static int targetElo(int level) {
        int elo = ratedElo(level);
        return elo >= MIN_UCI_ELO ? elo : 0;
    }

    static int ratedElo(int level) {
        return level <= PROVINCIAL ? BEGINNER_ELO + ELO_STEP * level : level == WORLD ? WORLD_ELO : 0;
    }

    static int estimatedElo(int level, ComputerPlayer.Parameters parameters) {
        int target = ratedElo(level);
        if (target != 0) return target;
        return parameters.equals(FULL_STRENGTH_PARAMETERS) ? FULL_STRENGTH_ESTIMATE : 0;
    }

    static int multiPv(int level) {
        return level < LOW_MULTI_PV.length ? LOW_MULTI_PV[level] : 1;
    }

    static int baseTimeoutMillis(int level) {
        if (level < LOW_MULTI_PV.length) return BEGINNER_TIMEOUT;
        if (level == HIGHEST) return 10_000;
        if (level == WORLD) return 2400;
        return (int) Math.round(BEGINNER_TIMEOUT * Math.pow((double) PROVINCIAL_TIMEOUT / BEGINNER_TIMEOUT,
                (double) (level - DEFAULT) / (PROVINCIAL - DEFAULT)));
    }

    static int timeBudgetMillis(SharedPreferences settings, int level) {
        return (int) Math.round(baseTimeoutMillis(level) *
                Math.min(5, Math.max(1, REFERENCE_NPS / (double) nodesPerSecond(settings))));
    }

    static double estimatedMillis(SharedPreferences settings, int level, ComputerPlayer.Parameters parameters) {
        return Math.min(1000.0 * estimatedNodes(level, parameters) / nodesPerSecond(settings),
                timeBudgetMillis(settings, level));
    }

    static int estimatedNodes(int level, ComputerPlayer.Parameters parameters) {
        if (level < TYPICAL_NODES.length) {
            ComputerPlayer.Parameters preset = defaults(level);
            if (parameters.depth() == preset.depth() && parameters.skill() == preset.skill()) {
                return Math.min(TYPICAL_NODES[level], parameters.nodes());
            }
        }
        return parameters.nodes();
    }

    private static int nodesPerSecond(SharedPreferences settings) {
        return Math.max(1, settings.getInt(SPEED_KEY, REFERENCE_NPS));
    }

    static void startCalibration(SharedPreferences settings) {
        if (settings.contains(SPEED_KEY) || !CALIBRATING.compareAndSet(false, true)) return;
        new Thread(() -> {
            try {
                if (!Library.LOADED || ACTIVE_SEARCHES.get() != 0) return;
                int nps = nativeCalibrate(() -> ACTIVE_SEARCHES.get() != 0);
                if (nps > 0) {
                    settings.edit().putInt(SPEED_KEY, nps).apply();
                    Log.i(TAG, "Calibration: " + nps + " nodes/s");
                }
            } catch (LinkageError unavailable) {
                Log.w(TAG, "Native calibration unavailable", unavailable);
            } finally {
                CALIBRATING.set(false);
            }
        }, "hce-calibration").start();
    }

    static int[] previousMoves(Xiangqi.Game game, int ply, Xiangqi.Position[] timeline) {
        int[] result = new int[timeline.length - 1];
        for (int i = 0; i < result.length; i++) {
            Xiangqi.Game.Ply move = game.moveAt(ply - result.length + i + 1);
            result[i] = encode(move.from, move.to);
        }
        return result;
    }

    int[] choose(Xiangqi.Position[] timeline, int[] history, int level, ComputerPlayer.Parameters custom,
                 int timeoutMillis, BooleanSupplier cancelled) {
        if (cancelled.getAsBoolean()) return null;
        int fallbackLevel = Math.min(level, ComputerPlayer.HIGHEST);
        int elo = targetElo(level);
        ComputerPlayer.Parameters parameters = custom == null ? defaults(level) : custom;
        ComputerPlayer.Parameters fallbackParameters = elo == 0 ? custom : parameters;
        ACTIVE_SEARCHES.incrementAndGet();
        try {
            if (Library.LOADED && supported(timeline[0])) {
                Xiangqi.Position current = timeline[timeline.length - 1];
                int[] legal = legalMoves(current, timeline);
                if (cancelled.getAsBoolean() || legal.length == 0) return null;
                if (legal.length == 1) return unpack(legal[0]);
                int move = nativeChoose(timeline[0].fen() + " - - 0 1", history, legal, parameters.skill(), elo,
                        multiPv(level), parameters.depth(), parameters.nodes(), timeoutMillis, cancelled);
                if (cancelled.getAsBoolean()) return null;
                if (Arrays.binarySearch(legal, move) >= 0) {
                    if (LOGGED_NATIVE.compareAndSet(false, true)) Log.i(TAG, "Pikafish HCE search active");
                    return unpack(move);
                }
            }
            return fallback.choose(timeline, fallbackLevel, fallbackParameters, cancelled);
        } catch (LinkageError unavailable) {
            Log.w(TAG, "Native search unavailable", unavailable);
            return fallback.choose(timeline, fallbackLevel, fallbackParameters, cancelled);
        } finally {
            ACTIVE_SEARCHES.decrementAndGet();
        }
    }

    static int[] legalMoves(Xiangqi.Position position, Xiangqi.Position[] timeline) {
        int[] moves = new int[Xiangqi.CELLS * Xiangqi.CELLS];
        int count = 0;
        for (int from = 0; from < Xiangqi.CELLS; from++) {
            if (!position.canSelect(from)) continue;
            for (int to : position.candidateSquares(from)) {
                Xiangqi.Position next = position.play(from, to);
                if (next != null && Repetition.forbidden(timeline, next) == null) {
                    moves[count++] = encode(from, to);
                }
            }
        }
        Arrays.sort(moves, 0, count);
        return Arrays.copyOf(moves, count);
    }

    private static boolean supported(Xiangqi.Position position) {
        if (position.inCheck(!position.redTurn)) return false;
        int[][] counts = new int[2][COUNTS.length];
        for (int cell = 0; cell < Xiangqi.CELLS; cell++) {
            char piece = position.at(cell);
            if (piece == 0) continue;
            int kind = PIECES.indexOf(Character.toLowerCase(piece));
            boolean red = Xiangqi.isRed(piece);
            if (kind < 0 || ++counts[red ? 0 : 1][kind] > COUNTS[kind]) return false;
            if (kind == 0) {
                int file = cell % Xiangqi.WIDTH;
                int rank = cell / Xiangqi.WIDTH;
                if (file < 3 || file > 5 || (red ? rank < 7 : rank > 2)) return false;
            }
        }
        return counts[0][0] == 1 && counts[1][0] == 1;
    }

    private static int encode(int from, int to) { return from * Xiangqi.CELLS + to; }
    private static int[] unpack(int move) { return new int[]{move / Xiangqi.CELLS, move % Xiangqi.CELLS}; }

    private static final class Library {
        static final boolean LOADED = load();

        private static boolean load() {
            try {
                System.loadLibrary("qiya_hce");
                return true;
            } catch (LinkageError unavailable) {
                Log.w(TAG, "Pikafish HCE unavailable", unavailable);
                return false;
            }
        }
    }

    private static native int nativeChoose(String fen, int[] history, int[] allowed, int skill, int elo,
                                           int multiPv, int depth, int nodes, int millis,
                                           BooleanSupplier cancelled);
    private static native int nativeCalibrate(BooleanSupplier cancelled);
}
