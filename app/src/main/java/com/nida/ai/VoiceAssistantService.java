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
 * User-started microphone foreground service.
 * On Android 14+, it must be started while the app is visibly open.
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
            stopSelf();
            return START_NOT_STICKY;
        }

        try {
            Notification notification = buildNotification("Starting voice recognition…");
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIFICATION_ID, notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
            } else {
                startForeground(NOTIFICATION_ID, notification);
            }
        } catch (RuntimeException error) {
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
            channel.setDescription("Persistent notification while NIDA listening is enabled.");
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

    private void createRecognizer() {
        if (!active) return;
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            updateNotification("Speech recognition unavailable");
            scheduleRestart(4000);
            return;
        }

        try {
            if (recognizer != null) {
                recognizer.destroy();
                recognizer = null;
            }
            if (Build.VERSION.SDK_INT >= 31
                    && SpeechRecognizer.isOnDeviceRecognitionAvailable(this)) {
                recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(this);
            } else {
                recognizer = SpeechRecognizer.createSpeechRecognizer(this);
            }

            recognizer.setRecognitionListener(new RecognitionListener() {
                @Override public void onReadyForSpeech(Bundle params) { waitingForSpeech = true; }
                @Override public void onBeginningOfSpeech() { waitingForSpeech = true; }
                @Override public void onRmsChanged(float rmsdB) { }
                @Override public void onBufferReceived(byte[] buffer) { }
                @Override public void onEndOfSpeech() { waitingForSpeech = false; }
                @Override public void onError(int error) {
                    waitingForSpeech = false;
                    if (!active) return;
                    if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                        updateNotification("Microphone permission was revoked");
                        stopAssistant();
                    } else {
                        retryCount = Math.min(retryCount + 1, 5);
                        long delay = Math.min(700L * (1L << retryCount), 6000L);
                        scheduleRestart(delay);
                    }
                }
                @Override public void onResults(Bundle results) {
                    waitingForSpeech = false;
                    retryCount = 0;
                    ArrayList<String> matches =
                            results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if (matches != null && !matches.isEmpty()) handleRecognizedText(matches.get(0));
                    scheduleRestart(450);
                }
                @Override public void onPartialResults(Bundle partialResults) { }
                @Override public void onEvent(int eventType, Bundle params) { }
            });
            startRecognition();
        } catch (RuntimeException error) {
            scheduleRestart(2500);
        }
    }

    private void startRecognition() {
        if (!active || recognizer == null || waitingForSpeech) return;
        try {
            Intent request = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            request.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            request.putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.US.toLanguageTag());
            request.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, Locale.US.toLanguageTag());
            request.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true);
            request.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false);
            request.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3);
            recognizer.startListening(request);
            waitingForSpeech = true;
        } catch (RuntimeException error) {
            waitingForSpeech = false;
            scheduleRestart(1800);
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

        if (normalized.equals("stop listening") || normalized.equals("stop assistant")
                || normalized.equals("nida stop")) {
            stopAssistant();
            return;
        }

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

        if (woke && normalized.isEmpty()) {
            wakeUntil = SystemClock.elapsedRealtime() + 9000L;
            updateNotification("NIDA is ready — say your command");
            return;
        }

        boolean armed = SystemClock.elapsedRealtime() <= wakeUntil;
        if (woke || armed) {
            wakeUntil = 0L;
            String result = NidaCommandEngine.execute(this, normalized);
            getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                    .putString("last_command", original + "  →  " + result).apply();
            updateNotification(result.length() > 65 ? result.substring(0, 62) + "…" : result);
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
