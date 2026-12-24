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
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;

import java.util.ArrayList;
import java.util.Locale;

/**
 * Visible, user-started microphone foreground service.
 * Uses the phone's default speech provider and exposes recognition diagnostics.
 */
public class VoiceAssistantService extends Service {
    public static final String ACTION_START = "com.nida.ai.action.START";
    public static final String ACTION_STOP = "com.nida.ai.action.STOP";
    public static final String PREFS = "nida_assistant_state";

    private static final String CHANNEL_ID = "nida_voice_channel";
    private static final int NOTIFICATION_ID = 4202;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private SpeechRecognizer recognizer;
    private boolean active = false;
    private boolean waitingForSpeech = false;
    private int retryCount = 0;
    private long wakeUntil = 0L;

    public static boolean isRunning(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getBoolean("running", false);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? ACTION_START : intent.getAction();
        if (ACTION_STOP.equals(action)) {
            stopAssistant();
            return START_NOT_STICKY;
        }
        if (active) return START_STICKY;

        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            saveDiagnostic("Microphone permission is missing.");
            stopSelf();
            return START_NOT_STICKY;
        }

        try {
            Notification notification = buildNotification("Starting speech recognition…");
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIFICATION_ID, notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
            } else {
                startForeground(NOTIFICATION_ID, notification);
            }
        } catch (RuntimeException error) {
            saveDiagnostic("Android blocked the microphone service: " + error.getClass().getSimpleName());
            stopSelf();
            return START_NOT_STICKY;
        }

        active = true;
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean("running", true).apply();
        updateNotification("Listening for “Hey NIDA”");
        createRecognizer();
        return START_STICKY;
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID, "NIDA voice assistant", NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("Visible microphone notification while NIDA is listening.");
            channel.setShowBadge(false);
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) manager.createNotificationChannel(channel);
        }
    }

    private Notification buildNotification(String message) {
        Intent openIntent = new Intent(this, MainActivity.class);
        PendingIntent content = PendingIntent.getActivity(this, 1, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Intent stopIntent = new Intent(this, VoiceAssistantService.class);
        stopIntent.setAction(ACTION_STOP);
        PendingIntent stop = PendingIntent.getService(this, 2, stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);
        builder.setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setContentTitle("NIDA AI is active")
                .setContentText(message)
                .setContentIntent(content)
                .setCategory(Notification.CATEGORY_SERVICE)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .addAction(android.R.drawable.ic_media_pause, "Stop", stop);
        return builder.build();
    }

    private void updateNotification(String message) {
        NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (manager != null && active) manager.notify(NOTIFICATION_ID, buildNotification(message));
    }

    private void saveDiagnostic(String message) {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putString("last_diagnostic", message).apply();
    }

    private String errorMessage(int code) {
        switch (code) {
            case SpeechRecognizer.ERROR_AUDIO: return "Audio input error. Check the microphone.";
            case SpeechRecognizer.ERROR_CLIENT: return "Speech service client error. Restarting recognition.";
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS: return "Microphone permission was revoked.";
            case SpeechRecognizer.ERROR_NETWORK: return "Network error from the speech provider.";
            case SpeechRecognizer.ERROR_NETWORK_TIMEOUT: return "Speech recognition network timed out.";
            case SpeechRecognizer.ERROR_NO_MATCH: return "No words recognized. Speak clearly after Hey NIDA.";
            case SpeechRecognizer.ERROR_RECOGNIZER_BUSY: return "Speech provider is busy. Retrying.";
            case SpeechRecognizer.ERROR_SERVER: return "Speech provider server error. Retrying.";
            case SpeechRecognizer.ERROR_SPEECH_TIMEOUT: return "No speech detected. Still listening.";
            default: return "Speech recognition error " + code + ". Retrying.";
        }
    }

    private void createRecognizer() {
        if (!active) return;
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            saveDiagnostic("No Android speech recognition service is installed or enabled.");
            updateNotification("No speech recognition service available");
            scheduleRestart(5000);
            return;
        }

        try {
            if (recognizer != null) {
                recognizer.destroy();
                recognizer = null;
            }

            // Use Android's configured default provider. Forcing the on-device provider can
            // fail when that provider has no English model installed.
            recognizer = SpeechRecognizer.createSpeechRecognizer(this);
            recognizer.setRecognitionListener(new RecognitionListener() {
                @Override public void onReadyForSpeech(Bundle params) {
                    waitingForSpeech = true;
                    updateNotification("Listening for “Hey NIDA”");
                }
                @Override public void onBeginningOfSpeech() { waitingForSpeech = true; }
                @Override public void onRmsChanged(float rmsdB) { }
                @Override public void onBufferReceived(byte[] buffer) { }
                @Override public void onEndOfSpeech() { }
                @Override public void onError(int error) {
                    waitingForSpeech = false;
                    if (!active) return;
                    String message = errorMessage(error);
                    saveDiagnostic(message);
                    updateNotification(message);
                    if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                        stopAssistant();
                        return;
                    }
                    retryCount = Math.min(retryCount + 1, 5);
                    long delay = error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                            || error == SpeechRecognizer.ERROR_NO_MATCH
                            ? 500L : Math.min(900L * (1L << retryCount), 10000L);
                    scheduleRestart(delay);
                }
                @Override public void onResults(Bundle results) {
                    waitingForSpeech = false;
                    retryCount = 0;
                    ArrayList<String> matches =
                            results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if (matches != null && !matches.isEmpty()) {
                        handleRecognizedText(matches.get(0));
                    } else {
                        saveDiagnostic("Speech provider returned no transcript.");
                        updateNotification("No transcript returned. Listening again.");
                    }
                    scheduleRestart(650L);
                }
                @Override public void onPartialResults(Bundle partialResults) { }
                @Override public void onEvent(int eventType, Bundle params) { }
            });
            startRecognition();
        } catch (RuntimeException error) {
            saveDiagnostic("Could not create speech recognizer: " + error.getClass().getSimpleName());
            updateNotification("Could not start speech recognition");
            scheduleRestart(3000L);
        }
    }

    private void startRecognition() {
        if (!active || recognizer == null || waitingForSpeech) return;
        try {
            Intent request = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            request.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            request.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US");
            request.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "en-US");
            request.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false);
            request.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false);
            request.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3);
            recognizer.startListening(request);
            waitingForSpeech = true;
        } catch (RuntimeException error) {
            waitingForSpeech = false;
            saveDiagnostic("Could not begin listening: " + error.getClass().getSimpleName());
            updateNotification("Could not begin listening. Retrying.");
            scheduleRestart(2000L);
        }
    }

    private void scheduleRestart(long delayMillis) {
        if (!active) return;
        handler.removeCallbacksAndMessages(null);
        handler.postDelayed(() -> {
            if (!active) return;
            if (recognizer == null) createRecognizer();
            else startRecognition();
        }, delayMillis);
    }

    private void handleRecognizedText(String spoken) {
        String original = spoken == null ? "" : spoken.trim();
        String normalized = original.toLowerCase(Locale.US)
                .replaceAll("[^a-z0-9 ]", " ")
                .replaceAll("\\s+", " ").trim();

        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putString("last_heard", original).apply();

        String[] wakePhrases = {
                "hey nida", "hey needa", "hey neeta", "okay nida", "ok nida", "nida"
        };
        boolean woke = false;
        for (String wake : wakePhrases) {
            if (normalized.startsWith(wake)) {
                normalized = normalized.substring(wake.length()).trim();
                woke = true;
                break;
            }
        }

        if (normalized.equals("stop listening") || normalized.equals("stop assistant")
                || normalized.equals("nida stop")) {
            stopAssistant();
            return;
        }

        if (woke && normalized.isEmpty()) {
            wakeUntil = SystemClock.elapsedRealtime() + 9000L;
            saveDiagnostic("Wake phrase detected. Say your command now.");
            updateNotification("Wake phrase detected — say your command");
            return;
        }

        boolean armed = SystemClock.elapsedRealtime() <= wakeUntil;
        if (woke || armed) {
            wakeUntil = 0L;
            String result = NidaCommandEngine.execute(this, normalized);
            saveDiagnostic("Heard: " + original + " → " + result);
            updateNotification(result.length() > 65 ? result.substring(0, 62) + "…" : result);
        } else {
            String message = "Heard: " + original + ". Say Hey NIDA first.";
            saveDiagnostic(message);
            updateNotification(message.length() > 65 ? message.substring(0, 62) + "…" : message);
        }
    }

    private void stopAssistant() {
        active = false;
        waitingForSpeech = false;
        handler.removeCallbacksAndMessages(null);
        if (recognizer != null) {
            recognizer.cancel();
            recognizer.destroy();
            recognizer = null;
        }
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean("running", false).apply();
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE);
        else stopForeground(true);
        stopSelf();
    }

    @Override
    public void onDestroy() {
        active = false;
        handler.removeCallbacksAndMessages(null);
        if (recognizer != null) {
            recognizer.cancel();
            recognizer.destroy();
            recognizer = null;
        }
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean("running", false).apply();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
