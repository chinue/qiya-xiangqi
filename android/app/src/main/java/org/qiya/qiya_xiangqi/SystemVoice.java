package org.qiya.qiya_xiangqi;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import android.util.Log;

import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.Deque;
import java.util.Set;

final class SystemVoice {
    static final float DEFAULT_RATE = 0.8f;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable unavailable;
    private TextToSpeech engine;
    private Voice voice;
    private final Deque<String> pending = new ArrayDeque<>();
    private boolean pendingMove;
    private boolean lastWasMove;
    private boolean initialized;
    private float speechRate;
    private int nextId;

    SystemVoice(Context context, float speechRate, Runnable unavailable) {
        this.unavailable = unavailable;
        this.speechRate = speechRate;
        engine = new TextToSpeech(context.getApplicationContext(),
                status -> handler.post(() -> configure(status)));
    }

    private void configure(int status) {
        if (engine == null) return;
        initialized = true;
        Set<Voice> available = status == TextToSpeech.SUCCESS ? engine.getVoices() : null;
        if (available != null) {
            voice = available.stream()
                    .filter(candidate -> candidate.getLocale().getLanguage().equals("zh"))
                    .filter(candidate -> !candidate.isNetworkConnectionRequired())
                    .filter(candidate -> !candidate.getFeatures().contains(
                            TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED))
                    .min(Comparator.comparing((Voice candidate) ->
                            !candidate.getLocale().getCountry().equals("CN"))
                            .thenComparing(Comparator.comparingInt(Voice::getQuality).reversed())
                            .thenComparing(Voice::getName))
                    .orElse(null);
        }
        if (voice == null || engine.setVoice(voice) != TextToSpeech.SUCCESS) {
            voice = null;
            unavailable.run();
        } else {
            engine.setSpeechRate(speechRate);
            engine.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override public void onStart(String id) {
                    Log.i("QiyaTts", "Playback started id=" + id);
                }
                @Override public void onDone(String id) {
                    Log.i("QiyaTts", "Playback completed id=" + id);
                }
                @Override public void onError(String id) {
                    handler.post(() -> {
                        if (engine != null) unavailable.run();
                    });
                }
            });
            Log.i("QiyaTts", "engine=" + engine.getDefaultEngine() + " voice=" + voice.getName() + " rate=" + speechRate);
        }
        if (voice != null) {
            for (String queued : pending) play(queued, pendingMove);
        }
        pending.clear();
    }

    void setSpeechRate(float rate) {
        speechRate = rate;
        if (initialized && engine != null && voice != null) engine.setSpeechRate(rate);
    }

    void speak(String text) { play(text, false); }

    void speakMove(String text) { play(text, true); }

    private void play(String text, boolean move) {
        if (!initialized) {
            if (!move || !pendingMove) pending.clear();
            pending.addLast(text);
            pendingMove = move;
        } else {
            // A quick computer reply must not replace the player's move announcement.
            int queue = move && lastWasMove ? TextToSpeech.QUEUE_ADD : TextToSpeech.QUEUE_FLUSH;
            lastWasMove = move;
            if (voice == null || engine.speak(VoiceCopy.forSynthesis(text), queue, null, Integer.toString(++nextId))
                    != TextToSpeech.SUCCESS) unavailable.run();
        }
    }

    void stop() {
        pending.clear();
        pendingMove = lastWasMove = false;
        if (engine != null) engine.stop();
    }

    void close() {
        stop();
        if (engine != null) engine.shutdown();
        engine = null;
    }
}
