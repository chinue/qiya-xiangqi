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
            15, 16, 18, 20, 23, 23, 29, 45
    };
    private static final int[] NODES = {
            45, 84, 280, 1_050, 1_670, 2_270, 3_730, 5_700,
            10_900, 13_700, 27_800, 47_400, 92_000, 187_000, 700_000, 4_500_000
    };
    private static final int[] TIMEOUT_MS = {
            60, 60, 60, 60, 60, 60, 60, 60,
            60, 60, 60, 79, 153, 312, 1_167, 2_812
    };
    // Estimates from paired-opening validation with Cyclone 2007C anchored at 2600.
    private static final int[] CALIBRATED_ELO = {
            101, 273, 422, 638, 800, 950, 1125, 1284,
            1469, 1646, 1815, 1977, 2137, 2328, 2579, 2800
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
        if (level == WORLD) return 2600;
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
        if (level == HIGHEST) return baseTimeoutMillis(level);
        return (int) Math.round(baseTimeoutMillis(level) *
                Math.min(5, Math.max(1, REFERENCE_NPS / (double) nodesPerSecond(settings))));
    }

    static double estimatedMillis(SharedPreferences settings, int level, ComputerPlayer.Parameters parameters) {
        double throughput = nodesPerSecond(settings) * (level == HIGHEST ? 2.0 : 1.0);
        return Math.min(1000.0 * parameters.nodes() / throughput,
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
        return choose(timeline, history, level, custom, timeoutMillis, cancelled, null);
    }

    int[] choose(Xiangqi.Position[] timeline, int[] history, int level, ComputerPlayer.Parameters custom,
                 int timeoutMillis, BooleanSupplier cancelled, java.util.Random variety) {
        if (cancelled.getAsBoolean()) return null;
        long deadline = System.nanoTime() + timeoutMillis * 1_000_000L;
        int fallbackLevel = Math.min(level, ComputerPlayer.HIGHEST);
        ComputerPlayer.Parameters parameters = custom == null ? defaults(level) : searchBudget(custom.depth(), custom.nodes());
        Xiangqi.Position current = timeline[timeline.length - 1];
        BooleanSupplier stop = () -> System.nanoTime() - deadline >= 0 ||
                Thread.currentThread().isInterrupted() || cancelled.getAsBoolean();
        int[] legal = legalMoves(current, timeline, stop);
        if (cancelled.getAsBoolean() || Thread.currentThread().isInterrupted() || legal.length == 0) return null;
        if (legal.length == 1) return unpack(legal[0]);
        int win = immediateWin(current, legal, stop);
        if (cancelled.getAsBoolean()) return null;
        if (win >= 0) return unpack(win);
        int[] preferred = Repetition.preferProgress(current, timeline, legal, stop);
        if (cancelled.getAsBoolean() || Thread.currentThread().isInterrupted()) return null;
        if (System.nanoTime() - deadline >= 0) return unpack(preferred[0]);
        ACTIVE_SEARCHES.incrementAndGet();
        try {
            if (Library.LOADED && supported(timeline[0])) {
                int[] alternate = null;
                if (variety != null && variety.nextInt(3) == 0) {
                    // Reserve at least 90% of the remaining budget for the engine.
                    long now = System.nanoTime();
                    long cutoff = now + (deadline - now) / 10;
                    if (MoveVariety.canCompare(current, () -> System.nanoTime() - cutoff >= 0 || stop.getAsBoolean()))
                        alternate = new int[]{-1, 0};
                }
                if (cancelled.getAsBoolean() || Thread.currentThread().isInterrupted()) return null;
                // searchHistory starts immediately after the last capture. Native replay rebuilds the clock.
                String fen = timeline[0].fen() + " - - 0 1";
                long remaining = deadline - System.nanoTime();
                if (remaining <= 0) return cancelled.getAsBoolean() ? null : unpack(preferred[0]);
                int move = nativeChoose(fen, history, legal, preferred == legal ? null : preferred,
                        parameters.depth(), parameters.nodes(), remaining, level == HIGHEST, cancelled, alternate);
                if (cancelled.getAsBoolean()) return null;
                if (Arrays.binarySearch(legal, move) >= 0) {
                    if (LOGGED_NATIVE.compareAndSet(false, true)) Log.i(TAG, "Pikafish HCE search active");
                    if (variety != null && !stop.getAsBoolean())
                        move = MoveVariety.select(timeline, preferred, move, alternate, level, variety, stop);
                    return cancelled.getAsBoolean() ? null : unpack(move);
                }
            }
        } catch (LinkageError unavailable) {
            Log.w(TAG, "Native search unavailable", unavailable);
        } finally {
            ACTIVE_SEARCHES.decrementAndGet();
        }
        if (cancelled.getAsBoolean() || Thread.currentThread().isInterrupted()) return null;
        int millis = (int) ((deadline - System.nanoTime()) / 1_000_000L);
        return millis > 0 ? fallback.choose(timeline, fallbackLevel, parameters, millis, cancelled)
                : unpack(preferred[0]);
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
        return legalMoves(position, timeline, () -> false);
    }

    private static int[] legalMoves(Xiangqi.Position position, Xiangqi.Position[] timeline, BooleanSupplier stop) {
        int[] moves = new int[Xiangqi.CELLS * Xiangqi.CELLS];
        int count = 0;
        for (int from = 0; from < Xiangqi.CELLS; from++) {
            if (!position.canSelect(from)) continue;
            for (int to : position.candidateSquares(from)) {
                Xiangqi.Position next = position.play(from, to);
                if (next != null && Repetition.forbidden(timeline, next) == null) {
                    moves[count++] = encode(from, to);
                    // A timeout must not look like a side with no legal move.
                    if (stop.getAsBoolean()) return new int[]{moves[0]};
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

    private static native int nativeChoose(String fen, int[] history, int[] allowed, int[] preferred, int depth, int nodes, long budgetNanos,
                                           boolean dualThread, BooleanSupplier cancelled, int[] alternate);
    private static native int nativeCalibrate(BooleanSupplier cancelled);
}
