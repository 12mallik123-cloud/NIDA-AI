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

/** Offline-first command parser. No cloud model or API key is required. */
public final class NidaCommandEngine {
    private NidaCommandEngine() { }

    public static String execute(Context context, String rawInput) {
        String text = normalize(rawInput);
        if (text.isEmpty()) return "I didn't catch that. Tap NIDA and try again.";

        text = removeWakePhrase(text);
        String[] parts = text.split("\\s+(?:and then|then|and)\\s+");
        String result = "";
        int count = Math.min(parts.length, 4);

        for (int i = 0; i < count; i++) {
            result = executeOne(context, clean(parts[i]));
            if (result.startsWith("I couldn't") || result.startsWith("Please enable")) break;
        }
        return result;
    }

    private static String removeWakePhrase(String text) {
        String[] prefixes = {"hey nida ", "hey needa ", "okay nida ", "ok nida ", "nida "};
        for (String prefix : prefixes) {
            if (text.startsWith(prefix)) return text.substring(prefix.length()).trim();
        }
        return text;
    }

    private static String executeOne(Context context, String text) {
        if (text.isEmpty()) return "I didn't catch a command.";

        AudioManager audio = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);

        Matcher volume = Pattern.compile("(?:set )?(?:the )?volume(?: level)?(?: to)? (\\d{1,3}) ?(?:percent|%)")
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
        if (has(text, "volume up", "turn up volume", "increase volume", "make it louder", "louder")) {
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                    AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI);
            return "Volume increased.";
        }
        if (has(text, "volume down", "turn down volume", "decrease volume", "make it quieter", "quieter")) {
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

        if (has(text, "open wifi settings", "open wi fi settings", "wifi settings", "wi fi settings")) {
            return openSettings(context, Settings.ACTION_WIFI_SETTINGS, "Opening Wi-Fi settings.");
        }
        if (has(text, "open bluetooth settings", "bluetooth settings")) {
            return openSettings(context, Settings.ACTION_BLUETOOTH_SETTINGS, "Opening Bluetooth settings.");
        }
        if (has(text, "open display settings", "display settings")) {
            return openSettings(context, Settings.ACTION_DISPLAY_SETTINGS, "Opening display settings.");
        }
        if (has(text, "open sound settings", "sound settings")) {
            return openSettings(context, Settings.ACTION_SOUND_SETTINGS, "Opening sound settings.");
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
        if (appName.isEmpty()) return "Say the app name after the word open.";
        return openInstalledApp(context, appName);
    }

    private static String extractAppName(String text) {
        String value = text;
        String[] prefixes = {
                "please open ", "can you open ", "could you open ",
                "open the app ", "open app ", "open the ", "open ",
                "launch the app ", "launch app ", "launch the ", "launch ",
                "start the app ", "start app ", "start the ", "start ",
                "run the app ", "run app ", "run "
        };
        for (String prefix : prefixes) {
            if (value.startsWith(prefix)) {
                value = value.substring(prefix.length()).trim();
                break;
            }
        }
        value = value.replaceAll("\\s+(please|for me)$", "").trim();
        value = value.replaceAll("\\s+(application|app)$", "").trim();
        if (value.equals("my phone")) return "";
        return alias(value);
    }

    private static String openInstalledApp(Context context, String wanted) {
        Intent launcher = new Intent(Intent.ACTION_MAIN);
        launcher.addCategory(Intent.CATEGORY_LAUNCHER);

        PackageManager pm = context.getPackageManager();
        List<ResolveInfo> apps = pm.queryIntentActivities(launcher, PackageManager.MATCH_DEFAULT_ONLY);
        ResolveInfo best = null;
        int bestScore = 0;

        for (ResolveInfo info : apps) {
            if (info.activityInfo == null) continue;
            String label = normalize(String.valueOf(info.loadLabel(pm)));
            String packageName = info.activityInfo.packageName.toLowerCase(Locale.US);
            String simplePackage = packageName.substring(packageName.lastIndexOf('.') + 1)
                    .replace('_', ' ').replace('-', ' ');

            int score = 0;
            if (label.equals(wanted) || simplePackage.equals(wanted)) score = 100;
            else if (label.startsWith(wanted) || simplePackage.startsWith(wanted)) score = 85;
            else if (label.contains(wanted) || simplePackage.contains(wanted)) score = 75;
            else if (wanted.contains(label) && label.length() >= 3) score = 60;

            if (score > bestScore) {
                bestScore = score;
                best = info;
            }
        }

        if (best == null || bestScore < 60) {
            return "I couldn't find an installed app named " + wanted + ".";
        }

        Intent launch = pm.getLaunchIntentForPackage(best.activityInfo.packageName);
        if (launch == null) return "This app has no launch shortcut.";
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            context.startActivity(launch);
            return "Opening " + String.valueOf(best.loadLabel(pm)) + ".";
        } catch (Exception error) {
            return "I couldn't open " + wanted + ".";
        }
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

    private static String alias(String name) {
        String q = normalize(name);
        if (q.equals("wa") || q.equals("whats app")) return "whatsapp";
        if (q.equals("yt")) return "youtube";
        if (q.equals("google map")) return "google maps";
        if (q.equals("maps")) return "google maps";
        if (q.equals("google chrome")) return "chrome";
        if (q.equals("tik tok")) return "tiktok";
        if (q.equals("photos")) return "gallery";
        if (q.equals("calculator app")) return "calculator";
        return q;
    }

    private static String clean(String value) {
        return value.replace("please ", "").trim();
    }

    private static String normalize(String value) {
        return value == null ? "" : value.toLowerCase(Locale.US)
                .replaceAll("[^a-z0-9% ]", " ")
                .replaceAll("\\s+", " ").trim();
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
}
