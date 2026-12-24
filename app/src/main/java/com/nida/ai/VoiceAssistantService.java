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
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;

import java.util.ArrayList;
import java.util.Locale;

/**
 * User-started foreground assistant. The orb stays visible while this service runs.
 * Speech recognition starts only after a deliberate tap on the orb or notification action.
 */
public class VoiceAssistantService extends Service {
    public static final String ACTION_START = "com.nida.ai.action.START";
    public static final String ACTION_STOP = "com.nida.ai.action.STOP";
    public static final String ACTION_TALK = "com.nida.ai.action.TALK";
    public static final String PREFS = "nida_assistant_state";

    private static final String CHANNEL_ID = "nida_voice_channel";
    private static final int NOTIFICATION_ID = 4303;
    private static volatile boolean running = false;

    private final Handler handler = new Handler(Looper.getMainLooper());

    private WindowManager windowManager;
    private WindowManager.LayoutParams orbParams;
    private NidaOrbView orb;
    private SpeechRecognizer recognizer;
    private TextToSpeech textToSpeech;
    private PowerManager.WakeLock voiceWakeLock;

    private boolean active = false;
    private boolean listening = false;
    private boolean ttsReady = false;
    private Runnable listenTimeout;

    public static boolean isRunning(Context context) {
        return running;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        textToSpeech = new TextToSpeech(getApplicationContext(), status -> {
            ttsReady = status == TextToSpeech.SUCCESS;
            if (ttsReady) textToSpeech.setLanguage(Locale.US);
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
            beginVoiceCapture();
            return START_NOT_STICKY;
        }

        if (active) return START_NOT_STICKY;

        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            saveDiagnostic("Microphone permission is missing. Open NIDA and allow the microphone.");
            stopSelf();
            return START_NOT_STICKY;
        }

        if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) {
            saveDiagnostic("Floating bubble permission is missing. Allow NIDA to appear on top of other apps.");
            stopSelf();
            return START_NOT_STICKY;
        }

        try {
            Notification notification = buildNotification("Assistant is starting…");
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIFICATION_ID, notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
            } else {
                startForeground(NOTIFICATION_ID, notification);
            }
        } catch (SecurityException | IllegalStateException error) {
            saveDiagnostic("Android blocked the foreground service: " + error.getClass().getSimpleName());
            stopSelf();
            return START_NOT_STICKY;
        }

        active = true;
        running = true;
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean("running", true).apply();

        if (!showOrb()) {
            saveDiagnostic("NIDA could not create the floating bubble. Check Display over other apps.");
            updateNotification("Bubble unavailable — check overlay permission");
        } else {
            setOrbState(NidaOrbView.READY);
            updateNotification("Ready. Tap the N bubble to speak.");
            saveDiagnostic("NIDA is ready. Tap the floating N bubble to give a command.");
        }

        // Do not keep SpeechRecognizer open while idle. A tap starts one bounded session.
        return START_NOT_STICKY;
    }

    private int dp(float value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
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
                    dp(68),
                    dp(68),
                    type,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                    PixelFormat.TRANSLUCENT);
            orbParams.gravity = Gravity.TOP | Gravity.LEFT;
            Rect bounds = new Rect();
            if (Build.VERSION.SDK_INT >= 30) {
                android.view.WindowMetrics metrics = windowManager.getCurrentWindowMetrics();
                bounds = metrics.getBounds();
            } else {
                bounds.set(0, 0, getResources().getDisplayMetrics().widthPixels,
                        getResources().getDisplayMetrics().heightPixels);
            }
            orbParams.x = Math.max(dp(8), bounds.width() - dp(84));
            orbParams.y = Math.max(dp(120), bounds.height() / 2 - dp(34));

            orb.setOnTouchListener(new View.OnTouchListener() {
                private float downRawX;
                private float downRawY;
                private int startX;
                private int startY;
                private boolean moved;

                @Override
                public boolean onTouch(View view, MotionEvent event) {
                    switch (event.getAction()) {
                        case MotionEvent.ACTION_DOWN:
                            downRawX = event.getRawX();
                            downRawY = event.getRawY();
                            startX = orbParams.x;
                            startY = orbParams.y;
                            moved = false;
                            return true;

                        case MotionEvent.ACTION_MOVE:
                            float dx = event.getRawX() - downRawX;
                            float dy = event.getRawY() - downRawY;
                            if (Math.abs(dx) > dp(6) || Math.abs(dy) > dp(6)) moved = true;
                            if (moved) {
                                int maxX = Math.max(0, getResources().getDisplayMetrics().widthPixels - dp(68));
                                int maxY = Math.max(0, getResources().getDisplayMetrics().heightPixels - dp(68));
                                orbParams.x = clamp(startX + Math.round(dx), 0, maxX);
                                orbParams.y = clamp(startY + Math.round(dy), 0, maxY);
                                try {
                                    windowManager.updateViewLayout(orb, orbParams);
                                } catch (Exception ignored) { }
                            }
                            return true;

                        case MotionEvent.ACTION_UP:
                            if (!moved) beginVoiceCapture();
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
            saveDiagnostic("Floating bubble error: " + error.getClass().getSimpleName());
            return false;
        }
    }

    private int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private void removeOrb() {
        if (orb != null && windowManager != null) {
            try {
                windowManager.removeView(orb);
            } catch (Exception ignored) { }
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
                    CHANNEL_ID, "NIDA floating assistant", NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("Shows when the NIDA floating assistant is active.");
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
                .setContentTitle("NIDA assistant is active")
                .setContentText(message)
                .setContentIntent(content)
                .setCategory(Notification.CATEGORY_SERVICE)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .addAction(android.R.drawable.ic_btn_speak_now, "Talk", talk)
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

    private void acquireVoiceWakeLock() {
        try {
            PowerManager power = (PowerManager) getSystemService(POWER_SERVICE);
            if (power == null) return;
            if (voiceWakeLock == null) {
                voiceWakeLock = power.newWakeLock(
                        PowerManager.PARTIAL_WAKE_LOCK, "NIDA:VoiceCapture");
                voiceWakeLock.setReferenceCounted(false);
            }
            if (!voiceWakeLock.isHeld()) voiceWakeLock.acquire(25000L);
        } catch (Exception error) {
            saveDiagnostic("Wake lock unavailable: " + error.getClass().getSimpleName());
        }
    }

    private void releaseVoiceWakeLock() {
        try {
            if (voiceWakeLock != null && voiceWakeLock.isHeld()) {
                voiceWakeLock.release();
            }
        } catch (Exception ignored) { }
    }

    private void beginVoiceCapture() {
        if (!active) return;
        if (listening) {
            cancelVoiceCapture();
            return;
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            reportError("NIDA microphone permission is missing. Grant 'Allow only while using the app' in NIDA App info.");
            return;
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            reportError("No Android speech-recognition provider is installed or enabled.");
            return;
        }

        listening = true;
        acquireVoiceWakeLock();
        setOrbState(NidaOrbView.WORKING);
        updateNotification("Checking microphone access…");
        saveDiagnostic("Checking NIDA microphone access before starting speech recognition.");

        if (listenTimeout != null) handler.removeCallbacks(listenTimeout);
        listenTimeout = () -> {
            if (listening) {
                listening = false;
                cancelRecognizerOnly();
                reportError("Microphone check or speech recognition timed out. Tap NIDA and retry.");
            }
        };
        handler.postDelayed(listenTimeout, 22000L);

        // First test RECORD_AUDIO directly from this microphone foreground service.
        // This separates NIDA's permission from a third-party recognition-provider error.
        new Thread(() -> {
            String probe = NidaMicrophoneProbe.captureTest(getApplicationContext());
            handler.post(() -> {
                if (!active || !listening) return;

                if (!probe.startsWith("NIDA_MIC_OK:")) {
                    listening = false;
                    if (listenTimeout != null) handler.removeCallbacks(listenTimeout);
                    reportError(probe);
                    return;
                }

                saveDiagnostic(probe + "\\n" + NidaSpeechProvider.diagnostic(this));
                startSpeechRecognition();
            });
        }, "NIDA-Microphone-Probe").start();
    }

    private void startSpeechRecognition() {
        if (!active || !listening) return;

        try {
            destroyRecognizer();
            recognizer = SpeechRecognizer.createSpeechRecognizer(this);
            recognizer.setRecognitionListener(new RecognitionListener() {
                @Override public void onReadyForSpeech(Bundle params) {
                    setOrbState(NidaOrbView.LISTENING);
                    updateNotification("Listening — speak your command now.");
                    saveDiagnostic("NIDA microphone test passed. Listening in English now.");
                }

                @Override public void onBeginningOfSpeech() {
                    setOrbState(NidaOrbView.LISTENING);
                }

                @Override public void onRmsChanged(float rmsdB) { }
                @Override public void onBufferReceived(byte[] buffer) { }

                @Override public void onEndOfSpeech() {
                    setOrbState(NidaOrbView.WORKING);
                    updateNotification("Processing your command…");
                }

                @Override public void onError(int error) {
                    listening = false;
                    releaseVoiceWakeLock();
                    if (!active) return;
                    reportError(speechError(error));
                    destroyRecognizer();
                }

                @Override public void onResults(Bundle results) {
                    listening = false;
                    releaseVoiceWakeLock();
                    if (!active) return;
                    ArrayList<String> matches =
                            results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if (matches == null || matches.isEmpty() || matches.get(0).trim().isEmpty()) {
                        reportError("I heard no words. Tap the bubble and try again.");
                    } else {
                        processCommand(matches.get(0));
                    }
                    destroyRecognizer();
                }

                @Override public void onPartialResults(Bundle partialResults) {
                    ArrayList<String> partial = partialResults.getStringArrayList(
                            SpeechRecognizer.RESULTS_RECOGNITION);
                    if (partial != null && !partial.isEmpty()) {
                        saveDiagnostic("Hearing: " + partial.get(0));
                    }
                }

                @Override public void onEvent(int eventType, Bundle params) { }
            });

            Intent request = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            request.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            request.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US");
            request.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "en-US");
            request.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false);
            request.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
            request.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5);
            request.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1600L);
            request.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 900L);

            setOrbState(NidaOrbView.LISTENING);
            updateNotification("Microphone ready — listening now.");
            recognizer.startListening(request);
        } catch (Exception error) {
            listening = false;
            destroyRecognizer();
            reportError("Speech could not start: " + error.getClass().getSimpleName()
                    + ". " + NidaSpeechProvider.diagnostic(this));
        }
    }

    private String speechError(int error) {
        switch (error) {
            case SpeechRecognizer.ERROR_AUDIO: return "Microphone input error. Check microphone access.";
            case SpeechRecognizer.ERROR_CLIENT: return "Speech service stopped. Tap the bubble and retry.";
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:
                return speechProviderPermissionError();
            case SpeechRecognizer.ERROR_NETWORK: return "Speech service network error. Check your internet connection.";
            case SpeechRecognizer.ERROR_NETWORK_TIMEOUT: return "Speech service timed out. Try again.";
            case SpeechRecognizer.ERROR_NO_MATCH: return "I couldn't understand that. Speak a little slower.";
            case SpeechRecognizer.ERROR_RECOGNIZER_BUSY: return "Speech service is busy. Wait a moment and retry.";
            case SpeechRecognizer.ERROR_SERVER: return "Speech provider error. Try again.";
            case SpeechRecognizer.ERROR_SPEECH_TIMEOUT: return "I didn't hear anything. Tap the bubble and try again.";
            default: return "Speech recognition error " + error + ". Tap to retry.";
        }
    }

    private String speechProviderPermissionError() {
        String provider = NidaSpeechProvider.displayName(this);
        boolean providerMic = NidaSpeechProvider.hasMicrophonePermission(this);
        String providerDetail = NidaSpeechProvider.diagnostic(this);
        if (!providerMic) {
            return "NIDA's direct microphone test passed, but the speech provider (" + provider
                    + ") reports no microphone permission. Open NIDA → Speech provider settings, "
                    + "then allow Microphone for that provider. 'While using the app' is sufficient. "
                    + providerDetail;
        }
        return "NIDA's direct microphone test passed, but Android's speech provider returned "
                + "permission error 9. Check the phone-wide Microphone access switch and the "
                + "speech provider app permission. " + providerDetail;
    }

    private void processCommand(String recognized) {
        String heard = recognized == null ? "" : recognized.trim();
        saveDiagnostic("Heard: " + heard);
        setOrbState(NidaOrbView.WORKING);
        updateNotification("Command: " + shorten(heard));

        String result = NidaCommandEngine.execute(this, heard);
        saveDiagnostic("Heard: " + heard + "\nResult: " + result);
        updateNotification(shorten(result));
        speak(result);

        handler.postDelayed(() -> {
            if (active && !listening) setOrbState(NidaOrbView.READY);
        }, 1800L);
    }

    private void speak(String text) {
        if (ttsReady && textToSpeech != null && text != null && !text.isEmpty()) {
            textToSpeech.speak(text, TextToSpeech.QUEUE_FLUSH, null, "NIDA_RESPONSE");
        }
    }

    private String shorten(String value) {
        if (value == null) return "";
        return value.length() > 70 ? value.substring(0, 67) + "…" : value;
    }

    private void reportError(String message) {
        releaseVoiceWakeLock();
        saveDiagnostic(message);
        setOrbState(NidaOrbView.ERROR);
        updateNotification(message);
        speak(message);
        handler.postDelayed(() -> {
            if (active && !listening) setOrbState(NidaOrbView.READY);
        }, 2200L);
    }

    private void cancelVoiceCapture() {
        listening = false;
        releaseVoiceWakeLock();
        if (listenTimeout != null) handler.removeCallbacks(listenTimeout);
        cancelRecognizerOnly();
        setOrbState(NidaOrbView.READY);
        updateNotification("Ready. Tap the N bubble to speak.");
        saveDiagnostic("Voice input cancelled.");
    }

    private void cancelRecognizerOnly() {
        if (recognizer != null) {
            try { recognizer.cancel(); } catch (Exception ignored) { }
            destroyRecognizer();
        }
    }

    private void destroyRecognizer() {
        if (recognizer != null) {
            try { recognizer.destroy(); } catch (Exception ignored) { }
            recognizer = null;
        }
        if (listenTimeout != null) {
            handler.removeCallbacks(listenTimeout);
            listenTimeout = null;
        }
    }

    private void stopAssistant() {
        active = false;
        running = false;
        listening = false;
        releaseVoiceWakeLock();
        if (listenTimeout != null) handler.removeCallbacks(listenTimeout);
        destroyRecognizer();
        removeOrb();

        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putBoolean("running", false)
                .putString("last_diagnostic", "NIDA assistant stopped.")
                .apply();

        if (textToSpeech != null) {
            textToSpeech.stop();
            textToSpeech.shutdown();
            textToSpeech = null;
        }
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE);
        else stopForeground(true);
        stopSelf();
    }

    @Override
    public void onDestroy() {
        active = false;
        running = false;
        listening = false;
        releaseVoiceWakeLock();
        handler.removeCallbacksAndMessages(null);
        destroyRecognizer();
        removeOrb();
        if (textToSpeech != null) {
            textToSpeech.stop();
            textToSpeech.shutdown();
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
