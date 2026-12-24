package com.nida.ai;

import android.app.SearchManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.media.AudioManager;
import android.provider.Settings;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Deterministic, offline-first intent parser for common English phone commands. */
public final class NidaCommandEngine {
    private NidaCommandEngine() { }

    public static String execute(Context context, String input) {
        String text = normalize(input);
        if (text.isEmpty()) return "I did not hear a command.";
        String[] sequence = text.split("\\s+(?:and then|then)\\s+");
        int count = Math.min(sequence.length, 3);
        String result = "";
        for (int i = 0; i < count; i++) {
            result = executeOne(context, clean(sequence[i]));
            if (result.startsWith("I could not") || result.startsWith("Enable NIDA")) break;
        }
        return result;
    }

    private static String executeOne(Context context, String text) {
        if (text.isEmpty()) return "I did not hear a command.";
        AudioManager audio = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);

        Matcher volume = Pattern.compile("(?:set )?volume(?: to)? (\\d{1,3}) percent").matcher(text);
        if (volume.matches()) {
            int percent = Math.max(0, Math.min(100, Integer.parseInt(volume.group(1))));
            int max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            audio.setStreamVolume(AudioManager.STREAM_MUSIC,
                    Math.round(max * percent / 100f), AudioManager.FLAG_SHOW_UI);
            return "Volume set to " + percent + " percent.";
        }
        if (contains(text, "unmute", "turn sound on", "restore sound")) {
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                    AudioManager.ADJUST_UNMUTE, AudioManager.FLAG_SHOW_UI);
            return "Media unmuted.";
        }
        if (contains(text, "mute", "mute volume", "silence audio")) {
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                    AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI);
            return "Media muted.";
        }
        if (contains(text, "volume up", "turn up volume", "increase volume", "louder")) {
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                    AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI);
            return "Volume increased.";
        }
        if (contains(text, "volume down", "turn down volume", "decrease volume", "quieter")) {
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                    AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI);
            return "Volume decreased.";
        }

        if (contains(text, "go back", "press back", "back")) {
            return accessibility("back", "Went back.");
        }
        if (contains(text, "go home", "home screen", "go to home")) {
            return accessibility("home", "Opened the home screen.");
        }
        if (contains(text, "recent apps", "open recents", "show recents")) {
            return accessibility("recents", "Opened recent apps.");
        }
        if (contains(text, "show notifications", "open notifications", "notification shade")) {
            return accessibility("notifications", "Opened notifications.");
        }
        if (contains(text, "scroll down", "swipe up")) {
            return accessibility("scroll_down", "Scrolled down.");
        }
        if (contains(text, "scroll up", "swipe down")) {
            return accessibility("scroll_up", "Scrolled up.");
        }
        if (contains(text, "lock phone", "lock screen")) {
            return accessibility("lock", "Locked the phone.");
        }
        if (contains(text, "take screenshot", "capture screen", "screen shot")) {
            return accessibility("screenshot", "Requested a screenshot.");
        }

        if (contains(text, "open wifi settings", "open wi fi settings", "wifi settings")) {
            return openSettings(context, Settings.ACTION_WIFI_SETTINGS, "Opened Wi-Fi settings.");
        }
        if (contains(text, "open bluetooth settings", "bluetooth settings")) {
            return openSettings(context, Settings.ACTION_BLUETOOTH_SETTINGS,
                    "Opened Bluetooth settings.");
        }
        if (contains(text, "open settings", "phone settings", "system settings")) {
            return openSettings(context, Settings.ACTION_SETTINGS, "Opened Settings.");
        }

        if (text.startsWith("search for ")) {
            String query = text.substring("search for ".length()).trim();
            if (query.isEmpty()) return "Tell me what to search for.";
            Intent search = new Intent(Intent.ACTION_WEB_SEARCH);
            search.putExtra(SearchManager.QUERY, query);
            search.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try {
                context.startActivity(search);
                return "Searching the web for " + query + ".";
            } catch (Exception error) {
                return "I could not open web search.";
            }
        }

        String appName = text;
        String[] prefixes = {"please open ", "open ", "launch ", "start ", "run "};
        for (String prefix : prefixes) {
            if (appName.startsWith(prefix)) {
                appName = appName.substring(prefix.length()).trim();
                break;
            }
        }
        if (appName.isEmpty()) return "Say the app name after open.";

        Intent launcher = new Intent(Intent.ACTION_MAIN);
        launcher.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> apps = context.getPackageManager()
                .queryIntentActivities(launcher, PackageManager.MATCH_DEFAULT_ONLY);

        String wanted = alias(appName);
        ResolveInfo best = null;
        int bestScore = 0;
        for (ResolveInfo info : apps) {
            if (info.activityInfo == null) continue;
            String label = normalize(String.valueOf(info.loadLabel(context.getPackageManager())));
            String pkg = info.activityInfo.packageName.toLowerCase(Locale.US);
            int score = 0;
            if (label.equals(wanted) || pkg.equals(wanted)) score = 100;
            else if (label.contains(wanted) || pkg.contains(wanted)) score = 80;
            else if (wanted.contains(label) && label.length() > 2) score = 60;
            if (score > bestScore) {
                bestScore = score;
                best = info;
            }
        }

        if (best != null && bestScore >= 60) {
            Intent open = context.getPackageManager()
                    .getLaunchIntentForPackage(best.activityInfo.packageName);
            if (open != null) {
                open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                try {
                    context.startActivity(open);
                    return "Opening " + String.valueOf(best.loadLabel(context.getPackageManager())) + ".";
                } catch (Exception error) {
                    return "I could not open " + appName + ".";
                }
            }
        }
        return "I could not find an app called " + appName + ".";
    }

    private static String accessibility(String action, String success) {
        NidaAccessibilityService service = NidaAccessibilityService.getInstance();
        if (service == null) {
            return "Enable NIDA Accessibility control in Android Settings first.";
        }
        return service.perform(action) ? success : "Android did not allow that system action.";
    }

    private static String openSettings(Context context, String action, String success) {
        try {
            Intent intent = new Intent(action);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
            return success;
        } catch (Exception error) {
            return "I could not open that settings page.";
        }
    }

    private static String alias(String name) {
        String q = normalize(name);
        if (q.equals("whatsapp")) return "whatsapp";
        if (q.equals("youtube")) return "youtube";
        if (q.equals("google maps") || q.equals("maps")) return "maps";
        if (q.equals("chrome") || q.equals("google chrome")) return "chrome";
        if (q.equals("instagram")) return "instagram";
        if (q.equals("facebook")) return "facebook";
        if (q.equals("telegram")) return "telegram";
        if (q.equals("tiktok") || q.equals("tik tok")) return "tiktok";
        if (q.equals("camera")) return "camera";
        if (q.equals("gallery") || q.equals("photos")) return "photos";
        if (q.equals("calculator")) return "calculator";
        return q;
    }

    private static String clean(String value) {
        return value.replace("please ", "").trim();
    }

    private static String normalize(String value) {
        return value == null ? "" : value.toLowerCase(Locale.US)
                .replaceAll("[^a-z0-9 ]", " ")
                .replaceAll("\\s+", " ").trim();
    }

    private static boolean contains(String text, String... phrases) {
        for (String phrase : phrases) {
            if (text.equals(phrase) || text.contains(phrase)) return true;
        }
        return false;
    }
}
