package com.nida.ai;

import android.Manifest;
import android.app.Activity;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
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
import android.view.animation.DecelerateInterpolator;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * NIDA AI 0.8 — refreshed visual system and performance-conscious home screen.
 * Voice recognition, permissions and command routing remain in their existing services.
 */
public class MainActivity extends Activity {
    private static final int REQ_MIC = 6101;
    private static final int REQ_NOTIFICATIONS = 6102;
    private static final int REQ_OVERLAY = 6103;

    private static final int BG = 0xFF07111F;
    private static final int TEXT = 0xFFF4F7FC;
    private static final int MUTED = 0xFF9AADC4;
    private static final int CYAN = 0xFF82E5D7;
    private static final int BLUE = 0xFF74B7FF;
    private static final int BORDER = 0x455D789A;

    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private final Runnable refreshTask = new Runnable() {
        @Override public void run() {
            refresh();
            uiHandler.postDelayed(this, 1200L);
        }
    };
    private final Runnable orbAudioTask = new Runnable() {
        @Override public void run() {
            if (heroOrb != null) {
                heroOrb.setAudioLevel(VoiceAssistantService.latestAudioLevel);
                heroOrb.setState(VoiceAssistantService.latestOrbState);
            }
            uiHandler.postDelayed(this, 90L);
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
        GradientDrawable shape = new GradientDrawable(GradientDrawable.Orientation.TL_BR, colors);
        shape.setCornerRadius(dp(radius));
        shape.setDither(true);
        if (strokeColor != 0) shape.setStroke(dp(1), strokeColor);
        return shape;
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setIncludeFontPadding(false);
        view.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        return view;
    }

    private LinearLayout.LayoutParams full() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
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

    private LinearLayout vertical() {
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        return column;
    }

    private LinearLayout surfaceCard(int radius, int padding) {
        LinearLayout card = vertical();
        card.setPadding(dp(padding), dp(padding), dp(padding), dp(padding));
        card.setBackground(rounded(
                new int[]{0xF01B2D46, 0xEE111E31, 0xF00B1625}, BORDER, radius));
        card.setElevation(dp(2));
        return card;
    }

    private TextView pill(String caption, int color) {
        TextView view = text(caption, 9, color, true);
        view.setGravity(Gravity.CENTER);
        view.setLetterSpacing(0.07f);
        view.setPadding(dp(11), dp(8), dp(11), dp(8));
        view.setBackground(rounded(new int[]{0xCC1A3048, 0xCC102239},
                0x554B7396, 30));
        return view;
    }

    private RippleDrawable rippleBackground(GradientDrawable background) {
        return new RippleDrawable(ColorStateList.valueOf(0x44FFFFFF), background, null);
    }

    private Button actionButton(String caption, boolean primary, Runnable action) {
        Button button = new Button(this);
        button.setText(caption);
        button.setAllCaps(false);
        button.setTextSize(14);
        button.setTextColor(Color.WHITE);
        button.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        button.setLetterSpacing(0.015f);
        button.setPadding(dp(16), dp(8), dp(16), dp(8));
        button.setMinHeight(dp(50));
        button.setBackground(rippleBackground(rounded(primary
                        ? new int[]{0xFF4A9FFF, 0xFF286AD6, 0xFF2156B9}
                        : new int[]{0xFF263C56, 0xFF17283D},
                primary ? 0x887DC0FF : 0x554D6B8C, 17)));
        button.setElevation(dp(primary ? 3 : 1));
        button.setOnClickListener(v -> action.run());
        return button;
    }

    private void animateIn(View view, long delay) {
        view.setAlpha(0f);
        view.setTranslationY(dp(12));
        view.animate().alpha(1f).translationY(0f)
                .setStartDelay(delay)
                .setDuration(420L)
                .setInterpolator(new DecelerateInterpolator())
                .start();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Window window = getWindow();
        window.setStatusBarColor(BG);
        window.setNavigationBarColor(BG);
        window.getDecorView().setSystemUiVisibility(0);
        setContentView(buildScreen());
        refresh();
        animateIn(findViewById(android.R.id.content), 30L);
    }

    private View buildScreen() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setBackground(rounded(
                new int[]{0xFF101D30, 0xFF091423, 0xFF050B14}, 0, 0));
        if (Build.VERSION.SDK_INT >= 23) {
            scroll.setScrollBarStyle(View.SCROLLBARS_INSIDE_OVERLAY);
        }

        LinearLayout page = vertical();
        page.setPadding(dp(20), dp(18), dp(20), dp(30));
        scroll.addView(page, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Brand row.
        LinearLayout header = horizontal();
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.nida_logo);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        header.addView(logo, new LinearLayout.LayoutParams(dp(46), dp(46)));

        LinearLayout brand = vertical();
        brand.setGravity(Gravity.CENTER_VERTICAL);
        brand.setPadding(dp(10), 0, 0, 0);
        TextView brandTitle = text("NIDA", 25, TEXT, true);
        brandTitle.setLetterSpacing(0.13f);
        brand.addView(brandTitle, full());
        TextView brandSub = text("VOICE • PRIVATE • LOCAL", 8, MUTED, true);
        brandSub.setLetterSpacing(0.12f);
        LinearLayout.LayoutParams brandParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        header.addView(brand, brandParams);
        header.addView(pill("ON DEVICE", CYAN));
        page.addView(header, full());

        gap(page, 22);

        // Main hero panel.
        LinearLayout hero = surfaceCard(30, 18);
        hero.setBackground(rounded(
                new int[]{0xF02B4563, 0xED172C46, 0xF00C192A},
                0x665E8DB7, 30));

        LinearLayout heroTop = horizontal();
        TextView eyebrow = text("YOUR PERSONAL VOICE ASSISTANT", 9, 0xFFB9CDE4, true);
        eyebrow.setLetterSpacing(0.11f);
        heroTop.addView(eyebrow, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        heroTop.addView(pill("V 0.8", 0xFFB8D5FF));
        hero.addView(heroTop, full());

        gap(hero, 18);
        TextView headline = text("A smarter way\nto use your phone.", 27, TEXT, true);
        headline.setGravity(Gravity.CENTER);
        headline.setLineSpacing(dp(1), 1f);
        hero.addView(headline, full());

        gap(hero, 7);
        TextView subtitle = text("Speak. NIDA listens. Your phone responds.", 11,
                0xFFB8C9DD, false);
        subtitle.setGravity(Gravity.CENTER);
        hero.addView(subtitle, full());

        gap(hero, 3);
        LinearLayout orbStage = new LinearLayout(this);
        orbStage.setGravity(Gravity.CENTER);
        orbStage.setPadding(0, dp(2), 0, dp(2));
        heroOrb = new NidaOrbView(this);
        heroOrb.setContentDescription("NIDA animated voice orb. Assistant status indicator.");
        orbStage.addView(heroOrb, new LinearLayout.LayoutParams(dp(236), dp(236)));
        hero.addView(orbStage, full());

        stateLabel = text("●  NIDA IS STOPPED", 10, 0xFFFFD18A, true);
        stateLabel.setLetterSpacing(0.07f);
        stateLabel.setGravity(Gravity.CENTER);
        hero.addView(stateLabel, full());

        gap(hero, 14);
        startButton = actionButton("Start NIDA", true, this::toggleAssistant);
        startButton.setTextSize(15);
        hero.addView(startButton, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(54)));

        gap(hero, 9);
        TextView hint = text("Say  “Hey NIDA”  followed by a command", 10,
                0xFFAFC4DC, false);
        hint.setGravity(Gravity.CENTER);
        hero.addView(hint, full());
        page.addView(hero, full());

        gap(page, 15);

        // Live permission / readiness indicators.
        LinearLayout statusRow = horizontal();
        microphoneStatus = addStatusTile(statusRow, "MICROPHONE", "CHECKING", "MIC");
        notificationStatus = addStatusTile(statusRow, "NOTIFICATIONS", "CHECKING", "BELL");
        overlayStatus = addStatusTile(statusRow, "FLOATING BUBBLE", "CHECKING", "ORB");
        page.addView(statusRow, full());

        gap(page, 18);

        // Quick actions.
        LinearLayout commands = surfaceCard(24, 15);
        LinearLayout commandHeader = horizontal();
        TextView commandTitle = text("QUICK ACTIONS", 10, 0xFFB8D5F7, true);
        commandTitle.setLetterSpacing(0.12f);
        commandHeader.addView(commandTitle, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        commandHeader.addView(pill("6 SHORTCUTS", 0xFFBBD7FF));
        commands.addView(commandHeader, full());
        gap(commands, 13);
        addCommandRow(commands,
                new String[]{"▶", "◉"},
                new String[]{"OPEN YOUTUBE", "OPEN WHATSAPP"});
        gap(commands, 8);
        addCommandRow(commands,
                new String[]{"+", "−"},
                new String[]{"VOLUME UP", "VOLUME DOWN"});
        gap(commands, 8);
        addCommandRow(commands,
                new String[]{"⌂", "Ⅱ"},
                new String[]{"GO HOME", "PAUSE MEDIA"});
        page.addView(commands, full());

        gap(page, 15);

        // Local engine feedback.
        LinearLayout engine = surfaceCard(22, 15);
        LinearLayout engineHeader = horizontal();
        TextView engineTitle = text("SYSTEM OVERVIEW", 10, 0xFFB8D5F7, true);
        engineTitle.setLetterSpacing(0.12f);
        engineHeader.addView(engineTitle, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        engineHeader.addView(pill("OFFLINE ENGINE", CYAN));
        engine.addView(engineHeader, full());
        gap(engine, 12);

        LinearLayout modelRow = horizontal();
        TextView modelDot = text("●", 11, CYAN, true);
        modelRow.addView(modelDot, new LinearLayout.LayoutParams(dp(17),
                ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout modelColumn = vertical();
        modelColumn.addView(text("VOICE MODEL", 8, MUTED, true), full());
        modelStatus = text("Offline English model is bundled in this build.", 11,
                0xFFE0E9F4, false);
        modelStatus.setMaxLines(2);
        modelStatus.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams modelTextParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        modelRow.addView(modelColumn, modelTextParams);
        modelColumn.addView(modelStatus, full());
        engine.addView(modelRow, full());

        gap(engine, 11);
        View divider = new View(this);
        divider.setBackgroundColor(0x334D688A);
        engine.addView(divider, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));
        gap(engine, 10);

        TextView diagnosticTitle = text("LATEST ACTIVITY", 8, MUTED, true);
        diagnosticTitle.setLetterSpacing(0.09f);
        engine.addView(diagnosticTitle, full());
        gap(engine, 5);
        diagnosticLabel = text("No voice activity yet.", 11, 0xFFD7E4F2, false);
        diagnosticLabel.setMaxLines(3);
        diagnosticLabel.setLineSpacing(dp(2), 1f);
        engine.addView(diagnosticLabel, full());
        page.addView(engine, full());

        gap(page, 15);

        // Permission and device tools.
        LinearLayout setup = surfaceCard(22, 14);
        TextView setupTitle = text("DEVICE SETTINGS", 10, 0xFFB8D5F7, true);
        setupTitle.setLetterSpacing(0.12f);
        setup.addView(setupTitle, full());
        gap(setup, 10);
        LinearLayout setupRow1 = horizontal();
        addMiniAction(setupRow1, "MICROPHONE", this::requestMicrophone);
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

        gap(page, 19);
        TextView footer = text("YOUR VOICE STAYS ON THIS DEVICE", 8,
                0xFF7890AC, true);
        footer.setLetterSpacing(0.16f);
        footer.setGravity(Gravity.CENTER);
        page.addView(footer, full());

        animateIn(hero, 70L);
        animateIn(statusRow, 130L);
        animateIn(commands, 190L);
        return scroll;
    }

    private TextView addStatusTile(LinearLayout row, String title, String initial, String icon) {
        LinearLayout tile = vertical();
        tile.setGravity(Gravity.CENTER_VERTICAL);
        tile.setPadding(dp(10), dp(10), dp(7), dp(10));
        tile.setBackground(rounded(new int[]{0xD91A2B42, 0xD8101D30},
                0x35496A8C, 16));

        TextView iconLabel = text(icon, 7, 0xFF8FB4DC, true);
        iconLabel.setLetterSpacing(0.10f);
        tile.addView(iconLabel, full());
        gap(tile, 6);
        TextView titleView = text(title, 7, MUTED, true);
        titleView.setMaxLines(1);
        tile.addView(titleView, full());
        gap(tile, 3);
        TextView value = text(initial, 9, 0xFFD8E6F5, true);
        value.setMaxLines(1);
        tile.addView(value, full());

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                0, dp(80), 1f);
        params.setMargins(dp(3), 0, dp(3), 0);
        row.addView(tile, params);
        return value;
    }

    private void addMiniAction(LinearLayout row, String caption, Runnable action) {
        Button button = actionButton(caption, false, action);
        button.setTextSize(9);
        button.setMinHeight(dp(40));
        button.setPadding(dp(3), dp(3), dp(3), dp(3));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                0, dp(44), 1f);
        params.setMargins(dp(3), 0, dp(3), 0);
        row.addView(button, params);
    }

    private void addCommandRow(LinearLayout parent, String[] symbols, String[] labels) {
        LinearLayout row = horizontal();
        addCommandCard(row, symbols[0], labels[0]);
        addCommandCard(row, symbols[1], labels[1]);
        parent.addView(row, full());
    }

    private void addCommandCard(LinearLayout row, String symbol, String label) {
        LinearLayout card = horizontal();
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(11), dp(8), dp(8), dp(8));
        card.setBackground(rippleBackground(rounded(
                new int[]{0xD9233853, 0xD9152941}, 0x4A4D7197, 15)));
        card.setClickable(true);
        card.setFocusable(true);
        card.setContentDescription("Run quick command: " + label);
        TextView icon = text(symbol, 18, 0xFF9BE6E0, true);
        icon.setGravity(Gravity.CENTER);
        icon.setBackground(rounded(new int[]{0x442C7890, 0x33235A78},
                0x334AA5B0, 12));
        card.addView(icon, new LinearLayout.LayoutParams(dp(35), dp(35)));

        TextView caption = text(label, 8, 0xFFE3ECF7, true);
        caption.setLetterSpacing(0.025f);
        caption.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams captionParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        captionParams.setMargins(dp(8), 0, dp(2), 0);
        card.addView(caption, captionParams);
        TextView arrow = text("›", 20, 0xFF8AA8C8, false);
        card.addView(arrow, new LinearLayout.LayoutParams(
                dp(13), ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                0, dp(58), 1f);
        params.setMargins(dp(3), 0, dp(3), 0);
        row.addView(card, params);
        card.setOnClickListener(v -> runQuickCommand(label));
    }

    private void runQuickCommand(String label) {
        if (!VoiceAssistantService.isRunning(this)) {
            Toast.makeText(this, "Start NIDA first to use quick actions.",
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
                stateLabel.setText("●  NIDA IS RUNNING");
                stateLabel.setTextColor(0xFF78E3C4);
                startButton.setText("Stop NIDA");
                startButton.setBackground(rippleBackground(rounded(
                        new int[]{0xFFC35B73, 0xFF87354F}, 0x88F29AAE, 17)));
            } else {
                stateLabel.setText("●  NIDA IS STOPPED");
                stateLabel.setTextColor(0xFFFFD18A);
                startButton.setText("Start NIDA");
                startButton.setBackground(rippleBackground(rounded(
                        new int[]{0xFF4A9FFF, 0xFF286AD6, 0xFF2156B9},
                        0x887DC0FF, 17)));
            }
            if (heroOrb != null) {
                heroOrb.setState(VoiceAssistantService.latestOrbState);
            }
        }

        boolean micAllowed = checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED;
        updateStatus(microphoneStatus, micAllowed, "READY", "NEEDS ACCESS");

        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        boolean notificationsAllowed = nm != null && nm.areNotificationsEnabled();
        updateStatus(notificationStatus, notificationsAllowed, "ENABLED", "DISABLED");

        boolean overlayAllowed = Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this);
        updateStatus(overlayStatus, overlayAllowed, "ENABLED", "NEEDS ACCESS");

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

    private void updateStatus(TextView view, boolean ready, String readyText, String offText) {
        if (view == null) return;
        view.setText((ready ? "●  " : "○  ") + (ready ? readyText : offText));
        view.setTextColor(ready ? CYAN : 0xFFFFC78D);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
        uiHandler.post(refreshTask);
        uiHandler.post(orbAudioTask);
        if (heroOrb != null) heroOrb.resumeVisuals();
    }

    @Override
    protected void onPause() {
        uiHandler.removeCallbacks(refreshTask);
        uiHandler.removeCallbacks(orbAudioTask);
        if (heroOrb != null) heroOrb.pauseVisuals();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        uiHandler.removeCallbacksAndMessages(null);
        if (heroOrb != null) heroOrb.pauseVisuals();
        super.onDestroy();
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
