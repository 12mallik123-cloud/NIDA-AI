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

/**
 * Offline-first command interpreter.
 *
 * It deliberately separates wake-word cleanup, intent detection, app-name
 * normalization, and execution. Unknown sentences are never treated as app names.
 */
public final class NidaCommandEngine {
    private NidaCommandEngine() { }

    public static String execute(Context context, String rawInput) {
        String text = NidaSpeechText.stripWakePhrase(rawInput);
        text = normalizeCommand(text);
        if (text.isEmpty()) {
            return "I heard the NIDA wake phrase, but no command followed. Try: open YouTube.";
        }

        String[] parts = text.split("\\s+(?:and then|then|and)\\s+");
        String result = "";
        int count = Math.min(parts.length, 4);

        for (int i = 0; i < count; i++) {
            result = executeOne(context, clean(parts[i]));
            if (result.startsWith("I couldn't") || result.startsWith("Please enable")) break;
        }
        return result;
    }

    private static String executeOne(Context context, String text) {
        if (text.isEmpty()) return "I didn't hear the command. Please say it again.";

        AudioManager audio = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);

        Matcher volume = Pattern.compile(
                "(?:set )?(?:the )?volume(?: level)?(?: to)? (\\d{1,3}) ?(?:percent|%)")
                .matcher(text);
        if (volume.matches()) {
            int percent = Math.max(0, Math.min(100, Integer.parseInt(volume.group(1))));
            int max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            audio.setStreamVolume(AudioManager.STREAM_MUSIC,
                    Math.round(max * percent / 100f), AudioManager.FLAG_SHOW_UI);
            return "Media volume set to " + percent + " percent.";
        }

        if (has(text, "unmute", "turn the sound on", "turn sound on", "restore sound")) {
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                    AudioManager.ADJUST_UNMUTE, AudioManager.FLAG_SHOW_UI);
            return "Media sound is on.";
        }
        if (has(text, "mute", "mute the sound", "silence audio")) {
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                    AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI);
            return "Media sound muted.";
        }
        if (has(text, "volume up", "turn up volume", "increase volume",
                "make it louder", "louder", "turn the volume up")) {
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                    AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI);
            return "Volume increased.";
        }
        if (has(text, "volume down", "turn down volume", "decrease volume",
                "make it quieter", "quieter", "turn the volume down")) {
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                    AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI);
            return "Volume decreased.";
        }

        if (has(text, "go back", "press back", "navigate back", "back")) {
            return accessibility("back", "Going back.");
        }
        if (has(text, "go home", "go to home", "home screen", "open home screen")) {
            return accessibility("home", "Going home.");
        }
        if (has(text, "recent apps", "open recents", "show recents", "switch apps")) {
            return accessibility("recents", "Opening recent apps.");
        }
        if (has(text, "show notifications", "open notifications", "notification shade")) {
            return accessibility("notifications", "Opening notifications.");
        }
        if (has(text, "open quick settings", "show quick settings")) {
            return accessibility("quick_settings", "Opening quick settings.");
        }
        if (has(text, "scroll down", "swipe up", "move down")) {
            return accessibility("scroll_down", "Scrolling down.");
        }
        if (has(text, "scroll up", "swipe down", "move up")) {
            return accessibility("scroll_up", "Scrolling up.");
        }
        if (has(text, "lock phone", "lock my phone", "lock screen")) {
            return accessibility("lock", "Locking the phone.");
        }
        if (has(text, "take screenshot", "capture screen", "screen shot")) {
            return accessibility("screenshot", "Taking a screenshot.");
        }
        if (has(text, "show power menu", "open power menu")) {
            return accessibility("power", "Opening the power menu.");
        }

        if (has(text, "open wifi settings", "open wi fi settings",
                "wifi settings", "wi fi settings")) {
            return openSettings(context, Settings.ACTION_WIFI_SETTINGS, "Opening Wi-Fi settings.");
        }
        if (has(text, "open bluetooth settings", "bluetooth settings")) {
            return openSettings(context, Settings.ACTION_BLUETOOTH_SETTINGS,
                    "Opening Bluetooth settings.");
        }
        if (has(text, "open display settings", "display settings")) {
            return openSettings(context, Settings.ACTION_DISPLAY_SETTINGS,
                    "Opening display settings.");
        }
        if (has(text, "open sound settings", "sound settings")) {
            return openSettings(context, Settings.ACTION_SOUND_SETTINGS,
                    "Opening sound settings.");
        }
        if (has(text, "open settings", "phone settings", "system settings")) {
            return openSettings(context, Settings.ACTION_SETTINGS, "Opening Settings.");
        }

        if (text.startsWith("search for ") || text.startsWith("google ")) {
            String query = text.startsWith("search for ")
                    ? text.substring("search for ".length()).trim()
                    : text.substring("google ".length()).trim();
            if (query.isEmpty()) return "Tell me what to search for.";
            Intent search = new Intent(Intent.ACTION_WEB_SEARCH);
            search.putExtra(SearchManager.QUERY, query);
            search.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try {
                context.startActivity(search);
                return "Searching for " + query + ".";
            } catch (Exception error) {
                return "I couldn't open web search.";
            }
        }

        String appName = extractAppName(text);
        if (appName.isEmpty()) {
            return "I heard: “" + text + "”. I don't recognize that command yet. "
                    + "Try: open YouTube, volume up, or go back.";
        }
        return openInstalledApp(context, appName);
    }

    private static String extractAppName(String text) {
        String value = text;
        String[] prefixes = {
                "could you please open ", "can you please open ", "would you please open ",
                "could you open ", "can you open ", "would you open ",
                "please open the app ", "please open app ", "please open ",
                "open the application ", "open the app ", "open app ", "open the ",
                "open ", "please launch ", "launch the application ", "launch the app ",
                "launch app ", "launch the ", "launch ",
                "please start ", "start the application ", "start the app ",
                "start app ", "start the ", "start ",
                "switch to ", "go to ", "show me ", "show "
        };

        boolean foundAction = false;
        for (String prefix : prefixes) {
            if (value.startsWith(prefix)) {
                value = value.substring(prefix.length()).trim();
                foundAction = true;
                break;
            }
        }
        if (!foundAction) return "";

        value = value.replaceAll("\\s+(please|for me|now|thank you)$", "").trim();
        value = value.replaceAll("\\s+(application|app)$", "").trim();
        if (value.startsWith("the ")) value = value.substring(4).trim();
        return alias(value);
    }

    private static String openInstalledApp(Context context, String wanted) {
        Intent launcher = new Intent(Intent.ACTION_MAIN);
        launcher.addCategory(Intent.CATEGORY_LAUNCHER);

        PackageManager pm = context.getPackageManager();
        List<ResolveInfo> apps = pm.queryIntentActivities(
                launcher, PackageManager.MATCH_DEFAULT_ONLY);

        ResolveInfo best = null;
        int bestScore = 0;

        for (ResolveInfo info : apps) {
            if (info.activityInfo == null) continue;
            String label = normalizeApp(String.valueOf(info.loadLabel(pm)));
            String packageName = info.activityInfo.packageName.toLowerCase(Locale.US);
            String simplePackage = normalizeApp(
                    packageName.substring(packageName.lastIndexOf('.') + 1)
                            .replace('_', ' ').replace('-', ' '));

            int score = scoreName(wanted, label);
            score = Math.max(score, scoreName(wanted, simplePackage));
            if (score > bestScore) {
                bestScore = score;
                best = info;
            }
        }

        if (best == null || bestScore < 60) {
            return "I couldn't match an installed app to “" + wanted
                    + "”. Check the app name shown on your phone.";
        }

        Intent launch = pm.getLaunchIntentForPackage(best.activityInfo.packageName);
        if (launch == null) return "Android found the app, but it has no launch shortcut.";
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            context.startActivity(launch);
            return "Opening " + String.valueOf(best.loadLabel(pm)) + ".";
        } catch (Exception error) {
            return "Android couldn't open " + wanted + ".";
        }
    }

    private static int scoreName(String wanted, String candidate) {
        if (wanted.equals(candidate)) return 100;
        if (candidate.startsWith(wanted) || wanted.startsWith(candidate)) return 86;
        if (candidate.contains(wanted) || wanted.contains(candidate)) return 76;

        int distance = levenshtein(wanted, candidate);
        int maxLength = Math.max(wanted.length(), candidate.length());
        if (maxLength >= 4 && distance <= 1) return 72;
        if (maxLength >= 7 && distance <= 2) return 62;
        return 0;
    }

    private static int levenshtein(String a, String b) {
        int[][] d = new int[a.length() + 1][b.length() + 1];
        for (int i = 0; i <= a.length(); i++) d[i][0] = i;
        for (int j = 0; j <= b.length(); j++) d[0][j] = j;
        for (int i = 1; i <= a.length(); i++) {
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                d[i][j] = Math.min(Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1),
                        d[i - 1][j - 1] + cost);
            }
        }
        return d[a.length()][b.length()];
    }

    private static int levenshtein(String a, String b, boolean ignored) {
        return levenshtein(a, b);
    }

    private static String normalizeApp(String value) {
        return NidaSpeechText.normalize(value).trim();
    }

    private static String alias(String name) {
        String q = normalizeApp(name);
        switch (q) {
            case "wa":
            case "what app":
            case "whats app":
                return "whatsapp";
            case "yt":
            case "you tube":
            case "you toob":
                return "youtube";
            case "google map":
            case "maps":
                return "google maps";
            case "google chrome":
                return "chrome";
            case "tik tok":
            case "tick tock":
                return "tiktok";
            case "face book":
                return "facebook";
            case "insta":
                return "instagram";
            case "photos":
                return "gallery";
            case "calculator app":
                return "calculator";
            default:
                return q;
        }
    }

    private static String clean(String value) {
        return value.replace("please ", "").trim();
    }

    private static String normalizeCommand(String value) {
        String normalized = NidaSpeechText.normalize(value);
        // Trim conversational filler only at the beginning, not inside an app name.
        String[] fillers = {"please ", "can you ", "could you ", "would you "};
        for (String filler : fillers) {
            if (normalized.startsWith(filler)) {
                normalized = normalized.substring(filler.length()).trim();
                break;
            }
        }
        return normalized;
    }

    private static boolean has(String text, String... phrases) {
        for (String phrase : phrases) {
            if (text.equals(phrase) || text.startsWith(phrase + " ")
                    || text.endsWith(" " + phrase) || text.contains(" " + phrase + " ")) {
                return true;
            }
        }
        return false;
    }

    private static String accessibility(String action, String success) {
        NidaAccessibilityService service = NidaAccessibilityService.getInstance();
        if (service == null) {
            return "Please enable NIDA Accessibility in Android Settings for this action.";
        }
        return service.perform(action) ? success : "Android blocked that system action.";
    }

    private static String openSettings(Context context, String action, String success) {
        try {
            Intent intent = new Intent(action);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
            return success;
        } catch (Exception error) {
            return "I couldn't open that Settings page.";
        }
    }
}
