package com.nida.ai;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.os.Build;
import android.util.DisplayMetrics;
import android.view.accessibility.AccessibilityEvent;

/** User-enabled system navigation bridge. This service does not read window content. */
public class NidaAccessibilityService extends AccessibilityService {
    private static NidaAccessibilityService instance;

    public static NidaAccessibilityService getInstance() {
        return instance;
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // Intentionally empty. NIDA does not inspect screen text, fields, or view hierarchies.
    }

    @Override
    public void onInterrupt() { }

    @Override
    public void onDestroy() {
        if (instance == this) instance = null;
        super.onDestroy();
    }

    public boolean perform(String action) {
        switch (action) {
            case "back": return performGlobalAction(GLOBAL_ACTION_BACK);
            case "home": return performGlobalAction(GLOBAL_ACTION_HOME);
            case "recents": return performGlobalAction(GLOBAL_ACTION_RECENTS);
            case "notifications": return performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS);
            case "quick_settings": return performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS);
            case "power": return performGlobalAction(GLOBAL_ACTION_POWER_DIALOG);
            case "lock":
                return Build.VERSION.SDK_INT >= 28
                        && performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN);
            case "screenshot":
                return Build.VERSION.SDK_INT >= 28
                        && performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT);
            case "scroll_down": return scroll(true);
            case "scroll_up": return scroll(false);
            default: return false;
        }
    }

    private boolean scroll(boolean down) {
        if (Build.VERSION.SDK_INT < 24) return false;
        DisplayMetrics metrics = getResources().getDisplayMetrics();
        float x = metrics.widthPixels * 0.5f;
        float startY = down ? metrics.heightPixels * 0.78f : metrics.heightPixels * 0.30f;
        float endY = down ? metrics.heightPixels * 0.28f : metrics.heightPixels * 0.78f;

        Path path = new Path();
        path.moveTo(x, startY);
        path.lineTo(x, endY);

        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(path, 0, 380))
                .build();
        return dispatchGesture(gesture, null, null);
    }
}
