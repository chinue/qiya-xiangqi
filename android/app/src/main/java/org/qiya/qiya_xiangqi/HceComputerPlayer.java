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
    static final int PROVINCIAL = ComputerPlayer.HIGHEST + 1;
    static final int WORLD = PROVINCIAL + 1;
    static final int HIGHEST = WORLD + 1;
    private static final String[] LABELS = Arrays.copyOf(ComputerPlayer.labels(), HIGHEST + 1);
    private static final int FIRST_GRADE_ELO = 100;
    private static final int ELO_STEP = 170;
    private static final int[] DEPTHS = {
            1, 3, 4, 7, 9, 10, 12, 14,
            15, 16, 18, 20, 23, 23, 37, 60
    };
    private static final int[] NODES = {
            45, 84, 280, 1_050, 1_670, 2_729, 4_000, 6_875,
            10_900, 18_200, 32_000, 58_500, 102_000, 220_000, 3_500_000, 80_000_000
    };
    private static final int[] TIMEOUT_MS = {
            60, 60, 60, 60, 60, 60, 60, 60,
            60, 60, 60, 98, 170, 367, 5_000, 60_000
    };
    // Estimates from paired-opening validation with Cyclone 2007C anchored at 2600.
    private static final int[] CALIBRATED_ELO = {
            101, 252, 432, 617, 776, 947, 1100, 1270,
            1452, 1636, 1808, 1984, 2134, 2325, 2756, 2846
    };
    private static final String PIECES = "kabnrcp";
    private static final int[] COUNTS = {1, 2, 2, 2, 2, 2, 5};

    static {
        LABELS[PROVINCIAL] = "省冠";
        LABELS[WORLD] = "国冠";
        LABELS[HIGHEST] = "超国冠";
    }

    private final ComputerPlayer fallback = new ComputerPlayer();

    static String label(int level) { return LABELS[level]; }
    static String[] labels() { return LABELS.clone(); }

    static int fromPreviousGrade(int level) {
        if (level <= ComputerPlayer.HIGHEST) return Math.max(0, level);
        if (level < ComputerPlayer.HIGHEST + 3) return ComputerPlayer.HIGHEST;
        return Math.min(HIGHEST, level - 2);
    }

    static ComputerPlayer.Parameters defaults(int level) {
        return searchBudget(DEPTHS[level], NODES[level]);
    }

    static int referenceElo(int level, ComputerPlayer.Parameters parameters) {
        if (!parameters.equals(defaults(level))) return 0;
        if (level == HIGHEST) return calibratedElo(level, parameters);
        if (level == WORLD) return 2700;
        return FIRST_GRADE_ELO + level * ELO_STEP;
    }

    static int calibratedElo(int level, ComputerPlayer.Parameters parameters) {
        return parameters.equals(defaults(level)) ? CALIBRATED_ELO[level] : 0;
    }

    static ComputerPlayer.Parameters interpolateGrade(int level, ComputerPlayer.Parameters first,
                                                     ComputerPlayer.Parameters provincial) {
        return searchBudget(first.depth(), first.nodes()).interpolateTo(searchBudget(provincial.depth(), provincial.nodes()),
                (double) (level - DEFAULT) / (PROVINCIAL - DEFAULT));
    }

    static int baseTimeoutMillis(int level) {
        return TIMEOUT_MS[level];
    }

    static ComputerPlayer.Parameters searchBudget(int depth, int nodes) {
        return new ComputerPlayer.Parameters(ComputerPlayer.MAX_SKILL, depth, nodes);
    }

    static int timeBudgetMillis(SharedPreferences settings, int level) {
        return (int) Math.round(baseTimeoutMillis(level) *
                Math.min(5, Math.max(1, REFERENCE_NPS / (double) nodesPerSecond(settings))));
    }

    static double estimatedMillis(SharedPreferences settings, int level, ComputerPlayer.Parameters parameters) {
        return Math.min(1000.0 * parameters.nodes() / nodesPerSecond(settings),
                timeBudgetMillis(settings, level));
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
        ComputerPlayer.Parameters parameters = custom == null ? defaults(level) : searchBudget(custom.depth(), custom.nodes());
        Xiangqi.Position current = timeline[timeline.length - 1];
        int[] legal = legalMoves(current, timeline);
        if (cancelled.getAsBoolean() || legal.length == 0) return null;
        if (legal.length == 1) return unpack(legal[0]);
        int win = immediateWin(current, legal, cancelled);
        if (cancelled.getAsBoolean()) return null;
        if (win >= 0) return unpack(win);
        ACTIVE_SEARCHES.incrementAndGet();
        try {
            if (Library.LOADED && supported(timeline[0])) {
                int move = nativeChoose(timeline[0].fen() + " - - 0 1", history, legal,
                        parameters.depth(), parameters.nodes(), timeoutMillis, cancelled);
                if (cancelled.getAsBoolean()) return null;
                if (Arrays.binarySearch(legal, move) >= 0) {
                    if (LOGGED_NATIVE.compareAndSet(false, true)) Log.i(TAG, "Pikafish HCE search active");
                    return unpack(move);
                }
            }
            return fallback.choose(timeline, fallbackLevel, parameters, timeoutMillis, cancelled);
        } catch (LinkageError unavailable) {
            Log.w(TAG, "Native search unavailable", unavailable);
            return fallback.choose(timeline, fallbackLevel, parameters, timeoutMillis, cancelled);
        } finally {
            ACTIVE_SEARCHES.decrementAndGet();
        }
    }

    private static int immediateWin(Xiangqi.Position position, int[] legal, BooleanSupplier cancelled) {
        int stalemate = -1;
        for (int move : legal) {
            if (cancelled.getAsBoolean()) return -1;
            Xiangqi.Position next = position.play(move / Xiangqi.CELLS, move % Xiangqi.CELLS);
            if (next.hasLegalMove()) continue;
            if (next.inCheck(next.redTurn)) return move;
            if (stalemate < 0) stalemate = move;
        }
        return stalemate;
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

    private static native int nativeChoose(String fen, int[] history, int[] allowed, int depth, int nodes, int millis,
                                           BooleanSupplier cancelled);
    private static native int nativeCalibrate(BooleanSupplier cancelled);
}
