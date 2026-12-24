package com.nida.ai;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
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

/** NIDA AI v0.2 — English voice controls and persistent background listening setup. */
public class MainActivity extends Activity {
    private static final int REQUEST_MIC = 4201;
    private static final int REQUEST_NOTIFICATIONS = 4202;

    private TextView serviceState;
    private TextView lastCommand;
    private Button mainButton;

    private int dp(float value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private GradientDrawable rounded(int color, int strokeColor, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));
        if (strokeColor != 0) drawable.setStroke(dp(1), strokeColor);
        return drawable;
    }

    private TextView label(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return view;
    }

    private LinearLayout.LayoutParams width() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private void space(LinearLayout root, int height) {
        View spacer = new View(this);
        root.addView(spacer, new LinearLayout.LayoutParams(1, dp(height)));
    }

    private Button actionButton(String caption, int background, Runnable action) {
        Button button = new Button(this);
        button.setText(caption);
        button.setAllCaps(false);
        button.setTextSize(15);
        button.setTextColor(Color.WHITE);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setBackground(rounded(background, 0, 18));
        button.setPadding(dp(12), dp(7), dp(12), dp(7));
        button.setOnClickListener(v -> action.run());
        return button;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Window window = getWindow();
        window.setStatusBarColor(Color.rgb(8, 13, 24));
        window.setNavigationBarColor(Color.rgb(8, 13, 24));
        window.getDecorView().setSystemUiVisibility(0);
        setContentView(createScreen());
        refreshState();
    }

    private View createScreen() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Color.rgb(8, 13, 24));

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(22), dp(28), dp(22), dp(30));
        scroll.addView(page);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout brandStack = new LinearLayout(this);
        brandStack.setOrientation(LinearLayout.VERTICAL);
        TextView brand = label("NIDA", 32, Color.WHITE, true);
        TextView subBrand = label("VOICE CONTROL SYSTEM", 10, 0xFF91A4C7, true);
        brandStack.addView(brand, width());
        brandStack.addView(subBrand, width());
        header.addView(brandStack, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView version = label("V 0.2.0", 11, 0xFFB8C9EB, true);
        version.setPadding(dp(12), dp(8), dp(12), dp(8));
        version.setBackground(rounded(0xFF16233B, 0xFF2B4169, 30));
        header.addView(version);
        page.addView(header, width());

        space(page, 24);

        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setPadding(dp(20), dp(22), dp(20), dp(20));
        hero.setBackground(rounded(0xFF111F36, 0xFF263B5E, 24));

        TextView eyebrow = label("PERSONAL VOICE ASSISTANT", 10, 0xFF8FB4FF, true);
        hero.addView(eyebrow, width());
        space(hero, 10);

        TextView headline = label("Your phone.\nYour voice.\nYour control.", 29, Color.WHITE, true);
        headline.setLineSpacing(dp(2), 1f);
        hero.addView(headline, width());
        space(hero, 12);

        TextView description = label(
                "Start NIDA once, then switch to other apps. It keeps listening in the background while its foreground notification is active.",
                14, 0xFFB9C7DF, false);
        description.setLineSpacing(dp(4), 1f);
        hero.addView(description, width());
        space(hero, 18);

        serviceState = label("●  ASSISTANT IS OFF", 12, 0xFFFFC477, true);
        hero.addView(serviceState, width());
        space(hero, 12);

        mainButton = actionButton("Start background listening", 0xFF356DE8, this::toggleAssistant);
        hero.addView(mainButton, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(54)));
        page.addView(hero, width());

        space(page, 18);

        LinearLayout wakeCard = card("HOW TO TALK TO NIDA",
                "Say the wake phrase first. NIDA will then listen for your command.");
        TextView wake = label("“Hey NIDA, open YouTube”", 17, Color.WHITE, true);
        wake.setPadding(dp(14), dp(13), dp(14), dp(13));
        wake.setBackground(rounded(0xFF0B1425, 0xFF263B5E, 14));
        wakeCard.addView(wake, width());
        space(wakeCard, 10);
        TextView examples = label(
                "“Hey NIDA, volume up”\n“Hey NIDA, scroll down”\n“Hey NIDA, go back”\n“Hey NIDA, open Settings”",
                13, 0xFFB9C7DF, false);
        examples.setLineSpacing(dp(5), 1f);
        wakeCard.addView(examples, width());
        page.addView(wakeCard, width());

        space(page, 16);

        LinearLayout controlCard = card("ADVANCED PHONE CONTROL",
                "Enable this optional Android service to let NIDA use system navigation gestures.");
        Button accessibility = actionButton("Set up Accessibility control", 0xFF253A5D,
                this::openAccessibilitySettings);
        controlCard.addView(accessibility, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(50)));
        TextView accessibilityNote = label(
                "NIDA uses this permission only for requested actions such as Back, Home, Recents and scrolling. It does not request permission to read screen text.",
                12, 0xFF91A4C7, false);
        accessibilityNote.setPadding(0, dp(10), 0, 0);
        controlCard.addView(accessibilityNote, width());
        page.addView(controlCard, width());

        space(page, 16);

        LinearLayout activityCard = card("LAST COMMAND",
                "The most recent command processed by NIDA.");
        lastCommand = label("No command yet", 14, Color.WHITE, true);
        activityCard.addView(lastCommand, width());
        page.addView(activityCard, width());

        space(page, 16);

        TextView privacy = label(
                "MICROPHONE PRIVACY\nWhile listening is on, Android keeps a foreground notification visible. Speech recognition is provided by Android; offline recognition depends on the speech service and language pack installed on your phone. Stop NIDA from the app or its notification.",
                11, 0xFF8192AF, false);
        privacy.setLineSpacing(dp(3), 1f);
        page.addView(privacy, width());

        return scroll;
    }

    private LinearLayout card(String title, String subtitle) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(17), dp(18), dp(18));
        box.setBackground(rounded(0xFF101A2C, 0xFF1D2D49, 20));
        TextView heading = label(title, 11, 0xFF8FB4FF, true);
        box.addView(heading, width());
        space(box, 7);
        TextView hint = label(subtitle, 13, 0xFF9EADC5, false);
        hint.setLineSpacing(dp(3), 1f);
        box.addView(hint, width());
        space(box, 13);
        return box;
    }

    private void toggleAssistant() {
        if (VoiceAssistantService.isRunning(this)) {
            Intent stop = new Intent(this, VoiceAssistantService.class);
            stop.setAction(VoiceAssistantService.ACTION_STOP);
            startService(stop);
            refreshState();
            return;
        }

        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQUEST_MIC);
            return;
        }
        requestNotificationsThenStart();
    }

    private void requestNotificationsThenStart() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},
                    REQUEST_NOTIFICATIONS);
        } else {
            startAssistantService();
        }
    }

    private void startAssistantService() {
        try {
            Intent start = new Intent(this, VoiceAssistantService.class);
            start.setAction(VoiceAssistantService.ACTION_START);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(start);
            else startService(start);
            Toast.makeText(this, "NIDA is starting. Say: Hey NIDA.", Toast.LENGTH_LONG).show();
            refreshState();
        } catch (RuntimeException error) {
            Toast.makeText(this,
                    "Could not start microphone service. Reopen NIDA and try again.",
                    Toast.LENGTH_LONG).show();
        }
    }

    private void openAccessibilitySettings() {
        try {
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        } catch (Exception error) {
            Toast.makeText(this, "Accessibility settings are unavailable.", Toast.LENGTH_SHORT).show();
        }
    }

    private void refreshState() {
        if (serviceState == null || mainButton == null) return;
        boolean active = VoiceAssistantService.isRunning(this);
        if (active) {
            serviceState.setText("●  BACKGROUND LISTENING IS ON");
            serviceState.setTextColor(0xFF79E2B3);
            mainButton.setText("Stop background listening");
            mainButton.setBackground(rounded(0xFF8A3342, 0, 18));
        } else {
            serviceState.setText("●  ASSISTANT IS OFF");
            serviceState.setTextColor(0xFFFFC477);
            mainButton.setText("Start background listening");
            mainButton.setBackground(rounded(0xFF356DE8, 0, 18));
        }
        String last = getSharedPreferences(VoiceAssistantService.PREFS, MODE_PRIVATE)
                .getString("last_command", "");
        if (lastCommand != null) lastCommand.setText(last.isEmpty() ? "No command yet" : last);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshState();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grants) {
        super.onRequestPermissionsResult(requestCode, permissions, grants);
        if (requestCode == REQUEST_MIC) {
            if (grants.length > 0 && grants[0] == PackageManager.PERMISSION_GRANTED) {
                requestNotificationsThenStart();
            } else {
                Toast.makeText(this, "Microphone permission is required.", Toast.LENGTH_LONG).show();
            }
        } else if (requestCode == REQUEST_NOTIFICATIONS) {
            // Android can run an FGS without this permission, but notification visibility is limited.
            startAssistantService();
        }
    }
}
