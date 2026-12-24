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

import org.json.JSONObject;
import org.vosk.Model;
import org.vosk.Recognizer;
import org.vosk.android.RecognitionListener;
import org.vosk.android.SpeechService;
import org.vosk.android.StorageService;

import java.io.IOException;
import java.util.Locale;

/**
 * Always-on, locally processed English voice assistant.
 *
 * The user explicitly starts this microphone foreground service while NIDA
 * is visible. Android keeps a persistent notification while Vosk listens.
 * No audio is sent to an online speech-recognition provider.
 */
public class VoiceAssistantService extends Service implements RecognitionListener {
    public static final String ACTION_START = "com.nida.ai.action.START";
    public static final String ACTION_STOP = "com.nida.ai.action.STOP";
    public static final String ACTION_TALK = "com.nida.ai.action.TALK";
    public static final String PREFS = "nida_assistant_state";

    private static final String CHANNEL_ID = "nida_voice_channel";
    private static final int NOTIFICATION_ID = 4404;
    private static final int SAMPLE_RATE = 16000;
    private static volatile boolean running = false;

    private final Handler handler = new Handler(Looper.getMainLooper());

    private WindowManager windowManager;
    private WindowManager.LayoutParams orbParams;
    private NidaOrbView orb;

    private Model model;
    private Recognizer recognizer;
    private SpeechService speechService;
    private TextToSpeech textToSpeech;
    private PowerManager.WakeLock wakeLock;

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
                reportError("Offline speech model is missing from this APK. Reinstall the full NIDA 0.4.0 build.");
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
        stopVoskRecognition();

        try {
            recognizer = new Recognizer(model, SAMPLE_RATE);
            recognizer.setWords(false);
            recognizer.setPartialWords(false);

            speechService = new SpeechService(recognizer, (float) SAMPLE_RATE);
            boolean started = speechService.startListening(this);
            if (!started) {
                throw new IOException("Vosk microphone listener did not start.");
            }

            getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                    .putString("model_status", "Offline English model ready").apply();
            saveDiagnostic("NIDA is listening locally. Say: Hey NIDA, open WhatsApp.");
            setOrbState(NidaOrbView.READY);
            updateNotification("Offline listening is ON. Say “Hey NIDA” + a command.");
        } catch (IOException | RuntimeException error) {
            stopVoskRecognition();
            reportError("Could not start local microphone capture: "
                    + error.getClass().getSimpleName() + " — " + error.getMessage());
        }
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

    private String normalize(String text) {
        return text == null ? "" : text.toLowerCase(Locale.US)
                .replaceAll("[^a-z0-9 ]", " ")
                .replaceAll("\\s+", " ").trim();
    }

    private void armManualCommand() {
        if (!active) return;
        if (model == null || speechService == null) {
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

    @Override
    public void onPartialResult(String hypothesis) {
        if (!active) return;
        String partial = parseVoskText(hypothesis, "partial");
        String normalized = normalize(partial);
        if (normalized.isEmpty()) return;

        if (normalized.contains("hey nida") || normalized.contains("hey needa")
                || normalized.contains("hey neda") || manualUntil > SystemClock.elapsedRealtime()) {
            setOrbState(NidaOrbView.LISTENING);
            getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                    .putString("last_partial", partial).apply();
        }
    }

    @Override
    public void onResult(String hypothesis) {
        if (!active) return;
        String recognized = parseVoskText(hypothesis, "text");
        if (recognized.isEmpty()) return;
        handleRecognizedText(recognized);
    }

    @Override
    public void onFinalResult(String hypothesis) {
        if (!active) return;
        String recognized = parseVoskText(hypothesis, "text");
        if (!recognized.isEmpty()) handleRecognizedText(recognized);
    }

    @Override
    public void onError(Exception error) {
        if (!active) return;
        reportError("Local microphone engine error: " + error.getClass().getSimpleName()
                + " — " + error.getMessage());
    }

    @Override
    public void onTimeout() {
        if (active) {
            setOrbState(NidaOrbView.READY);
            updateNotification("Offline listening is ON. Say “Hey NIDA” + a command.");
        }
    }

    private void handleRecognizedText(String original) {
        String normalized = normalize(original);
        if (normalized.isEmpty()) return;

        if (normalized.equals("stop listening") || normalized.equals("stop assistant")
                || normalized.equals("nida stop")) {
            stopAssistant();
            return;
        }

        String[] wakePhrases = {
                "hey nida", "hey needa", "hey neda", "hey neeta",
                "okay nida", "ok nida", "nida"
        };

        String command = normalized;
        boolean wakeDetected = false;

        for (String wake : wakePhrases) {
            if (normalized.equals(wake) || normalized.startsWith(wake + " ")) {
                command = normalized.equals(wake)
                        ? "" : normalized.substring(wake.length()).trim();
                wakeDetected = true;
                break;
            }
        }

        boolean manuallyArmed = SystemClock.elapsedRealtime() <= manualUntil;
        boolean wakeArmed = SystemClock.elapsedRealtime() <= wakeUntil;

        if (wakeDetected && command.isEmpty()) {
            wakeUntil = SystemClock.elapsedRealtime() + 12000L;
            manualUntil = 0L;
            setOrbState(NidaOrbView.LISTENING);
            saveDiagnostic("Wake phrase heard. Say your command now.");
            updateNotification("Hey NIDA heard. Say your command now.");
            speak("Yes?");
            return;
        }

        if (wakeDetected || wakeArmed || manuallyArmed) {
            wakeUntil = 0L;
            manualUntil = 0L;
            if (command.isEmpty()) command = normalized;
            setOrbState(NidaOrbView.WORKING);

            String result = NidaCommandEngine.execute(this, command);
            saveDiagnostic("Heard: " + original + "\\nCommand: " + command + "\\nResult: " + result);
            updateNotification(shorten(result));
            speak(result);

            handler.postDelayed(() -> {
                if (active) setOrbState(NidaOrbView.READY);
            }, 1800L);
        } else {
            // Ignore ordinary nearby speech. NIDA only executes after its wake phrase.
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

    private void stopVoskRecognition() {
        if (speechService != null) {
            try { speechService.stop(); } catch (Exception ignored) { }
            try { speechService.shutdown(); } catch (Exception ignored) { }
            speechService = null;
        }
        if (recognizer != null) {
            try { recognizer.close(); } catch (Exception ignored) { }
            recognizer = null;
        }
    }

    private void stopAssistant() {
        active = false;
        running = false;
        wakeUntil = 0L;
        manualUntil = 0L;

        stopVoskRecognition();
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
