package com.nida.ai;

import android.Manifest;
import android.app.Activity;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** NIDA AI v0.3 — floating orb controller and permission onboarding. */
public class MainActivity extends Activity {
    private static final int REQ_MIC = 5101;
    private static final int REQ_NOTIFICATIONS = 5102;
    private static final int REQ_OVERLAY = 5103;

    private TextView stateLabel;
    private TextView diagnosticLabel;
    private TextView microphoneStatus;
    private TextView notificationStatus;
    private TextView overlayStatus;
    private TextView modelStatus;
    private Button startButton;
    private boolean pendingStart = false;

    private int dp(float value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private GradientDrawable rounded(int color, int stroke, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        if (stroke != 0) shape.setStroke(dp(1), stroke);
        return shape;
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        return view;
    }

    private LinearLayout.LayoutParams full() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private void gap(LinearLayout parent, int height) {
        View spacer = new View(this);
        parent.addView(spacer, new LinearLayout.LayoutParams(1, dp(height)));
    }

    private Button button(String title, int background, Runnable action) {
        Button b = new Button(this);
        b.setText(title);
        b.setAllCaps(false);
        b.setTextSize(14);
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        b.setTextColor(Color.WHITE);
        b.setPadding(dp(12), dp(8), dp(12), dp(8));
        b.setBackground(rounded(background, 0, 15));
        b.setOnClickListener(v -> action.run());
        return b;
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Window window = getWindow();
        window.setStatusBarColor(0xFF080D18);
        window.setNavigationBarColor(0xFF080D18);
        window.getDecorView().setSystemUiVisibility(0);
        setContentView(buildScreen());
        refresh();
    }

    private View buildScreen() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(0xFF080D18);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(22), dp(24), dp(22), dp(30));
        scroll.addView(page);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout brand = new LinearLayout(this);
        brand.setOrientation(LinearLayout.VERTICAL);
        brand.addView(text("NIDA", 34, Color.WHITE, true), full());
        brand.addView(text("PERSONAL VOICE ASSISTANT", 10, 0xFF8DA5C9, true), full());
        top.addView(brand, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView version = text("V 0.3.1", 11, 0xFFB9C9E5, true);
        version.setPadding(dp(12), dp(8), dp(12), dp(8));
        version.setBackground(rounded(0xFF182640, 0xFF2C456A, 30));
        top.addView(version);
        page.addView(top, full());

        gap(page, 20);

        LinearLayout hero = card();
        TextView eyebrow = text("FLOATING CONTROL", 10, 0xFF67DCCB, true);
        hero.addView(eyebrow, full());
        gap(hero, 8);

        TextView headline = text("Your assistant,\nwherever you are.", 28, Color.WHITE, true);
        headline.setLineSpacing(dp(2), 1f);
        hero.addView(headline, full());
        gap(hero, 7);

        TextView explanation = text(
                "Start NIDA once. The assistant then listens locally for “Hey NIDA” while you use other apps. A floating N bubble shows that it is active.",
                13, 0xFFB6C5DF, false);
        explanation.setLineSpacing(dp(4), 1f);
        hero.addView(explanation, full());
        gap(hero, 14);

        NidaOrbView preview = new NidaOrbView(this);
        LinearLayout previewHolder = new LinearLayout(this);
        previewHolder.setGravity(Gravity.CENTER);
        previewHolder.addView(preview, new LinearLayout.LayoutParams(dp(104), dp(104)));
        hero.addView(previewHolder, full());
        gap(hero, 6);

        stateLabel = text("●  ASSISTANT IS OFF", 12, 0xFFFFC56F, true);
        stateLabel.setGravity(Gravity.CENTER);
        hero.addView(stateLabel, full());
        gap(hero, 12);

        startButton = button("Enable floating assistant", 0xFF286BDF, this::toggleAssistant);
        hero.addView(startButton, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(52)));
        page.addView(hero, full());

        gap(page, 16);

        LinearLayout talkCard = card();
        talkCard.addView(text("HOW TO USE", 11, 0xFF8FB4FF, true), full());
        gap(talkCard, 8);
        talkCard.addView(text("1. Enable the assistant while NIDA is open.\n2. Leave NIDA and open any app.\n3. Say “Hey NIDA, open WhatsApp”.\n4. NIDA recognizes your voice locally and performs the command.\n5. It speaks the result. You do not need to tap the bubble for each command.",
                13, 0xFFD6E0F2, false), full());
        gap(talkCard, 10);
        TextView examples = text(
                "“Hey NIDA, open WhatsApp”\n“Hey NIDA, set volume to 40 percent”\n“Hey NIDA, go back”\n“Hey NIDA, scroll down”\n“Hey NIDA, open Settings”\n“Hey NIDA, open YouTube then volume down”",
                13, 0xFF9FB3D4, false);
        examples.setLineSpacing(dp(5), 1f);
        talkCard.addView(examples, full());
        page.addView(talkCard, full());

        gap(page, 16);

        LinearLayout permissions = card();
        permissions.addView(text("DEVICE PERMISSIONS", 11, 0xFF8FB4FF, true), full());
        gap(permissions, 8);

        microphoneStatus = text("", 12, 0xFFD3DDEF, false);
        permissions.addView(microphoneStatus, full());
        Button micButton = button("Microphone permission", 0xFF203653, this::requestMicrophone);
        permissions.addView(micButton, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));

        gap(permissions, 9);
        modelStatus = text("", 12, 0xFFD3DDEF, false);
        modelStatus.setLineSpacing(dp(3), 1f);
        permissions.addView(modelStatus, full());

        gap(permissions, 9);
        Button micTestButton = button("Test NIDA microphone (stop assistant first)", 0xFF286BDF,
                this::runMicrophoneTest);
        permissions.addView(micTestButton, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));

        gap(permissions, 9);
        Button privacyButton = button("Phone microphone privacy settings", 0xFF203653,
                this::openMicrophonePrivacySettings);
        permissions.addView(privacyButton, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));

        gap(permissions, 9);
        notificationStatus = text("", 12, 0xFFD3DDEF, false);
        permissions.addView(notificationStatus, full());
        Button notiButton = button("Notification settings", 0xFF203653,
                this::openNotificationSettings);
        permissions.addView(notiButton, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));

        gap(permissions, 9);
        overlayStatus = text("", 12, 0xFFD3DDEF, false);
        permissions.addView(overlayStatus, full());
        Button overlayButton = button("Floating bubble permission", 0xFF203653,
                this::openOverlaySettings);
        permissions.addView(overlayButton, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));

        gap(permissions, 9);
        Button accessButton = button("Accessibility controls", 0xFF203653,
                this::openAccessibilitySettings);
        permissions.addView(accessButton, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));

        gap(permissions, 9);
        Button batteryButton = button("Samsung battery settings", 0xFF203653,
                this::openBatterySettings);
        permissions.addView(batteryButton, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));
        page.addView(permissions, full());

        gap(page, 16);

        LinearLayout diagnostics = card();
        diagnostics.addView(text("LAST VOICE RESULT", 11, 0xFF8FB4FF, true), full());
        gap(diagnostics, 8);
        diagnosticLabel = text("No command yet.", 13, Color.WHITE, false);
        diagnosticLabel.setLineSpacing(dp(4), 1f);
        diagnostics.addView(diagnosticLabel, full());
        page.addView(diagnostics, full());

        gap(page, 16);
        TextView privacy = text(
                "VOICE PRIVACY\nAfter you press Enable, NIDA continuously listens for the wake phrase using the bundled Vosk English model on this phone. Audio is processed locally; this speech engine does not upload recordings to an online recognition provider. Android keeps the microphone foreground service and its notification visible. Stop NIDA when you no longer need it. Continuous listening and the CPU wake lock use battery.",
                11, 0xFF8295B4, false);
        privacy.setLineSpacing(dp(3), 1f);
        page.addView(privacy, full());
        return scroll;
    }

    private LinearLayout card() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(17), dp(16), dp(17), dp(17));
        box.setBackground(rounded(0xFF111C2E, 0xFF233854, 20));
        return box;
    }

    private void toggleAssistant() {
        if (VoiceAssistantService.isRunning(this)) {
            Intent stop = new Intent(this, VoiceAssistantService.class);
            stop.setAction(VoiceAssistantService.ACTION_STOP);
            startService(stop);
            refresh();
        } else {
            pendingStart = true;
            continueSetup();
        }
    }

    private void continueSetup() {
        if (!pendingStart) return;

        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC);
            return;
        }

        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},
                    REQ_NOTIFICATIONS);
            return;
        }

        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null && !nm.areNotificationsEnabled()) {
            pendingStart = false;
            Toast.makeText(this,
                    "Turn NIDA notifications on in App info, then press Enable floating assistant again.",
                    Toast.LENGTH_LONG).show();
            openNotificationSettings();
            return;
        }

        if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Allow NIDA to display the floating bubble.", Toast.LENGTH_LONG).show();
            openOverlaySettings();
            return;
        }

        startAssistant();
    }

    private void startAssistant() {
        try {
            Intent start = new Intent(this, VoiceAssistantService.class);
            start.setAction(VoiceAssistantService.ACTION_START);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(start);
            else startService(start);
            pendingStart = false;
            Toast.makeText(this, "NIDA is on. Tap the floating N bubble to speak.", Toast.LENGTH_LONG).show();
            stateLabel.postDelayed(this::refresh, 500);
        } catch (RuntimeException error) {
            pendingStart = false;
            Toast.makeText(this,
                    "Android could not start NIDA. Check permissions and reopen the app.",
                    Toast.LENGTH_LONG).show();
        }
    }

    private void requestMicrophone() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC);
        } else {
            Toast.makeText(this, "Microphone permission is already allowed.", Toast.LENGTH_SHORT).show();
        }
    }

    private void openMicrophonePrivacySettings() {
        try {
            startActivity(new Intent(Settings.ACTION_PRIVACY_SETTINGS));
        } catch (Exception error) {
            Toast.makeText(this,
                    "Open Quick Settings and make sure Microphone access is turned on.",
                    Toast.LENGTH_LONG).show();
        }
    }

    private void runMicrophoneTest() {
        if (VoiceAssistantService.isRunning(this)) {
            Toast.makeText(this,
                    "Stop NIDA first. The offline engine is already using the microphone.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            requestMicrophone();
            return;
        }
        if (diagnosticLabel != null) {
            diagnosticLabel.setText("Testing direct microphone access…");
        }
        new Thread(() -> {
            String result = NidaMicrophoneProbe.captureTest(getApplicationContext());
            runOnUiThread(() -> {
                if (diagnosticLabel != null) {
                    diagnosticLabel.setText(result + "\\n\\n" + NidaSpeechProvider.diagnostic(this));
                }
                Toast.makeText(this,
                        result.startsWith("NIDA_MIC_OK:")
                                ? "NIDA microphone test passed."
                                : "Microphone test failed. See diagnostics.",
                        Toast.LENGTH_LONG).show();
            });
        }, "NIDA-Mic-Test").start();
    }

    private void openNotificationSettings() {
        try {
            Intent intent = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
            intent.putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
            startActivity(intent);
        } catch (Exception error) {
            openAppInfo();
        }
    }

    private void openOverlaySettings() {
        try {
            Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName()));
            startActivityForResult(intent, REQ_OVERLAY);
        } catch (Exception error) {
            Toast.makeText(this, "Could not open floating permission settings.", Toast.LENGTH_SHORT).show();
        }
    }

    private void openAccessibilitySettings() {
        try {
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        } catch (Exception error) {
            Toast.makeText(this, "Could not open Accessibility settings.", Toast.LENGTH_SHORT).show();
        }
    }

    private void openBatterySettings() {
        try {
            startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
        } catch (Exception error) {
            openAppInfo();
        }
    }

    private void openAppInfo() {
        Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
        intent.setData(Uri.parse("package:" + getPackageName()));
        startActivity(intent);
    }

    private void refresh() {
        boolean active = VoiceAssistantService.isRunning(this);
        if (stateLabel != null) {
            if (active) {
                stateLabel.setText("●  FLOATING ASSISTANT IS ACTIVE");
                stateLabel.setTextColor(0xFF63E1B8);
                startButton.setText("Stop floating assistant");
                startButton.setBackground(rounded(0xFF823646, 0, 15));
            } else {
                stateLabel.setText("●  ASSISTANT IS OFF");
                stateLabel.setTextColor(0xFFFFC56F);
                startButton.setText("Enable floating assistant");
                startButton.setBackground(rounded(0xFF286BDF, 0, 15));
            }
        }

        if (microphoneStatus != null) {
            boolean granted = checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                    == PackageManager.PERMISSION_GRANTED;
            microphoneStatus.setText((granted ? "✓ " : "○ ")
                    + "Microphone: " + (granted ? "Allowed" : "Not allowed"));
        }
        if (modelStatus != null) {
            String status = getSharedPreferences(VoiceAssistantService.PREFS, MODE_PRIVATE)
                    .getString("model_status", "Offline English model is bundled in this build.");
            modelStatus.setText("Offline speech engine: " + status
                    + "\\nNo Google/Speech Services microphone permission is required.");
        }
        if (notificationStatus != null) {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            boolean allowed = nm != null && nm.areNotificationsEnabled();
            notificationStatus.setText((allowed ? "✓ " : "○ ")
                    + "Notifications: " + (allowed ? "Allowed" : "Blocked"));
        }
        if (overlayStatus != null) {
            boolean allowed = Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this);
            overlayStatus.setText((allowed ? "✓ " : "○ ")
                    + "Floating bubble: " + (allowed ? "Allowed" : "Not allowed"));
        }
        if (diagnosticLabel != null) {
            String last = getSharedPreferences(VoiceAssistantService.PREFS, MODE_PRIVATE)
                    .getString("last_diagnostic", "");
            diagnosticLabel.setText(last.isEmpty() ? "No command yet." : last);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_OVERLAY) {
            if (Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this)) {
                continueSetup();
            } else {
                pendingStart = false;
                Toast.makeText(this,
                        "Floating bubble permission is still off. Enable it to continue.",
                        Toast.LENGTH_LONG).show();
            }
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grants) {
        super.onRequestPermissionsResult(requestCode, permissions, grants);
        if (requestCode == REQ_MIC) {
            if (grants.length > 0 && grants[0] == PackageManager.PERMISSION_GRANTED) {
                if (pendingStart) continueSetup();
            } else {
                pendingStart = false;
                Toast.makeText(this, "Microphone permission is required.", Toast.LENGTH_LONG).show();
            }
        } else if (requestCode == REQ_NOTIFICATIONS) {
            if (grants.length > 0 && grants[0] == PackageManager.PERMISSION_GRANTED) {
                if (pendingStart) continueSetup();
            } else {
                pendingStart = false;
                Toast.makeText(this,
                        "Allow notifications in App info, then enable the assistant again.",
                        Toast.LENGTH_LONG).show();
            }
        }
    }
}
