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
import android.os.Handler;
import android.os.Looper;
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

/** NIDA AI v0.5 — glass interface, wake-phrase diagnostics and permission setup. */
public class MainActivity extends Activity {
    private static final int REQ_MIC = 6101;
    private static final int REQ_NOTIFICATIONS = 6102;
    private static final int REQ_OVERLAY = 6103;

    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private final Runnable refreshTask = new Runnable() {
        @Override public void run() {
            refresh();
            uiHandler.postDelayed(this, 1000L);
        }
    };

    private TextView stateLabel;
    private TextView modelStatus;
    private TextView diagnosticLabel;
    private TextView microphoneStatus;
    private TextView notificationStatus;
    private TextView overlayStatus;
    private Button startButton;
    private NidaOrbView heroOrb;
    private boolean pendingStart = false;

    private int dp(float value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private GradientDrawable rounded(int[] colors, int strokeColor, int radius) {
        GradientDrawable shape = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR, colors);
        shape.setCornerRadius(dp(radius));
        if (strokeColor != 0) shape.setStroke(dp(1), strokeColor);
        return shape;
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setIncludeFontPadding(true);
        if (bold) view.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        else view.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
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

    private LinearLayout horizontal() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    private LinearLayout glassCard(int radius, int padding) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(padding), dp(padding), dp(padding), dp(padding));
        card.setBackground(rounded(
                new int[]{0xE6223550, 0xE6101B2D, 0xE90B1423},
                0x443D5D82, radius));
        card.setElevation(dp(5));
        return card;
    }

    private TextView pill(String caption, int color) {
        TextView view = text(caption, 10, color, true);
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(10), dp(7), dp(10), dp(7));
        view.setBackground(rounded(new int[]{0xCC172A43, 0xCC101B2D},
                0x443C5877, 30));
        return view;
    }

    private Button actionButton(String caption, boolean primary, Runnable action) {
        Button button = new Button(this);
        button.setText(caption);
        button.setAllCaps(false);
        button.setTextSize(14);
        button.setTextColor(Color.WHITE);
        button.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        button.setPadding(dp(14), dp(8), dp(14), dp(8));
        button.setMinHeight(dp(48));
        button.setBackground(rounded(primary
                        ? new int[]{0xFF4B9CFF, 0xFF2459C8}
                        : new int[]{0xFF243B59, 0xFF15263D},
                primary ? 0x887FB8FF : 0x554D6B90, 16));
        button.setElevation(dp(primary ? 4 : 2));
        button.setOnClickListener(v -> action.run());
        return button;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Window window = getWindow();
        window.setStatusBarColor(0xFF091322);
        window.setNavigationBarColor(0xFF091322);
        window.getDecorView().setSystemUiVisibility(0);
        setContentView(buildScreen());
        refresh();
    }

    private View buildScreen() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setBackground(rounded(
                new int[]{0xFF102541, 0xFF081321, 0xFF050B13}, 0, 0));

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(18), dp(23), dp(18), dp(32));
        scroll.addView(page);

        // Header
        LinearLayout header = horizontal();
        LinearLayout brand = new LinearLayout(this);
        brand.setOrientation(LinearLayout.VERTICAL);
        TextView title = text("NIDA", 30, Color.WHITE, true);
        title.setLetterSpacing(0.12f);
        brand.addView(title, full());
        brand.addView(text("PERSONAL VOICE INTELLIGENCE", 9, 0xFF8DA9CA, true), full());
        header.addView(brand, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        header.addView(pill("OFFLINE AI  •  V0.5", 0xFF9EEADF));
        page.addView(header, full());

        gap(page, 18);

        // Hero / orb card
        LinearLayout hero = glassCard(28, 19);
        hero.addView(text("VOICE CONTROL", 10, 0xFF79DCCF, true), full());
        gap(hero, 8);
        TextView headline = text("Say it naturally.\nNIDA takes action.", 27, Color.WHITE, true);
        headline.setLineSpacing(dp(1), 1.0f);
        hero.addView(headline, full());
        gap(hero, 6);
        TextView explanation = text(
                "Local English recognition with a wake phrase that tolerates common pronunciation differences.",
                12, 0xFFB8C9DF, false);
        explanation.setLineSpacing(dp(3), 1.0f);
        hero.addView(explanation, full());
        gap(hero, 2);

        LinearLayout orbStage = new LinearLayout(this);
        orbStage.setGravity(Gravity.CENTER);
        orbStage.setPadding(0, dp(2), 0, dp(2));
        heroOrb = new NidaOrbView(this);
        orbStage.addView(heroOrb, new LinearLayout.LayoutParams(dp(174), dp(174)));
        hero.addView(orbStage, full());

        stateLabel = text("●  ASSISTANT IS OFF", 11, 0xFFFFC977, true);
        stateLabel.setGravity(Gravity.CENTER);
        hero.addView(stateLabel, full());
        gap(hero, 12);

        startButton = actionButton("Enable floating assistant", true, this::toggleAssistant);
        hero.addView(startButton, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(52)));
        gap(hero, 8);

        TextView hint = text(
                "After activation, say:  “Hi Nido, open YouTube”",
                11, 0xFF9EB4D1, false);
        hint.setGravity(Gravity.CENTER);
        hero.addView(hint, full());
        page.addView(hero, full());

        gap(page, 15);

        // Three state indicators
        LinearLayout statusRow = horizontal();
        microphoneStatus = pill("MIC  •  CHECKING", 0xFFDAE7F5);
        notificationStatus = pill("ALERTS  •  CHECKING", 0xFFDAE7F5);
        overlayStatus = pill("BUBBLE  •  CHECKING", 0xFFDAE7F5);
        LinearLayout.LayoutParams statusParams = new LinearLayout.LayoutParams(
                0, dp(38), 1f);
        statusParams.setMargins(0, 0, dp(5), 0);
        statusRow.addView(microphoneStatus, statusParams);
        LinearLayout.LayoutParams statusParams2 = new LinearLayout.LayoutParams(
                0, dp(38), 1f);
        statusParams2.setMargins(dp(2), 0, dp(2), 0);
        statusRow.addView(notificationStatus, statusParams2);
        LinearLayout.LayoutParams statusParams3 = new LinearLayout.LayoutParams(
                0, dp(38), 1f);
        statusParams3.setMargins(dp(5), 0, 0, 0);
        statusRow.addView(overlayStatus, statusParams3);
        page.addView(statusRow, full());

        gap(page, 15);

        // Command examples in a clean two-column grid
        LinearLayout commands = glassCard(22, 16);
        LinearLayout commandHeader = horizontal();
        commandHeader.addView(text("TRY THESE COMMANDS", 10, 0xFF8FB4FF, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        commandHeader.addView(pill("ENGLISH", 0xFFB9D5FF));
        commands.addView(commandHeader, full());
        gap(commands, 12);

        addCommandRow(commands, "HEY NIDA, OPEN YOUTUBE", "HEY NIDA, OPEN WHATSAPP");
        gap(commands, 8);
        addCommandRow(commands, "HEY NIDA, VOLUME UP", "HEY NIDA, GO BACK");
        gap(commands, 8);
        addCommandRow(commands, "HEY NIDA, SCROLL DOWN", "HEY NIDA, OPEN SETTINGS");
        gap(commands, 8);
        addCommandRow(commands, "HEY NIDA, SET VOLUME 40%", "HEY NIDA, RECENT APPS");
        page.addView(commands, full());

        gap(page, 15);

        // Engine state and last transcript
        LinearLayout engine = glassCard(22, 16);
        engine.addView(text("VOICE ENGINE", 10, 0xFF8FB4FF, true), full());
        gap(engine, 6);
        modelStatus = text("Offline model: checking…", 12, 0xFFD7E4F5, false);
        modelStatus.setLineSpacing(dp(3), 1f);
        engine.addView(modelStatus, full());
        gap(engine, 12);
        View separator = new View(this);
        separator.setBackgroundColor(0x334D688A);
        engine.addView(separator, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));
        gap(engine, 11);
        engine.addView(text("LAST HEARD / ACTION", 9, 0xFF8FB4FF, true), full());
        gap(engine, 5);
        diagnosticLabel = text("No voice activity yet.", 12, Color.WHITE, false);
        diagnosticLabel.setLineSpacing(dp(3), 1f);
        engine.addView(diagnosticLabel, full());
        page.addView(engine, full());

        gap(page, 15);

        // Permission and maintenance controls
        LinearLayout settings = glassCard(22, 16);
        settings.addView(text("DEVICE SETUP", 10, 0xFF8FB4FF, true), full());
        gap(settings, 10);

        Button mic = actionButton("Microphone permission", false, this::requestMicrophone);
        settings.addView(mic, full());
        gap(settings, 7);

        Button overlay = actionButton("Floating bubble permission", false, this::openOverlaySettings);
        settings.addView(overlay, full());
        gap(settings, 7);

        Button notifications = actionButton("Notification settings", false, this::openNotificationSettings);
        settings.addView(notifications, full());
        gap(settings, 7);

        Button accessibility = actionButton("Accessibility controls", false, this::openAccessibilitySettings);
        settings.addView(accessibility, full());
        gap(settings, 7);

        Button battery = actionButton("Samsung background / battery settings", false, this::openBatterySettings);
        settings.addView(battery, full());
        gap(settings, 7);

        Button micTest = actionButton("Run direct microphone test", false, this::runMicrophoneTest);
        settings.addView(micTest, full());
        page.addView(settings, full());

        gap(page, 15);
        TextView privacy = text(
                "PRIVACY & BATTERY\nNIDA uses the bundled Vosk English model on this phone. Speech recognition is local. The microphone foreground service shows a permanent Android notification while active. Continuous recognition and the CPU wake lock use battery. Stop NIDA when you are not using it.",
                10, 0xFF8197B5, false);
        privacy.setLineSpacing(dp(3), 1f);
        page.addView(privacy, full());

        return scroll;
    }

    private void addCommandRow(LinearLayout parent, String left, String right) {
        LinearLayout row = horizontal();
        TextView a = commandChip(left);
        TextView b = commandChip(right);
        LinearLayout.LayoutParams chip = new LinearLayout.LayoutParams(0, dp(43), 1f);
        chip.setMargins(0, 0, dp(4), 0);
        row.addView(a, chip);
        LinearLayout.LayoutParams chip2 = new LinearLayout.LayoutParams(0, dp(43), 1f);
        chip2.setMargins(dp(4), 0, 0, 0);
        row.addView(b, chip2);
        parent.addView(row, full());
    }

    private TextView commandChip(String label) {
        TextView chip = text(label, 9, 0xFFD7E6FA, true);
        chip.setGravity(Gravity.CENTER);
        chip.setPadding(dp(7), dp(5), dp(7), dp(5));
        chip.setBackground(rounded(new int[]{0xCC1B304C, 0xCC122136},
                0x443C5A7E, 13));
        return chip;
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
            Toast.makeText(this, "Allow NIDA notifications, then enable it again.",
                    Toast.LENGTH_LONG).show();
            openNotificationSettings();
            return;
        }

        if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Allow NIDA to display the floating bubble.",
                    Toast.LENGTH_LONG).show();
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
            Toast.makeText(this, "NIDA is starting its offline voice engine.",
                    Toast.LENGTH_LONG).show();
        } catch (RuntimeException error) {
            pendingStart = false;
            Toast.makeText(this, "Android could not start NIDA. Check permissions.",
                    Toast.LENGTH_LONG).show();
        }
    }

    private void requestMicrophone() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC);
        } else {
            Toast.makeText(this, "Microphone permission is already allowed.",
                    Toast.LENGTH_SHORT).show();
        }
    }

    private void runMicrophoneTest() {
        if (VoiceAssistantService.isRunning(this)) {
            Toast.makeText(this, "Stop NIDA before running the microphone test.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            requestMicrophone();
            return;
        }
        if (diagnosticLabel != null) diagnosticLabel.setText("Testing microphone…");
        new Thread(() -> {
            String result = NidaMicrophoneProbe.captureTest(getApplicationContext());
            runOnUiThread(() -> {
                if (diagnosticLabel != null) diagnosticLabel.setText(result);
                Toast.makeText(this, result.startsWith("NIDA_MIC_OK:")
                                ? "Microphone test passed." : "Microphone test failed. See details.",
                        Toast.LENGTH_LONG).show();
            });
        }, "NIDA-Microphone-Test").start();
    }

    private void openMicrophonePrivacySettings() {
        try {
            startActivity(new Intent(Settings.ACTION_PRIVACY_SETTINGS));
        } catch (Exception error) {
            Toast.makeText(this, "Check the Microphone access switch in Quick Settings.",
                    Toast.LENGTH_LONG).show();
        }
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
            Toast.makeText(this, "Could not open floating permission settings.",
                    Toast.LENGTH_SHORT).show();
        }
    }

    private void openAccessibilitySettings() {
        try {
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        } catch (Exception error) {
            Toast.makeText(this, "Could not open Accessibility settings.",
                    Toast.LENGTH_SHORT).show();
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
                stateLabel.setTextColor(0xFF69E2C2);
                startButton.setText("Stop floating assistant");
                startButton.setBackground(rounded(
                        new int[]{0xFFB84D67, 0xFF7B3048}, 0x88EE8297, 16));
                if (heroOrb != null) heroOrb.setState(NidaOrbView.READY);
            } else {
                stateLabel.setText("●  ASSISTANT IS OFF");
                stateLabel.setTextColor(0xFFFFC977);
                startButton.setText("Enable floating assistant");
                startButton.setBackground(rounded(
                        new int[]{0xFF4B9CFF, 0xFF2459C8}, 0x887FB8FF, 16));
                if (heroOrb != null) heroOrb.setState(NidaOrbView.READY);
            }
        }

        boolean micAllowed = checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED;
        if (microphoneStatus != null) {
            microphoneStatus.setText((micAllowed ? "✓ " : "○ ") + "MIC "
                    + (micAllowed ? "READY" : "OFF"));
        }

        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        boolean notificationsAllowed = nm != null && nm.areNotificationsEnabled();
        if (notificationStatus != null) {
            notificationStatus.setText((notificationsAllowed ? "✓ " : "○ ") + "ALERTS "
                    + (notificationsAllowed ? "ON" : "OFF"));
        }

        boolean overlayAllowed = Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this);
        if (overlayStatus != null) {
            overlayStatus.setText((overlayAllowed ? "✓ " : "○ ") + "BUBBLE "
                    + (overlayAllowed ? "ON" : "OFF"));
        }

        if (modelStatus != null) {
            String status = getSharedPreferences(VoiceAssistantService.PREFS, MODE_PRIVATE)
                    .getString("model_status", "Offline English model is bundled in this build.");
            modelStatus.setText(status);
        }

        if (diagnosticLabel != null) {
            String last = getSharedPreferences(VoiceAssistantService.PREFS, MODE_PRIVATE)
                    .getString("last_diagnostic", "");
            diagnosticLabel.setText(last.isEmpty() ? "No voice activity yet." : last);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
        uiHandler.post(refreshTask);
    }

    @Override
    protected void onPause() {
        uiHandler.removeCallbacks(refreshTask);
        super.onPause();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_OVERLAY) {
            if (Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this)) {
                continueSetup();
            } else {
                pendingStart = false;
                Toast.makeText(this, "Floating bubble permission is still off.",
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
                Toast.makeText(this, "Microphone permission is required.",
                        Toast.LENGTH_LONG).show();
            }
        } else if (requestCode == REQ_NOTIFICATIONS) {
            if (grants.length > 0 && grants[0] == PackageManager.PERMISSION_GRANTED) {
                if (pendingStart) continueSetup();
            } else {
                pendingStart = false;
                Toast.makeText(this, "Allow NIDA notifications, then try again.",
                        Toast.LENGTH_LONG).show();
            }
        }
    }
}
