package org.qiya.qiya_xiangqi;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Insets;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.provider.MediaStore;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.SpannableStringBuilder;
import android.text.Layout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.UnderlineSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.DragEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsetsController;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

import androidx.core.content.FileProvider;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.IntConsumer;
import java.util.function.Consumer;

public final class MainActivity extends Activity {
    private static final int GREEN = 0xff285c47;
    private static final int PAPER = 0xfffff9ed;
    private static final int MINT = 0xffe7efe1;
    private static final int MOVE_RED = 0xffa7372a;
    private static final int MOVE_BLACK = 0xff000000;
    private static final int ACCENT_BLUE = 0xff225bb5;
    private static final int BATTLE_TITLE_TEXT_SP = 15;
    private static final int INSTRUCTION_SP = 14;
    private static final String MUTED_KEY = "muted";
    private static final String SPEECH_RATE_KEY = "voice-rate";
    private static final String HINT_MINIMUM_LEVEL_KEY = "hint-minimum-level";
    private static final float[] SPEECH_RATES = {0.5f, 0.8f, 1.0f, 1.2f, 1.5f, 1.8f, 2.0f};
    private static final String VARIETY_KEY = "machine-variety";
    private static final String MACHINE_DELAY_KEY = "machine-delay-millis";
    private static final int MACHINE_VOICE_MIN_DELAY = 1_600;
    private static final int[] MACHINE_DELAYS = {
            100, 200, 300, 500, 700, 1_000, 1_300, MACHINE_VOICE_MIN_DELAY, 2_000
    };

    private SystemVoice voice;
    private boolean muted;
    private boolean voiceUnavailable;
    private TextView voiceNotice;
    private Lesson lesson;
    private Xiangqi.Game game;
    private int selected;
    private int lastFrom;
    private int lastTo;
    private boolean completed;
    private ChessBoard board;
    private TextView prompt;
    private TextView caption;
    private LinearLayout controls;
    private OnBackInvokedCallback sessionBack;
    private Runnable backAction;
    private final BeginnerCourse course = new BeginnerCourse();
    private CourseProgress progress;
    private List<Lesson> practice;
    private int practiceIndex;
    private boolean reviewing;
    private boolean intermediateReview;
    private boolean missed;
    private Lesson originalLesson;
    private boolean showHint;
    private List<Lesson> assessment;
    private final List<Lesson> assessmentMistakes = new ArrayList<>();
    private int answers;
    private ShortGame shortGame;
    private long deadline;
    private final Handler clock = new Handler(Looper.getMainLooper());
    private final Runnable updateClock = this::tick;
    private final Runnable opponentTurn = this::computerTurn;
    private final HceComputerPlayer opponent = new HceComputerPlayer();
    private boolean playingComputer;
    private boolean machineMatch;
    private boolean machinePaused = true;
    private boolean battleScreenVisible;
    private boolean trainingGameVisible;
    private Bundle trainingPractice;
    private Bundle studyState;
    private AdvancedExam.State advancedState;
    private boolean historyVisible;
    private boolean levelPickerVisible;
    private boolean levelPickerRed;
    private boolean foreground;
    private boolean confirmingMachineMatch;
    private boolean playerRed = true;
    private int computerLevel = HceComputerPlayer.DEFAULT;
    private int redMachineLevel = HceComputerPlayer.HIGHEST;
    private int blackMachineLevel = HceComputerPlayer.HIGHEST;
    private SharedPreferences settings;
    private TextView battleTitle;
    private Button upperMachineLevel, lowerMachineLevel;
    private long lastComputerSearchNanos = -1;
    private boolean lastComputerSearchRed;
    private boolean restartPending;
    private volatile int computerRequest;
    private int reviewPly = -1;
    private volatile int hintRequest;
    private int[] battleHint;
    private boolean findingHint;
    private boolean playHintWhenReady;
    private VoiceCopy battleFeedback = VoiceCopy.START;
    private ImageButton previousMove;
    private ImageButton nextMove;
    private ImageButton hintMove;
    private ScrollView moveScroll;
    private LinearLayout moveRows;
    private LinearLayout moveRow;
    private final List<Button> moveButtons = new ArrayList<>();
    private Xiangqi.Game listedGame;
    private String battleFen = Xiangqi.INITIAL_FEN;
    private String battleName = "";
    private SavedPositions savedPositions;
    private BattleArchive battleArchive;
    private BattleArchive.Mode archiveMode;
    private ReplayPage replayPage;
    private EditorPage activeEditor;
    private static final int CAPTURE_BOARD = 501;
    private static final int PICK_BOARD = 502;
    private Uri captureUri;
    private final ExecutorService puzzleWorker = Executors.newSingleThreadExecutor();
    private PracticeCatalog auditedPractice;
    private final Random random = new Random();
    private int puzzleRequest;
    private RoutePuzzle puzzle;
    private RoutePuzzle.Session route;
    private boolean routeFinished;
    private int routeRequestedLimit;
    private PracticeNavigation practiceNavigation;
    private char sequenceChecker = 'R';
    private PracticeGroup activeGroup;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
        }
        // Keep the original preference file so saved battle choices survive upgrades.
        settings = getSharedPreferences("battle-settings", MODE_PRIVATE);
        muted = settings.getBoolean(MUTED_KEY, false);
        migrateBattleGrades();
        voice = new SystemVoice(this, savedSpeechRate(), () -> {
            voiceUnavailable = true;
            updateVoiceNotice();
        });
        MiddleStudy.load();
        progress = new CourseProgress(getSharedPreferences("beginner-course", MODE_PRIVATE));
        savedPositions = new SavedPositions(getSharedPreferences("saved-positions", MODE_PRIVATE));
        battleArchive = new BattleArchive(new File(getFilesDir(), "battle-history"));
        if (Build.VERSION.SDK_INT >= 33) sessionBack = () -> {
            if (backAction != null) backAction.run();
        };
        if (!restoreSession(state)) showHome();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        cancelComputerTurn();
        state.putBoolean("history-visible", historyVisible);
        if (studyState != null) state.putBundle("study-card", studyState);
        if (advancedState != null) state.putIntArray("advanced-exam", advancedState.save());
        if (trainingPractice != null) {
            Bundle saved = new Bundle(trainingPractice);
            saved.putParcelableArrayList("frames", new ArrayList<>(practiceNavigation.snapshots));
            saved.putInt("frame-index", practiceNavigation.index);
            state.putBundle("training-practice", saved);
        }
        else if (trainingGameVisible && game != null) state.putBundle("training-game", saveTrainingGame());
        if (archiveMode != null) {
            state.putInt("archive-mode", archiveMode.ordinal());
            if (replayPage != null) {
                state.putString("archive-name", replayPage.name);
                state.putInt("archive-ply", replayPage.ply);
            }
        }
        if (game != null && hasBattleReview() && trainingPractice == null) {
            savePositionState(state, "battle-fen", battleFen);
            state.putString("battle-name", battleName);
            state.putBoolean("computer", playingComputer);
            state.putBoolean("machine-match", machineMatch);
            state.putBoolean("machine-paused", machinePaused);
            state.putBoolean("level-picker-visible", levelPickerVisible);
            state.putBoolean("level-picker-red", levelPickerRed);
            state.putBoolean("restart-pending", restartPending);
            state.putBoolean("player-red", playerRed);
            state.putInt("grade-level", computerLevel);
            state.putBoolean("short-grade-list", true);
            state.putInt("red-machine-grade-level", redMachineLevel);
            state.putInt("black-machine-grade-level", blackMachineLevel);
            state.putInt("review-ply", reviewPly);
            state.putLong("search-time", lastComputerSearchNanos);
            state.putBoolean("search-red", lastComputerSearchRed);
            state.putString("feedback", battleFeedback.display);
            state.putBoolean("repetition-draw", game.outcome() == Xiangqi.Outcome.REPETITION);
            state.putBoolean("repetition-loss", game.outcome() == Xiangqi.Outcome.REPETITION_LOSS);
            int[] moves = new int[game.plyCount()];
            for (int ply = 1; ply <= moves.length; ply++) {
                Xiangqi.Game.Ply move = game.moveAt(ply);
                moves[ply - 1] = move.from * Xiangqi.CELLS + move.to;
            }
            state.putIntArray("moves", moves);
        }
        if (activeEditor != null) {
            savePositionState(state, "editor-fen", activeEditor.setup.position().fen());
            state.putBoolean("editor-flipped", activeEditor.flipped);
            state.putParcelable("capture-uri", captureUri);
        }
    }

    private static void savePositionState(Bundle state, String key, String fen) {
        try {
            state.putByteArray(key + "-compact", PositionCodec.pack(fen));
        } catch (IllegalArgumentException unsupported) {
            state.putString(key, fen);
        }
    }

    private static String restorePositionState(Bundle state, String key) {
        byte[] compact = state.getByteArray(key + "-compact");
        if (compact != null) {
            try {
                return PositionCodec.unpack(compact).fen();
            } catch (IllegalArgumentException ignored) {
                // Ignore a damaged position and use any legacy state.
            }
        }
        return state.getString(key);
    }

    private Bundle saveTrainingGame() {
        Bundle state = new Bundle();
        state.putBundle("lesson", TrainingState.lesson(lesson));
        state.putBundle("original", TrainingState.lesson(originalLesson));
        state.putParcelableArrayList("practice", TrainingState.lessons(practice));
        state.putParcelableArrayList("assessment", TrainingState.lessons(assessment));
        state.putParcelableArrayList("mistakes", TrainingState.lessons(assessmentMistakes));
        if (activeGroup != null) state.putString("group", activeGroup.key);
        state.putInt("index", practiceIndex);
        state.putInt("answers", answers);
        state.putBoolean("reviewing", reviewing);
        state.putBoolean("intermediate-review", intermediateReview);
        state.putBoolean("completed", completed);
        state.putBoolean("missed", missed);
        state.putBoolean("hint", showHint);
        state.putInt("selected", selected);
        state.putString("feedback", caption.getText().toString());
        savePositionState(state, "opening", game.positionAt(0).fen());
        int[] moves = new int[game.plyCount()];
        for (int i = 0; i < moves.length; i++) {
            Xiangqi.Game.Ply move = game.moveAt(i + 1);
            moves[i] = move.from * Xiangqi.CELLS + move.to;
        }
        state.putIntArray("moves", moves);
        if (shortGame != null) {
            ShortGame.Snapshot saved = shortGame.snapshot();
            state.putString("short-opening", saved.fen());
            state.putInt("short-turns", saved.turns());
            state.putBoolean("short-previous-gift", saved.previousGift());
            state.putBoolean("short-consecutive-gifts", saved.consecutiveGifts());
            state.putLong("short-deadline", deadline);
        }
        return state;
    }

    private void restoreTrainingGame(Bundle state) {
        lesson = TrainingState.lesson(state.getBundle("lesson"));
        originalLesson = TrainingState.lesson(state.getBundle("original"));
        practice = TrainingState.lessons(state.getParcelableArrayList("practice"));
        assessment = TrainingState.lessons(state.getParcelableArrayList("assessment"));
        assessmentMistakes.clear();
        assessmentMistakes.addAll(TrainingState.lessons(state.getParcelableArrayList("mistakes")));
        activeGroup = findPracticeGroup(state.getString("group"));
        practiceIndex = state.getInt("index");
        answers = state.getInt("answers");
        reviewing = state.getBoolean("reviewing");
        intermediateReview = state.getBoolean("intermediate-review");
        completed = state.getBoolean("completed");
        missed = state.getBoolean("missed");
        showHint = state.getBoolean("hint");
        selected = state.getInt("selected", -1);
        String shortOpening = state.getString("short-opening");
        if (shortOpening != null) {
            shortGame = new ShortGame(new ShortGame.Snapshot(shortOpening, state.getInt("short-turns"),
                    state.getBoolean("short-previous-gift"), state.getBoolean("short-consecutive-gifts")));
            deadline = state.getLong("short-deadline");
        }
        game = new Xiangqi.Game(restorePositionState(state, "opening"), shortGame != null && middleTest());
        lastFrom = lastTo = -1;
        for (int move : state.getIntArray("moves")) {
            if (!game.play(move / Xiangqi.CELLS, move % Xiangqi.CELLS)) break;
            lastFrom = move / Xiangqi.CELLS;
            lastTo = move % Xiangqi.CELLS;
        }
        buildGameScreen();
        renderStandardBoard(new VoiceCopy(state.getString("feedback", ""), ""));
        if (lesson != null && completed && assessment == null) {
            int ply = game.plyCount();
            showLessonResult(ply > 0 && lesson.accepts(game.positionAt(ply - 1), lastFrom, lastTo));
        }
    }

    private PracticeGroup findPracticeGroup(String key) {
        if (key == null) return null;
        for (BeginnerCourse.Topic topic : BeginnerCourse.Topic.values()) {
            if (!topic.listed() || topic == BeginnerCourse.Topic.MOVES) continue;
            for (PracticeGroup group : PracticeGroup.of(course, topic)) {
                if (group.key.equals(key)) return group;
            }
        }
        return null;
    }

    private boolean restorePractice(Bundle state) {
        ExerciseReview review = ExerciseReview.restore(state.getString("exercise"));
        reviewing = state.getBoolean("reviewing");
        if (review.key().startsWith("route:")) {
            MovementDrill drill = review.drill();
            puzzle = review.openRoute(drill);
            routeRequestedLimit = state.getInt("requested-limit");
            showRoute(drill);
            restorePracticeFrames(state, frame -> applyRouteFrame(drill, frame));
            return true;
        }
        PracticeGroup group = findPracticeGroup(review.key());
        if (group == null) return false;
        PracticeSequence exercise = review.openSequence(group);
        int[] hint = state.getIntArray("opening-hint");
        if (hint != null && exercise instanceof MateSequence mate) mate.withOpeningHint(hint[0], hint[1]);
        int limit = state.getInt("requested-limit");
        char checker = state.getChar("checker");
        PracticeSequence.Session session = showSequence(group, exercise, limit, checker);
        restorePracticeFrames(state, frame -> applySequenceFrame(group, exercise, session, limit, checker, frame));
        return true;
    }

    private void restorePracticeFrames(Bundle state, Consumer<Bundle> apply) {
        ArrayList<Bundle> frames = state.getParcelableArrayList("frames");
        practiceNavigation.reset();
        for (Bundle frame : frames) practiceNavigation.record(() -> apply.accept(frame), frame);
        practiceNavigation.seek(state.getInt("frame-index"));
    }

    private Bundle practiceState(ExerciseReview review, int limit, String result, VoiceCopy feedback) {
        Bundle state = new Bundle();
        state.putString("exercise", review.stored());
        state.putInt("requested-limit", limit);
        state.putString("result", result);
        state.putString("feedback", feedback.display);
        state.putBoolean("reviewing", reviewing);
        state.putInt("selected", selected);
        state.putInt("last-from", lastFrom);
        state.putInt("last-to", lastTo);
        return state;
    }

    private void restorePracticeSelection(Bundle state) {
        trainingPractice = state;
        selected = state.getInt("selected");
        lastFrom = state.getInt("last-from");
        lastTo = state.getInt("last-to");
        board.suggest(-1, -1);
    }

    private boolean restoreSession(Bundle state) {
        if (state == null) return false;
        AdvancedExam.State exam = AdvancedExam.State.restore(state.getIntArray("advanced-exam"));
        if (exam != null) {
            showAdvancedState(exam);
            return true;
        }
        Bundle savedStudy = state.getBundle("study-card");
        if (savedStudy != null) {
            MiddleStudy.Card card = MiddleStudy.find(savedStudy.getString("id"));
            studyCard(MiddleStudy.Unit.valueOf(savedStudy.getString("unit")), card,
                    savedStudy.getBoolean("multi"), savedStudy.getBoolean("reason"), savedStudy.getBoolean("retry"));
            return true;
        }
        Bundle savedPractice = state.getBundle("training-practice");
        if (savedPractice != null && restorePractice(savedPractice)) return true;
        Bundle savedTrainingGame = state.getBundle("training-game");
        if (savedTrainingGame != null) {
            restoreTrainingGame(savedTrainingGame);
            return true;
        }
        String savedBattleFen = restorePositionState(state, "battle-fen");
        if (savedBattleFen != null) {
            battleFen = savedBattleFen;
            battleName = state.getString("battle-name", "");
            playingComputer = state.getBoolean("computer");
            machineMatch = state.getBoolean("machine-match");
            machinePaused = state.getBoolean("machine-paused", true);
            playerRed = state.getBoolean("player-red");
            computerLevel = state.getInt("grade-level", state.containsKey("level") ?
                    ComputerPlayer.fromLegacyLevel(state.getInt("level")) : savedBattleLevel(false));
            redMachineLevel = state.getInt("red-machine-grade-level",
                    state.getInt("machine-grade-level", savedMachineLevel(true)));
            blackMachineLevel = state.getInt("black-machine-grade-level",
                    state.getInt("machine-grade-level", savedMachineLevel(false)));
            if (!state.getBoolean("short-grade-list")) {
                if (state.containsKey("grade-level")) computerLevel = HceComputerPlayer.fromPreviousGrade(computerLevel);
                if (state.containsKey("red-machine-grade-level") || state.containsKey("machine-grade-level")) {
                    redMachineLevel = HceComputerPlayer.fromPreviousGrade(redMachineLevel);
                }
                if (state.containsKey("black-machine-grade-level") || state.containsKey("machine-grade-level")) {
                    blackMachineLevel = HceComputerPlayer.fromPreviousGrade(blackMachineLevel);
                }
            }
            resetGame();
            int[] moves = state.getIntArray("moves");
            for (int move : moves) {
                if (!game.play(move / Xiangqi.CELLS, move % Xiangqi.CELLS)) break;
                lastFrom = move / Xiangqi.CELLS;
                lastTo = move % Xiangqi.CELLS;
            }
            game.restoreDraw(state.getBoolean("repetition-draw",
                    VoiceCopy.REPETITION_DRAW.display.equals(state.getString("feedback"))));
            if (state.getBoolean("repetition-loss") && game.outcome() == Xiangqi.Outcome.PLAYING) {
                Repetition.Ruling blocked = game.blockedRepetition();
                if (blocked != null) game.forfeitRepetition(blocked);
            }
            pauseMachineAtEnd();
            reviewPly = Math.min(state.getInt("review-ply", -1), game.plyCount() - 1);
            restartPending = state.getBoolean("restart-pending") && game.plyCount() > 0 &&
                    game.outcome() == Xiangqi.Outcome.PLAYING;
            lastComputerSearchRed = state.getBoolean("search-red");
            lastComputerSearchNanos = state.containsKey("search-red") ? state.getLong("search-time", -1) : -1;
            battleFeedback = new VoiceCopy(state.getString("feedback", VoiceCopy.START.display));
        }
        Runnable back = game == null ? this::showHome : this::buildGameScreen;
        String savedEditorFen = restorePositionState(state, "editor-fen");
        if (savedEditorFen != null) {
            captureUri = state.getParcelable("capture-uri");
            activeEditor = new EditorPage(back, new PositionEditor(savedEditorFen),
                    state.getBoolean("editor-flipped"));
        }
        int savedMode = state.getInt("archive-mode", -1);
        if (savedMode >= 0 && savedMode < BattleArchive.Mode.values().length) {
            BattleArchive.Mode mode = BattleArchive.Mode.values()[savedMode];
            Runnable historyBack = () -> showHistory(activeEditor == null ? back : activeEditor::show);
            String name = state.getString("archive-name");
            if (name == null) showBattleHistory(mode, historyBack);
            else openRecordedBattle(mode, name, state.getInt("archive-ply"), historyBack);
            return true;
        }
        if (state.getBoolean("history-visible")) {
            showHistory(activeEditor == null ? back : activeEditor::show);
            return true;
        }
        if (activeEditor != null) {
            activeEditor.show();
            return true;
        }
        if (game == null) return false;
        if (state.getBoolean("level-picker-visible")) selectComputerLevel(state.getBoolean("level-picker-red", playerRed));
        else buildGameScreen();
        return true;
    }

    private LinearLayout screen() { return screen(PAPER); }

    private LinearLayout screen(int backgroundColor) {
        if (replayPage != null) {
            replayPage.pause();
            replayPage = null;
        }
        archiveMode = null;
        battleScreenVisible = false;
        trainingGameVisible = false;
        trainingPractice = null;
        studyState = null;
        advancedState = null;
        practiceNavigation = null;
        historyVisible = false;
        levelPickerVisible = false;
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(backgroundColor);
        if (Build.VERSION.SDK_INT >= 30) {
            root.setOnApplyWindowInsetsListener((view, insets) -> {
                Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
                WindowInsetsController controller = view.getWindowInsetsController();
                if (controller != null) {
                    int lightBars = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS |
                            WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                    controller.setSystemBarsAppearance(lightBars, lightBars);
                }
                return insets;
            });
        }
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        root.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setGravity(Gravity.CENTER_HORIZONTAL);
        body.setPadding(dp(14), dp(8), dp(14), dp(16));
        scroll.addView(body, new ScrollView.LayoutParams(-1, -2));
        setContentView(root);
        return body;
    }

    @SuppressWarnings("deprecation")
    private String appVersion() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException unavailable) {
            return null;
        }
    }

    private CharSequence homeTitle(String version) {
        SpannableStringBuilder label = new SpannableStringBuilder("棋芽");
        label.setSpan(new UnderlineSpan(), 0, label.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        if (TextUtils.isEmpty(version)) return label;
        label.append("  ");
        int versionStart = label.length();
        label.append("v").append(version);
        label.setSpan(new ForegroundColorSpan(ACCENT_BLUE), versionStart, label.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        label.setSpan(new RelativeSizeSpan(.48f), versionStart, label.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return label;
    }

    private void showAbout(String version) {
        ScrollView scroll = new ScrollView(this);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(24), dp(12), dp(24), dp(8));
        scroll.addView(body, new ScrollView.LayoutParams(-1, -2));

        String release = getString(R.string.about_release,
                TextUtils.isEmpty(version) ? getString(R.string.version_unavailable) : "v" + version,
                getString(R.string.release_date));
        add(body, text(release, 16, GREEN, false), 0);
        add(body, text(getString(R.string.about_updates), 17, GREEN, true), 16);
        TextView notes = text("", 15, GREEN, false);
        SpannableStringBuilder highlights = new SpannableStringBuilder();
        for (CharSequence entry : getResources().getTextArray(R.array.release_notes)) {
            if (highlights.length() > 0) highlights.append("\n\n");
            highlights.append(entry);
        }
        notes.setText(highlights);
        notes.setLineSpacing(dp(3), 1);
        notes.setPadding(dp(14), dp(12), dp(14), dp(12));
        notes.setBackground(background(MINT, 12));
        add(body, notes, 8);

        new AlertDialog.Builder(this)
                .setTitle(R.string.about_title)
                .setView(scroll)
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }

    private void showHome() {
        machineMatch = false;
        activeEditor = null;
        puzzleRequest++;
        setBackAction(null);
        LinearLayout body = screen();
        LinearLayout bar = row();
        String version = appVersion();
        TextView brand = text("棋芽", 25, GREEN, true);
        brand.setText(homeTitle(version));
        brand.setFocusable(true);
        brand.setOnClickListener(view -> showAbout(version));
        bar.addView(brand, new LinearLayout.LayoutParams(0, dp(48), 1));
        ImageButton sound = iconButton(muted ? R.drawable.ic_muted : R.drawable.ic_listen,
                muted ? "开声音" : "关声音", () -> {
            muted = !muted;
            settings.edit().putBoolean(MUTED_KEY, muted).apply();
            if (muted) voice.stop();
            else say("声音打开了。");
            showHome();
        });
        bar.addView(sound);
        addSpacedControl(bar, iconButton(R.drawable.ic_settings, "设置", this::showSettings));
        add(body, bar, 6);

        TextView banner = text("学本领", 24, 0xffffffff, true);
        banner.setPadding(dp(20), dp(14), dp(20), dp(14));
        banner.setBackground(background(GREEN, 20));
        add(body, banner, 9);
        add(body, labeledButton(R.drawable.ic_learn, "初级 · 走法入门", 0xffffffff, GREEN,
                this::showBeginner), 6);
        add(body, labeledButton(R.drawable.ic_learn, "中级 · 战术进阶", 0xffffffff, GREEN,
                this::showIntermediate), 5);
        add(body, labeledButton(R.drawable.ic_learn, "高级 · 系统提高", 0xffffffff, GREEN,
                this::enterAdvanced), 5);
        add(body, labeledButton(R.drawable.ic_people, "双人对战", MINT, GREEN,
                () -> startBattle(false, false, Xiangqi.INITIAL_FEN, "")), 12);
        add(body, labeledButton(R.drawable.ic_computer, "人机对战", MINT, GREEN,
                () -> startBattle(true, false, Xiangqi.INITIAL_FEN, "")), 5);
        add(body, labeledButton(R.drawable.ic_board, "摆谱", MINT, GREEN,
                () -> showEditor(this::showHome)), 5);
        voiceNotice = text(VoiceCopy.UNAVAILABLE, 14, GREEN, false);
        add(body, voiceNotice, 8);
        updateVoiceNotice();
    }

    private void showBeginner() { showCourse(false); }

    private void showIntermediate() {
        enterCourse(progress.canEnterIntermediate(course), "答对一题进入中级", () -> showCourse(true));
    }

    private void enterAdvanced() {
        enterCourse(progress.canEnterAdvanced(course), "答对一题进入高级", this::showAdvanced);
    }

    private void enterCourse(boolean ready, String title, Runnable open) {
        if (ready) {
            open.run();
            return;
        }
        MixedQuestion question = new MixedQuestion(random);
        EditText answer = numberInput("");
        answer.setHint("输入答案");
        AlertDialog dialog = numberDialog(title, answer, "进入", question.expression);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            if (enteredNumber(answer) != question.answer) {
                answer.setError("请再算一次");
                answer.selectAll();
                return;
            }
            dialog.dismiss();
            open.run();
        });
    }

    private List<BeginnerCourse.Topic> advancedTopics() {
        return java.util.Arrays.asList(BeginnerCourse.Topic.COMBINATIONS,
                BeginnerCourse.Topic.ADVANCED_MATES, BeginnerCourse.Topic.CLASSICS);
    }

    private void showAdvanced() {
        puzzleRequest++;
        reviewing = false;
        activeGroup = null;
        practice = null;
        route = null;
        LinearLayout body = screen();
        addHeader(body, "高级 · 系统提高", this::showHome);
        for (BeginnerCourse.Topic topic : advancedTopics()) {
            int done = 0, total = 0;
            for (PracticeGroup group : PracticeGroup.of(course, topic)) {
                done += progress.groupCompleted(group);
                total += progress.groupTarget(group);
            }
            add(body, labeledButton(R.drawable.ic_board, topic.title + " · " + done + "/" + total,
                    0xffffffff, GREEN, () -> showPracticeGroups(topic)), 4);
        }
        for (MiddleStudy.Unit unit : MiddleStudy.Unit.values()) {
            if (!unit.advanced) continue;
            int done = progress.studyCount(unit, false) + progress.studyCount(unit, true);
            add(body, labeledButton(unit == MiddleStudy.Unit.RECORD ? R.drawable.ic_history : R.drawable.ic_learn,
                    unit.title + " · " + done + "/" + progress.studyTarget(unit), 0xffffffff, GREEN,
                    () -> showStudy(unit)), 4);
        }
        add(body, labeledButton(R.drawable.ic_reset, "错题回炉", MINT, GREEN, this::advancedReview), 8);
        add(body, labeledButton(R.drawable.ic_confirm, "出口测评", MINT, GREEN, this::advancedIntro), 5);
        if (settings.getBoolean("advanced-passed", false)) add(body, text("★ 高级测评已通过", 15, GREEN, true), 6);
    }

    private void advancedReview() {
        puzzleRequest++;
        activeGroup = null;
        reviewing = true;
        practice = null;
        LinearLayout body = screen();
        addHeader(body, "高级错题回炉", this::showAdvanced);
        int count = addGeneratedReviews(body, false, true);
        for (String key : settings.getStringSet("advanced-retry", java.util.Collections.emptySet())) {
            String[] parts = key.split("/");
            int attempt = Integer.parseInt(parts[0]), index = Integer.parseInt(parts[1]);
            add(body, labeledButton(R.drawable.ic_board, (index < 5 ? "盲摆" : "记谱") + " · 第 " +
                    (attempt + 1) + " 组第 " + (index + 1) + " 题", MINT, GREEN,
                    () -> advancedQuestion(attempt, index, -1, false)), 5);
            count++;
        }
        if (count == 0) add(body, text("今天没有到期的练习。", 16, GREEN, false), 10);
    }

    private void advancedIntro() {
        LinearLayout body = screen();
        addHeader(body, "高级出口测评", this::showAdvanced);
        add(body, text("先观察棋盘，补回消失的棋子。再看箭头，选出正确的棋谱。", 18, GREEN, true), 12);
        add(body, text("盲摆和记谱各 5 题。答对至少 8 题，再口述三个转折点并自评。错题可从高级错题回炉重做。", 16, GREEN, false), 10);
        add(body, labeledButton(R.drawable.ic_next, "开始", MINT, GREEN, () -> {
            int attempt = settings.getInt("advanced-test", 0);
            settings.edit().putInt("advanced-test", attempt + 1).apply();
            advancedQuestion(attempt, 0, 0, false);
        }), 12);
    }

    private void advancedQuestion(int attempt, int index, int score, boolean masked) {
        showAdvancedState(AdvancedExam.State.question(attempt, index, score, masked));
    }

    private void showAdvancedState(AdvancedExam.State state) {
        LinearLayout body = screen();
        advancedState = state;
        if (state.stage() == AdvancedExam.Stage.COMPLETE) {
            addHeader(body, "测评结果", this::showAdvanced);
            add(body, text(state.score() >= 8 ? "★ 高级测评通过" : "再练练盲摆和记谱。", 19, GREEN, true), 12);
            add(body, labeledButton(R.drawable.ic_reset, "错题回炉", MINT, GREEN, this::advancedReview), 12);
            return;
        }
        if (state.stage() == AdvancedExam.Stage.REFLECTION) {
            advancedReflection(body, state);
            return;
        }
        int attempt = state.attempt(), index = state.index(), score = state.score();
        AdvancedExam.Question item = AdvancedExam.question(attempt, index);
        Runnable back = score < 0 ? this::advancedReview : this::advancedIntro;
        String title = (index < 5 ? "盲摆" : "记谱") + " · " + (index + 1) + "/10";
        addHeader(body, title, back);
        if (state.stage() == AdvancedExam.Stage.CORRECT || state.stage() == AdvancedExam.Stage.WRONG) {
            boolean correct = state.stage() == AdvancedExam.Stage.CORRECT;
            add(body, boardInstruction((correct ? "答对了" : "已加入高级错题回炉") + (index < 5 ?
                    " · 看标出的棋子" : " · " + item.correct())), 10);
            if (index < 5) {
                ChessBoard diagram = new ChessBoard(this, new ChessBoard.Input() {
                    public void tap(int at) {}
                    public void drag(int from, int to) {}
                });
                diagram.show(item.board(), item.hidden(), -1, -1, false);
                add(body, diagram, 6);
            } else studyDiagram(body, item.board(), item.from(), item.to());
            add(body, labeledButton(R.drawable.ic_next, score < 0 ? "回到错题回炉" : index == 9 ? "复盘口述" : "下一题",
                    MINT, GREEN, score < 0 ? back : () -> showAdvancedState(state.next())), 8);
            return;
        }
        Consumer<Boolean> grade = correct -> {
            if (advancedState != state) return;
            Set<String> mistakes = new HashSet<>(settings.getStringSet("advanced-retry", java.util.Collections.emptySet()));
            String key = attempt + "/" + index;
            if (correct) mistakes.remove(key);
            else mistakes.add(key);
            settings.edit().putStringSet("advanced-retry", mistakes).apply();
            showAdvancedState(state.grade(correct));
        };
        if (index >= 5) {
            add(body, boardInstruction("箭头所示的红方走法，应该怎样记录？"), 8);
            studyDiagram(body, item.board(), item.from(), item.to());
            choiceButtons(body, item.correct(), item.other(), grade);
        } else if (state.stage() == AdvancedExam.Stage.QUESTION) {
            add(body, boardInstruction("记住各个棋子的位置，再点「记好了」。"), 8);
            studyDiagram(body, item.board(), -1, -1);
            add(body, labeledButton(R.drawable.ic_next, "记好了", MINT, GREEN,
                    () -> advancedQuestion(attempt, index, score, true)), 8);
        } else {
            add(body, boardInstruction("点出消失的" + VoiceCopy.namedPiece(item.board().at(item.hidden())) + "原来的位置。"), 8);
            ChessBoard diagram = new ChessBoard(this, new ChessBoard.Input() {
                public void tap(int at) { if (at == item.hidden() || item.board().at(at) == 0) grade.accept(at == item.hidden()); }
                public void drag(int from, int to) { }
            });
            diagram.show(item.masked(), -1, -1, -1, true);
            add(body, diagram, 6);
        }
    }

    private void advancedReflection(LinearLayout body, AdvancedExam.State state) {
        addHeader(body, "复盘口述", this::showAdvanced);
        add(body, text("盲摆与记谱答对 " + state.score() + " / 10", 19, GREEN, true), 12);
        add(body, text("回想一盘输棋，向家人讲出三个转折点。每次说清当时的威胁、自己走了什么，以及下次会怎样改。", 16, GREEN, false), 10);
        add(body, text("口述由自己或家人核对，应用不录音。", 14, GREEN, false), 8);
        String[] points = {"开局 · 哪一步丢了先手？", "中局 · 哪一步错过了机会？", "残局 · 最后一次防守机会在哪里？"};
        Button confirm = labeledButton(R.drawable.ic_confirm, "完成自评", MINT, GREEN, () -> {
            AdvancedExam.State result = advancedState.complete();
            if (result.score() >= 8) settings.edit().putBoolean("advanced-passed", true).apply();
            showAdvancedState(result);
        });
        confirm.setEnabled(state.checks() == 7);
        for (int i = 0; i < points.length; i++) {
            int bit = i;
            android.widget.CheckBox check = new android.widget.CheckBox(this);
            check.setText(points[i]);
            check.setTextColor(GREEN);
            check.setMinHeight(dp(48));
            check.setChecked((state.checks() & (1 << bit)) != 0);
            check.setOnCheckedChangeListener((v, selected) -> {
                advancedState = advancedState.check(bit, selected);
                confirm.setEnabled(advancedState.checks() == 7);
            });
            add(body, check, 6);
        }
        add(body, confirm, 10);
    }

    private void showCourse(boolean intermediate) {
        puzzleRequest++;
        reviewing = false;
        route = null;
        activeGroup = null;
        LinearLayout body = screen();
        addHeader(body, intermediate ? "中级 · 战术进阶" : "初级 · 走法入门", this::showHome);
        if (!intermediate) {
            int done = 0;
            int target = 0;
            for (MovementDrill drill : MovementDrill.values()) {
                done += progress.drillCompleted(drill, course);
                target += progress.drillTarget(drill);
            }
            add(body, labeledButton(R.drawable.ic_learn, "走法 · " + done + "/" + target,
                    0xffffffff, GREEN, this::showMovementList), 4);
        }
        for (BeginnerCourse.Topic group : BeginnerCourse.topics(intermediate)) {
            if (group == BeginnerCourse.Topic.MOVES || !group.listed()) continue;
            int done = 0;
            int target = 0;
            for (PracticeGroup entry : PracticeGroup.of(course, group)) {
                done += progress.groupCompleted(entry);
                target += progress.groupTarget(entry);
            }
            String label = group.title + " · " + done + "/" + target;
            int icon = group == BeginnerCourse.Topic.ESCAPES ? R.drawable.ic_shield :
                    group == BeginnerCourse.Topic.MATES ? R.drawable.ic_confirm : R.drawable.ic_learn;
            add(body, labeledButton(icon, label, 0xffffffff, GREEN,
                    () -> showPracticeGroups(group)), 4);
        }
        if (intermediate) {
            for (MiddleStudy.Unit unit : MiddleStudy.Unit.values()) {
                if (unit.advanced) continue;
                int count = progress.studyCount(unit, false) + progress.studyCount(unit, true);
                add(body, labeledButton(unit == MiddleStudy.Unit.REVIEW ? R.drawable.ic_history : R.drawable.ic_learn,
                        unit.title + " · " + count + "/" + progress.studyTarget(unit),
                        0xffffffff, GREEN, () -> showStudy(unit)), 4);
            }
        }
        add(body, labeledButton(R.drawable.ic_reset, "错题回炉", MINT, GREEN,
                () -> showReview(intermediate)), 8);
        if (intermediate) {
            add(body, labeledButton(R.drawable.ic_confirm, "出口测评", MINT, GREEN, this::showMiddleAssessment), 5);
        }
        if (!intermediate) {
            add(body, labeledButton(R.drawable.ic_confirm, "出口测评", MINT, GREEN, this::showAssessmentIntro), 5);
            if (progress.passed()) add(body, text("★ 初级已通过 · 中级已解锁", 15, GREEN, true), 6);
        }
        voiceNotice = text(VoiceCopy.UNAVAILABLE, 14, GREEN, false);
        add(body, voiceNotice, 8);
        updateVoiceNotice();
    }

    private void showSettings() {
        LinearLayout body = screen();
        addHeader(body, "设置", this::showHome);
        add(body, labeledButton(R.drawable.ic_computer, "默认棋力", MINT, GREEN, this::showBattleDefaults), 5);
        add(body, labeledButton(R.drawable.ic_hint,
                "提示最低棋力  ·  " + HceComputerPlayer.label(hintMinimumLevel()), MINT, GREEN,
                this::showHintMinimumPicker), 5);
        add(body, labeledButton(R.drawable.ic_settings, "棋力参数", MINT, GREEN, this::showSearchParameters), 5);
        add(body, labeledButton(R.drawable.ic_listen, "语音倍速  ·  " + speechRateLabel(savedSpeechRate()),
                MINT, GREEN, this::showSpeechSettings), 5);
        add(body, labeledButton(R.drawable.ic_play, "双机对战等待时间  ·  " + machineDelayLabel(machineDelay()),
                MINT, GREEN, this::showMachineDelaySettings), 5);
        add(body, labeledButton(R.drawable.ic_learn, "练习题量", MINT, GREEN,
                () -> askParent(this::showPracticeSettings)), 5);
        add(body, labeledButton(R.drawable.ic_next, "多步练习步数", MINT, GREEN, this::showMultiStepSettings), 5);
        Switch variety = new Switch(this);
        variety.setText(R.string.machine_variety);
        variety.setTextColor(GREEN);
        variety.setMinHeight(dp(48));
        variety.setPadding(dp(12), 0, dp(12), 0);
        variety.setBackground(background(MINT, 13));
        variety.setChecked(settings.getBoolean(VARIETY_KEY, true));
        variety.setOnCheckedChangeListener((v, enabled) -> settings.edit().putBoolean(VARIETY_KEY, enabled).apply());
        add(body, variety, 5);
        boolean advancedHints = settings.getBoolean("advanced-hints", true);
        add(body, labeledButton(R.drawable.ic_hint, "高级解题提示 · " + (advancedHints ? "开" : "关"), MINT, GREEN, () -> {
            settings.edit().putBoolean("advanced-hints", !advancedHints).apply();
            showSettings();
        }), 5);
        for (BattleArchive.Mode mode : BattleArchive.Mode.values()) {
            Switch autoSave = new Switch(this);
            autoSave.setText("自动保存" + mode.label);
            autoSave.setTextColor(GREEN);
            autoSave.setMinHeight(dp(48));
            autoSave.setPadding(dp(12), 0, dp(12), 0);
            autoSave.setBackground(background(MINT, 13));
            autoSave.setChecked(settings.getBoolean(mode.settingKey(), false));
            autoSave.setOnCheckedChangeListener((button, checked) ->
                    settings.edit().putBoolean(mode.settingKey(), checked).apply());
            add(body, autoSave, 5);
        }
    }

    private int hintMinimumLevel() {
        return settings.getInt(HINT_MINIMUM_LEVEL_KEY, HceComputerPlayer.PROVINCIAL);
    }

    private void showHintMinimumPicker() {
        showGradePicker("提示最低棋力", hintMinimumLevel(), this::showSettings, level -> {
            settings.edit().putInt(HINT_MINIMUM_LEVEL_KEY, level).apply();
            showSettings();
        });
    }

    private void showSearchParameters() {
        LinearLayout body = screen();
        addHeader(body, "棋力参数", this::showSettings);
        add(body, labeledButton(R.drawable.ic_edit, "自动填充中间等级", MINT, GREEN,
                this::confirmFillSearchParameters), 5);
        for (int level = HceComputerPlayer.DEFAULT; level <= HceComputerPlayer.HIGHEST; level++) {
            int selected = level;
            ComputerPlayer.Parameters p = searchParameters(level);
            String label = HceComputerPlayer.label(level) + " • " + searchEstimate(level, p);
            Button summary = labeledButton(R.drawable.ic_edit, label, 0xffffffff, GREEN,
                    () -> editSearchParameters(selected));
            summary.setPadding(dp(8), dp(8), dp(8), dp(8));
            summary.setCompoundDrawablePadding(dp(6));
            fitSingleLineOnLayout(summary, 12);
            add(body, summary, 5);
        }
    }

    private void editSearchParameters(int level) {
        LinearLayout body = screen();
        addHeader(body, HceComputerPlayer.label(level) + "棋力参数", this::showSearchParameters);
        ComputerPlayer.Parameters current = searchParameters(level);
        add(body, text(searchEstimate(level, current), 15, GREEN, false), 6);
        add(body, text("等级分以象棋旋风 2007C 的 2600 分为基准。自定义参数需另测。", 14, GREEN, false), 6);
        int calibratedElo = HceComputerPlayer.calibratedElo(level, current);
        if (calibratedElo > 0 && level != HceComputerPlayer.HIGHEST) {
            add(body, text("对测估算 " + calibratedElo + " Elo", 14, GREEN, false), 6);
        }
        add(body, text("先检查一步将死或困毙，再由皮卡鱼 HCE 搜索合法着。", 14, GREEN, false), 6);
        EditText depth = addSearchParameterInput(body, "搜索深度（1–" + ComputerPlayer.MAX_DEPTH + "）", current.depth());
        EditText nodes = addSearchParameterInput(body, "搜索节点上限", current.nodes());
        add(body, labeledButton(R.drawable.ic_confirm, "保存", GREEN, 0xffffffff, () -> {
            int depthValue = enteredNumber(depth);
            int nodeValue = enteredNumber(nodes);
            if (depthValue < 1 || depthValue > ComputerPlayer.MAX_DEPTH) {
                depth.setError("请输入 1 到 " + ComputerPlayer.MAX_DEPTH);
                depth.requestFocus();
            } else if (nodeValue < 1) {
                nodes.setError("请输入 1 到 2147483647");
                nodes.requestFocus();
            } else {
                SharedPreferences.Editor editor = settings.edit();
                putSearchParameters(editor, level, HceComputerPlayer.searchBudget(depthValue, nodeValue));
                editor.apply();
                showSearchParameters();
            }
        }), 12);
        String key = "search." + level + ".";
        if (settings.contains(key + "depth")) {
            add(body, labeledButton(R.drawable.ic_reset, "恢复本档默认参数", MINT, GREEN, () -> {
                settings.edit().remove(key + "skill").remove(key + "depth").remove(key + "nodes").apply();
                showSearchParameters();
            }), 5);
        }
    }

    private String searchEstimate(int level, ComputerPlayer.Parameters parameters) {
        int elo = HceComputerPlayer.referenceElo(level, parameters);
        String rating = elo == 0 ? "Elo 未测" :
                (level == HceComputerPlayer.HIGHEST ? "估算 " : "目标 ") + elo + " Elo";
        double millis = HceComputerPlayer.estimatedMillis(settings, level, parameters);
        int timeout = HceComputerPlayer.timeBudgetMillis(settings, level);
        return rating + " • 深度 " + parameters.depth() + " • " + parameters.nodes() + " 节点" +
                " • 每步约 " + searchDuration(millis) + " • 上限 " + searchDuration(timeout);
    }

    private String searchDuration(double millis) {
        if (millis >= 1000) return String.format(Locale.ROOT, "%.1f 秒", millis / 1000);
        return String.format(Locale.ROOT, millis >= 10 ? "%.0f ms" : "%.1f ms", millis);
    }

    private EditText addSearchParameterInput(LinearLayout body, String label, int value) {
        EditText input = numberInput(Integer.toString(value));
        input.setId(View.generateViewId());
        TextView title = text(label, 15, GREEN, true);
        title.setLabelFor(input.getId());
        add(body, title, 8);
        add(body, input, 0);
        return input;
    }

    private void confirmFillSearchParameters() {
        String lowest = HceComputerPlayer.label(HceComputerPlayer.DEFAULT);
        String highest = HceComputerPlayer.label(HceComputerPlayer.PROVINCIAL);
        new AlertDialog.Builder(this)
                .setTitle("自动填充中间等级")
                .setMessage("按" + lowest + "和" + highest + "的参数等比计算，替换中间等级的参数。")
                .setNegativeButton("取消", null)
                .setPositiveButton("填充", (dialog, which) -> fillSearchParameters())
                .show();
    }

    private void fillSearchParameters() {
        int first = HceComputerPlayer.DEFAULT;
        int last = HceComputerPlayer.PROVINCIAL;
        ComputerPlayer.Parameters lowest = searchParameters(first);
        ComputerPlayer.Parameters highest = searchParameters(last);
        SharedPreferences.Editor editor = settings.edit();
        for (int level = first + 1; level < last; level++) {
            putSearchParameters(editor, level, HceComputerPlayer.interpolateGrade(level, lowest, highest));
        }
        editor.apply();
        showSearchParameters();
        Toast.makeText(this, "已填充中间等级", Toast.LENGTH_SHORT).show();
    }

    private ComputerPlayer.Parameters searchParameters(int level) {
        ComputerPlayer.Parameters defaults = HceComputerPlayer.defaults(level);
        String key = "search." + level + ".";
        return HceComputerPlayer.searchBudget(settings.getInt(key + "depth", defaults.depth()),
                settings.getInt(key + "nodes", defaults.nodes()));
    }

    private ComputerPlayer.Parameters customSearchParameters(int level) {
        return settings.contains("search." + level + ".depth") ? searchParameters(level) : null;
    }

    private void putSearchParameters(SharedPreferences.Editor editor, int level, ComputerPlayer.Parameters p) {
        String key = "search." + level + ".";
        editor.remove(key + "skill").putInt(key + "depth", p.depth()).putInt(key + "nodes", p.nodes());
    }

    private void showBattleDefaults() {
        LinearLayout body = screen();
        addHeader(body, "默认棋力", this::showSettings);
        add(body, labeledButton(R.drawable.ic_computer,
                "人机默认  ·  " + HceComputerPlayer.label(defaultBattleLevel(false)), MINT, GREEN,
                () -> showDefaultGradePicker(false)), 5);
        add(body, labeledButton(R.drawable.ic_computer,
                "双机默认  ·  " + HceComputerPlayer.label(defaultBattleLevel(true)), MINT, GREEN,
                () -> showDefaultGradePicker(true)), 5);
    }

    private void showDefaultGradePicker(boolean dualMachine) {
        LinearLayout body = showGradePicker(dualMachine ? "双机默认棋力" : "人机默认棋力",
                defaultBattleLevel(dualMachine), this::showBattleDefaults, level -> {
                    settings.edit().putInt(defaultLevelKey(dualMachine), level).apply();
                    showDefaultGradePicker(dualMachine);
                });
        if (settings.contains(battleLevelKey(dualMachine)) || dualMachine &&
                (settings.contains(machineLevelKey(true)) || settings.contains(machineLevelKey(false)))) {
            String current = dualMachine ? "紅方 " + HceComputerPlayer.label(savedMachineLevel(true)) + " · 黑方 " +
                    HceComputerPlayer.label(savedMachineLevel(false)) : HceComputerPlayer.label(savedBattleLevel(false));
            add(body, text("对弈沿用上次选择：" + current, 15, GREEN, false), 12);
            add(body, labeledButton(R.drawable.ic_reset, "对弈使用默认棋力", MINT, GREEN, () -> {
                SharedPreferences.Editor edit = settings.edit().remove(battleLevelKey(dualMachine));
                if (dualMachine) edit.remove(machineLevelKey(true)).remove(machineLevelKey(false));
                edit.apply();
                showDefaultGradePicker(dualMachine);
            }), 5);
        }
    }

    private float savedSpeechRate() {
        return settings.getFloat(SPEECH_RATE_KEY, SystemVoice.DEFAULT_RATE);
    }

    private String speechRateLabel(float rate) {
        return String.format(Locale.ROOT, "%.1f 倍", rate);
    }

    private void showSpeechSettings() {
        LinearLayout body = screen();
        addHeader(body, "语音倍速", this::showSettings);
        float current = savedSpeechRate();
        for (float rate : SPEECH_RATES) {
            boolean selected = rate == current;
            Button option = labeledButton(R.drawable.ic_listen, speechRateLabel(rate),
                    selected ? MINT : 0xffffffff, GREEN, () -> {
                        settings.edit().putFloat(SPEECH_RATE_KEY, rate).apply();
                        voice.setSpeechRate(rate);
                        showSpeechSettings();
                        say("语音播放速度已调整。");
                    });
            option.setSelected(selected);
            add(body, option, 5);
        }
    }

    private int machineDelay() {
        return settings.getInt(MACHINE_DELAY_KEY, MACHINE_VOICE_MIN_DELAY);
    }

    private boolean fastMachineMatch() {
        return machineMatch && machineDelay() < MACHINE_VOICE_MIN_DELAY;
    }

    private String machineDelayLabel(int millis) {
        String seconds = String.format(Locale.ROOT, "%.1f 秒", millis / 1_000.0);
        return millis < MACHINE_VOICE_MIN_DELAY ? seconds + " · 语音关闭" : seconds;
    }

    private void showMachineDelaySettings() {
        LinearLayout body = screen();
        addHeader(body, "双机对战等待时间", this::showSettings);
        int current = machineDelay();
        Button[] options = new Button[MACHINE_DELAYS.length];
        ColorStateList optionColors = new ColorStateList(
                new int[][]{{android.R.attr.state_selected}, {}}, new int[]{MINT, 0xffffffff});
        for (int i = 0; i < options.length; i++) {
            int millis = MACHINE_DELAYS[i];
            Button option = labeledButton(R.drawable.ic_play, machineDelayLabel(millis), 0xffffffff, GREEN,
                    () -> selectMachineDelay(millis, () -> {
                        for (int j = 0; j < options.length; j++) {
                            options[j].setSelected(MACHINE_DELAYS[j] == millis);
                        }
                    }));
            GradientDrawable surface = background(0xffffffff, 13);
            surface.setColor(optionColors);
            option.setBackground(new android.graphics.drawable.RippleDrawable(
                    ColorStateList.valueOf(0x33285c47), surface, null));
            options[i] = option;
            option.setSelected(millis == current);
            add(body, option, 5);
        }
    }

    private void selectMachineDelay(int millis, Runnable updateSelection) {
        Runnable save = () -> {
            settings.edit().putInt(MACHINE_DELAY_KEY, millis).apply();
            updateSelection.run();
        };
        if (millis < MACHINE_VOICE_MIN_DELAY) {
            new AlertDialog.Builder(this)
                    .setTitle("关闭双机对战语音？")
                    .setMessage("等待时间低于 1.6 秒时，双机对战会自动关闭语音提示。")
                    .setNegativeButton("取消", null)
                    .setPositiveButton("确定", (dialog, button) -> save.run())
                    .show();
        } else {
            save.run();
        }
    }

    private void showPracticeSettings() {
        LinearLayout body = screen();
        addHeader(body, "练习题量", this::showSettings);
        add(body, labeledButton(R.drawable.ic_learn, BeginnerCourse.Topic.MOVES.title, MINT, GREEN,
                this::showDrillSettings), 5);
        for (BeginnerCourse.Topic topic : BeginnerCourse.Topic.values()) {
            if (topic == BeginnerCourse.Topic.MOVES || !topic.listed()) continue;
            add(body, labeledButton(R.drawable.ic_learn, topic.title, MINT, GREEN,
                    () -> showGroupSettings(topic)), 5);
        }
        for (MiddleStudy.Unit unit : MiddleStudy.Unit.values()) {
            add(body, labeledButton(R.drawable.ic_learn, unit.title + " · " + progress.studyTarget(unit) + " 题",
                    MINT, GREEN, () -> editPracticeTarget(unit.title, progress.studyTarget(unit),
                            n -> progress.setStudyTarget(unit, n), this::showPracticeSettings, unit.cards.size() * 2)), 5);
        }
    }

    private void showMultiStepSettings() {
        LinearLayout body = screen();
        addHeader(body, "多步练习步数", this::showSettings);
        for (CourseProgress.MultiStep practice : CourseProgress.MultiStep.values()) {
            if (practice.maximum == 2) {
                add(body, text("多步" + practice.label + " · 2步", 17, GREEN, true), 5);
                continue;
            }
            int icon = practice == CourseProgress.MultiStep.PROTECTION ? R.drawable.ic_shield : R.drawable.ic_next;
            add(body, labeledButton(icon, "多步" + practice.label + " · 最多" + progress.multiSteps(practice) + "步",
                    MINT, GREEN, () -> showMultiStepPicker(practice)), 5);
        }
    }

    private void showMultiStepPicker(CourseProgress.MultiStep practice) {
        LinearLayout body = screen();
        addHeader(body, "多步" + practice.label, this::showMultiStepSettings);
        for (int steps = 2; steps <= practice.maximum; steps++) {
            int choice = steps;
            boolean selected = steps == progress.multiSteps(practice);
            Button button = labeledButton(R.drawable.ic_next, "最多" + steps + "步", selected ? MINT : 0xffffffff,
                    GREEN, () -> {
                        progress.setMultiSteps(practice, choice);
                        showMultiStepSettings();
                    });
            button.setSelected(selected);
            add(body, button, 5);
        }
    }

    private void startBattle(boolean computer, boolean dualMachine, String fen, String name) {
        activeGroup = null;
        practice = null;
        reviewing = false;
        assessment = null;
        shortGame = null;
        clock.removeCallbacksAndMessages(null);
        computerRequest++;
        playingComputer = computer;
        setMachineMatch(dualMachine);
        machinePaused = true;
        playerRed = true;
        computerLevel = savedBattleLevel(false);
        redMachineLevel = savedMachineLevel(true);
        blackMachineLevel = savedMachineLevel(false);
        battleFen = fen;
        battleName = name;
        openLesson(null);
    }

    private void showReview(boolean intermediate) {
        puzzleRequest++;
        activeGroup = null;
        reviewing = true;
        intermediateReview = intermediate;
        practice = progress.due(course, intermediate);
        LinearLayout body = screen();
        addHeader(body, "错题回炉", () -> showCourse(intermediate));
        if (addGeneratedReviews(body, intermediate) == 0 && practice.isEmpty()) {
            add(body, text("今天没有到期的练习。", 16, GREEN, false), 10);
        }
        for (int index = 0; index < practice.size(); index++) {
            Lesson item = practice.get(index);
            int choice = index;
            String label = (index + 1) + "  " + item.title + (progress.completed(item) ? "  ★" : "");
            add(body, labeledButton(pieceIcon(item.iconPiece), label, 0xffffffff, GREEN, () -> {
                practiceIndex = choice;
                openLesson(item);
            }), 4);
        }
    }

    private int addGeneratedReviews(LinearLayout body, boolean intermediate) {
        return addGeneratedReviews(body, intermediate, false);
    }

    private int addGeneratedReviews(LinearLayout body, boolean intermediate, boolean advanced) {
        List<PracticeGroup> groups = new ArrayList<>();
        for (BeginnerCourse.Topic topic : advanced ? advancedTopics() : BeginnerCourse.topics(intermediate)) {
            if (topic.listed() && topic != BeginnerCourse.Topic.MOVES) groups.addAll(PracticeGroup.of(course, topic));
        }
        int count = 0;
        if (intermediate || advanced) {
            for (MiddleStudy.Unit unit : MiddleStudy.Unit.values()) {
                if (unit.advanced != advanced) continue;
                for (MiddleStudy.Card card : unit.cards) {
                    for (boolean multi : new boolean[]{false, true}) {
                        if (!progress.studyMissed(card, multi)) continue;
                        count++;
                        add(body, labeledButton(R.drawable.ic_reset, unit.title + " · " + (multi ? "两步" : "一步") +
                                " " + card.id().substring(card.id().lastIndexOf('-') + 1), MINT, GREEN,
                                () -> studyCard(unit, card, multi, false, true)), 4);
                    }
                }
            }
        }
        for (ExerciseReview entry : progress.practiceReview()) {
            try {
                if (!intermediate && !advanced && entry.key().startsWith("route:")) {
                    MovementDrill drill = entry.drill();
                    RoutePuzzle reviewedRoute = entry.openRoute(drill);
                    if (drill.requiresCapture() && !reviewedRoute.capture) continue;
                    add(body, labeledButton(pieceIcon(drill.piece), drill.title, 0xffffffff, GREEN, () -> {
                        puzzle = reviewedRoute;
                        showRoute(drill);
                    }), 4);
                    count++;
                    continue;
                }
                for (PracticeGroup group : groups) {
                    if (!group.key.equals(entry.key())) continue;
                    PracticeSequence exercise = entry.openSequence(group);
                    if (exercise instanceof PatternExercise pattern && !pattern.matchesCurrentTheme()) continue;
                    char checker = exercise instanceof MateSequence mate ? mate.checker : 0;
                    add(body, labeledButton(groupIcon(group), group.title, 0xffffffff, GREEN,
                            () -> showSequence(group, exercise, exercise.limit, checker)), 4);
                    count++;
                    break;
                }
            } catch (IllegalArgumentException | IndexOutOfBoundsException ignored) {
                // Invalid saved reviews do not block the rest of the list.
            }
        }
        return count;
    }

    private void showPracticeGroups(BeginnerCourse.Topic topic) {
        puzzleRequest++;
        activeGroup = null;
        practice = null;
        reviewing = false;
        LinearLayout body = screen();
        addHeader(body, topic.title, topic.advanced() ? this::showAdvanced : () -> showCourse(topic.intermediate()));
        for (PracticeGroup group : PracticeGroup.of(course, topic)) {
            String label = group.title + "  " + progress.groupCompleted(group) + "/" + progress.groupTarget(group);
            add(body, labeledButton(groupIcon(group), label, 0xffffffff, GREEN,
                    () -> {
                        if (group.stepwise()) showSequenceOptions(group);
                        else generateGroupLesson(group);
                    }), 5);
        }
    }

    private Drawable groupIcon(PracticeGroup group) {
        if (group.topic.advanced() || group.topic == BeginnerCourse.Topic.FINISHES) return getDrawable(R.drawable.ic_confirm);
        if (group.templates.isEmpty()) return pieceIcon(group.iconPiece);
        TacticalPattern tactic = group.templates.get(0).tactic;
        if (group.topic == BeginnerCourse.Topic.CAPTURES || (tactic != null && tactic.singlePiece())) {
            return pieceIcon(group.iconPiece);
        }
        return getDrawable(group.topic == BeginnerCourse.Topic.ESCAPES ? R.drawable.ic_shield : R.drawable.ic_confirm);
    }

    private void generateGroupLesson(PracticeGroup group) {
        Set<String> recent = new HashSet<>();
        recent.add(progress.lastGroupBoard(group));
        if (activeGroup != null && activeGroup.key.equals(group.key) && lesson != null) {
            recent.add(lesson.fen);
            recent.add(originalLesson.fen);
        }
        Set<String> solved = progress.groupExclusions(group);
        Lesson generated = LessonVariants.generate(group.templates, solved, recent, random);
        activeGroup = group;
        progress.rememberGroupBoard(group, generated.fen);
        openLesson(generated);
    }

    private void addHeader(LinearLayout body, String name, Runnable back, View... actions) {
        setBackAction(back);
        LinearLayout bar = row();
        bar.addView(iconButton(R.drawable.ic_back, "返回", back));
        TextView title = text(name, 22, GREEN, true);
        title.setPadding(dp(actions.length >= 4 ? 5 : 10), 0, actions.length >= 4 ? 0 : dp(6), 0);
        if (actions.length >= 4 && getResources().getConfiguration().screenWidthDp < 348) {
            title.setTextSize(14);
            title.setMaxLines(2);
        } else if (actions.length >= 3) fitSingleLineOnLayout(title, 22);
        bar.addView(title, new LinearLayout.LayoutParams(0, dp(48), 1));
        for (View action : actions) addSpacedControl(bar, action);
        add(body, bar, 8);
    }

    private String drillLabel(MovementDrill drill) {
        return drill.title + "  " + progress.drillCompleted(drill, course) + "/" + progress.drillTarget(drill);
    }

    private void showMovementList() {
        puzzleRequest++;
        reviewing = false;
        activeGroup = null;
        route = null;
        lesson = null;
        game = null;
        practice = null;
        LinearLayout body = screen(0xffffffff);
        addHeader(body, "走法", this::showBeginner);
        for (MovementDrill drill : MovementDrill.values()) {
            add(body, labeledButton(pieceIcon(drill.piece), drillLabel(drill), 0xffffffff, GREEN,
                    () -> openMovementDrill(drill)), 5);
        }
    }

    private void askParent(Runnable verified) {
        int left = 5 + random.nextInt(12);
        int right = 5 + random.nextInt(12);
        EditText answer = numberInput("");
        String question = left + " + " + right + " =";
        answer.setHint(question);
        AlertDialog dialog = numberDialog("家长验证", answer, "进入");
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            if (enteredNumber(answer) == left + right) {
                dialog.dismiss();
                verified.run();
            } else {
                answer.setError("请再算一次");
            }
        });
    }

    private void showDrillSettings() {
        LinearLayout body = screen();
        addHeader(body, "设置走法题量", this::showPracticeSettings);
        for (MovementDrill drill : MovementDrill.values()) {
            add(body, labeledButton(pieceIcon(drill.piece), drill.title + "  " + progress.drillTarget(drill) + " 题",
                    0xffffffff, GREEN, () -> editPracticeTarget(drill.title, progress.drillTarget(drill),
                            target -> progress.setDrillTarget(drill, target), this::showDrillSettings)), 5);
        }
    }

    private void showGroupSettings(BeginnerCourse.Topic topic) {
        LinearLayout body = screen();
        addHeader(body, topic.title + "题量", this::showPracticeSettings);
        for (PracticeGroup group : PracticeGroup.of(course, topic)) {
            add(body, labeledButton(groupIcon(group), group.title + "  " + progress.groupTarget(group) + " 题",
                    0xffffffff, GREEN, () -> editPracticeTarget(group.title, progress.groupTarget(group),
                            target -> progress.setGroupTarget(group, target), () -> showGroupSettings(topic))), 5);
        }
    }

    private void editPracticeTarget(String name, int current, IntConsumer save, Runnable refresh) {
        editPracticeTarget(name, current, save, refresh, CourseProgress.MAX_DRILL_TARGET);
    }

    private void editPracticeTarget(String name, int current, IntConsumer save, Runnable refresh, int maximum) {
        EditText input = numberInput(Integer.toString(current));
        AlertDialog dialog = numberDialog(name + "题量", input, "保存");
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            int target = enteredNumber(input);
            if (target < 1 || target > maximum) {
                input.setError("请输入 1 到 " + maximum);
            } else {
                save.accept(target);
                dialog.dismiss();
                refresh.run();
            }
        });
    }

    private EditText numberInput(String value) {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        input.setText(value);
        input.selectAll();
        return input;
    }

    private AlertDialog numberDialog(String title, EditText input, String action) {
        return numberDialog(title, input, action, null);
    }

    private AlertDialog numberDialog(String title, EditText input, String action, String message) {
        LinearLayout box = new LinearLayout(this);
        box.setPadding(dp(20), 0, dp(20), 0);
        box.addView(input, new LinearLayout.LayoutParams(-1, -2));
        return new AlertDialog.Builder(this).setTitle(title).setMessage(message).setView(box)
                .setNegativeButton("取消", null).setPositiveButton(action, null).show();
    }

    private int enteredNumber(EditText input) {
        try {
            return Integer.parseInt(input.getText().toString().trim());
        } catch (NumberFormatException invalid) {
            return -1;
        }
    }

    private void openMovementDrill(MovementDrill drill) {
        showRouteOptions(drill, progress.drillCapture(drill));
    }

    private void openLesson(Lesson item) {
        originalLesson = lesson = item;
        missed = showHint = false;
        openGameScreen();
    }

    private void openGameScreen() {
        resetGame();
        buildGameScreen();
    }

    private void buildGameScreen() {
        activeEditor = null;
        LinearLayout body = screen();
        boolean compact = hasBattleReview();
        battleScreenVisible = compact;
        trainingGameVisible = !compact;
        LinearLayout bar = row();
        bar.addView(gameIcon(compact, R.drawable.ic_back, "返回", this::returnHome));
        String name = shortGame != null ? "测评短局" : assessment != null ?
                "测评 " + (practiceIndex + 1) + "/" + assessment.size() :
                lesson == null ? (playingComputer ? "人机对战" : "双人对战") : lesson.title;
        TextView title;
        if (compact) {
            Button mode = new Button(this);
            mode.setAllCaps(false);
            mode.setTextColor(GREEN);
            mode.setGravity(Gravity.CENTER);
            mode.setPadding(dp(3), dp(3), dp(3), dp(3));
            styleButton(mode, MINT, this::toggleBattleMode);
            mode.setMinHeight(dp(40));
            mode.setMinimumHeight(dp(40));
            battleTitle = mode;
            fitSingleLineOnLayout(mode, BATTLE_TITLE_TEXT_SP);
            updateBattleTitle();
            title = mode;
        } else {
            battleTitle = null;
            title = text(name, 22, GREEN, true);
            title.setPadding(dp(10), 0, dp(6), 0);
        }
        bar.addView(title, new LinearLayout.LayoutParams(0, compact ? -2 : dp(48), 1));
        if (compact && (playingComputer || machineMatch)) addBattleLevels(bar);
        if (lesson != null) {
            bar.addView(iconButton(R.drawable.ic_listen, "听题目", () -> say(instruction().speech)));
            if (activeGroup != null) {
                PracticeGroup group = activeGroup;
                bar.addView(iconButton(R.drawable.ic_shuffle, "刷新", () -> generateGroupLesson(group)));
            }
        } else if (shortGame == null) {
            bar.addView(gameIcon(compact, R.drawable.ic_edit, "编辑", () -> {
                cancelComputerTurn();
                clearBattleHint();
                new EditorPage(this::buildGameScreen, new PositionEditor(inputPosition()), !playerRed).show();
            }));
            bar.addView(gameIcon(compact, R.drawable.ic_history, "历史", () -> {
                cancelComputerTurn();
                clearBattleHint();
                showHistory(this::buildGameScreen);
            }));
        }
        for (int i = 1; i < bar.getChildCount(); i++) {
            View control = bar.getChildAt(i);
            if (control == title && !compact) continue;
            LinearLayout.LayoutParams cell = (LinearLayout.LayoutParams) control.getLayoutParams();
            cell.setMarginStart(dp(compact ? 8 : 4));
        }
        add(body, bar, 8);
        if (!compact) {
            addPracticePrompt(body);
        }

        board = new ChessBoard(this, new ChessBoard.Input() {
            @Override public void tap(int at) { tapCell(at); }
            @Override public void drag(int from, int to) { propose(from, to); }
        });
        add(body, board, 9);
        caption = text("", compact ? 14 : 17, GREEN, true);
        caption.setGravity(Gravity.CENTER);
        caption.setMinHeight(dp(compact ? 26 : 30));
        if (compact) caption.setBackground(background(MINT, 8));
        caption.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        add(body, caption, compact ? 4 : 8);
        controls = row();
        if (!compact) add(body, controls, 5);
        voiceNotice = text(VoiceCopy.UNAVAILABLE, 14, GREEN, false);
        add(body, voiceNotice, 4);
        updateVoiceNotice();
        if (compact) {
            body.setPadding(body.getPaddingLeft(), body.getPaddingTop(), body.getPaddingRight(), 0);
            addBattleReview(body);
        } else if (lesson != null && assessment == null) {
            practiceNavigation = new PracticeNavigation(body, this::refreshLesson);
            rememberLessonOpening();
        }

        setBackAction(this::returnHome);
        if (compact) {
            renderBattleReview();
            renderGameControls();
        } else {
            render(lesson == null ? new VoiceCopy(turnLabel(game.position())) : instruction());
        }
        queueComputerTurn();
    }

    private void addBattleLevels(LinearLayout bar) {
        int height = dp(38);
        if (!machineMatch) {
            Button level = battleLevelButton(false, () -> selectComputerLevel(!playerRed));
            renderBattleLevel(level, !playerRed, false);
            bar.addView(level, new LinearLayout.LayoutParams(dp(52), height));
            return;
        }
        LinearLayout levels = new LinearLayout(this);
        levels.setOrientation(LinearLayout.VERTICAL);
        int gap = 4;
        int upperHeight = (height - gap) / 2;
        upperMachineLevel = battleLevelButton(true, () -> selectComputerLevel(!playerRed));
        lowerMachineLevel = battleLevelButton(true, () -> selectComputerLevel(playerRed));
        renderMachineLevels();
        levels.addView(upperMachineLevel, new LinearLayout.LayoutParams(-1, upperHeight));
        LinearLayout.LayoutParams lower = new LinearLayout.LayoutParams(-1, height - gap - upperHeight);
        lower.topMargin = gap;
        levels.addView(lowerMachineLevel, lower);
        bar.addView(levels, new LinearLayout.LayoutParams(dp(52), height));
    }

    private Button battleLevelButton(boolean dual, Runnable select) {
        Button level = new Button(this);
        level.setGravity(Gravity.CENTER);
        level.setPadding(dp(3), 0, dp(3), 0);
        level.setAllCaps(false);
        styleButton(level, MINT, select);
        level.setMinHeight(0);
        level.setMinimumHeight(0);
        if (dual) level.setIncludeFontPadding(false);
        fitSingleLineOnLayout(level, dual ? 11 : 12);
        return level;
    }

    private void renderBattleLevel(Button level, boolean red, boolean dual) {
        String label = HceComputerPlayer.label(dual ? machineLevel(red) : computerLevel);
        level.setText(label);
        level.setTextColor(dual ? (red ? MOVE_RED : MOVE_BLACK) : GREEN);
        level.setContentDescription((dual ? VoiceCopy.side(red) + "方棋力 " : "机器棋力 ") + label);
        fitSingleLine(level, dual ? 11 : 12);
    }

    private void renderMachineLevels() {
        renderBattleLevel(upperMachineLevel, !playerRed, true);
        renderBattleLevel(lowerMachineLevel, playerRed, true);
    }

    private void resetGame() {
        String fen = shortGame != null ? shortGame.openingFen :
                lesson == null ? battleFen : lesson.fen;
        game = new Xiangqi.Game(fen, (lesson == null && shortGame == null) || (shortGame != null && middleTest()));
        selected = lastFrom = lastTo = -1;
        completed = false;
        reviewPly = -1;
        restartPending = false;
        battleFeedback = new VoiceCopy(battleName);
        lastComputerSearchNanos = -1;
        updateBattleTitle();
        clearBattleHint();
    }

    private boolean canPlay() {
        if (restartPending || (machineMatch && !machinePaused && hasBattleReview())) return false;
        if (reviewPly >= 0) return hasBattleReview();
        return !completed && !isComputerTurn(game.position()) &&
                game.outcome() == Xiangqi.Outcome.PLAYING;
    }

    private Xiangqi.Position inputPosition() {
        return reviewPly >= 0 ? game.positionAt(reviewPly) : game.position();
    }

    private boolean isComputerTurn(Xiangqi.Position position) {
        return shortGame != null ? !position.redTurn :
                lesson == null && (machineMatch ? !machinePaused : playingComputer && position.redTurn != playerRed);
    }

    private boolean canComputerMove() {
        return foreground && (battleScreenVisible || trainingGameVisible && shortGame != null)
                && game != null && !isFinishing() && !isDestroyed() && !confirmingMachineMatch
                && game.outcome() == Xiangqi.Outcome.PLAYING && isComputerTurn(game.position())
                && !restartPending && reviewPly < 0;
    }

    private void queueComputerTurn() {
        if (!canComputerMove()) return;
        clock.removeCallbacks(opponentTurn);
        if (machineMatch) {
            int delay = machineDelay();
            if (game.graceRemaining() > 0) delay = Math.max(delay, game.drawWarning() ? 1800 : 600);
            clock.postDelayed(opponentTurn, delay);
        } else if (shortGame != null) clock.postDelayed(opponentTurn, 420);
        else clock.post(opponentTurn);
    }

    private void cancelComputerTurn() {
        clock.removeCallbacks(opponentTurn);
        computerRequest++;
    }

    private void tapCell(int at) {
        if (!canPlay()) return;
        Xiangqi.Position position = inputPosition();
        if (position.canSelect(at)) {
            selected = at;
            render(VoiceCopy.select(position.at(at)));
        } else if (selected >= 0) {
            propose(selected, at);
        } else if (position.at(at) != 0) {
            render(VoiceCopy.illegal(Xiangqi.Error.UNAVAILABLE));
        }
    }

    private void propose(int from, int to) {
        if (!canPlay()) return;
        selected = from;
        Xiangqi.Position before = inputPosition();
        Xiangqi.Error error = before.error(from, to);
        if (error != Xiangqi.Error.OK) {
            VoiceCopy feedback = error == Xiangqi.Error.KING_EXPOSED && before.inCheck(before.redTurn) ?
                    new VoiceCopy("还没有应将，请解除将军。") : VoiceCopy.illegal(error);
            if (lesson != null && assessment == null) {
                recordMistake();
                completed = true;
                render(feedback);
                showLessonResult(false);
            } else {
                render(feedback);
            }
            return;
        }
        boolean correct = lesson == null || lesson.accepts(before, from, to);
        if (reviewPly >= 0) {
            if (!game.playAt(reviewPly, from, to)) return;
            cancelComputerTurn();
            reviewPly = -1;
            listedGame = null;
            lastComputerSearchNanos = -1;
            updateBattleTitle();
        } else if (!game.play(from, to)) {
            return;
        }
        clearBattleHint();
        boolean battle = hasBattleReview();
        if (battle) saveFinishedBattle();
        boolean capture = battle && before.at(to) != 0;
        VoiceCopy move = battle ? VoiceCopy.battleMove(before, from, to) : VoiceCopy.move(before, from, to);
        lastFrom = from;
        lastTo = to;
        selected = -1;
        completed = lesson != null;
        if (!correct) {
            recordMistake();
            VoiceCopy feedback = assessment != null ? new VoiceCopy("这题先记下，继续下一题。") :
                    lesson.matePattern != null && game.outcome() == Xiangqi.Outcome.CHECKMATE ?
                            new VoiceCopy("这步也将死了，再试试这题的杀法。", "绝杀。再试试这题的杀法。") :
                            VoiceCopy.TRY_AGAIN;
            renderMove(feedback.withMove(move, game.outcome(), false));
            if (assessment == null) showLessonResult(false);
            return;
        }
        if (lesson != null) completeLesson();
        if (shortGame != null) {
            shortGame.recordPlayerTurn();
            if (game.outcome() != Xiangqi.Outcome.PLAYING) {
                finishAssessment();
                return;
            }
        }
        Xiangqi.Position after = game.position();
        boolean check = after.inCheck(after.redTurn);
        VoiceCopy outcome = game.outcome() == Xiangqi.Outcome.PLAYING ?
                completed ? VoiceCopy.SUCCESS : check ? VoiceCopy.check(after.redTurn) :
                        before.inCheck(before.redTurn) ? new VoiceCopy("应将成功。") :
                                new VoiceCopy(VoiceCopy.side(after.redTurn) + "方走。") :
                battleResult();
        String warning = game.outcome() == Xiangqi.Outcome.PLAYING ? repetitionWarning() : null;
        if (warning != null) {
            outcome = new VoiceCopy(warning);
        }
        boolean urgent = !capture && (check || game.outcome() != Xiangqi.Outcome.PLAYING);
        renderMove(outcome.withMove(move, game.outcome(), urgent));
        if (capture) board.showCapture(fastMachineMatch());
        queueComputerTurn();
        if (lesson != null && assessment == null) showLessonResult(true);
    }

    private void render(VoiceCopy text) {
        render(text, false);
    }

    private void renderMove(VoiceCopy text) {
        render(text, true);
    }

    private void render(VoiceCopy text, boolean move) {
        boolean battle = hasBattleReview();
        if (battle) battleFeedback = text;
        if (reviewPly < 0 && (!battle || !fastMachineMatch())) {
            say(text.speech, move && !machineMatch);
        }
        if (hasBattleReview()) {
            renderBattleReview();
        } else {
            renderStandardBoard(text);
        }
        renderGameControls();
    }

    private void renderGameControls() {
        boolean ended = game.outcome() != Xiangqi.Outcome.PLAYING;
        controls.removeAllViews();
        if (restartPending && hasBattleReview()) {
            addBoardAction(R.drawable.ic_back, "取消", MINT, GREEN, () -> {
                restartPending = false;
                renderBattleReview();
                renderGameControls();
                queueComputerTurn();
            });
            addBoardAction(R.drawable.ic_reset, "重新开局", GREEN, 0xffffffff, this::resetBattle);
        } else if (shortGame != null) {
            return;
        } else if (lesson != null && completed && assessment != null) {
            String label = practiceIndex + 1 == assessment.size() ? "下短局" : "下一题";
            controls.addView(labeledButton(R.drawable.ic_next, label, MINT, GREEN, this::continueLesson));
        } else if (lesson != null && assessment != null) {
            controls.addView(labeledButton(R.drawable.ic_next, "跳过", MINT, GREEN, () -> {
                recordMistake();
                continueLesson();
            }));
        } else if (lesson != null || (ended && !hasBattleReview())) {
            controls.addView(iconButton(R.drawable.ic_reset, "重摆", () -> {
                resetGame();
                rememberLessonOpening();
                render(lesson == null ? VoiceCopy.START : instruction());
                queueComputerTurn();
            }));
            if (lesson != null && (practice != null || activeGroup != null) &&
                    !completed) {
                addSpacedControl(controls, labeledButton(R.drawable.ic_hint, "提示", MINT, GREEN, () -> {
                    showHint = true;
                    VoiceCopy hint = lesson.goal == Lesson.Goal.ESCAPE_CHECK ?
                            new VoiceCopy("这是一个应将办法，也可以试别的。") :
                            lesson.goal == Lesson.Goal.MATE ? lesson.prompt :
                                    new VoiceCopy("看看亮起的棋子和星星。");
                    render(hint);
                }));
            }
        }
    }

    private void renderStandardBoard(VoiceCopy feedback) {
        Xiangqi.Position position = game.position();
        setPracticePrompt(lesson != null ? instruction().display :
                game.outcome() != Xiangqi.Outcome.PLAYING ? "对局结束" : turnLabel(position));
        caption.setText(feedback.display);
        boolean guide = lesson != null && !completed;
        boolean showSource = guide && showHint;
        boolean showTarget = guide && (showHint ||
                ((practice != null || activeGroup != null) && lesson.goal == Lesson.Goal.MOVE) ||
                (assessment != null && lesson.goal == Lesson.Goal.MOVE));
        board.guide(showSource ? lesson.from : -1, showTarget ? lesson.to : -1);
        board.show(position, selected, lastFrom, lastTo, canPlay());
    }

    private boolean hasBattleReview() {
        return lesson == null && shortGame == null;
    }

    private ImageButton gameIcon(boolean compact, int icon, String label, Runnable action) {
        ImageButton button = iconButton(icon, label, action);
        if (compact) button.setLayoutParams(new LinearLayout.LayoutParams(dp(40), dp(38)));
        return button;
    }

    private void addBattleReview(LinearLayout body) {
        LinearLayout navigation = row();
        navigation.addView(gameIcon(true, R.drawable.ic_swap_sides, "交换红黑", this::swapSides));
        navigation.addView(new View(this), new LinearLayout.LayoutParams(0, 0, 1));
        previousMove = gameIcon(true, R.drawable.ic_back, "上一步", () -> jumpToMove(displayedPly() - 1));
        nextMove = gameIcon(true, R.drawable.ic_next, "下一步", () -> jumpToMove(displayedPly() + 1));
        hintMove = gameIcon(true, R.drawable.ic_hint, "提示", () -> {
            if (machineMatch) toggleMachinePause();
            else requestBattleHint();
        });
        hintMove.setOnLongClickListener(view -> {
            confirmMachineMatch();
            return true;
        });
        navigation.addView(previousMove);
        LinearLayout.LayoutParams center = new LinearLayout.LayoutParams(dp(40), dp(38));
        center.setMargins(dp(8), 0, dp(8), 0);
        navigation.addView(hintMove, center);
        navigation.addView(nextMove);
        navigation.addView(new View(this), new LinearLayout.LayoutParams(0, 0, 1));
        navigation.addView(gameIcon(true, R.drawable.ic_reset, "刷新", this::restartBattle));
        add(body, navigation, 4);
        add(body, controls, 0);
        moveScroll = new ScrollView(this) {
            @Override public boolean dispatchTouchEvent(MotionEvent event) {
                if (event.getActionMasked() == MotionEvent.ACTION_DOWN && canScrollVerticallyEitherWay()) {
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                boolean handled = super.dispatchTouchEvent(event);
                if (event.getActionMasked() == MotionEvent.ACTION_UP ||
                        event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                    getParent().requestDisallowInterceptTouchEvent(false);
                }
                return handled;
            }

            private boolean canScrollVerticallyEitherWay() {
                return canScrollVertically(1) || canScrollVertically(-1);
            }
        };
        moveScroll.setFocusable(false);
        moveScroll.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        moveScroll.setContentDescription("走棋步骤");
        moveRows = new LinearLayout(this);
        moveRows.setOrientation(LinearLayout.VERTICAL);
        moveScroll.addView(moveRows, new ScrollView.LayoutParams(-1, -2));
        // Reserve some room on smaller screens and use the rest of the viewport on taller ones.
        LinearLayout.LayoutParams list = new LinearLayout.LayoutParams(-1, dp(144), 1);
        list.topMargin = dp(4);
        body.addView(moveScroll, list);
        listedGame = null;
    }

    private void confirmMachineMatch() {
        cancelComputerTurn();
        clearBattleHint();
        renderBattleReview();
        confirmingMachineMatch = true;
        boolean entering = !machineMatch;
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(entering ? "切换成双机对战？" : "退出双机对战？")
                .setMessage(entering ? "进入后可先设置双方棋力，再开始自动对战。" : "保留棋局和已走着法。")
                .setNegativeButton("取消", null)
                .setPositiveButton(entering ? "切换" : "退出", (ignored, button) -> {
                    setMachineMatch(entering);
                    machinePaused = true;
                    rebuildBattleForMode();
                })
                .create();
        dialog.setOnDismissListener(ignored -> {
            confirmingMachineMatch = false;
            queueComputerTurn();
        });
        dialog.show();
    }

    private void toggleBattleMode() {
        cancelComputerTurn();
        if (machineMatch) {
            setMachineMatch(false);
            playingComputer = false;
        } else if (playingComputer) {
            setMachineMatch(true);
            machinePaused = true;
        } else {
            playingComputer = true;
        }
        rebuildBattleForMode();
    }

    private void setMachineMatch(boolean enabled) {
        machineMatch = enabled;
        if (fastMachineMatch()) voice.stop();
    }

    private void toggleMachinePause() {
        if (restartPending || (machinePaused && game.outcome() != Xiangqi.Outcome.PLAYING)) return;
        cancelComputerTurn();
        machinePaused = !machinePaused;
        selected = -1;
        if (!machinePaused && reviewPly >= 0) jumpToMove(game.plyCount());
        else {
            renderBattleReview();
            queueComputerTurn();
        }
    }

    private void rebuildBattleForMode() {
        clearBattleHint();
        selected = -1;
        restartPending = false;
        lastComputerSearchNanos = -1;
        buildGameScreen();
    }

    private void swapSides() {
        cancelComputerTurn();
        playerRed = !playerRed;
        selected = -1;
        clearBattleHint();
        if (machineMatch) {
            renderMachineLevels();
            renderBattleReview();
        } else if (game.outcome() != Xiangqi.Outcome.PLAYING) renderBattleReview();
        else render(new VoiceCopy(playerRed ? "你执红。" : "你执黑。"));
        queueComputerTurn();
    }

    private void restartBattle() {
        if (game.plyCount() == 0 || game.outcome() != Xiangqi.Outcome.PLAYING) {
            resetBattle();
        } else {
            restartPending = true;
            cancelComputerTurn();
            clearBattleHint();
            renderBattleReview();
            renderGameControls();
        }
    }

    private void resetBattle() {
        cancelComputerTurn();
        resetGame();
        render(VoiceCopy.RESET_BOARD);
        queueComputerTurn();
    }

    private int displayedPly() { return reviewPly < 0 ? game.plyCount() : reviewPly; }

    private void jumpToMove(int ply) {
        if (ply < 0 || ply > game.plyCount() || ply == displayedPly()) return;
        // An in-flight human-vs-computer search also becomes stale while reviewing.
        cancelComputerTurn();
        reviewPly = ply == game.plyCount() ? -1 : ply;
        selected = -1;
        clearBattleHint();
        board.clearTacticNotice();
        renderBattleReview();
        renderGameControls();
        if (reviewPly < 0) queueComputerTurn();
        if (ply == 0) {
            moveScroll.smoothScrollTo(0, 0);
        } else {
            View row = (View) moveButtons.get(ply - 1).getParent();
            int top = row.getTop();
            int current = moveScroll.getScrollY();
            if (top < current) moveScroll.smoothScrollTo(0, top);
            else if (row.getBottom() > current + moveScroll.getHeight()) {
                moveScroll.smoothScrollTo(0, row.getBottom() - moveScroll.getHeight());
            }
        }
    }

    private void clearBattleHint() {
        hintRequest++;
        findingHint = false;
        battleHint = null;
        playHintWhenReady = false;
    }

    private void requestBattleHint() {
        Xiangqi.Position position = game.positionAt(displayedPly());
        if (!canAskBattleHint(position)) return;
        if (battleHint != null) {
            propose(battleHint[0], battleHint[1]);
            return;
        }
        if (findingHint) {
            playHintWhenReady = true;
            renderBattleReview();
            return;
        }
        findingHint = true;
        int request = ++hintRequest;
        int level = Math.max(computerLevel, hintMinimumLevel());
        ComputerPlayer.Parameters parameters = customSearchParameters(level);
        int ply = displayedPly();
        Xiangqi.Position[] timeline = game.searchHistory(ply);
        int[] history = HceComputerPlayer.previousMoves(game, ply, timeline);
        int timeout = HceComputerPlayer.timeBudgetMillis(settings, level);
        renderBattleReview();
        puzzleWorker.execute(() -> {
            int[] suggestion = opponent.choose(timeline, history, level, parameters, timeout,
                    () -> request != hintRequest);
            runOnUiThread(() -> {
                if (request != hintRequest || isDestroyed() || game == null ||
                        game.positionAt(displayedPly()) != position) return;
                findingHint = false;
                battleHint = suggestion;
                if (playHintWhenReady && suggestion != null) {
                    propose(suggestion[0], suggestion[1]);
                } else {
                    playHintWhenReady = false;
                    renderBattleReview();
                    if (suggestion != null) say("提示。" + VoiceCopy.move(position, suggestion[0], suggestion[1]).speech);
                    else say("没有可提示的着法。");
                }
            });
        });
    }

    private boolean canAskBattleHint(Xiangqi.Position position) {
        return !machineMatch && !restartPending && (reviewPly >= 0 ||
                (!isComputerTurn(position) && game.outcome() == Xiangqi.Outcome.PLAYING));
    }

    private void renderBattleReview() {
        int shown = displayedPly();
        Xiangqi.Position position = game.positionAt(shown);
        boolean live = reviewPly < 0;
        Xiangqi.Game.Ply move = shown > 0 ? game.moveAt(shown) : null;
        String turn = VoiceCopy.side(position.redTurn) + "方走";
        String seat = machineMatch ? (machinePaused ? " · 已暂停，可手动走棋" : " · 电脑") :
                playingComputer ? (isComputerTurn(position) ? " · 电脑" : " · 你走") : "";
        String status = live ? (game.outcome() == Xiangqi.Outcome.PLAYING ? turn + seat : battleResult().display) :
                shown == 0 ? "回看 · 起始局面" : "回看 · " + shown + " · " + move.notation;
        if (!live) status += machineMatch && !machinePaused ? " · 回到最新着法继续" : " · 可续走";
        String warning = live && game.outcome() == Xiangqi.Outcome.PLAYING ? repetitionWarning() : null;
        if (warning != null) status += " · " + warning;
        else if (live && game.graceRemaining() > 0)
            status += " · 请变着，再重复 " + game.graceRemaining() + " 步将判和";
        else if (live && game.outcome() == Xiangqi.Outcome.PLAYING &&
                !battleFeedback.display.equals("轮到你啦。") &&
                !battleFeedback.display.equals(turn) &&
                !battleFeedback.display.equals(turn + "。") &&
                !battleFeedback.display.isEmpty() &&
                !battleFeedback.display.equals("电脑走")) {
            status += " · " + battleFeedback.display;
        }
        if (findingHint) status += playHintWhenReady ? " · 找到走法后代走" : " · 正在找走法…";
        else if (battleHint != null) status += " · 看箭头，再点提示可走棋";
        if (restartPending) status = "重新开局会清空本局着法。";
        caption.setText(status);
        board.setFlipped(!playerRed);
        board.suggest(battleHint == null ? -1 : battleHint[0], battleHint == null ? -1 : battleHint[1]);
        board.show(position, selected, move == null ? -1 : move.from,
                move == null ? -1 : move.to, canPlay());
        previousMove.setEnabled(shown > 0);
        nextMove.setEnabled(shown < game.plyCount());
        hintMove.setEnabled(!restartPending);
        boolean finishedMachineMatch = machineMatch && game.outcome() != Xiangqi.Outcome.PLAYING;
        hintMove.setClickable(!finishedMachineMatch);
        hintMove.setImageResource(machineMatch ? (machinePaused ? R.drawable.ic_play : R.drawable.ic_pause) : R.drawable.ic_hint);
        hintMove.setContentDescription(finishedMachineMatch ? "双机对战已结束，长按退出双机对战" :
                machineMatch ? (machinePaused ? "开始双机对战" : "暂停双机对战") + "，长按退出双机对战" :
                "提示，长按切换双机对战");
        previousMove.setAlpha(previousMove.isEnabled() ? 1f : .42f);
        nextMove.setAlpha(nextMove.isEnabled() ? 1f : .42f);
        hintMove.setAlpha(restartPending || finishedMachineMatch ? .42f : 1f);
        moveScroll.setVisibility(game.plyCount() == 0 ? View.GONE : View.VISIBLE);
        populateMoveList(shown, live);
    }

    private void populateMoveList(int shown, boolean live) {
        if (listedGame != game) {
            listedGame = game;
            moveRows.removeAllViews();
            moveButtons.clear();
            moveRow = null;
        }
        boolean added = moveButtons.size() < game.plyCount();
        for (int ply = moveButtons.size() + 1; ply <= game.plyCount(); ply++) {
            Xiangqi.Game.Ply move = game.moveAt(ply);
            int column = (ply - 1) % 4;
            if (column == 0) {
                moveRow = row();
                moveRows.addView(moveRow, new LinearLayout.LayoutParams(-1, -2));
                for (int i = 0; i < 4; i++) moveRow.addView(new View(this), new LinearLayout.LayoutParams(0, 0, 1));
            }
            int index = ply;
            Button step = new Button(this);
            step.setAllCaps(false);
            String number = ply + ".";
            SpannableStringBuilder label = new SpannableStringBuilder(number).append(" ").append(move.notation);
            label.setSpan(new ForegroundColorSpan(ACCENT_BLUE), 0, number.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            label.setSpan(new RelativeSizeSpan(.85f), 0, number.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            step.setText(label);
            step.setTextColor(move.red ? MOVE_RED : MOVE_BLACK);
            step.setTextSize(12);
            step.setIncludeFontPadding(false);
            step.setPadding(0, 0, 0, 0);
            step.setContentDescription("第" + ply + "步，" + VoiceCopy.side(move.red) + "方，" + move.notation);
            styleButton(step, 0xffffffff, () -> jumpToMove(index));
            step.setMinHeight(0);
            step.setMinimumHeight(0);
            step.setStateListAnimator(null);
            GradientDrawable surface = background(0xffffffff, 10);
            surface.setColor(new ColorStateList(new int[][]{{android.R.attr.state_selected}, {}},
                    new int[]{MINT, 0xffffffff}));
            step.setBackground(new android.graphics.drawable.RippleDrawable(
                    ColorStateList.valueOf(0x33285c47), surface, null));
            android.graphics.Paint.FontMetrics metrics = step.getPaint().getFontMetrics();
            int height = Math.max(dp(16), (int) Math.ceil(metrics.descent - metrics.ascent));
            LinearLayout.LayoutParams cell = new LinearLayout.LayoutParams(0, height, 1);
            cell.setMargins(dp(2), dp(1), dp(2), dp(1));
            moveRow.removeViewAt(column);
            moveRow.addView(step, column, cell);
            moveButtons.add(step);
        }
        for (int i = 0; i < moveButtons.size(); i++) moveButtons.get(i).setSelected(i + 1 == shown);
        if (added && live) moveScroll.post(() -> moveScroll.scrollTo(0, moveRows.getHeight()));
    }

    private VoiceCopy instruction() {
        if (lesson.goal == Lesson.Goal.MATE) {
            return new VoiceCopy("找一步把对方将死。");
        }
        return lesson.prompt;
    }

    private void recordMistake() {
        if (lesson == null || lesson.id.isEmpty()) return;
        missed = true;
        if (assessment == null) progress.mistake(lesson);
        else assessmentMistakes.add(lesson);
    }

    private void completeLesson() {
        if (assessment != null) {
            answers++;
        } else if (activeGroup != null) {
            progress.solveGroup(activeGroup, originalLesson.fen, false);
        } else if (!lesson.id.isEmpty()) {
            progress.complete(lesson);
            if (reviewing && !missed) progress.reviewed(lesson);
        }
    }

    private void continueLesson() {
        if (assessment != null) {
            practiceIndex++;
            if (practiceIndex < assessment.size()) openLesson(assessment.get(practiceIndex));
            else beginShortGame();
        } else if (++practiceIndex < practice.size()) {
            openLesson(practice.get(practiceIndex));
        } else {
            returnHome();
        }
    }

    private void showDemos(MiddleStudy.Unit unit) {
        LinearLayout body = screen();
        addHeader(body, unit.title + " · 棋盘示范", () -> showStudy(unit));
        for (MiddleDemo demo : MiddleDemo.examples(unit)) {
            add(body, labeledButton(R.drawable.ic_board, demo.title(), MINT, GREEN, () -> showDemo(demo, 0)), 6);
        }
    }

    private void showDemo(MiddleDemo demo, int step) {
        LinearLayout body = screen();
        addHeader(body, demo.title(), () -> showDemos(demo.unit()));
        Xiangqi.Position pos = demo.start();
        String note = "按下一步查看示范，箭头标出下一着。";
        for (int i = 0; i < step; i++) {
            MiddleDemo.Step move = demo.steps().get(i);
            note = VoiceCopy.side(pos.redTurn) + MoveNotation.format(pos, move.from(), move.to()) + "　" + move.note();
            pos = pos.play(move.from(), move.to());
        }
        MiddleDemo.Step next = step < demo.steps().size() ? demo.steps().get(step) : null;
        add(body, boardInstruction(note), 8);
        studyDiagram(body, pos, next == null ? -1 : next.from(), next == null ? -1 : next.to());
        LinearLayout bar = row();
        bar.setGravity(Gravity.CENTER);
        ImageButton previous = iconButton(R.drawable.ic_back, "上一步", () -> showDemo(demo, step - 1));
        previous.setEnabled(step > 0);
        previous.setAlpha(step > 0 ? 1f : .35f);
        bar.addView(previous);
        addSpacedControl(bar, text("  " + step + " / " + demo.steps().size() + "  ", 16, GREEN, false));
        addSpacedControl(bar, next == null ? iconButton(R.drawable.ic_reset, "重新演示", () -> showDemo(demo, 0))
                : iconButton(R.drawable.ic_next, "下一步", () -> showDemo(demo, step + 1)));
        add(body, bar, 8);
    }

    private void showStudy(MiddleStudy.Unit unit) {
        LinearLayout body = screen();
        addHeader(body, unit.title, unit.advanced ? this::showAdvanced : () -> showCourse(true));
        int total = progress.studyTarget(unit);
        add(body, text("先判断局面，再想想为什么。", 16, GREEN, false), 10);
        for (boolean multi : new boolean[]{false, true}) {
            String title = multi ? "两步 · 判断并选理由" : "一步 · 判断";
            add(body, labeledButton(R.drawable.ic_next, title + "  " + progress.studyCount(unit, multi)
                    + "/" + CourseProgress.modeTarget(total, multi), MINT, GREEN,
                    () -> nextCard(unit, multi)), 8);
        }
        if (unit != MiddleStudy.Unit.REVIEW && unit != MiddleStudy.Unit.RECORD) {
            add(body, labeledButton(R.drawable.ic_board, "棋盘示范", 0xffffffff, GREEN, () -> showDemos(unit)), 12);
        }
        if (unit == MiddleStudy.Unit.REVIEW || unit == MiddleStudy.Unit.RECORD) {
            add(body, text("从已保存的对局中找出丢子、漏杀和兑子机会。", 16, GREEN, false), 18);
            for (BattleArchive.Mode mode : BattleArchive.Mode.values()) {
                add(body, labeledButton(R.drawable.ic_history, mode.label + "记录", MINT, GREEN,
                        () -> showBattleHistory(mode, () -> showStudy(unit))), 6);
            }
        }
    }

    private void nextCard(MiddleStudy.Unit unit, boolean multi) {
        MiddleStudy.Card card = progress.nextCard(unit, multi, random);
        studyCard(unit, card, multi, false, false);
    }

    private void studyCard(MiddleStudy.Unit unit, MiddleStudy.Card card, boolean multi, boolean reason, boolean retry) {
        LinearLayout body = screen();
        studyState = new Bundle();
        studyState.putString("unit", unit.name());
        studyState.putString("id", card.id());
        studyState.putBoolean("multi", multi);
        studyState.putBoolean("reason", reason);
        studyState.putBoolean("retry", retry);
        Runnable back = retry ? (unit.advanced ? this::advancedReview : () -> showReview(true)) : () -> showStudy(unit);
        if (retry) addHeader(body, unit.title, back);
        else addHeader(body, unit.title, back, iconButton(R.drawable.ic_shuffle, "换题", () -> nextCard(unit, multi)));
        add(body, text(reason ? "第 2 步 · 选择理由" : multi ? "第 1 步 · 判断" : "判断", 15, GREEN, true), 14);
        add(body, text(card.question(), 20, GREEN, true), 12);
        if (reason) add(body, text("你的选择　" + card.answer(), 16, GREEN, false), 12);
        choiceButtons(body, reason ? card.reason() : card.answer(), reason ? card.misconception() : card.other(), correct -> {
            if (correct && multi && !reason) {
                studyCard(unit, card, true, true, retry);
                return;
            }
            progress.studyResult(card, multi, correct);
            LinearLayout result = screen();
            addHeader(result, unit.title, back);
            add(result, text(correct ? "答对了" : "再想一想", 21, correct ? GREEN : MOVE_RED, true), 16);
            add(result, text(card.question(), 17, GREEN, false), 12);
            add(result, text(card.answer(), 19, GREEN, true), 14);
            add(result, text(card.reason() + "。", 17, GREEN, false), 10);
            if (!correct) {
                add(result, text(unit.advanced ? "已加入高级错题回炉" : "已加入中级错题回炉", 14, GREEN, false), 8);
                add(result, labeledButton(R.drawable.ic_reset, "重做", MINT, GREEN,
                        () -> studyCard(unit, card, multi, false, retry)), 12);
            }
            add(result, labeledButton(R.drawable.ic_next, retry ? "回到错题回炉" : "下一题", MINT, GREEN,
                    retry ? back : () -> nextCard(unit, multi)), 10);
        });
    }

    private void choiceButtons(LinearLayout body, String answer, String other, Consumer<Boolean> finish) {
        boolean first = random.nextBoolean();
        for (boolean correct : new boolean[]{first, !first}) {
            Button choice = labeledButton(R.drawable.ic_next, correct ? answer : other,
                    0xffffffff, GREEN, () -> finish.accept(correct));
            choice.setTextSize(16);
            add(body, choice, 12);
        }
    }

    private void showMiddleAssessment() {
        LinearLayout body = screen();
        addHeader(body, "中级出口测评", () -> showCourse(true));
        add(body, text("捉双、抽将各 6 题，答对至少 10 题。再和电脑下一盘 15 分钟短局，避免连续送子，最后判断一步棋的问题。", 17, GREEN, false), 14);
        if (progress.middlePassed()) add(body, text("★ 已通过中级测评", 16, GREEN, true), 10);
        add(body, labeledButton(R.drawable.ic_next, "开始", MINT, GREEN, () -> {
            practice = null;
            activeGroup = null;
            reviewing = false;
            assessment = MiddleStudy.assessment(course, progress.nextMiddleAssessment());
            assessmentMistakes.clear();
            answers = practiceIndex = 0;
            openLesson(assessment.get(0));
        }), 12);
    }

    private boolean middleTest() {
        return assessment != null && !assessment.isEmpty() && assessment.get(0).tactic != null;
    }

    private void finishMiddleTest(Xiangqi.Game playedGame, int score, boolean eligible, boolean played, boolean gifts) {
        LinearLayout body = screen();
        addHeader(body, "测评 · 找出问题", () -> showCourse(true));
        TextView loading = text("正在检查短局…", 16, GREEN, false);
        add(body, loading, 10);
        puzzleWorker.execute(() -> {
            List<ReviewCoach.Finding> notes = ReviewCoach.inspect(playedGame, true);
            runOnUiThread(() -> {
                if (isDestroyed() || !loading.isAttachedToWindow()) return;
                body.removeView(loading);
                askMiddleReview(body, playedGame, score, eligible, played, gifts, notes);
            });
        });
    }

    private void askMiddleReview(LinearLayout body, Xiangqi.Game playedGame, int score, boolean eligible,
                                 boolean played, boolean gifts, List<ReviewCoach.Finding> notes) {
        ReviewCoach.Finding mistake = notes.isEmpty() ? null : notes.get(0);
        Consumer<Boolean> finish = correct -> {
            boolean passed = eligible && correct;
            if (passed) progress.passMiddle();
            LinearLayout result = screen();
            addHeader(result, "中级测评结果", () -> showCourse(true));
            add(result, text(passed ? "★ 中级测评通过" : "再练一练", 21, GREEN, true), 12);
            add(result, text("战术答对 " + score + " / 12", 17, GREEN, false), 10);
            if (!played || gifts) add(result, text(played ? "短局连续送子，请先看对方能否回吃。" : "短局需要实际走棋。", 16, GREEN, false), 8);
            add(result, text(correct ? "错因判断正确" : "错因判断需要再练", 16, GREEN, true), 10);
            add(result, text(mistake == null || mistake.title().equals("兑子机会")
                    ? "能一步绝杀时，优先结束对局。" : mistake.reason(), 16, GREEN, false), 8);
            add(result, labeledButton(R.drawable.ic_history, "复盘这局", MINT, GREEN,
                    () -> showAnalysis(playedGame, () -> showCourse(true))), 12);
            add(result, labeledButton(R.drawable.ic_next, "返回中级", MINT, GREEN, () -> showCourse(true)), 8);
        };
        if (mistake == null || mistake.title().equals("兑子机会")) {
            add(body, text("本局没有检出明显丢子或漏杀。看一个例子，能一步将死却只吃了车，错在哪里？", 18, GREEN, true), 12);
            choiceButtons(body, "漏掉绝杀", "没有先出车", finish);
        } else {
            boolean loss = mistake.title().equals("丢子");
            int ply = mistake.ply();
            int move = loss ? ply : ply + 1;
            add(body, boardInstruction("你走了「" + playedGame.moveAt(move).notation + "」。看" +
                    (loss ? "走后" : "走前") + "的棋面，这步有什么问题？"), 10);
            studyDiagram(body, playedGame.positionAt(ply), -1, -1);
            choiceButtons(body, loss ? "刚走的子会被对方吃掉" : "漏掉一步绝杀", "没有遵守固定开局顺序", finish);
        }
    }

    private void studyDiagram(LinearLayout body, Xiangqi.Position p, int from, int to) {
        ChessBoard diagram = new ChessBoard(this, new ChessBoard.Input() {
            @Override public void tap(int at) {}
            @Override public void drag(int a, int b) {}
        });
        if (from >= 0) diagram.suggest(from, to);
        diagram.show(p, -1, -1, -1, false);
        add(body, diagram, 8);
    }

    private void showAnalysis(Xiangqi.Game recorded, Runnable back) {
        LinearLayout body = screen();
        addHeader(body, "实战复盘", back);
        TextView status = text("正在检查走法…", 16, GREEN, false);
        add(body, status, 12);
        puzzleWorker.execute(() -> {
            List<ReviewCoach.Finding> notes = ReviewCoach.inspect(recorded, false);
            runOnUiThread(() -> {
                if (isDestroyed() || !status.isAttachedToWindow()) return;
                status.setText("检查一步漏杀、走后丢子和等值兑子机会。每类列出一处供复盘。");
                for (String title : new String[]{"丢子", "漏杀", "兑子机会"}) {
                    ReviewCoach.Finding found = null;
                    for (ReviewCoach.Finding note : notes) if (note.title().equals(title)) found = note;
                    if (found == null) {
                        add(body, text(title + " · 未检出", 16, GREEN, false), 12);
                        continue;
                    }
                    ReviewCoach.Finding note = found;
                    int move = title.equals("丢子") ? note.ply() : note.ply() + 1;
                    add(body, labeledButton(R.drawable.ic_board, title + " · 第 " + move + " 步　" +
                            recorded.moveAt(move).notation, MINT, GREEN, () -> {
                        LinearLayout detail = screen();
                        addHeader(detail, title, () -> showAnalysis(recorded, back));
                        Xiangqi.Position position = recorded.positionAt(note.ply());
                        add(detail, boardInstruction(note.reason()), 12);
                        studyDiagram(detail, position, note.from(), note.to());
                        add(detail, text("可走　" + MoveNotation.format(position, note.from(), note.to()), 17, GREEN, true), 8);
                    }), 10);
                }
            });
        });
    }

    private void showAssessmentIntro() {
        LinearLayout body = screen();
        addHeader(body, "出口测评", this::showBeginner);
        add(body, text("先做 10 道走法、吃子和应将题，再做 5 道小杀法题，最后和电脑下一盘 8 分钟短局。",
                16, GREEN, false), 12);
        add(body, labeledButton(R.drawable.ic_next, "开始", MINT, GREEN, () -> {
            practice = null;
            reviewing = false;
            assessment = course.assessment(progress.nextAssessment());
            assessmentMistakes.clear();
            answers = practiceIndex = 0;
            openLesson(assessment.get(0));
        }), 10);
    }

    private void beginShortGame() {
        lesson = null;
        shortGame = progress.startShortGame();
        deadline = SystemClock.elapsedRealtime() + (middleTest() ? 15 * 60_000L : ShortGame.DURATION_MS);
        openGameScreen();
        tick();
    }

    private void tick() {
        if (shortGame == null) return;
        if (SystemClock.elapsedRealtime() >= deadline) {
            finishAssessment();
        } else {
            prompt.setText(turnLabel(game.position()));
            clock.postDelayed(updateClock, 250);
        }
    }

    private String turnLabel(Xiangqi.Position position) {
        if (shortGame == null) return isComputerTurn(position) ? "电脑走" :
                VoiceCopy.side(position.redTurn) + "方走";
        long seconds = Math.max(0, (deadline - SystemClock.elapsedRealtime() + 999) / 1000);
        return String.format(Locale.ROOT, "%d:%02d   %s", seconds / 60, seconds % 60,
                position.redTurn ? "紅方走" : "电脑走");
    }

    private void computerTurn() {
        if (!canComputerMove()) return;
        if (shortGame != null && SystemClock.elapsedRealtime() >= deadline) {
            finishAssessment();
            return;
        }
        Xiangqi.Position before = game.position();
        Xiangqi.Position[] timeline = game.searchHistory(game.plyCount());
        if (shortGame != null) {
            applyComputerMove(before, shortGame.reply(timeline, lastTo), -1);
            return;
        }
        int request = ++computerRequest;
        boolean vary = machineMatch && settings.getBoolean(VARIETY_KEY, true);
        int level = machineMatch ? machineLevel(before.redTurn) : computerLevel;
        ComputerPlayer.Parameters parameters = customSearchParameters(level);
        int[] history = HceComputerPlayer.previousMoves(game, game.plyCount(), timeline);
        int timeout = HceComputerPlayer.timeBudgetMillis(settings, level);
        puzzleWorker.execute(() -> {
            long started = SystemClock.elapsedRealtimeNanos();
            int[] move = opponent.choose(timeline, history, level, parameters, timeout,
                    () -> request != computerRequest, vary ? random : null);
            long searchNanos = SystemClock.elapsedRealtimeNanos() - started;
            runOnUiThread(() -> {
                if (request == computerRequest && canComputerMove() && game.position() == before) {
                    applyComputerMove(before, move, searchNanos);
                }
            });
        });
    }

    private void applyComputerMove(Xiangqi.Position before, int[] move, long searchNanos) {
        if (move == null) {
            Repetition.Ruling blocked = game.blockedRepetition();
            if (blocked != null) {
                game.forfeitRepetition(blocked);
                saveFinishedBattle();
                pauseMachineAtEnd();
                if (shortGame != null) finishAssessment();
                else render(repetitionLoss());
            }
            return;
        }
        if (!game.play(move[0], move[1])) return;
        saveFinishedBattle();
        pauseMachineAtEnd();
        if (shortGame != null) shortGame.recordReply(before, move[0], move[1], lastTo);
        if (searchNanos >= 0) {
            lastComputerSearchNanos = searchNanos;
            lastComputerSearchRed = before.redTurn;
            updateBattleTitle();
        }
        if (reviewPly < 0) clearBattleHint();
        lastFrom = move[0];
        lastTo = move[1];
        boolean battle = hasBattleReview();
        boolean capture = battle && reviewPly < 0 && before.at(lastTo) != 0;
        VoiceCopy played = battle ? VoiceCopy.battleMove(before, lastFrom, lastTo) : VoiceCopy.move(before, lastFrom, lastTo);
        if (game.outcome() != Xiangqi.Outcome.PLAYING) {
            if (shortGame != null) finishAssessment();
            else {
                VoiceCopy result = battleResult();
                renderMove(result.withMove(played, game.outcome(), false));
            }
        } else {
            boolean check = game.position().inCheck(game.position().redTurn);
            VoiceCopy notice = VoiceCopy.check(game.position().redTurn);
            String warning = repetitionWarning();
            if (warning != null) renderMove(new VoiceCopy(warning, played.speech + warning));
            else if (check) renderMove(new VoiceCopy(notice.display,
                    capture ? played.speech + notice.speech : notice.speech + played.speech));
            else if (machineMatch) renderMove(new VoiceCopy(VoiceCopy.side(game.position().redTurn) + "方走", played.speech));
            else renderMove(new VoiceCopy("轮到你啦。", played.speech + "轮到你啦。"));
            if (machineMatch) queueComputerTurn();
        }
        if (capture) board.showCapture(fastMachineMatch());
    }

    private void pauseMachineAtEnd() {
        if (machineMatch && game.outcome() != Xiangqi.Outcome.PLAYING) machinePaused = true;
    }

    private void saveFinishedBattle() {
        if (!hasBattleReview() || game.plyCount() == 0 || game.outcome() == Xiangqi.Outcome.PLAYING) return;
        BattleArchive.Mode mode = machineMatch ? BattleArchive.Mode.COMPUTER_COMPUTER
                : playingComputer ? BattleArchive.Mode.HUMAN_COMPUTER : BattleArchive.Mode.TWO_PLAYER;
        if (!settings.getBoolean(mode.settingKey(), false)) return;
        try {
            battleArchive.save(mode, game, System.currentTimeMillis());
        } catch (IOException failure) {
            Toast.makeText(this, "本局自动保存失败。", Toast.LENGTH_SHORT).show();
        }
    }

    private VoiceCopy battleResult() {
        return battleResult(game);
    }

    private VoiceCopy battleResult(Xiangqi.Game finished) {
        String winner = VoiceCopy.side(!finished.position().redTurn) + "方赢了！";
        switch (finished.outcome()) {
            case CHECKMATE: return VoiceCopy.checkmate(!finished.position().redTurn);
            case STALEMATE: return new VoiceCopy("困毙，" + winner);
            case REPETITION: return finished.legacyRepetition() ? VoiceCopy.REPETITION_DRAW : VoiceCopy.LOOP_DRAW;
            case REPETITION_LOSS: return repetitionLoss(finished);
            case NO_CAPTURE_DRAW: return VoiceCopy.NO_CAPTURE_DRAW;
            case MOVE_LIMIT: return VoiceCopy.MOVE_LIMIT;
            default: throw new IllegalStateException("Game is still in progress");
        }
    }

    private String repetitionWarning() {
        if (game.drawWarning()) return VoiceCopy.DRAW_WARNING;
        Repetition.Ruling ruling = game.ruling();
        if (ruling == null || ruling.attack == Repetition.Attack.IDLE) return null;
        String subject = ruling.bothChecking ? "双方连续将军" :
                VoiceCopy.side(ruling.offenderRed) + "方" + Repetition.name(ruling.attack);
        return subject + "，请变着。继续循环将判负。";
    }

    private VoiceCopy repetitionLoss() {
        return repetitionLoss(game);
    }

    private VoiceCopy repetitionLoss(Xiangqi.Game finished) {
        Repetition.Ruling ruling = finished.ruling();
        return new VoiceCopy(VoiceCopy.side(ruling.offenderRed) + "方" + Repetition.name(ruling.attack) +
                "判负，" + VoiceCopy.side(!ruling.offenderRed) + "方胜。");
    }

    private void finishAssessment() {
        if (shortGame == null) return;
        VoiceCopy verdict = game.outcome() == Xiangqi.Outcome.PLAYING ? null : battleResult();
        boolean passed = shortGame.qualifies(answers, assessment.size());
        boolean enoughAnswers = ShortGame.enoughAnswers(answers, assessment.size());
        boolean played = shortGame.playerTurns() > 0;
        boolean gifts = shortGame.consecutiveGifts();
        for (Lesson mistake : assessmentMistakes) progress.mistake(mistake);
        assessmentMistakes.clear();
        if (middleTest()) {
            clock.removeCallbacksAndMessages(null);
            Xiangqi.Game playedGame = game;
            shortGame = null;
            assessment = null;
            game = null;
            finishMiddleTest(playedGame, answers, passed, played, gifts);
            return;
        }
        if (passed) progress.pass();
        clock.removeCallbacksAndMessages(null);
        shortGame = null;
        assessment = null;
        game = null;
        LinearLayout body = screen();
        addHeader(body, "测评结果", this::showHome);
        add(body, text(passed ? "★ 初级通过，中级已解锁。" : "再练一练，就能更稳。",
                20, GREEN, true), 12);
        if (verdict != null) add(body, text(verdict.display, 16, GREEN, false), 8);
        if (!enoughAnswers) add(body, text("复习走法、应将和小杀法。", 16, GREEN, false), 8);
        if (!played) add(body, text("下次记得在短局里走棋。", 16, GREEN, false), 8);
        if (gifts) add(body, text("走棋前看看对手能不能吃到你的棋子。", 16, GREEN, false), 8);
        add(body, labeledButton(R.drawable.ic_next, "回首页", MINT, GREEN, this::showHome), 12);
        String result = passed ? "初级通过了。" : "再练一练，就能更稳。";
        say(verdict == null ? result : verdict.speech + result);
    }

    private void setBackAction(Runnable action) {
        if (Build.VERSION.SDK_INT >= 33) {
            if (backAction != null) getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(sessionBack);
            if (action != null) getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, sessionBack);
        }
        backAction = action;
    }

    private void returnHome() {
        boolean inPractice = practice != null && assessment == null;
        boolean inCourse = lesson != null || assessment != null || shortGame != null;
        boolean middle = middleTest();
        clock.removeCallbacksAndMessages(null);
        computerRequest++;
        clearBattleHint();
        reviewPly = -1;
        game = null;
        board = null;
        assessment = null;
        shortGame = null;
        assessmentMistakes.clear();
        if (activeGroup != null) showPracticeGroups(activeGroup.topic);
        else if (inPractice) showReview(intermediateReview);
        else if (inCourse) {
            showCourse(middle);
        } else {
            showHome();
            say("选一道练习，或开始下棋。");
        }
    }

    private String battleLevelKey(boolean dualMachine) {
        return dualMachine ? "machine-grade" : "human-grade";
    }

    private void migrateBattleGrades() {
        String migrated = "short-grade-list";
        if (settings.getBoolean(migrated, false)) return;
        SharedPreferences.Editor edit = settings.edit();
        for (String key : new String[]{battleLevelKey(false), battleLevelKey(true),
                defaultLevelKey(false), defaultLevelKey(true), machineLevelKey(true),
                machineLevelKey(false), HINT_MINIMUM_LEVEL_KEY}) {
            if (settings.contains(key)) edit.putInt(key, HceComputerPlayer.fromPreviousGrade(settings.getInt(key, 0)));
        }
        String[] suffixes = {"depth", "nodes", "skill"};
        for (int index = HceComputerPlayer.PROVINCIAL; index <= HceComputerPlayer.HIGHEST + 2; index++) {
            for (String suffix : suffixes) edit.remove("search." + index + "." + suffix);
        }
        for (int grade = HceComputerPlayer.PROVINCIAL; grade <= HceComputerPlayer.HIGHEST; grade++) {
            for (String suffix : suffixes) {
                String oldKey = "search." + (grade + 2) + "." + suffix;
                if (settings.contains(oldKey)) edit.putInt("search." + grade + "." + suffix, settings.getInt(oldKey, 0));
            }
        }
        edit.putBoolean(migrated, true).apply();
    }

    private String defaultLevelKey(boolean dualMachine) {
        return "default-" + battleLevelKey(dualMachine);
    }

    private int defaultBattleLevel(boolean dualMachine) {
        return settings.getInt(defaultLevelKey(dualMachine),
                dualMachine ? HceComputerPlayer.HIGHEST : HceComputerPlayer.DEFAULT);
    }

    private int savedBattleLevel(boolean dualMachine) {
        return settings.getInt(battleLevelKey(dualMachine), defaultBattleLevel(dualMachine));
    }

    private String machineLevelKey(boolean red) {
        return battleLevelKey(true) + (red ? "-red" : "-black");
    }

    private int savedMachineLevel(boolean red) {
        return settings.getInt(machineLevelKey(red), savedBattleLevel(true));
    }

    private int machineLevel(boolean red) { return red ? redMachineLevel : blackMachineLevel; }

    private void updateBattleTitle() {
        if (battleTitle == null) return;
        String title = machineMatch ? "双机对战" : playingComputer ? "人机对战" : "双人对战";
        CharSequence label = title;
        if ((playingComputer || machineMatch) && lastComputerSearchNanos >= 0) {
            String elapsed = lastComputerSearchNanos < 1_000_000 ? "<1 ms" :
                    Math.round(lastComputerSearchNanos / 1_000_000.0) + " ms";
            SpannableStringBuilder timed = new SpannableStringBuilder(title).append("  ").append(elapsed);
            timed.setSpan(new RelativeSizeSpan(.75f), title.length(), timed.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            timed.setSpan(new ForegroundColorSpan(lastComputerSearchRed ? MOVE_RED : MOVE_BLACK),
                    title.length(), timed.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            label = timed;
        }
        battleTitle.setText(label);
        fitSingleLine(battleTitle, BATTLE_TITLE_TEXT_SP);
        String nextMode = machineMatch ? "双人对战" : playingComputer ? "双机对战" : "人机对战";
        battleTitle.setContentDescription(label + "，点击切换到" + nextMode);
    }

    private void selectComputerLevel(boolean red) {
        cancelComputerTurn();
        clearBattleHint();
        String title = machineMatch ? (red ? "紅方棋力" : "黑方棋力") : "机器棋力";
        showGradePicker(title, machineMatch ? machineLevel(red) : computerLevel, this::buildGameScreen, level -> {
            if (machineMatch) {
                if (red) redMachineLevel = level;
                else blackMachineLevel = level;
            } else computerLevel = level;
            settings.edit().putInt(machineMatch ? machineLevelKey(red) : battleLevelKey(false), level).apply();
            buildGameScreen();
        });
        levelPickerVisible = true;
        levelPickerRed = red;
    }

    private LinearLayout showGradePicker(String title, int currentLevel, Runnable back, IntConsumer select) {
        LinearLayout body = screen();
        addHeader(body, title, back);
        String[] labels = HceComputerPlayer.labels();
        LinearLayout grades = null;
        for (int index = 0; index < labels.length; index++) {
            if (index % 3 == 0) {
                grades = row();
                add(body, grades, 4);
            }
            int level = index;
            Button button = new Button(this);
            button.setText(labels[index]);
            button.setTextColor(GREEN);
            button.setAllCaps(false);
            button.setSelected(level == currentLevel);
            styleButton(button, level == currentLevel ? MINT : 0xffffffff, () -> select.accept(level));
            LinearLayout.LayoutParams cell = new LinearLayout.LayoutParams(0, -2, 1);
            cell.setMargins(dp(2), 0, dp(2), 0);
            grades.addView(button, cell);
        }
        return body;
    }

    private void showEditor(Runnable back) {
        new EditorPage(back, new PositionEditor(), false).show();
    }

    private void discardCapture(Uri photo) {
        if (photo == null) return;
        revokeUriPermission(photo, Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        getContentResolver().delete(photo, null, null);
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != CAPTURE_BOARD && request != PICK_BOARD) return;
        Uri photo = captureUri;
        captureUri = null;
        if (activeEditor == null || result != RESULT_OK) {
            discardCapture(photo);
            return;
        }
        Uri uri = photo;
        if (request == PICK_BOARD && data != null) uri = data.getData();
        if (uri == null || !"content".equals(uri.getScheme())) {
            discardCapture(photo);
            activeEditor.message.setText("图片不可用，请重试。");
            return;
        }
        activeEditor.readImage(uri, photo);
    }

    private void showHistory(Runnable back) {
        LinearLayout body = screen();
        historyVisible = true;
        addHeader(body, "历史棋谱", back);
        for (BattleArchive.Mode mode : BattleArchive.Mode.values()) {
            add(body, labeledButton(R.drawable.ic_history, mode.label + "记录", MINT, GREEN,
                    () -> showBattleHistory(mode, () -> showHistory(back))), 5);
        }
        List<SavedPositions.Entry> entries = savedPositions.all();
        if (entries.isEmpty()) add(body, text("还没有保存的摆谱。", 16, GREEN, false), 10);
        for (SavedPositions.Entry entry : entries) {
            LinearLayout record = row();
            Bitmap bitmap = Bitmap.createBitmap(BoardThumbnail.draw(Xiangqi.Position.fromFen(entry.fen)),
                    BoardThumbnail.SIZE, BoardThumbnail.SIZE, Bitmap.Config.ARGB_8888);
            BitmapDrawable thumbnail = new BitmapDrawable(getResources(), bitmap);
            Button open = labeledButton(thumbnail, entry.name, 0xffffffff, GREEN,
                    () -> openSavedBattle(entry.fen, entry.name));
            thumbnail.setBounds(0, 0, dp(38), dp(38));
            open.setCompoundDrawablesRelative(thumbnail, null, null, null);
            open.setPadding(dp(4), 0, dp(4), 0);
            open.setSingleLine(true);
            open.setEllipsize(TextUtils.TruncateAt.END);
            open.setMinimumWidth(0);
            record.addView(open, new LinearLayout.LayoutParams(0, dp(48), 1));
            addSpacedControl(record, historyAction(R.drawable.ic_edit, "重命名 " + entry.name,
                    () -> renameSavedPosition(entry, back)));
            addSpacedControl(record, historyAction(R.drawable.ic_delete, "删除 " + entry.name,
                    () -> askParent(() -> deleteSavedPosition(entry, back))));
            add(body, record, 5);
        }
    }

    private void showBattleHistory(BattleArchive.Mode mode, Runnable back) {
        LinearLayout body = screen();
        archiveMode = mode;
        addHeader(body, mode.label + "记录", back);
        List<String> names = battleArchive.names(mode);
        if (names.isEmpty()) add(body, text("还没有保存的对局。", 16, GREEN, false), 10);
        for (String name : names) {
            add(body, labeledButton(R.drawable.ic_play, name, 0xffffffff, GREEN,
                    () -> openRecordedBattle(mode, name, 0, back)), 5);
        }
    }

    private void openRecordedBattle(BattleArchive.Mode mode, String name, int ply, Runnable back) {
        try {
            new ReplayPage(mode, name, battleArchive.open(mode, name), ply, back).show();
        } catch (IOException unreadable) {
            showBattleHistory(mode, back);
            Toast.makeText(this, "这盘对局无法打开。", Toast.LENGTH_SHORT).show();
        }
    }

    private final class ReplayPage {
        private final BattleArchive.Mode mode;
        private final String name;
        private final Xiangqi.Game recorded;
        private final Runnable back;
        private final Runnable nextFrame = this::advance;
        private int ply;
        private boolean playing;
        private ChessBoard replayBoard;
        private ImageButton previous, playPause, next;
        private TextView status;

        ReplayPage(BattleArchive.Mode mode, String name, Xiangqi.Game recorded, int ply, Runnable back) {
            this.mode = mode;
            this.name = name;
            this.recorded = recorded;
            this.ply = Math.max(0, Math.min(recorded.plyCount(), ply));
            this.back = back;
        }

        void show() {
            LinearLayout body = screen();
            replayPage = this;
            archiveMode = mode;
            addHeader(body, name, () -> showBattleHistory(mode, back));
            replayBoard = new ChessBoard(MainActivity.this, new ChessBoard.Input() {
                @Override public void tap(int at) {}
                @Override public void drag(int from, int to) {}
            });
            add(body, replayBoard, 9);
            status = text("", 16, GREEN, false);
            status.setGravity(Gravity.CENTER);
            add(body, status, 8);

            LinearLayout navigation = row();
            navigation.setGravity(Gravity.CENTER);
            previous = gameIcon(true, R.drawable.ic_back, "上一步", () -> seek(ply - 1));
            playPause = gameIcon(true, R.drawable.ic_play, "开始播放", this::togglePlay);
            next = gameIcon(true, R.drawable.ic_next, "下一步", () -> seek(ply + 1));
            navigation.addView(previous);
            addSpacedControl(navigation, playPause);
            addSpacedControl(navigation, next);
            add(body, labeledButton(R.drawable.ic_learn, "实战复盘", MINT, GREEN,
                    () -> showAnalysis(recorded, this::show)), 5);
            add(body, navigation, 5);
            renderFrame();
        }

        void pause() {
            playing = false;
            clock.removeCallbacks(nextFrame);
            playPause.setImageResource(R.drawable.ic_play);
            playPause.setContentDescription("开始播放");
        }

        private void seek(int step) {
            pause();
            ply = step;
            renderFrame();
        }

        private void togglePlay() {
            if (playing) {
                pause();
                return;
            }
            if (ply == recorded.plyCount()) {
                ply = 0;
                renderFrame();
            }
            playing = true;
            playPause.setImageResource(R.drawable.ic_pause);
            playPause.setContentDescription("暂停播放");
            advance();
        }

        private void advance() {
            if (!playing || replayPage != this) return;
            ply++;
            renderFrame();
            if (ply == recorded.plyCount()) pause();
            else clock.postDelayed(nextFrame, 900);
        }

        private void renderFrame() {
            Xiangqi.Game.Ply move = ply > 0 ? recorded.moveAt(ply) : null;
            replayBoard.show(recorded.positionAt(ply), -1,
                    move == null ? -1 : move.from, move == null ? -1 : move.to, false);
            String label = move == null ? "起始局面" : move.notation;
            String verdict = ply == recorded.plyCount() ? " · " + battleResult(recorded).display : "";
            status.setText(ply + "/" + recorded.plyCount() + " · " + label + verdict);
            previous.setEnabled(ply > 0);
            next.setEnabled(ply < recorded.plyCount());
        }
    }

    private ImageButton historyAction(int icon, String label, Runnable action) {
        ImageButton button = iconButton(icon, label, action);
        button.setMinimumWidth(0);
        button.setPadding(0, 0, 0, 0);
        button.setLayoutParams(new LinearLayout.LayoutParams(dp(40), dp(48)));
        return button;
    }

    private void renameSavedPosition(SavedPositions.Entry entry, Runnable back) {
        LinearLayout body = screen();
        addHeader(body, "重命名棋谱", () -> showHistory(back));
        EditText name = nameInput(entry.name);
        add(body, name, 10);
        add(body, labeledButton(R.drawable.ic_confirm, "保存", GREEN, 0xffffffff, () -> {
            String label = name.getText().toString().trim();
            if (label.isEmpty()) {
                name.setError("请输入棋谱名称");
            } else if (!label.equals(entry.name) && savedPositions.nameTaken(label, entry)) {
                name.setError("已有同名棋谱，请换一个名字。");
            } else if (label.equals(entry.name)) {
                showHistory(back);
            } else {
                boolean saved = savedPositions.rename(entry, label);
                if (saved && entry.name.equals(battleName) && entry.fen.equals(battleFen)) battleName = label;
                updateHistory(saved, back);
            }
        }), 8);
    }

    private void deleteSavedPosition(SavedPositions.Entry entry, Runnable back) {
        new AlertDialog.Builder(this)
                .setTitle("删除棋谱？")
                .setMessage(entry.name)
                .setNegativeButton("取消", null)
                .setPositiveButton("删除", (dialog, button) -> updateHistory(savedPositions.delete(entry), back))
                .show();
    }

    private void updateHistory(boolean saved, Runnable back) {
        showHistory(back);
        if (!saved) Toast.makeText(this, "棋谱记录未更新，请重试。", Toast.LENGTH_SHORT).show();
    }

    private void openSavedBattle(String fen, String name) {
        boolean fromBattle = game != null && hasBattleReview();
        startBattle(fromBattle && playingComputer, fromBattle && machineMatch, fen, name);
    }

    private final class EditorPage {
        private final PositionEditor setup;
        private final Runnable back;
        private final boolean flipped;
        private ChessBoard grid;
        private LinearLayout tray;
        private TextView message;
        private int pickedSquare = -1;
        private char pickedPiece;
        private int imageRequest;

        EditorPage(Runnable back, PositionEditor setup, boolean flipped) {
            this.back = back;
            this.setup = setup;
            this.flipped = flipped;
        }

        void show() {
            activeEditor = this;
            LinearLayout body = screen();
            LinearLayout images = row();
            images.setVisibility(View.GONE);
            Button clear = smallTextButton("清空", GREEN, () -> resetDraft(false));
            clear.setPadding(dp(2), 0, dp(2), 0);
            fitSingleLineOnLayout(clear, 13);
            ImageButton opening = new ImageButton(MainActivity.this);
            opening.setContentDescription("摆成标准开局");
            opening.setImageBitmap(Bitmap.createBitmap(
                    BoardThumbnail.draw(Xiangqi.Position.fromFen(Xiangqi.INITIAL_FEN)),
                    BoardThumbnail.SIZE, BoardThumbnail.SIZE, Bitmap.Config.ARGB_8888));
            opening.setScaleType(ImageButton.ScaleType.FIT_CENTER);
            styleButton(opening, MINT, () -> resetDraft(true));
            opening.setPadding(dp(5), dp(5), dp(5), dp(5));
            ImageButton camera = iconButton(R.drawable.ic_camera, "拍照或导入图片识别棋谱", () ->
                    images.setVisibility(images.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE));
            ImageButton history = iconButton(R.drawable.ic_history, "历史", () -> showHistory(this::show));
            for (View action : new View[]{clear, opening, camera, history}) {
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(48), dp(48));
                params.setMarginStart(dp(8));
                action.setLayoutParams(params);
            }
            addHeader(body, "编辑棋谱", back, clear, opening, camera, history);
            Button take = labeledButton(R.drawable.ic_camera, "拍照", MINT, GREEN, () -> {
                images.setVisibility(View.GONE);
                chooseImage(true);
            });
            Button pick = labeledButton(R.drawable.ic_gallery, "导入图片", MINT, GREEN, () -> {
                images.setVisibility(View.GONE);
                chooseImage(false);
            });
            addSpacedControl(images, take, new LinearLayout.LayoutParams(0, -2, 1));
            addSpacedControl(images, pick, new LinearLayout.LayoutParams(0, -2, 1));
            add(body, images, 5);
            message = text("", 16, GREEN, false);
            add(body, message, 5);
            grid = new ChessBoard(MainActivity.this, new ChessBoard.Input() {
                @Override public void tap(int at) {
                    if (pickedPiece != 0) {
                        place(pickedPiece, at);
                    } else if (setup.position().at(at) != 0) {
                        pickedSquare = at;
                        refresh();
                    } else if (pickedSquare >= 0) {
                        move(pickedSquare, at);
                    }
                }
                @Override public void drag(int from, int to) { move(from, to); }
            });
            grid.enableEditing();
            grid.setFlipped(flipped);
            grid.setOnDragListener((view, event) -> {
                if (!(event.getLocalState() instanceof Character)) return false;
                if (event.getAction() == DragEvent.ACTION_DROP) {
                    int at = grid.hit(event.getX(), event.getY());
                    if (at < 0) return false;
                    place((Character) event.getLocalState(), at);
                }
                return true;
            });
            add(body, grid, 8);
            tray = new LinearLayout(MainActivity.this);
            tray.setOrientation(LinearLayout.VERTICAL);
            add(body, tray, 7);
            LinearLayout row = row();
            Button turn = labeledButton(R.drawable.ic_shuffle,
                    setup.redTurn ? "紅方先走" : "黑方先走", MINT, GREEN, () -> {});
            row.addView(turn);
            turn.setOnClickListener(view -> {
                setup.redTurn = !setup.redTurn;
                turn.setText(setup.redTurn ? "紅方先走" : "黑方先走");
                refresh();
            });
            ImageButton remove = iconButton(R.drawable.ic_reconsider, "移回棋盒", () -> {
                if (setup.remove(pickedSquare)) {
                    pickedSquare = -1;
                    refresh();
                }
            });
            addSpacedControl(row, remove);
            addSpacedControl(row, labeledButton(R.drawable.ic_confirm, "确定", GREEN, 0xffffffff, this::nameAndSave));
            add(body, row, 7);
            refresh();
        }

        private void chooseImage(boolean camera) {
            refresh();
            try {
                if (camera) {
                    File folder = new File(getCacheDir(), "board-capture");
                    if (!folder.isDirectory() && !folder.mkdirs()) throw new IOException("Capture cache");
                    File photo = File.createTempFile("board-", ".jpg", folder);
                    captureUri = FileProvider.getUriForFile(MainActivity.this, getPackageName() + ".capture", photo);
                    Intent capture = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
                    capture.putExtra(MediaStore.EXTRA_OUTPUT, captureUri);
                    capture.setClipData(ClipData.newRawUri("棋盘", captureUri));
                    capture.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    startActivityForResult(capture, CAPTURE_BOARD);
                } else {
                    Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*");
                    pick.addCategory(Intent.CATEGORY_OPENABLE);
                    startActivityForResult(pick, PICK_BOARD);
                }
            } catch (IOException | RuntimeException unavailable) {
                discardCapture(captureUri);
                captureUri = null;
                message.setText(camera ? "无法打开相机，请导入图片。" : "无法打开图片选择器。");
            }
        }

        private void readImage(Uri uri, Uri photo) {
            int request = ++imageRequest;
            boolean redTurn = setup.redTurn;
            message.setText("正在识别棋盘…");
            puzzleWorker.execute(() -> {
                PositionEditor recognized = null;
                try {
                    String fen = BoardImage.read(() -> getContentResolver().openInputStream(uri), redTurn);
                    recognized = PositionEditor.fromRecognition(fen);
                } catch (IOException | RuntimeException | LinkageError | OutOfMemoryError failed) {
                    // A bad or inaccessible image must leave the current draft intact.
                }
                PositionEditor result = recognized;
                runOnUiThread(() -> {
                    discardCapture(photo);
                    if (isDestroyed() || activeEditor != this || request != imageRequest ||
                            !grid.isAttachedToWindow()) return;
                    if (result == null) {
                        message.setText("识别失败，请拍全棋盘和将帅。");
                        return;
                    }
                    EditorPage editor = new EditorPage(back, result, flipped);
                    editor.show();
                    editor.message.setText("请核对棋子和先手。");
                });
            });
        }

        private void resetDraft(boolean standard) {
            if (standard) setup.standardOpening();
            else setup.clear();
            pickedSquare = -1;
            pickedPiece = 0;
            show();
        }

        private void move(int from, int to) {
            if (setup.move(from, to)) {
                pickedSquare = to;
                pickedPiece = 0;
                refresh();
            } else {
                message.setText("这枚棋子不能放在这里。");
            }
        }

        private void place(char piece, int at) {
            if (setup.put(piece, at)) {
                pickedPiece = 0;
                pickedSquare = at;
                refresh();
            } else {
                message.setText("这枚棋子不能放在这里。");
            }
        }

        private void refresh() {
            imageRequest++;
            grid.show(setup.position(), pickedSquare, -1, -1, true);
            message.setText(pickedPiece == 0 ? "把下方棋子拖到棋盘上。" :
                    "已选" + VoiceCopy.namedPiece(pickedPiece) + "，点棋盘落子。");
            tray.removeAllViews();
            for (int side = 0; side < 2; side++) {
                LinearLayout line = row();
                for (int i = 0; i < 6; i++) {
                    char piece = PositionEditor.TRAY.charAt(side * 6 + i);
                    int left = setup.remaining(piece);
                    ImageButton chip = new ImageButton(MainActivity.this);
                    chip.setImageDrawable(pieceIcon(piece));
                    chip.setContentDescription(VoiceCopy.namedPiece(piece) + "，剩" + left + "枚");
                    styleButton(chip, pickedPiece == piece ? MINT : PAPER, () -> {
                        pickedPiece = piece;
                        pickedSquare = -1;
                        refresh();
                    });
                    chip.setEnabled(left > 0);
                    chip.setAlpha(left > 0 ? 1f : .35f);
                    chip.setOnLongClickListener(view -> startTrayDrag(view, piece));
                    chip.setOnTouchListener(new View.OnTouchListener() {
                        float downX;
                        float downY;
                        @Override public boolean onTouch(View view, android.view.MotionEvent event) {
                            switch (event.getActionMasked()) {
                                case android.view.MotionEvent.ACTION_DOWN:
                                    downX = event.getX();
                                    downY = event.getY();
                                    view.getParent().requestDisallowInterceptTouchEvent(true);
                                    break;
                                case android.view.MotionEvent.ACTION_MOVE:
                                    if (Math.hypot(event.getX() - downX, event.getY() - downY) >
                                            android.view.ViewConfiguration.get(MainActivity.this).getScaledTouchSlop()) {
                                        view.setPressed(false);
                                        return startTrayDrag(view, piece);
                                    }
                                    break;
                                case android.view.MotionEvent.ACTION_UP:
                                case android.view.MotionEvent.ACTION_CANCEL:
                                    view.getParent().requestDisallowInterceptTouchEvent(false);
                                    break;
                                default:
                                    break;
                            }
                            return false;
                        }
                    });
                    FrameLayout slot = new FrameLayout(MainActivity.this);
                    slot.addView(chip, new FrameLayout.LayoutParams(-1, -1));
                    TextView count = text(Integer.toString(left), 11, GREEN, true);
                    count.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                    FrameLayout.LayoutParams badge = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END);
                    badge.setMargins(0, 0, dp(5), dp(2));
                    slot.addView(count, badge);
                    addSpacedControl(line, slot, new LinearLayout.LayoutParams(0, dp(48), 1));
                }
                tray.addView(line);
            }
        }

        private boolean startTrayDrag(View chip, char piece) {
            return chip.startDragAndDrop(ClipData.newPlainText("棋子", String.valueOf(piece)),
                    new View.DragShadowBuilder(chip), Character.valueOf(piece), 0);
        }

        private void nameAndSave() {
            String warning = setup.warning();
            if (warning != null) {
                message.setText(warning);
                return;
            }
            String automatic = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(new Date());
            // The current board may have changed since opening the saved position.
            String original = game != null && hasBattleReview() ? battleName : "";
            EditText name = nameInput(SavedPositions.suggestedName(original, automatic));
            LinearLayout body = screen();
            addHeader(body, "保存棋谱", this::show);
            add(body, name, 10);
            add(body, labeledButton(R.drawable.ic_confirm, "保存", GREEN, 0xffffffff, () -> {
                String label = name.getText().toString().trim();
                if (label.isEmpty()) label = automatic;
                savePosition(name, label, setup.position().fen());
            }), 8);
        }

        private void savePosition(EditText name, String label, String fen) {
            SavedPositions.Entry existing = savedPositions.matchingName(label);
            if (existing == null) {
                finishSaving(name, label, fen, savedPositions.save(label, fen));
                return;
            }
            new AlertDialog.Builder(MainActivity.this)
                    .setTitle("已有同名棋谱")
                    .setMessage("要覆盖最新一条「" + label + "」吗？")
                    .setNegativeButton("换个名字", (dialog, button) -> {
                        name.requestFocus();
                        name.selectAll();
                        name.setError("请输入不同的棋谱名称。");
                    })
                    .setPositiveButton("覆盖", (dialog, button) ->
                            finishSaving(name, label, fen, savedPositions.overwrite(existing, fen)))
                    .show();
        }

        private void finishSaving(EditText name, String label, String fen, boolean saved) {
            if (saved) openSavedBattle(fen, label);
            else name.setError("棋谱未保存，请重试。");
        }

    }

    private void showSequenceOptions(PracticeGroup group) {
        puzzleRequest++;
        reviewing = false;
        LinearLayout body = screen();
        addHeader(body, group.title, () -> showPracticeGroups(group.topic));
        if (group.topic == BeginnerCourse.Topic.MATES && group.title.equals("白脸將")) {
            LinearLayout pieces = row();
            for (char piece : "RNCP".toCharArray()) {
                Button choice = labeledButton(pieceIcon(piece), VoiceCopy.piece(piece),
                        sequenceChecker == piece ? MINT : 0xffffffff, GREEN, () -> {
                            sequenceChecker = piece;
                            showSequenceOptions(group);
                        });
                choice.setSelected(sequenceChecker == piece);
                choice.setPadding(dp(4), 0, dp(4), 0);
                addSpacedControl(pieces, choice, new LinearLayout.LayoutParams(0, -2, 1));
            }
            add(body, pieces, 5);
        }
        CourseProgress.MultiStep practice = CourseProgress.MultiStep.forTopic(group.topic);
        int total = progress.groupTarget(group);
        String one = stepModeLabel(practice, false, progress.groupCompleted(group, false), total);
        String multi = stepModeLabel(practice, true, progress.groupCompleted(group, true), total);
        if (group.topic.advanced()) {
            String guide = switch (group.topic) {
                case COMBINATIONS -> "先看最后一击，再算怎样弃子引开防守。";
                case CLASSICS -> "取自《适情雅趣》收官片段，题号对应原谱。";
                default -> "先检查对手的逃路、回吃和垫子，再找连续将军的路线。";
            };
            add(body, text(guide + "限步内其他绝杀也算通过。", 16, GREEN, false), 10);
        }
        if (group.topic == BeginnerCourse.Topic.FINISHES)
            add(body, text("多步题用两步连将练习。限步内其他绝杀走法也算正确。", 15, GREEN, false), 8);
        add(body, labeledButton(R.drawable.ic_next, one, 0xffffffff, GREEN,
                () -> generateSequence(group, 1, sequenceChecker)), 5);
        add(body, labeledButton(R.drawable.ic_next, multi, 0xffffffff, GREEN,
                () -> generateSequence(group, progress.multiSteps(practice), sequenceChecker)), 5);
    }

    private String stepModeLabel(CourseProgress.MultiStep practice, boolean multi, int completed, int total) {
        return (multi ? "多步" : "一步") + practice.label + " · " + completed + "/" + CourseProgress.modeTarget(total, multi);
    }

    private void generateSequence(PracticeGroup group, int limit, char checker) {
        reviewing = false;
        activeGroup = group;
        List<String> recent = progress.recentGroupBoards(group);
        Set<String> solved = progress.groupExclusions(group);
        int request = ++puzzleRequest;
        LinearLayout body = screen();
        addHeader(body, group.title, () -> showSequenceOptions(group));
        TextView loading = text("正在准备新棋局…", 17, GREEN, false);
        add(body, loading, 12);
        puzzleWorker.execute(() -> {
            try {
                PracticeSequence exercise = chooseSequence(group, limit, checker, solved, recent);
                runOnUiThread(() -> {
                    if (request != puzzleRequest || isDestroyed()) return;
                    if (group.topic.intermediate() && exercise instanceof PatternExercise pattern) {
                        progress.rememberTemplate(group, pattern.lesson.id);
                    }
                    if (exercise instanceof MiddleMate mate) progress.rememberTemplate(group, mate.id);
                    progress.rememberGroupBoard(group, exercise.opening.fen());
                    showSequence(group, exercise, limit, checker);
                });
            } catch (IOException | IllegalStateException unavailable) {
                runOnUiThread(() -> {
                    if (request != puzzleRequest || isDestroyed()) return;
                    loading.setText("这次没有准备好棋局，请再试一次。");
                    add(body, labeledButton(R.drawable.ic_shuffle, "换一局", MINT, GREEN,
                            () -> generateSequence(group, limit, checker)), 8);
                });
            }
        });
    }

    private PracticeSequence chooseSequence(PracticeGroup group, int limit, char checker, Set<String> solved,
                                            List<String> recent) throws IOException {
        Random selection = new Random();
        if (group.topic.advanced())
            return AdvancedLines.choose(group, limit, solved, recent, progress.recentTemplates(group), selection);
        if (group.topic == BeginnerCourse.Topic.FINISHES)
            return MiddleMate.choose(group, limit, solved, recent, progress.recentTemplates(group), selection);
        if (group.topic.intermediate()) {
            return PatternExercise.generate(group, limit, solved, recent.isEmpty() ? "" : recent.get(0),
                    selection, progress.recentTemplates(group));
        }
        if (!PracticeCatalog.covers(group)) {
            String previous = recent.isEmpty() ? "" : recent.get(0);
            return SequenceExercises.create(group, limit, checker, solved, previous, selection);
        }
        if (auditedPractice == null) auditedPractice = PracticeCatalog.read(getAssets().open("practice-corpus.tsv"));
        return auditedPractice.choose(group, limit, checker, solved, recent, selection);
    }

    private PracticeSequence.Session showSequence(PracticeGroup group, PracticeSequence exercise, int requestedLimit,
                                                   char checker) {
        PracticeSequence.Session session = exercise.new Session();
        selected = session.runner;
        lastFrom = lastTo = -1;
        LinearLayout body = screen();
        View listen = iconButton(R.drawable.ic_listen, "听题目", () -> say(exercise.instruction));
        String title = group.title;
        if (group.topic == BeginnerCourse.Topic.CLASSICS && exercise instanceof MiddleMate mate)
            title += " · " + mate.id.substring(mate.id.lastIndexOf('-') + 1);
        if (reviewing) addHeader(body, title, group.topic.advanced() ? this::advancedReview : () -> showReview(group.topic.intermediate()), listen);
        else addHeader(body, title, () -> showSequenceOptions(group), listen,
                    iconButton(R.drawable.ic_shuffle, "刷新", () -> generateSequence(group, requestedLimit, checker)));
        addPracticePrompt(body);
        board = new ChessBoard(this, new ChessBoard.Input() {
            @Override public void tap(int at) {
                if (session.finished) return;
                if (session.runner < 0 && session.position.canSelect(at)) {
                    selected = at;
                    renderSequence(exercise, session, VoiceCopy.select(session.position.at(at)), false);
                } else {
                    int from = session.runner >= 0 ? session.runner : selected;
                    if (from >= 0 && from != at) sequenceStep(group, exercise, session, requestedLimit, checker, from, at);
                }
            }
            @Override public void drag(int from, int to) {
                sequenceStep(group, exercise, session, requestedLimit, checker, from, to);
            }
        });
        board.emphasizeTrainingStar();
        add(body, board, 9);
        caption = text("", 17, GREEN, true);
        caption.setGravity(Gravity.CENTER);
        caption.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        add(body, caption, 8);
        controls = row();
        add(body, controls, 5);
        practiceNavigation = new PracticeNavigation(body, () -> {
            if (reviewing) showSequence(group, exercise, requestedLimit, checker);
            else generateSequence(group, requestedLimit, checker);
        });
        showSequenceControls(group, exercise, session, requestedLimit, checker, null);
        VoiceCopy instruction = new VoiceCopy(exercise.instruction);
        renderSequence(exercise, session, instruction, false);
        rememberSequenceStep(group, exercise, session, requestedLimit, checker, null, instruction);
        return session;
    }

    private void showSequenceControls(PracticeGroup group, PracticeSequence exercise, PracticeSequence.Session session,
                                      int requestedLimit, char checker, PracticeSequence.Reply result) {
        if (session.finished) {
            Runnable next = reviewing ? (group.topic.advanced() ? this::advancedReview : () -> showReview(group.topic.intermediate())) :
                    () -> generateSequence(group, requestedLimit, checker);
            showResultControls(() -> showSequence(group, exercise, requestedLimit, checker),
                    reviewing ? null : next, result.result == PracticeSequence.Result.SUCCESS ? next : null);
            return;
        }
        controls.removeAllViews();
        if (group.topic.advanced() && !settings.getBoolean("advanced-hints", true)) return;
        controls.addView(labeledButton(R.drawable.ic_hint, "提示", MINT, GREEN, () -> {
            int[] move = session.hint();
            if (move == null) {
                renderSequence(exercise, session, new VoiceCopy("可以重来，再找一条路线。"), false);
                return;
            }
            selected = move[0];
            board.suggest(move[0], move[1]);
            renderSequence(exercise, session, new VoiceCopy("看看箭头指向的落点。"), false);
        }));
    }

    private void rememberSequenceStep(PracticeGroup group, PracticeSequence exercise, PracticeSequence.Session session,
                                      int limit, char checker, PracticeSequence.Reply result, VoiceCopy feedback) {
        Bundle state = practiceState(ExerciseReview.sequence(group, exercise), limit,
                (result == null ? PracticeSequence.Result.CONTINUE : result.result).name(), feedback);
        state.putChar("checker", checker);
        if (exercise instanceof MateSequence mate) state.putIntArray("opening-hint", mate.openingHint());
        TrainingState.saveSequence(state, session.snapshot());
        trainingPractice = state;
        practiceNavigation.record(() -> applySequenceFrame(group, exercise, session, limit, checker, state), state);
    }

    private void applySequenceFrame(PracticeGroup group, PracticeSequence exercise, PracticeSequence.Session session,
                                    int limit, char checker, Bundle state) {
        session.restore(TrainingState.sequence(state));
        restorePracticeSelection(state);
        VoiceCopy feedback = new VoiceCopy(state.getString("feedback", ""), "");
        PracticeSequence.Reply result = PracticeSequence.finish(
                PracticeSequence.Result.valueOf(state.getString("result")), feedback.display);
        renderSequence(exercise, session, feedback, false);
        showSequenceControls(group, exercise, session, limit, checker, result);
    }

    private void renderSequence(PracticeSequence exercise, PracticeSequence.Session session, VoiceCopy feedback,
            boolean move) {
        setPracticePrompt(getString(R.string.practice_remaining, exercise.instruction, exercise.limit - session.used));
        caption.setText(feedback.display);
        board.guide(session.finished ? -1 : session.runner, session.finished ? -1 : exercise.goal);
        board.show(session.position, session.finished ? -1 : selected, lastFrom, lastTo, !session.finished);
        say(feedback.speech, move);
    }

    private void sequenceStep(PracticeGroup group, PracticeSequence exercise, PracticeSequence.Session session,
            int requestedLimit, char checker, int from, int to) {
        if (session.finished) return;
        if (session.runner >= 0 && session.runner != from) {
            renderSequence(exercise, session, new VoiceCopy("请移动标记的练习棋子。"), false);
            return;
        }
        Xiangqi.Error error = session.position.error(from, to);
        if (error != Xiangqi.Error.OK) {
            renderSequence(exercise, session, VoiceCopy.illegal(error), false);
            return;
        }
        VoiceCopy red = VoiceCopy.move(session.position, from, to);
        board.suggest(-1, -1);
        PracticeSequence.Reply answer = session.play(from, to);
        VoiceCopy black = session.beforeReply == null ? null :
                VoiceCopy.move(session.beforeReply, session.replyFrom, session.replyTo);
        lastFrom = black == null ? from : session.replyFrom;
        lastTo = black == null ? to : session.replyTo;
        selected = session.runner;
        boolean success = answer.result == PracticeSequence.Result.SUCCESS;
        if (success) progress.solveGroup(group, exercise.opening.fen(), requestedLimit > 1);
        if (session.finished) progress.practiceResult(ExerciseReview.sequence(group, exercise), success);
        String speech = success && exercise instanceof MateSequence ? "绝杀。完成了这题。" :
                red.speech + (black == null ? "" : black.speech) + answer.feedback;
        VoiceCopy result = new VoiceCopy(answer.feedback, speech);
        renderSequence(exercise, session, result, true);
        if (session.finished) showSequenceControls(group, exercise, session, requestedLimit, checker, answer);
        rememberSequenceStep(group, exercise, session, requestedLimit, checker, answer, result);
    }

    private void showRouteOptions(MovementDrill drill, boolean requestedCapture) {
        puzzleRequest++;
        reviewing = false;
        LinearLayout body = screen();
        addHeader(body, drill.title, this::showMovementList);
        boolean capture = drill.requiresCapture() || requestedCapture;
        if (drill.requiresCapture()) {
            add(body, text("隔一个炮架，吃掉星星标记的黑子。", 16, GREEN, false), 7);
        } else {
            LinearLayout goals = row();
            Button land = labeledButton(R.drawable.ic_next, "走到星星处", capture ? PAPER : GREEN,
                    capture ? GREEN : 0xffffffff, () -> showRouteOptions(drill, false));
            Button take = labeledButton(R.drawable.ic_board, "吃指定棋子", capture ? GREEN : PAPER,
                    capture ? 0xffffffff : GREEN, () -> showRouteOptions(drill, true));
            land.setSelected(!capture);
            take.setSelected(capture);
            goals.addView(land, new LinearLayout.LayoutParams(0, -2, 1));
            LinearLayout.LayoutParams second = new LinearLayout.LayoutParams(0, -2, 1);
            second.leftMargin = dp(6);
            goals.addView(take, second);
            add(body, goals, 7);
        }
        CourseProgress.MultiStep practice = CourseProgress.MultiStep.MOVEMENT;
        int total = progress.drillTarget(drill);
        String one = stepModeLabel(practice, false, progress.drillCompleted(drill, course, false), total);
        String multi = stepModeLabel(practice, true, progress.drillCompleted(drill, course, true), total);
        add(body, labeledButton(R.drawable.ic_next, one, 0xffffffff, GREEN, () -> generateRoute(drill, capture, 1)), 5);
        add(body, labeledButton(R.drawable.ic_next, multi, 0xffffffff, GREEN,
                () -> generateRoute(drill, capture, Math.min(drill.maxSteps(), progress.multiSteps(practice)))), 5);
    }

    private void generateRoute(MovementDrill drill, boolean requestedCapture, int limit) {
        reviewing = false;
        boolean capture = drill.requiresCapture() || requestedCapture;
        progress.rememberRouteGoal(drill, capture);
        String previousFen = progress.lastDrillBoard(drill);
        Set<String> solved = progress.drillExclusions(drill, course);
        int request = ++puzzleRequest;
        LinearLayout body = screen();
        addHeader(body, drill.title, () -> showRouteOptions(drill, capture));
        TextView loading = text("正在准备新棋局…", 17, GREEN, false);
        add(body, loading, 12);
        puzzleWorker.execute(() -> {
            try {
                RoutePuzzle generated = RoutePuzzle.generate(drill.piece, capture, limit, new Random(), previousFen, solved);
                runOnUiThread(() -> {
                    if (request != puzzleRequest || isDestroyed()) return;
                    puzzle = generated;
                    routeRequestedLimit = limit;
                    progress.rememberDrillBoard(drill, routeFen());
                    showRoute(drill);
                });
            } catch (IllegalStateException unavailable) {
                runOnUiThread(() -> {
                    if (request != puzzleRequest || isDestroyed()) return;
                    loading.setText("这次没有准备好棋局，请再试一次。");
                    add(body, labeledButton(R.drawable.ic_shuffle, "换一局", MINT, GREEN,
                            () -> generateRoute(drill, capture, limit)), 8);
                });
            }
        });
    }

    private String routeFen() { return puzzle.position(puzzle.start, puzzle.defender, true).fen(); }

    private void showRoute(MovementDrill drill) {
        route = puzzle.new Session();
        routeFinished = false;
        selected = route.at;
        lastFrom = lastTo = -1;
        LinearLayout body = screen();
        if (reviewing) addHeader(body, drill.title, () -> showReview(false));
        else addHeader(body, drill.title, () -> showRouteOptions(drill, puzzle.capture),
                    iconButton(R.drawable.ic_settings, "难度与目标", () -> showRouteOptions(drill, puzzle.capture)),
                    iconButton(R.drawable.ic_shuffle, "刷新", () -> generateRoute(drill, puzzle.capture, routeRequestedLimit)));
        addPracticePrompt(body);
        board = new ChessBoard(this, new ChessBoard.Input() {
            @Override public void tap(int at) {
                if (at == route.at) {
                    renderRoute(VoiceCopy.select(puzzle.runner));
                } else routeStep(drill, route.at, at);
            }
            @Override public void drag(int from, int to) { routeStep(drill, from, to); }
        });
        board.emphasizeTrainingStar();
        add(body, board, 9);
        caption = text("", 17, GREEN, true);
        caption.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        caption.setGravity(Gravity.CENTER);
        add(body, caption, 8);
        controls = row();
        add(body, controls, 5);
        practiceNavigation = new PracticeNavigation(body, () -> {
            if (reviewing) showRoute(drill);
            else generateRoute(drill, puzzle.capture, routeRequestedLimit);
        });
        showRouteControls(drill, RoutePuzzle.Result.CONTINUE);
        String display = drill.requiresCapture() ? "隔一个炮架，吃掉星星标记的黑子。" :
                puzzle.capture ? "吃掉星星标记的棋子。" : "把棋子走到星星处。";
        if (puzzle.defender >= 0) display += "黑卒会拦截。";
        VoiceCopy instruction = new VoiceCopy(display);
        renderRoute(instruction);
        rememberRouteStep(drill, RoutePuzzle.Result.CONTINUE, instruction);
    }

    private void showRouteControls(MovementDrill drill, RoutePuzzle.Result result) {
        if (result != RoutePuzzle.Result.CONTINUE) {
            Runnable next = reviewing ? () -> showReview(false) : () -> generateRoute(drill, puzzle.capture, routeRequestedLimit);
            showResultControls(() -> showRoute(drill), reviewing ? null : next,
                    result == RoutePuzzle.Result.SUCCESS ? next : null);
            return;
        }
        controls.removeAllViews();
        controls.addView(labeledButton(R.drawable.ic_hint, "提示", MINT, GREEN, () -> {
            int to = route.hint();
            if (to >= 0) board.suggest(route.at, to);
            renderRoute(new VoiceCopy(to >= 0 ? "看箭头指向的落点。" : "这条路线已经走不通，可以重来。"));
        }));
    }

    private void rememberRouteStep(MovementDrill drill, RoutePuzzle.Result result, VoiceCopy feedback) {
        Bundle state = practiceState(ExerciseReview.route(drill, puzzle), routeRequestedLimit, result.name(), feedback);
        TrainingState.saveRoute(state, route.snapshot());
        trainingPractice = state;
        practiceNavigation.record(() -> applyRouteFrame(drill, state), state);
    }

    private void applyRouteFrame(MovementDrill drill, Bundle state) {
        route.restore(TrainingState.route(state));
        restorePracticeSelection(state);
        RoutePuzzle.Result result = RoutePuzzle.Result.valueOf(state.getString("result"));
        routeFinished = result != RoutePuzzle.Result.CONTINUE;
        renderRoute(new VoiceCopy(state.getString("feedback", ""), ""));
        showRouteControls(drill, result);
    }

    private void renderRoute(VoiceCopy copy) {
        renderRoute(copy, false);
    }

    private void renderRoute(VoiceCopy copy, boolean move) {
        String goal = puzzle.runner == 'C' && puzzle.capture ? "隔一个炮架吃子" :
                puzzle.capture ? "吃指定棋子" : "走到星星处";
        setPracticePrompt(getString(R.string.practice_remaining, goal,
                puzzle.limit - route.used));
        caption.setText(copy.display);
        board.guide(routeFinished ? -1 : route.at,
                routeFinished && route.at == puzzle.goal ? -1 : puzzle.goal);
        board.show(route.position, routeFinished ? -1 : route.at, lastFrom, lastTo, !routeFinished);
        say(copy.speech, move);
    }

    private void routeStep(MovementDrill drill, int from, int to) {
        if (routeFinished || from != route.at) return;
        Xiangqi.Error error = route.position.error(from, to);
        if (error != Xiangqi.Error.OK) {
            renderRoute(VoiceCopy.illegal(error));
            return;
        }
        VoiceCopy move = VoiceCopy.move(route.position, from, to);
        board.suggest(-1, -1);
        RoutePuzzle.Result result = route.step(to);
        lastFrom = route.replyFrom >= 0 ? route.replyFrom : from;
        lastTo = route.replyTo >= 0 ? route.replyTo : to;
        VoiceCopy reply = route.beforeReply == null ? null :
                VoiceCopy.move(route.beforeReply, route.replyFrom, route.replyTo);
        String movesSpoken = move.speech + (reply == null ? "" : reply.speech);
        if (result == RoutePuzzle.Result.CONTINUE) {
            VoiceCopy feedback = reply == null ? move : new VoiceCopy(reply.display, movesSpoken);
            renderRoute(feedback, true);
            rememberRouteStep(drill, result, feedback);
            return;
        }
        routeFinished = true;
        boolean success = result == RoutePuzzle.Result.SUCCESS;
        if (success) progress.solveDrill(drill, course, routeFen(), puzzle.limit > 1);
        progress.practiceResult(ExerciseReview.route(drill, puzzle), success);
        VoiceCopy feedback = success ? new VoiceCopy("走对了！") :
                new VoiceCopy(route.replyTo == to ? "练习棋子被吃了，换条线路再试。" : "这次没走到目标。");
        renderRoute(new VoiceCopy(feedback.display, movesSpoken + feedback.speech), true);
        showRouteControls(drill, result);
        rememberRouteStep(drill, result, feedback);
    }

    private void showLessonResult(boolean success) {
        Xiangqi.Game played = game;
        String feedback = caption.getText().toString();
        rememberPracticeStep(() -> {
            game = played;
            completed = true;
            renderStandardBoard(new VoiceCopy(feedback, ""));
            showLessonResultControls(success);
        });
        showLessonResultControls(success);
    }

    private void rememberLessonOpening() {
        if (practiceNavigation == null) return;
        practiceNavigation.reset();
        rememberPracticeStep(() -> {
            resetGame();
            renderStandardBoard(instruction());
            renderGameControls();
        });
    }

    private void refreshLesson() {
        if (activeGroup != null) generateGroupLesson(activeGroup);
        else replaceLesson();
    }

    private void showLessonResultControls(boolean success) {
        PracticeGroup group = activeGroup;
        Runnable replace = this::refreshLesson;
        Runnable next = null;
        if (success) {
            if (group != null) next = replace;
            else if (practice != null) next = this::continueLesson;
        }
        showResultControls(() -> {
            resetGame();
            rememberLessonOpening();
            render(instruction());
        }, replace, next);
    }

    private void replaceLesson() {
        if (reviewing) {
            Lesson mirrored = BeginnerCourse.mirrored(lesson);
            openLesson(mirrored);
            return;
        }
        List<Lesson> alternatives = new ArrayList<>();
        for (BeginnerCourse.Topic group : BeginnerCourse.Topic.values()) {
            for (Lesson item : course.group(group)) {
                if (!item.fen.equals(originalLesson.fen) && !item.fen.equals(lesson.fen) &&
                        item.goal == originalLesson.goal && item.title.equals(originalLesson.title)) {
                    alternatives.add(item);
                }
            }
        }
        if (alternatives.isEmpty() && practice != null) {
            for (Lesson item : practice) if (!item.fen.equals(originalLesson.fen)) alternatives.add(item);
        }
        if (alternatives.isEmpty()) {
            lesson = BeginnerCourse.mirrored(lesson);
            resetGame();
            rememberLessonOpening();
            render(instruction());
        } else {
            Lesson next = alternatives.get(random.nextInt(alternatives.size()));
            if (practice != null && practice.contains(next)) practiceIndex = practice.indexOf(next);
            openLesson(next);
        }
    }

    private void showResultControls(Runnable retry, Runnable replace, Runnable next) {
        controls.removeAllViews();
        addBoardAction(R.drawable.ic_reset, "重来", MINT, GREEN, retry);
        if (replace != null) addBoardAction(R.drawable.ic_shuffle, "换一局", MINT, GREEN, replace);
        if (next != null) addBoardAction(R.drawable.ic_next, "下一局", GREEN, 0xffffffff, next);
    }

    private void rememberPracticeStep(Runnable restore) {
        if (practiceNavigation == null) return;
        int from = lastFrom, to = lastTo, selection = selected;
        practiceNavigation.record(() -> {
            selected = selection;
            lastFrom = from;
            lastTo = to;
            board.suggest(-1, -1);
            restore.run();
        });
    }

    private final class PracticeNavigation {
        private final List<Runnable> frames = new ArrayList<>();
        private final List<Bundle> snapshots = new ArrayList<>();
        private final ImageButton previous, next;
        private int index = -1;

        PracticeNavigation(LinearLayout body, Runnable refresh) {
            LinearLayout navigation = row();
            previous = iconButton(R.drawable.ic_back, "上一步", () -> seek(index - 1));
            next = iconButton(R.drawable.ic_next, "下一步", () -> seek(index + 1));
            addSpacedControl(navigation, previous);
            addSpacedControl(navigation, next);
            addSpacedControl(navigation, iconButton(R.drawable.ic_shuffle, "刷新", refresh));
            add(body, navigation, 6);
            updateButtons();
        }

        void reset() {
            frames.clear();
            snapshots.clear();
            index = -1;
            updateButtons();
        }

        void record(Runnable frame) {
            record(frame, null);
        }

        void record(Runnable frame, Bundle snapshot) {
            frames.subList(index + 1, frames.size()).clear();
            snapshots.subList(index + 1, snapshots.size()).clear();
            frames.add(frame);
            snapshots.add(snapshot);
            index++;
            updateButtons();
        }

        private void seek(int destination) {
            if (destination < 0 || destination >= frames.size()) return;
            index = destination;
            frames.get(index).run();
            updateButtons();
        }

        private void updateButtons() {
            boolean canRewind = index > 0;
            boolean canAdvance = index + 1 < frames.size();
            previous.setEnabled(canRewind);
            previous.setAlpha(canRewind ? 1f : .4f);
            next.setEnabled(canAdvance);
            next.setAlpha(canAdvance ? 1f : .4f);
        }
    }

    private void addBoardAction(int icon, String label, int surface, int ink, Runnable action) {
        Button button = labeledButton(icon, label, surface, ink, action);
        button.setPadding(dp(6), dp(6), dp(6), dp(6));
        button.setCompoundDrawablePadding(dp(4));
        LinearLayout.LayoutParams cell = new LinearLayout.LayoutParams(0, -2, 1);
        cell.setMargins(dp(2), 0, dp(2), 0);
        controls.addView(button, cell);
    }

    @SuppressLint("GestureBackNavigation") // Android 13 and later use the registered dispatcher.
    @Override @SuppressWarnings("deprecation") public void onBackPressed() {
        if (Build.VERSION.SDK_INT < 33 && backAction != null) backAction.run();
        else super.onBackPressed();
    }

    private void say(String speech) {
        say(speech, false);
    }

    private void say(String speech, boolean move) {
        if (!muted && !TextUtils.isEmpty(speech)) {
            if (move) voice.speakMove(speech);
            else voice.speak(speech);
        }
    }

    private void updateVoiceNotice() {
        if (voiceNotice != null) voiceNotice.setVisibility(voiceUnavailable && !muted ? View.VISIBLE : View.GONE);
    }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER);
        return row;
    }

    private void addSpacedControl(LinearLayout row, View control) {
        LinearLayout.LayoutParams cell = (LinearLayout.LayoutParams) control.getLayoutParams();
        addSpacedControl(row, control, cell == null ? new LinearLayout.LayoutParams(-2, -2) : cell);
    }

    private void addSpacedControl(LinearLayout row, View control, LinearLayout.LayoutParams cell) {
        if (row.getChildCount() > 0) cell.setMarginStart(Math.max(cell.getMarginStart(), dp(4)));
        row.addView(control, cell);
    }

    private void add(LinearLayout container, View child, int top) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(top);
        container.addView(child, params);
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setGravity(Gravity.CENTER_VERTICAL);
        if (bold) view.setTypeface(Typeface.DEFAULT_BOLD);
        return view;
    }

    private EditText nameInput(String name) {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setText(name);
        input.selectAll();
        return input;
    }

    private Button smallTextButton(String label, int ink, Runnable action) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextSize(12);
        button.setTextColor(ink);
        button.setPadding(dp(8), 0, dp(8), 0);
        styleButton(button, MINT, action);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, dp(48));
        params.setMarginStart(dp(4));
        button.setLayoutParams(params);
        return button;
    }

    private ImageButton iconButton(int icon, String label, Runnable action) {
        ImageButton button = new ImageButton(this);
        button.setImageResource(icon);
        button.setContentDescription(label);
        button.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(48)));
        styleButton(button, MINT, action);
        return button;
    }

    private Button labeledButton(int icon, String label, int background, int ink, Runnable action) {
        Drawable graphic = getDrawable(icon).mutate();
        graphic.setTint(ink);
        return labeledButton(graphic, label, background, ink, action);
    }

    private Drawable pieceIcon(char piece) {
        int size = dp(28);
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        bitmap.setDensity(getResources().getDisplayMetrics().densityDpi);
        float center = size / 2f;
        ChessBoard.drawPiece(new Canvas(bitmap), new Paint(Paint.ANTI_ALIAS_FLAG), piece,
                center, center, center - dp(1), ChessBoard.PIECE_SURFACE,
                ChessBoard.pieceInk(piece), dp(1));
        return new BitmapDrawable(getResources(), bitmap);
    }

    private Button labeledButton(Drawable graphic, String label, int background, int ink, Runnable action) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextColor(ink);
        button.setTextSize(14);
        button.setAllCaps(false);
        button.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        button.setPadding(dp(14), dp(8), dp(14), dp(8));
        button.setCompoundDrawablesRelativeWithIntrinsicBounds(graphic, null, null, null);
        button.setCompoundDrawablePadding(dp(8));
        button.setMinHeight(dp(48));
        styleButton(button, background, action);
        return button;
    }

    private void styleButton(View button, int background, Runnable action) {
        button.setMinimumHeight(dp(48));
        button.setMinimumWidth(dp(48));
        button.setBackground(new android.graphics.drawable.RippleDrawable(
                ColorStateList.valueOf(0x33285c47), background(background, 13), null));
        button.setOnClickListener(view -> action.run());
    }

    private TextView boardInstruction(String message) {
        TextView view = text(message, INSTRUCTION_SP, GREEN, true);
        view.setContentDescription(message);
        view.addOnLayoutChangeListener((v, l, t, r, b, oldL, oldT, oldR, oldB) -> {
            if (r - l != oldR - oldL) fitInstruction(view);
        });
        return view;
    }

    private void addPracticePrompt(LinearLayout body) {
        prompt = shortGame == null ? boardInstruction("") : text("", 16, GREEN, true);
        prompt.setBackground(background(MINT, 14));
        prompt.setPadding(dp(8), dp(9), dp(8), dp(9));
        add(body, prompt, 8);
    }

    private void setPracticePrompt(String message) {
        if (shortGame != null) {
            prompt.setText(message);
        } else if (!TextUtils.equals(prompt.getContentDescription(), message)) {
            prompt.setContentDescription(message);
            prompt.setText(message);
            if (prompt.getWidth() > 0) fitInstruction(prompt);
        }
    }

    private void fitInstruction(TextView view) {
        // Always remeasure the original string, including after widening the window.
        String full = view.getContentDescription().toString();
        String visible = full;
        int available = view.getWidth() - view.getCompoundPaddingLeft() - view.getCompoundPaddingRight();
        float minimum = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 12,
                view.getResources().getDisplayMetrics());
        TextPaint paint = new TextPaint(view.getPaint());
        paint.setTextSize(minimum);
        if (Layout.getDesiredWidth(full, paint) > available - 1) {
            visible = full.replace(" · 还可走 ", " 余").replace(" 步", "步");
        }
        if (!TextUtils.equals(view.getText(), visible)) view.setText(visible);
        // Leave wrapping enabled if even the compact wording cannot fit at 12sp.
        fitSingleLine(view, INSTRUCTION_SP, minimum);
    }

    private void fitSingleLineOnLayout(TextView view, int textSizeSp) {
        view.setSingleLine(true);
        view.setTextSize(textSizeSp);
        view.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (right - left != oldRight - oldLeft) fitSingleLine(view, textSizeSp);
        });
    }

    private void fitSingleLine(TextView view, int textSizeSp) {
        fitSingleLine(view, textSizeSp, 0);
    }

    private void fitSingleLine(TextView view, int textSizeSp, float minimum) {
        int available = view.getWidth() - view.getCompoundPaddingLeft() - view.getCompoundPaddingRight();
        if (available <= 1) return;
        float preferred = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, textSizeSp,
                view.getResources().getDisplayMetrics());
        TextPaint paint = new TextPaint(view.getPaint());
        paint.setTextSize(preferred);
        if (Layout.getDesiredWidth(view.getText(), paint) <= available - 1) {
            view.setTextSize(TypedValue.COMPLEX_UNIT_PX, preferred);
            return;
        }
        float lower = minimum;
        float upper = preferred;
        while (upper - lower > 0.1f) {
            float candidate = (lower + upper) / 2;
            paint.setTextSize(candidate);
            if (Layout.getDesiredWidth(view.getText(), paint) <= available - 1) lower = candidate;
            else upper = candidate;
        }
        view.setTextSize(TypedValue.COMPLEX_UNIT_PX, lower);
    }

    private GradientDrawable background(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));
        return drawable;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override protected void onResume() {
        super.onResume();
        foreground = true;
        if (trainingGameVisible && shortGame != null) {
            clock.removeCallbacks(updateClock);
            tick();
        }
        queueComputerTurn();
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            getWindow().getDecorView().postDelayed(() -> {
                if (!isDestroyed() && hasWindowFocus()) HceComputerPlayer.startCalibration(settings);
            }, 300);
        }
    }

    @Override protected void onPause() {
        foreground = false;
        cancelComputerTurn();
        clock.removeCallbacks(updateClock);
        if (replayPage != null) replayPage.pause();
        if (machineMatch) voice.stop();
        super.onPause();
    }

    @Override protected void onDestroy() {
        computerRequest++;
        hintRequest++;
        clock.removeCallbacksAndMessages(null);
        puzzleWorker.shutdownNow();
        if (voice != null) voice.close();
        super.onDestroy();
    }
}
