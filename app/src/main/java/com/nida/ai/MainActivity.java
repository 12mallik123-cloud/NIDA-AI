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
import android.widget.ImageView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** NIDA AI v0.7 — liquid glass interface, wake-phrase diagnostics and permission setup. */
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

    private final Runnable orbAudioTask = new Runnable() {
        @Override public void run() {
            if (heroOrb != null) {
                heroOrb.setAudioLevel(VoiceAssistantService.latestAudioLevel);
                heroOrb.setState(VoiceAssistantService.latestOrbState);
            }
            uiHandler.postDelayed(this, 55L);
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
        scroll.setBackground(rounded(new int[]{0xFF101C2D, 0xFF08111D, 0xFF050A12}, 0, 0));

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(20), dp(24), dp(20), dp(30));
        scroll.addView(page);

        // Brand header: original vector identity generated by tools/generate_logo.py.
        LinearLayout header = horizontal();
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.nida_logo);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        header.addView(logo, new LinearLayout.LayoutParams(dp(48), dp(48)));

        LinearLayout brand = new LinearLayout(this);
        brand.setOrientation(LinearLayout.VERTICAL);
        brand.setGravity(Gravity.CENTER_VERTICAL);
        brand.setPadding(dp(11), 0, 0, 0);
        TextView brandTitle = text("NIDA", 27, Color.WHITE, true);
        brandTitle.setLetterSpacing(0.14f);
        brand.addView(brandTitle, full());
        brand.addView(text("OFFLINE VOICE AGENT", 9, 0xFF8CA8C8, true), full());
        header.addView(brand, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        header.addView(pill("ON-DEVICE", 0xFF8BE6D9));
        page.addView(header, full());

        gap(page, 19);

        // Main hero — the orb, its state and one clear primary action.
        LinearLayout hero = glassCard(32, 19);
        hero.setBackground(rounded(new int[]{0xE8273D58, 0xE716293F, 0xEE0B1727},
                0x665A80A7, 32));
        TextView headline = text("Your voice.\nYour phone.", 28, Color.WHITE, true);
        headline.setGravity(Gravity.CENTER);
        hero.addView(headline, full());
        TextView subtitle = text("Private. Local. Ready.", 11, 0xFF8CE6DA, true);
        subtitle.setGravity(Gravity.CENTER);
        hero.addView(subtitle, full());
        gap(hero, 2);

        LinearLayout orbStage = new LinearLayout(this);
        orbStage.setGravity(Gravity.CENTER);
        orbStage.setPadding(0, dp(2), 0, dp(2));
        heroOrb = new NidaOrbView(this);
        orbStage.addView(heroOrb, new LinearLayout.LayoutParams(dp(232), dp(232)));
        hero.addView(orbStage, full());

        stateLabel = text("●  ASSISTANT IS OFF", 10, 0xFFFFC977, true);
        stateLabel.setGravity(Gravity.CENTER);
        hero.addView(stateLabel, full());
        gap(hero, 13);

        startButton = actionButton("Start NIDA", true, this::toggleAssistant);
        startButton.setTextSize(15);
        hero.addView(startButton, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(54)));
        gap(hero, 9);

        TextView hint = text("Say  “Hey NIDA”  +  your command", 10, 0xFFA9C1DE, false);
        hint.setGravity(Gravity.CENTER);
        hero.addView(hint, full());
        page.addView(hero, full());

        gap(page, 14);

        // Three compact setup indicators.
        LinearLayout statusRow = horizontal();
        microphoneStatus = pill("MIC  •  CHECKING", 0xFFDAE7F5);
        notificationStatus = pill("ALERTS  •  CHECKING", 0xFFDAE7F5);
        overlayStatus = pill("BUBBLE  •  CHECKING", 0xFFDAE7F5);
        addStatusPill(statusRow, microphoneStatus, true);
        addStatusPill(statusRow, notificationStatus, false);
        addStatusPill(statusRow, overlayStatus, false);
        page.addView(statusRow, full());

        gap(page, 14);

        LinearLayout commands = glassCard(24, 16);
        LinearLayout commandHeader = horizontal();
        commandHeader.addView(text("QUICK COMMANDS", 10, 0xFF8EB6E9, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        commandHeader.addView(pill("ENGLISH", 0xFFBBD7FF));
        commands.addView(commandHeader, full());
        gap(commands, 11);
        addCommandRow(commands, "OPEN YOUTUBE", "OPEN WHATSAPP");
        gap(commands, 7);
        addCommandRow(commands, "VOLUME UP", "VOLUME DOWN");
        gap(commands, 7);
        addCommandRow(commands, "GO HOME", "PAUSE MEDIA");
        page.addView(commands, full());

        gap(page, 14);

        LinearLayout engine = glassCard(22, 15);
        LinearLayout engineHeader = horizontal();
        engineHeader.addView(text("ENGINE STATUS", 9, 0xFF8EB6E9, true), full());
        engine.addView(engineHeader, full());
        gap(engine, 6);
        modelStatus = text("Offline voice models are bundled in this build.", 11, 0xFFC8D8EA, false);
        modelStatus.setMaxLines(2);
        modelStatus.setLineSpacing(dp(2), 1f);
        engine.addView(modelStatus, full());
        gap(engine, 8);
        View divider = new View(this);
        divider.setBackgroundColor(0x334D688A);
        engine.addView(divider, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));
        gap(engine, 8);
        diagnosticLabel = text("No voice activity yet.", 11, Color.WHITE, false);
        diagnosticLabel.setMaxLines(3);
        diagnosticLabel.setLineSpacing(dp(2), 1f);
        engine.addView(diagnosticLabel, full());
        page.addView(engine, full());

        gap(page, 14);

        // Device controls stay available, but are visually secondary.
        LinearLayout setup = glassCard(22, 14);
        setup.addView(text("DEVICE SETUP", 9, 0xFF8EB6E9, true), full());
        gap(setup, 9);
        LinearLayout setupRow1 = horizontal();
        addMiniAction(setupRow1, "MIC", this::requestMicrophone);
        addMiniAction(setupRow1, "BUBBLE", this::openOverlaySettings);
        addMiniAction(setupRow1, "ALERTS", this::openNotificationSettings);
        setup.addView(setupRow1, full());
        gap(setup, 7);
        LinearLayout setupRow2 = horizontal();
        addMiniAction(setupRow2, "ACCESSIBILITY", this::openAccessibilitySettings);
        addMiniAction(setupRow2, "BATTERY", this::openBatterySettings);
        addMiniAction(setupRow2, "MIC TEST", this::runMicrophoneTest);
        setup.addView(setupRow2, full());
        page.addView(setup, full());

        gap(page, 17);
        TextView footer = text("PRIVATE BY DESIGN  •  RUNS ON YOUR DEVICE", 8, 0xFF7188A6, true);
        footer.setGravity(Gravity.CENTER);
        page.addView(footer, full());

        return scroll;
    }

    private void addStatusPill(LinearLayout row, TextView pill, boolean first) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                0, dp(36), 1f);
        params.setMargins(first ? 0 : dp(4), 0, dp(4), 0);
        row.addView(pill, params);
    }

    private void addMiniAction(LinearLayout row, String caption, Runnable action) {
        Button button = actionButton(caption, false, action);
        button.setTextSize(10);
        button.setMinHeight(dp(39));
        button.setPadding(dp(4), dp(4), dp(4), dp(4));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                0, dp(42), 1f);
        params.setMargins(dp(3), 0, dp(3), 0);
        row.addView(button, params);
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
        chip.setClickable(true);
        chip.setFocusable(true);
        chip.setOnClickListener(v -> runQuickCommand(label));
        return chip;
    }

    private void runQuickCommand(String label) {
        if (!VoiceAssistantService.isRunning(this)) {
            Toast.makeText(this, "Start NIDA first to use quick commands.",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        String command;
        switch (label) {
            case "OPEN YOUTUBE": command = "open youtube"; break;
            case "OPEN WHATSAPP": command = "open whatsapp"; break;
            case "VOLUME UP": command = "volume up"; break;
            case "VOLUME DOWN": command = "volume down"; break;
            case "GO HOME": command = "go home"; break;
            case "PAUSE MEDIA": command = "pause media"; break;
            default: return;
        }
        Intent action = new Intent(this, VoiceAssistantService.class);
        action.setAction(VoiceAssistantService.ACTION_COMMAND);
        action.putExtra(VoiceAssistantService.EXTRA_COMMAND, command);
        try {
            startService(action);
        } catch (RuntimeException error) {
            Toast.makeText(this, "NIDA could not run this quick command.",
                    Toast.LENGTH_SHORT).show();
        }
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
                startButton.setText("Stop NIDA");
                startButton.setBackground(rounded(
                        new int[]{0xFFB84D67, 0xFF7B3048}, 0x88EE8297, 16));
                if (heroOrb != null) heroOrb.setState(NidaOrbView.READY);
            } else {
                stateLabel.setText("●  ASSISTANT IS OFF");
                stateLabel.setTextColor(0xFFFFC977);
                startButton.setText("Start NIDA");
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
        uiHandler.post(orbAudioTask);
    }

    @Override
    protected void onPause() {
        uiHandler.removeCallbacks(refreshTask);
        uiHandler.removeCallbacks(orbAudioTask);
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
