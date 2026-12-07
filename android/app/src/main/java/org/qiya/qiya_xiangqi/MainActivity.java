package org.qiya.qiya_xiangqi;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsetsController;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

public final class MainActivity extends Activity {
    private static final int GREEN = 0xff285c47;
    private static final int PAPER = 0xfffff9ed;
    private static final int MINT = 0xffe7efe1;

    private SystemVoice voice;
    private boolean muted;
    private boolean voiceUnavailable;
    private TextView voiceNotice;
    private Lesson lesson;
    private Xiangqi.Game game;
    private int selected;
    private int preview;
    private int lastFrom;
    private int lastTo;
    private boolean completed;
    private ChessBoard board;
    private TextView prompt;
    private TextView caption;
    private LinearLayout controls;
    private OnBackInvokedCallback sessionBack;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
        }
        voice = new SystemVoice(this, () -> {
            voiceUnavailable = true;
            updateVoiceNotice();
        });
        if (Build.VERSION.SDK_INT >= 33) sessionBack = this::returnHome;
        showHome();
    }

    private LinearLayout screen() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(PAPER);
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

    private void showHome() {
        LinearLayout body = screen();
        LinearLayout bar = row();
        TextView brand = text("棋芽", 25, GREEN, true);
        bar.addView(brand, new LinearLayout.LayoutParams(0, dp(48), 1));
        Button sound = button(muted ? "开声音" : "关声音", MINT, GREEN, () -> {
            muted = !muted;
            if (muted) voice.stop();
            else say("声音打开了。");
            showHome();
        });
        bar.addView(sound);
        add(body, bar, 6);

        TextView banner = text("学本领\n初级 · 走法入门", 24, 0xffffffff, true);
        banner.setPadding(dp(20), dp(14), dp(20), dp(14));
        banner.setBackground(background(GREEN, 20));
        add(body, banner, 9);
        for (Lesson item : Lesson.BEGINNER) {
            add(body, button(item.title, 0xffffffff, GREEN, () -> begin(item)), 4);
        }
        add(body, button("两人玩", MINT, GREEN, () -> begin(null)), 12);
        voiceNotice = text(VoiceCopy.UNAVAILABLE, 14, GREEN, false);
        add(body, voiceNotice, 8);
        updateVoiceNotice();
    }

    private void begin(Lesson item) {
        lesson = item;
        resetGame();
        LinearLayout body = screen();
        LinearLayout bar = row();
        Button back = button("←", MINT, GREEN, this::returnHome);
        back.setContentDescription("返回");
        bar.addView(back, new LinearLayout.LayoutParams(dp(48), dp(48)));
        TextView title = text(item == null ? "两人玩" : item.title, 22, GREEN, true);
        title.setPadding(dp(10), 0, dp(6), 0);
        bar.addView(title, new LinearLayout.LayoutParams(0, dp(48), 1));
        if (item != null) bar.addView(button("听题目", MINT, GREEN, () -> say(item.prompt.speech)));
        add(body, bar, 8);

        prompt = text("", 16, GREEN, true);
        prompt.setBackground(background(MINT, 14));
        prompt.setPadding(dp(12), dp(9), dp(12), dp(9));
        add(body, prompt, 8);

        board = new ChessBoard(this, new ChessBoard.Input() {
            @Override public void tap(int at) { tapCell(at); }
            @Override public void drag(int from, int to) { propose(from, to); }
        });
        add(body, board, 9);
        caption = text("", 17, GREEN, true);
        caption.setGravity(Gravity.CENTER);
        caption.setMinHeight(dp(30));
        caption.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        add(body, caption, 8);
        controls = row();
        add(body, controls, 5);
        voiceNotice = text(VoiceCopy.UNAVAILABLE, 14, GREEN, false);
        add(body, voiceNotice, 4);
        updateVoiceNotice();

        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, sessionBack);
        }
        render(item == null ? VoiceCopy.START : item.prompt);
    }

    private void resetGame() {
        game = new Xiangqi.Game(lesson == null ? Xiangqi.INITIAL_FEN : lesson.fen);
        selected = preview = lastFrom = lastTo = -1;
        completed = false;
    }

    private boolean canPlay() {
        return preview == -1 && !completed && game.outcome() == Xiangqi.Outcome.PLAYING;
    }

    private void tapCell(int at) {
        if (!canPlay()) return;
        Xiangqi.Position position = game.position();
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
        Xiangqi.Error error = game.position().error(from, to);
        if (error == Xiangqi.Error.OK) preview = to;
        render(preview >= 0 ? VoiceCopy.CONFIRM : VoiceCopy.illegal(error));
    }

    private void confirm() {
        if (preview < 0) return;
        if (lesson != null && (lesson.from != selected || lesson.to != preview)) {
            preview = -1;
            render(VoiceCopy.TRY_AGAIN);
            return;
        }
        Xiangqi.Position before = game.position();
        if (!game.play(selected, preview)) {
            preview = -1;
            render(VoiceCopy.illegal(Xiangqi.Error.UNAVAILABLE));
            return;
        }
        VoiceCopy move = VoiceCopy.move(before, selected, preview);
        lastFrom = selected;
        lastTo = preview;
        preview = selected = -1;
        completed = lesson != null;
        Xiangqi.Position after = game.position();
        boolean check = after.inCheck(after.redTurn);
        String winner = VoiceCopy.side(!after.redTurn) + "方赢了！";
        VoiceCopy outcome;
        switch (game.outcome()) {
            case CHECKMATE: outcome = new VoiceCopy("将死，" + winner); break;
            case STALEMATE: outcome = new VoiceCopy("困毙，" + winner); break;
            case REPETITION: outcome = new VoiceCopy("同一局面出现三次，打平了。"); break;
            default:
                outcome = completed ? VoiceCopy.SUCCESS : check ? VoiceCopy.CHECK :
                        new VoiceCopy(VoiceCopy.side(after.redTurn) + "方走。");
                break;
        }
        boolean urgent = check || game.outcome() != Xiangqi.Outcome.PLAYING;
        render(new VoiceCopy(outcome.display, urgent ? outcome.speech + move.speech : move.speech + outcome.speech));
    }

    private void render(VoiceCopy text) {
        say(text.speech);
        Xiangqi.Position position = game.position();
        boolean ended = game.outcome() != Xiangqi.Outcome.PLAYING;
        prompt.setText(lesson != null ? lesson.prompt.display :
                ended ? "对局结束" : VoiceCopy.side(position.redTurn) + "方走");
        caption.setText(text.display);
        board.show(position, selected, preview, lastFrom, lastTo, canPlay());
        controls.removeAllViews();
        if (preview >= 0) {
            controls.addView(button("再想想", MINT, GREEN, () -> {
                preview = -1;
                render(VoiceCopy.RECONSIDER);
            }), new LinearLayout.LayoutParams(0, -2, 1));
            LinearLayout.LayoutParams confirm = new LinearLayout.LayoutParams(0, -2, 1);
            confirm.leftMargin = dp(8);
            controls.addView(button("确定", GREEN, 0xffffffff, this::confirm), confirm);
        } else if (lesson != null || ended) {
            controls.addView(button("重摆", MINT, GREEN, () -> {
                resetGame();
                render(lesson == null ? VoiceCopy.START : lesson.prompt);
            }));
        }
    }

    private void returnHome() {
        if (game == null) return;
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(sessionBack);
        }
        game = null;
        board = null;
        showHome();
        say("选一道练习，或开始下棋。");
    }

    @Override @SuppressWarnings("deprecation") public void onBackPressed() {
        if (game != null) returnHome();
        else super.onBackPressed();
    }

    private void say(String speech) {
        if (!muted) voice.speak(speech);
    }

    private void updateVoiceNotice() {
        if (voiceNotice != null) voiceNotice.setVisibility(voiceUnavailable && !muted ? View.VISIBLE : View.GONE);
    }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER);
        return row;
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

    private Button button(String label, int background, int ink, Runnable action) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextColor(ink);
        button.setTextSize(16);
        button.setAllCaps(false);
        button.setMinHeight(dp(48));
        button.setMinimumHeight(dp(48));
        button.setMinWidth(dp(44));
        button.setMinimumWidth(dp(44));
        button.setBackground(new android.graphics.drawable.RippleDrawable(
                ColorStateList.valueOf(0x33285c47), background(background, 13), null));
        button.setOnClickListener(view -> action.run());
        return button;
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

    @Override protected void onDestroy() {
        if (voice != null) voice.close();
        super.onDestroy();
    }
}
