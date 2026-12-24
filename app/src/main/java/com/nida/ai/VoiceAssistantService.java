package com.nida.ai;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.speech.tts.TextToSpeech;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;

import org.json.JSONArray;
import org.json.JSONObject;
import org.vosk.Model;
import org.vosk.Recognizer;
import org.vosk.android.StorageService;

import java.io.IOException;
import java.util.Locale;

/**
 * Local English voice assistant with a tolerant wake phrase.
 *
 * The user explicitly starts this microphone foreground service while NIDA
 * is visible. Android keeps a persistent notification while Vosk listens.
 * No audio is sent to an online speech-recognition provider.
 */
public class VoiceAssistantService extends Service {
    public static final String ACTION_START = "com.nida.ai.action.START";
    public static final String ACTION_STOP = "com.nida.ai.action.STOP";
    public static final String ACTION_TALK = "com.nida.ai.action.TALK";
    public static final String ACTION_COMMAND = "com.nida.ai.action.COMMAND";
    public static final String EXTRA_COMMAND = "command";
    public static final String PREFS = "nida_assistant_state";

    private static final String CHANNEL_ID = "nida_voice_channel";
    private static final int NOTIFICATION_ID = 4404;
    private static final int SAMPLE_RATE = 16000;
    private static volatile boolean running = false;
    public static volatile float latestAudioLevel = 0f;
    public static volatile int latestOrbState = NidaOrbView.READY;

    private final Handler handler = new Handler(Looper.getMainLooper());

    private WindowManager windowManager;
    private WindowManager.LayoutParams orbParams;
    private NidaOrbView orb;

    private Model model;
    private volatile NidaWakeWordDetector wakeWordDetector;
    private Thread wakeWordInitThread;
    private Recognizer recognizer;
    private volatile AudioRecord audioRecord;
    private volatile boolean audioLoopRunning = false;
    private Thread audioThread;
    private TextToSpeech textToSpeech;
    private PowerManager.WakeLock wakeLock;
    private final NidaVoiceActivityGate voiceActivityGate = new NidaVoiceActivityGate();

    private boolean active = false;
    private boolean modelLoading = false;
    private long wakeUntil = 0L;
    private long manualUntil = 0L;

    public static boolean isRunning(Context context) {
        return running;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        textToSpeech = new TextToSpeech(getApplicationContext(), status -> {
            if (status == TextToSpeech.SUCCESS && textToSpeech != null) {
                int language = textToSpeech.setLanguage(Locale.US);
                if (language == TextToSpeech.LANG_MISSING_DATA
                        || language == TextToSpeech.LANG_NOT_SUPPORTED) {
                    saveDiagnostic("English text-to-speech voice is not installed.");
                }
            }
        });
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? ACTION_START : intent.getAction();

        if (ACTION_STOP.equals(action)) {
            stopAssistant();
            return START_NOT_STICKY;
        }

        if (ACTION_TALK.equals(action)) {
            armManualCommand();
            return START_NOT_STICKY;
        }

        if (ACTION_COMMAND.equals(action)) {
            if (!active) {
                saveDiagnostic("Start NIDA before using a quick command.");
                return START_NOT_STICKY;
            }
            String command = intent == null ? "" : intent.getStringExtra(EXTRA_COMMAND);
            if (command == null || command.trim().isEmpty()) return START_NOT_STICKY;
            setOrbState(NidaOrbView.WORKING);
            String result = NidaCommandEngine.execute(getApplicationContext(), command);
            saveDiagnostic("Quick action: " + command + "\\nResult: " + result);
            updateNotification(shorten(result));
            speak(result);
            handler.postDelayed(() -> {
                if (active) setOrbState(NidaOrbView.READY);
            }, 1500L);
            return START_NOT_STICKY;
        }

        if (active) return START_NOT_STICKY;

        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            saveDiagnostic("NIDA microphone permission is missing. Allow 'While using the app'.");
            stopSelf();
            return START_NOT_STICKY;
        }

        if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) {
            saveDiagnostic("Floating bubble permission is missing. Allow NIDA to appear over other apps.");
            stopSelf();
            return START_NOT_STICKY;
        }

        try {
            Notification notification = buildNotification("Starting offline English voice engine…");
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIFICATION_ID, notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
            } else {
                startForeground(NOTIFICATION_ID, notification);
            }
        } catch (SecurityException | IllegalStateException error) {
            saveDiagnostic("Android blocked the microphone foreground service: "
                    + error.getClass().getSimpleName() + ". Start NIDA while its screen is open.");
            stopSelf();
            return START_NOT_STICKY;
        }

        active = true;
        running = true;
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putBoolean("running", true)
                .putString("model_status", "Loading offline English model…")
                .apply();

        acquireWakeLock();

        if (!showOrb()) {
            saveDiagnostic("Assistant service started, but the floating bubble could not be shown. Check overlay permission.");
            updateNotification("Bubble unavailable — check floating permission");
        } else {
            setOrbState(NidaOrbView.WORKING);
            updateNotification("Loading offline English voice model…");
        }

        latestAudioLevel = 0f;
        latestOrbState = NidaOrbView.WORKING;
        loadOfflineModel();
        return START_NOT_STICKY;
    }

    private int dp(float value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void acquireWakeLock() {
        try {
            PowerManager manager = (PowerManager) getSystemService(POWER_SERVICE);
            if (manager == null) return;
            if (wakeLock == null) {
                wakeLock = manager.newWakeLock(
                        PowerManager.PARTIAL_WAKE_LOCK, "NIDA:OfflineVoiceRecognition");
                wakeLock.setReferenceCounted(false);
            }
            if (!wakeLock.isHeld()) wakeLock.acquire();
        } catch (Exception error) {
            saveDiagnostic("CPU wake lock unavailable: " + error.getClass().getSimpleName());
        }
    }

    private void releaseWakeLock() {
        try {
            if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        } catch (Exception ignored) { }
    }

    private void loadOfflineModel() {
        if (!active || modelLoading || model != null) return;
        modelLoading = true;

        try {
            String[] assets = getAssets().list("model-en-us");
            if (assets == null || assets.length == 0) {
                modelLoading = false;
                reportError("Offline speech model is missing from this APK. Reinstall the full NIDA 0.7.0 build.");
                return;
            }

            saveDiagnostic("Preparing the offline English model. First launch may take a little time.");
            getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                    .putString("model_status", "Preparing local model files…").apply();

            StorageService.unpack(
                    getApplicationContext(),
                    "model-en-us",
                    "model",
                    loaded -> {
                        modelLoading = false;
                        if (!active) {
                            try { loaded.close(); } catch (Exception ignored) { }
                            return;
                        }
                        model = loaded;
                        startVoskRecognition();
                    },
                    exception -> {
                        modelLoading = false;
                        reportError("Could not load the offline model: " + exception.getMessage());
                    }
            );
        } catch (IOException | RuntimeException error) {
            modelLoading = false;
            reportError("Offline model setup failed: " + error.getClass().getSimpleName()
                    + " — " + error.getMessage());
        }
    }

    private void startVoskRecognition() {
        if (!active || model == null) return;
        stopAudioCapture();
        closeRecognizer();

        try {
            String speechGrammar = NidaSpeechGrammar.build(getApplicationContext());
            recognizer = new Recognizer(model, SAMPLE_RATE, speechGrammar);
            // Ask Vosk for multiple plausible transcripts. The wake-word and
            // command parser can select a usable alternative instead of blindly
            // trusting the first spelling of "NIDA".
            recognizer.setMaxAlternatives(5);
            recognizer.setWords(false);
            recognizer.setPartialWords(false);
            loadWakeWordDetector();
            startAudioCapture();
        } catch (IOException | RuntimeException error) {
            closeRecognizer();
            reportError("Could not initialize local speech recognition: "
                    + error.getClass().getSimpleName() + " — " + error.getMessage());
        }
    }

    /**
     * Capture PCM directly from Android's microphone and feed it to Vosk.
     * This avoids Android SpeechRecognizer and its separate cloud-provider permission path.
     */
    private void startAudioCapture() {
        if (!active || recognizer == null || audioLoopRunning) return;

        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            reportError("NIDA microphone permission is missing. Allow it while using the app.");
            return;
        }

        int minimum = AudioRecord.getMinBufferSize(
                SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT);
        if (minimum <= 0) {
            reportError("Android could not create a 16 kHz microphone input buffer: " + minimum);
            return;
        }

        int bufferBytes = Math.max(minimum * 2, 6400); // about 200 ms at 16 kHz mono PCM
        voiceActivityGate.reset();
        AudioRecord record = null;

        try {
            record = new AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferBytes);

            if (record.getState() != AudioRecord.STATE_INITIALIZED) {
                record.release();
                reportError("Android could not initialize the microphone. Check Microphone access and close other recording apps.");
                return;
            }

            record.startRecording();
            if (record.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) {
                record.release();
                reportError("Android did not start microphone capture. Check phone-wide Microphone access.");
                return;
            }

            audioRecord = record;
            audioLoopRunning = true;
            final AudioRecord activeRecord = record;
            final Recognizer activeRecognizer = recognizer;
            final int sampleCount = Math.max(1024, bufferBytes / 2);

            audioThread = new Thread(() -> {
                short[] pcm = new short[sampleCount];
                String lastPartial = "";

                try {
                    while (audioLoopRunning && active && !Thread.currentThread().isInterrupted()) {
                        int count = activeRecord.read(pcm, 0, pcm.length, AudioRecord.READ_BLOCKING);

                        if (count > 0) {
                            // Use the same microphone samples to animate the orb.
                            double energy = 0.0;
                            for (int i = 0; i < count; i++) {
                                double sample = pcm[i] / 32768.0;
                                energy += sample * sample;
                            }
                            float rms = (float) Math.sqrt(energy / count);
                            float visualLevel = Math.min(1.0f, rms * 7.5f);
                            latestAudioLevel = visualLevel;
                            NidaWakeWordDetector detector = wakeWordDetector;
                            if (detector != null) {
                                try {
                                    String detectedKeyword = detector.accept(pcm, count);
                                    if (detectedKeyword != null && !detectedKeyword.trim().isEmpty()) {
                                        handler.post(() -> handleKwsWake(detectedKeyword));
                                    }
                                } catch (Throwable wakeError) {
                                    wakeWordDetector = null;
                                    try { detector.close(); } catch (Exception ignored) { }
                                    saveDiagnostic("Wake-word model stopped; Vosk phrase detection remains active. "
                                            + wakeError.getClass().getSimpleName());
                                }
                            }
                            handler.post(() -> {
                                if (active && orb != null) orb.setAudioLevel(visualLevel);
                            });

                            // Keep keyword spotting hot for every frame, but send
                            // long silence only through its short endpointer tail to Vosk.
                            // This reduces repeated full-ASR work while keeping utterance
                            // boundaries and quiet command endings intact.
                            if (voiceActivityGate.shouldFeedRecognizer(
                                    pcm, count, SystemClock.elapsedRealtime())) {
                                boolean utteranceComplete = activeRecognizer.acceptWaveForm(pcm, count);
                                if (utteranceComplete) {
                                    String finalText = activeRecognizer.getResult();
                                    if (finalText != null && !finalText.trim().isEmpty()) {
                                        handler.post(() -> {
                                            if (active) handleVoskResult(finalText);
                                        });
                                    }
                                    lastPartial = "";
                                } else {
                                    String partial = activeRecognizer.getPartialResult();
                                    if (partial != null && !partial.equals(lastPartial)) {
                                        lastPartial = partial;
                                        final String partialCopy = partial;
                                        handler.post(() -> {
                                            if (active) handleVoskPartial(partialCopy);
                                        });
                                    }
                                }
                            }
                        } else if (count == AudioRecord.ERROR_DEAD_OBJECT
                                || count == AudioRecord.ERROR
                                || count == AudioRecord.ERROR_INVALID_OPERATION) {
                            throw new IOException("AudioRecord.read returned " + count);
                        }
                    }
                } catch (Exception error) {
                    if (active && audioLoopRunning) {
                        handler.post(() -> {
                            if (!active) return;
                            reportError("Microphone capture stopped: "
                                    + error.getClass().getSimpleName() + " — " + error.getMessage());
                            scheduleAudioRestart();
                        });
                    }
                } finally {
                    audioLoopRunning = false;
                    try {
                        if (activeRecord.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING) {
                            activeRecord.stop();
                        }
                    } catch (Exception ignored) { }
                    try { activeRecord.release(); } catch (Exception ignored) { }
                    if (audioRecord == activeRecord) audioRecord = null;
                    if (audioThread == Thread.currentThread()) audioThread = null;
                }
            }, "NIDA-Offline-Audio");
            audioThread.start();

            getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                    .putString("model_status", "Offline English model ready; microphone capture active")
                    .apply();
            saveDiagnostic("NIDA is listening locally with app-aware phrase bias. Say: Hey NIDA, open YouTube.");
            setOrbState(NidaOrbView.READY);
            updateNotification("Offline listening is ON. Say “Hey NIDA” + a command.");
        } catch (SecurityException | IllegalStateException error) {
            if (record != null) {
                try { record.release(); } catch (Exception ignored) { }
            }
            audioRecord = null;
            audioLoopRunning = false;
            reportError("Android denied microphone capture: "
                    + error.getClass().getSimpleName() + " — " + error.getMessage());
        }
    }

    private void loadWakeWordDetector() {
        if (wakeWordDetector != null || wakeWordInitThread != null) return;
        wakeWordInitThread = new Thread(() -> {
            NidaWakeWordDetector detector = null;
            try {
                detector = new NidaWakeWordDetector(getApplicationContext());
                if (active) {
                    wakeWordDetector = detector;
                    saveDiagnostic("Offline wake-word detector ready. Say Hey NIDA.");
                    updateNotification("Local wake-word detection is ready.");
                } else {
                    detector.close();
                }
            } catch (Throwable error) {
                if (detector != null) {
                    try { detector.close(); } catch (Exception ignored) { }
                }
                saveDiagnostic("Wake-word model unavailable; using Vosk phrase detection. "
                        + error.getClass().getSimpleName());
            } finally {
                wakeWordInitThread = null;
            }
        }, "NIDA-WakeWord-Init");
        wakeWordInitThread.start();
    }

    private void handleKwsWake(String keyword) {
        if (!active) return;
        long now = SystemClock.elapsedRealtime();
        if (wakeUntil > now || manualUntil > now) return;
        wakeUntil = now + 12000L;
        manualUntil = 0L;
        setOrbState(NidaOrbView.LISTENING);
        saveDiagnostic("Wake word detected offline: " + keyword
                + "\\nSay your command now.");
        updateNotification("NIDA heard its wake phrase. Say a command.");
    }

    private void closeWakeWordDetector() {
        NidaWakeWordDetector detector = wakeWordDetector;
        wakeWordDetector = null;
        if (detector != null) {
            try { detector.close(); } catch (Exception ignored) { }
        }
    }

    private void scheduleAudioRestart() {
        handler.postDelayed(() -> {
            if (!active || model == null || audioLoopRunning) return;
            try {
                if (recognizer != null) recognizer.reset();
            } catch (Exception ignored) { }
            startAudioCapture();
        }, 2200L);
    }

    private void handleVoskPartial(String hypothesis) {
        String partial = parseVoskText(hypothesis, "partial");
        String normalized = normalize(partial);
        if (normalized.isEmpty()) return;

        if (containsWakePhrase(normalized)
                || manualUntil > SystemClock.elapsedRealtime()
                || wakeUntil > SystemClock.elapsedRealtime()) {
            setOrbState(NidaOrbView.LISTENING);
            getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                    .putString("last_partial", partial).apply();
        }
    }

    private void handleVoskResult(String hypothesis) {
        String recognized = parseBestVoskTranscript(hypothesis);
        if (!recognized.isEmpty()) handleRecognizedText(recognized);
    }

    private boolean containsWakePhrase(String normalized) {
        return NidaSpeechText.detectWakePhrase(normalized).detected;
    }

    private boolean showOrb() {
        if (orb != null) return true;
        if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) return false;

        try {
            orb = new NidaOrbView(this);
            int type = Build.VERSION.SDK_INT >= 26
                    ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                    : WindowManager.LayoutParams.TYPE_PHONE;

            orbParams = new WindowManager.LayoutParams(
                    dp(68), dp(68), type,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                    PixelFormat.TRANSLUCENT);
            orbParams.gravity = Gravity.TOP | Gravity.LEFT;

            Rect bounds;
            if (Build.VERSION.SDK_INT >= 30) {
                bounds = windowManager.getCurrentWindowMetrics().getBounds();
            } else {
                bounds = new Rect(0, 0,
                        getResources().getDisplayMetrics().widthPixels,
                        getResources().getDisplayMetrics().heightPixels);
            }
            orbParams.x = Math.max(dp(8), bounds.width() - dp(84));
            orbParams.y = Math.max(dp(120), bounds.height() / 2 - dp(34));

            orb.setOnTouchListener(new View.OnTouchListener() {
                private float downX;
                private float downY;
                private int startX;
                private int startY;
                private boolean moved;

                @Override
                public boolean onTouch(View view, MotionEvent event) {
                    switch (event.getAction()) {
                        case MotionEvent.ACTION_DOWN:
                            downX = event.getRawX();
                            downY = event.getRawY();
                            startX = orbParams.x;
                            startY = orbParams.y;
                            moved = false;
                            return true;

                        case MotionEvent.ACTION_MOVE:
                            float dx = event.getRawX() - downX;
                            float dy = event.getRawY() - downY;
                            if (Math.abs(dx) > dp(6) || Math.abs(dy) > dp(6)) moved = true;
                            if (moved) {
                                int maxX = Math.max(0,
                                        getResources().getDisplayMetrics().widthPixels - dp(68));
                                int maxY = Math.max(0,
                                        getResources().getDisplayMetrics().heightPixels - dp(68));
                                orbParams.x = clamp(startX + Math.round(dx), 0, maxX);
                                orbParams.y = clamp(startY + Math.round(dy), 0, maxY);
                                try { windowManager.updateViewLayout(orb, orbParams); }
                                catch (Exception ignored) { }
                            }
                            return true;

                        case MotionEvent.ACTION_UP:
                            if (!moved) armManualCommand();
                            return true;

                        case MotionEvent.ACTION_CANCEL:
                            return true;
                    }
                    return false;
                }
            });

            windowManager.addView(orb, orbParams);
            return true;
        } catch (Exception error) {
            orb = null;
            orbParams = null;
            saveDiagnostic("Floating bubble error: " + error.getClass().getSimpleName()
                    + " — " + error.getMessage());
            return false;
        }
    }

    private int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private void removeOrb() {
        if (orb != null && windowManager != null) {
            try { windowManager.removeView(orb); }
            catch (Exception ignored) { }
        }
        orb = null;
        orbParams = null;
    }

    private void setOrbState(int state) {
        latestOrbState = state;
        if (orb != null) orb.setState(state);
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID, "NIDA offline voice assistant", NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("Visible status while NIDA locally listens for the wake phrase.");
            channel.setShowBadge(false);
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) manager.createNotificationChannel(channel);
        }
    }

    private Notification buildNotification(String message) {
        Intent openIntent = new Intent(this, MainActivity.class);
        PendingIntent content = PendingIntent.getActivity(this, 10, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Intent stopIntent = new Intent(this, VoiceAssistantService.class);
        stopIntent.setAction(ACTION_STOP);
        PendingIntent stop = PendingIntent.getService(this, 11, stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Intent talkIntent = new Intent(this, VoiceAssistantService.class);
        talkIntent.setAction(ACTION_TALK);
        PendingIntent talk = PendingIntent.getService(this, 12, talkIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);

        builder.setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setContentTitle("NIDA offline assistant is active")
                .setContentText(message)
                .setContentIntent(content)
                .setCategory(Notification.CATEGORY_SERVICE)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .addAction(android.R.drawable.ic_btn_speak_now, "Listen now", talk)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stop);
        return builder.build();
    }

    private void updateNotification(String message) {
        NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (manager != null && active) {
            manager.notify(NOTIFICATION_ID, buildNotification(message));
        }
    }

    private void saveDiagnostic(String message) {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putString("last_diagnostic", message).apply();
    }

    private String parseVoskText(String json, String field) {
        try {
            return new JSONObject(json == null ? "{}" : json).optString(field, "").trim();
        } catch (Exception error) {
            return "";
        }
    }

    /**
     * Choose among Vosk n-best transcripts. A transcript containing a recognized
     * NIDA wake phrase and a command verb is preferred, even if another spelling
     * has a marginally higher acoustic confidence.
     */
    private String parseBestVoskTranscript(String json) {
        try {
            JSONObject root = new JSONObject(json == null ? "{}" : json);
            JSONArray alternatives = root.optJSONArray("alternatives");
            if (alternatives == null || alternatives.length() == 0) {
                return root.optString("text", "").trim();
            }

            String bestText = "";
            double bestScore = -1.0;

            for (int i = 0; i < alternatives.length(); i++) {
                JSONObject alternative = alternatives.optJSONObject(i);
                if (alternative == null) continue;

                String candidate = alternative.optString("text", "").trim();
                if (candidate.isEmpty()) continue;

                double score = alternative.optDouble("confidence", 0.0);
                NidaSpeechText.WakeResult wake =
                        NidaSpeechText.detectWakePhrase(candidate);

                if (wake.detected) {
                    score += 1.25;
                    if (looksLikeAction(wake.command)) score += 0.45;
                    if (wake.command.contains("youtube")
                            || wake.command.contains("whatsapp")
                            || wake.command.contains("chrome")
                            || wake.command.contains("settings")) {
                        score += 0.15;
                    }
                }

                if (score > bestScore) {
                    bestScore = score;
                    bestText = candidate;
                }
            }

            if (!bestText.isEmpty()) return bestText;
            return root.optString("text", "").trim();
        } catch (Exception error) {
            return parseVoskText(json, "text");
        }
    }

    private boolean looksLikeAction(String command) {
        if (command == null || command.isEmpty()) return false;
        String value = NidaSpeechText.normalize(command);
        return value.startsWith("open ") || value.startsWith("launch ")
                || value.startsWith("start ") || value.startsWith("switch to ")
                || value.startsWith("go to ") || value.startsWith("volume ")
                || value.startsWith("go back") || value.startsWith("go home")
                || value.startsWith("scroll ") || value.startsWith("set volume");
    }

    private String normalize(String text) {
        return text == null ? "" : text.toLowerCase(Locale.US)
                .replaceAll("[^a-z0-9 ]", " ")
                .replaceAll("\\s+", " ").trim();
    }

    private void armManualCommand() {
        if (!active) return;
        if (model == null || !audioLoopRunning) {
            updateNotification("Offline voice engine is still loading…");
            speak("NIDA is still loading.");
            return;
        }
        manualUntil = SystemClock.elapsedRealtime() + 12000L;
        setOrbState(NidaOrbView.LISTENING);
        updateNotification("Ready for your command for 12 seconds.");
        saveDiagnostic("Manual command mode. Speak now.");
        speak("I'm listening.");
    }

    private void handleRecognizedText(String original) {
        NidaSpeechText.WakeResult wake = NidaSpeechText.detectWakePhrase(original);
        String normalized = NidaSpeechText.normalize(original);
        if (normalized.isEmpty()) return;

        boolean manuallyArmed = SystemClock.elapsedRealtime() <= manualUntil;
        boolean wakeArmed = SystemClock.elapsedRealtime() <= wakeUntil;
        String command = wake.detected ? wake.command : normalized;

        // sherpa-onnx may reliably detect the wake phrase while Vosk spells the
        // name differently. Since KWS/manual mode already opened the gate,
        // skip only the uncertain leading wake tokens and preserve the action.
        if (!wake.detected && (wakeArmed || manuallyArmed)) {
            command = NidaSpeechText.stripProbableWakePrefix(original);
        }

        // Stop commands are allowed with or without the wake phrase.
        if (command.equals("stop listening") || command.equals("stop assistant")
                || command.equals("stop nida") || normalized.equals("stop listening")
                || normalized.equals("stop assistant")) {
            saveDiagnostic("Voice command: stop listening.");
            stopAssistant();
            return;
        }

        if (wake.detected && command.isEmpty()) {
            wakeUntil = SystemClock.elapsedRealtime() + 12000L;
            manualUntil = 0L;
            setOrbState(NidaOrbView.LISTENING);
            saveDiagnostic("Wake phrase heard as: " + original
                    + "\\nNow say the command, for example: open YouTube.");
            updateNotification("NIDA heard you. Say your command now.");
            speak("Yes?");
            return;
        }

        if (wake.detected || wakeArmed || manuallyArmed) {
            wakeUntil = 0L;
            manualUntil = 0L;
            if (command.isEmpty()) command = normalized;
            setOrbState(NidaOrbView.WORKING);

            String result = NidaCommandEngine.execute(this, command);
            saveDiagnostic("Heard: " + original
                    + "\\nParsed command: " + command
                    + "\\nResult: " + result);
            updateNotification(shorten(result));
            speak(result);

            handler.postDelayed(() -> {
                if (active) setOrbState(NidaOrbView.READY);
            }, 1800L);
        } else {
            // Keep a useful transcript in diagnostics rather than silently discarding it.
            saveDiagnostic("Heard: " + original
                    + "\\nWaiting for the wake phrase “Hey NIDA”.");
            setOrbState(NidaOrbView.READY);
        }
    }

    private String shorten(String value) {
        if (value == null) return "";
        return value.length() > 72 ? value.substring(0, 69) + "…" : value;
    }

    private void reportError(String message) {
        saveDiagnostic(message);
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putString("model_status", "Error").apply();
        setOrbState(NidaOrbView.ERROR);
        updateNotification(message);
        speak(message);
    }

    private void speak(String message) {
        if (textToSpeech == null || message == null || message.trim().isEmpty()) return;
        try {
            textToSpeech.speak(message, TextToSpeech.QUEUE_FLUSH, null, "NIDA_REPLY");
        } catch (Exception ignored) { }
    }

    private void stopAudioCapture() {
        audioLoopRunning = false;
        AudioRecord current = audioRecord;
        if (current != null) {
            try {
                if (current.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING) {
                    current.stop();
                }
            } catch (Exception ignored) { }
        }

        Thread thread = audioThread;
        if (thread != null && thread != Thread.currentThread()) {
            thread.interrupt();
            try { thread.join(1800L); }
            catch (InterruptedException error) {
                Thread.currentThread().interrupt();
            }
        }

        audioThread = null;
        audioRecord = null;
    }

    private void closeRecognizer() {
        if (recognizer != null) {
            try { recognizer.close(); } catch (Exception ignored) { }
            recognizer = null;
        }
    }

    private void stopVoskRecognition() {
        stopAudioCapture();
        closeRecognizer();
    }

    private void stopAssistant() {
        active = false;
        running = false;
        wakeUntil = 0L;
        manualUntil = 0L;

        stopVoskRecognition();
        closeWakeWordDetector();
        latestAudioLevel = 0f;
        latestOrbState = NidaOrbView.READY;
        removeOrb();
        releaseWakeLock();

        if (model != null) {
            try { model.close(); } catch (Exception ignored) { }
            model = null;
        }

        if (textToSpeech != null) {
            try { textToSpeech.stop(); textToSpeech.shutdown(); }
            catch (Exception ignored) { }
            textToSpeech = null;
        }

        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putBoolean("running", false)
                .putString("model_status", "Stopped")
                .putString("last_diagnostic", "NIDA assistant stopped by the user.")
                .apply();

        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE);
        else stopForeground(true);
        stopSelf();
    }

    @Override
    public void onDestroy() {
        active = false;
        running = false;
        stopVoskRecognition();
        closeWakeWordDetector();
        latestAudioLevel = 0f;
        latestOrbState = NidaOrbView.READY;
        removeOrb();
        releaseWakeLock();

        if (model != null) {
            try { model.close(); } catch (Exception ignored) { }
            model = null;
        }
        if (textToSpeech != null) {
            try { textToSpeech.stop(); textToSpeech.shutdown(); }
            catch (Exception ignored) { }
            textToSpeech = null;
        }

        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putBoolean("running", false).apply();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
