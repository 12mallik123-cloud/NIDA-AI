package com.nida.ai;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.os.Build;
import android.os.Bundle;
import android.util.DisplayMetrics;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Explicit user-enabled bridge for phone navigation and visible UI actions.
 * Screen nodes are inspected only when the user asks NIDA to read, tap or type.
 * No screen content is collected continuously or sent to a remote server.
 */
public class NidaAccessibilityService extends AccessibilityService {
    private static volatile NidaAccessibilityService instance;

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
        // Intentionally do not collect event text or screen hierarchy in the background.
    }

    @Override
    public void onInterrupt() { }

    @Override
    public void onDestroy() {
        if (instance == this) instance = null;
        super.onDestroy();
    }

    public boolean perform(String action) {
        if (action == null) return false;

        if (action.startsWith("tap:")) {
            return tapVisibleText(action.substring(4));
        }
        if (action.startsWith("type:")) {
            return typeIntoFocusedField(action.substring(5));
        }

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

    /** Read a small amount of visible, non-password UI text only on explicit request. */
    public String readVisibleText() {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return "";
        try {
            ArrayList<String> pieces = new ArrayList<>();
            collectVisibleText(root, pieces, 0);
            StringBuilder out = new StringBuilder();
            for (String piece : pieces) {
                if (out.length() + piece.length() > 1200) break;
                if (out.length() > 0) out.append(". ");
                out.append(piece);
            }
            return out.toString();
        } finally {
            root.recycle();
        }
    }

    private void collectVisibleText(AccessibilityNodeInfo node,
                                    List<String> out, int depth) {
        if (node == null || depth > 22 || out.size() >= 45) return;
        if (node.isVisibleToUser() && !node.isPassword()) {
            CharSequence text = node.getText();
            if (text == null || text.length() == 0) text = node.getContentDescription();
            if (text != null) {
                String value = text.toString().trim().replaceAll("\\s+", " ");
                if (!value.isEmpty() && value.length() < 220 && !out.contains(value)) {
                    out.add(value);
                }
            }
        }
        for (int i = 0; i < node.getChildCount() && out.size() < 45; i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            if (child != null) {
                collectVisibleText(child, out, depth + 1);
                child.recycle();
            }
        }
    }

    private boolean tapVisibleText(String spokenTarget) {
        String target = normalize(spokenTarget);
        if (target.isEmpty()) return false;

        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return false;
        try {
            AccessibilityNodeInfo match = findNode(root, target, 0);
            if (match == null) return false;

            try {
                AccessibilityNodeInfo clickNode = match;
                while (clickNode != null && !clickNode.isClickable()) {
                    AccessibilityNodeInfo parent = clickNode.getParent();
                    if (clickNode != match) clickNode.recycle();
                    clickNode = parent;
                }
                if (clickNode == null) return false;
                try {
                    return clickNode.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                } finally {
                    if (clickNode != match) clickNode.recycle();
                }
            } finally {
                match.recycle();
            }
        } finally {
            root.recycle();
        }
    }

    private AccessibilityNodeInfo findNode(AccessibilityNodeInfo node,
                                            String target, int depth) {
        if (node == null || depth > 22) return null;

        if (node.isVisibleToUser() && !node.isPassword()) {
            CharSequence label = node.getText();
            if (label == null || label.length() == 0) label = node.getContentDescription();
            if (label != null) {
                String value = normalize(label.toString());
                if (value.equals(target) || value.contains(target)) {
                    return AccessibilityNodeInfo.obtain(node);
                }
            }
        }

        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            if (child == null) continue;
            AccessibilityNodeInfo result = findNode(child, target, depth + 1);
            child.recycle();
            if (result != null) return result;
        }
        return null;
    }

    private boolean typeIntoFocusedField(String value) {
        if (value == null || value.isEmpty()) return false;
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return false;
        try {
            AccessibilityNodeInfo focused = root.findFocus(
                    AccessibilityNodeInfo.FOCUS_INPUT);
            if (focused == null) return false;
            try {
                if (!focused.isEditable()) return false;
                Bundle args = new Bundle();
                args.putCharSequence(
                        AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value);
                return focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args);
            } finally {
                focused.recycle();
            }
        } finally {
            root.recycle();
        }
    }

    private String normalize(String value) {
        return value == null ? "" : value.toLowerCase(Locale.US)
                .replaceAll("[^a-z0-9 ]", " ")
                .replaceAll("\\s+", " ").trim();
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
