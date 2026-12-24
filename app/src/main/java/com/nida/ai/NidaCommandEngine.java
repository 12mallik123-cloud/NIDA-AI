package com.nida.ai;

import android.app.SearchManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.media.AudioManager;
import android.provider.AlarmClock;
import android.provider.Settings;
import android.view.KeyEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * NIDA's action router. Speech text is converted to structured intents first,
 * then each action is executed by a dedicated handler.
 */
public final class NidaCommandEngine {
    private NidaCommandEngine() { }

    public static String execute(Context context, String rawInput) {
        List<NidaIntent> plan = NidaIntentParser.parse(
                rawInput, NidaConversationMemory.lastApp(context));

        if (plan.isEmpty()) {
            return "I didn't catch a command. Try saying: Hey NIDA, open YouTube.";
        }

        if (plan.size() == 1 && plan.get(0).type == NidaIntent.Type.REPEAT_LAST) {
            String previous = NidaConversationMemory.lastCommand(context);
            if (previous.isEmpty()) return "There is no previous command to repeat.";
            return execute(context, previous);
        }

        ArrayList<String> outcomes = new ArrayList<>();
        String lastCommand = "";
        String lastOpenedApp = "";

        for (NidaIntent intent : plan) {
            if (intent.type == NidaIntent.Type.UNKNOWN) {
                outcomes.add(unknownMessage(intent.value));
                continue;
            }

            String result = executeOne(context, intent);
            outcomes.add(result);
            lastCommand = intent.type == NidaIntent.Type.REPEAT_LAST
                    ? lastCommand : describe(intent);

            if (intent.type == NidaIntent.Type.OPEN_APP && !intent.value.isEmpty()) {
                lastOpenedApp = intent.value;
                NidaConversationMemory.rememberApp(context, intent.value);
            }

            if (result.startsWith("I couldn't") || result.startsWith("Please enable")
                    || result.startsWith("I need")) {
                break;
            }
        }

        if (!lastCommand.isEmpty()) {
            NidaConversationMemory.rememberCommand(context, rawInput);
        }

        return String.join(" ", outcomes);
    }

    private static String executeOne(Context context, NidaIntent intent) {
        AudioManager audio = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);

        switch (intent.type) {
            case OPEN_APP:
                return openInstalledApp(context, intent.value);

            case VOLUME_UP:
                audio.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                        AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI);
                return "Volume increased.";

            case VOLUME_DOWN:
                audio.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                        AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI);
                return "Volume decreased.";

            case VOLUME_SET:
                int max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                audio.setStreamVolume(AudioManager.STREAM_MUSIC,
                        Math.round(max * intent.number / 100f), AudioManager.FLAG_SHOW_UI);
                return "Media volume set to " + intent.number + " percent.";


            case MEDIA_PLAY:
                return dispatchMediaKey(audio, KeyEvent.KEYCODE_MEDIA_PLAY, "Sending media play command.");

            case MEDIA_PAUSE:
                return dispatchMediaKey(audio, KeyEvent.KEYCODE_MEDIA_PAUSE, "Sending media pause command.");

            case MEDIA_NEXT:
                return dispatchMediaKey(audio, KeyEvent.KEYCODE_MEDIA_NEXT, "Sending next-track command.");

            case MEDIA_PREVIOUS:
                return dispatchMediaKey(audio, KeyEvent.KEYCODE_MEDIA_PREVIOUS, "Sending previous-track command.");

            case MUTE:
                audio.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                        AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI);
                return "Media sound muted.";

            case UNMUTE:
                audio.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                        AudioManager.ADJUST_UNMUTE, AudioManager.FLAG_SHOW_UI);
                return "Media sound is on.";

            case GO_BACK:
                return access(context, "back", "Going back.");

            case GO_HOME:
                return access(context, "home", "Going home.");

            case RECENTS:
                return access(context, "recents", "Opening recent apps.");

            case NOTIFICATIONS:
                return access(context, "notifications", "Opening notifications.");

            case QUICK_SETTINGS:
                return access(context, "quick_settings", "Opening quick settings.");

            case SCROLL_UP:
                return access(context, "scroll_up", "Scrolling up.");

            case SCROLL_DOWN:
                return access(context, "scroll_down", "Scrolling down.");

            case SCREENSHOT:
                return access(context, "screenshot", "Taking a screenshot.");

            case LOCK_SCREEN:
                return access(context, "lock", "Locking the screen.");

            case POWER_MENU:
                return access(context, "power", "Opening the power menu.");

            case TAP_TEXT:
                return access(context, "tap:" + intent.value,
                        "Tapping " + intent.value + ".");

            case TYPE_TEXT:
                return access(context, "type:" + intent.value,
                        "Typing your text.");

            case READ_SCREEN:
                NidaAccessibilityService accessibility = NidaAccessibilityService.getInstance();
                if (accessibility == null) {
                    return "Please enable NIDA Accessibility to read visible screen text.";
                }
                String screen = accessibility.readVisibleText();
                if (screen.isEmpty()) return "I couldn't find readable text on this screen.";
                return "The screen says: " + screen;

            case OPEN_SETTINGS:
                return openSettings(context, Settings.ACTION_SETTINGS, "Opening Settings.");

            case OPEN_WIFI_SETTINGS:
                return openSettings(context, Settings.ACTION_WIFI_SETTINGS, "Opening Wi-Fi settings.");

            case OPEN_BLUETOOTH_SETTINGS:
                return openSettings(context, Settings.ACTION_BLUETOOTH_SETTINGS, "Opening Bluetooth settings.");

            case OPEN_DISPLAY_SETTINGS:
                return openSettings(context, Settings.ACTION_DISPLAY_SETTINGS, "Opening display settings.");

            case OPEN_SOUND_SETTINGS:
                return openSettings(context, Settings.ACTION_SOUND_SETTINGS, "Opening sound settings.");

            case SET_ALARM:
                return setAlarm(context, intent.hour, intent.minute);

            case SET_TIMER:
                return setTimer(context, intent.number);

            case GET_TIME:
                return "The current time is " + java.text.DateFormat
                        .getTimeInstance(java.text.DateFormat.SHORT).format(new java.util.Date()) + ".";

            case GET_DATE:
                return "Today is " + java.text.DateFormat
                        .getDateInstance(java.text.DateFormat.FULL, Locale.US)
                        .format(new java.util.Date()) + ".";

            case GET_BATTERY:
                android.content.IntentFilter batteryFilter =
                        new android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED);
                android.content.Intent battery = context.registerReceiver(null, batteryFilter);
                if (battery == null) return "I couldn't read the battery status.";
                int level = battery.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1);
                int scale = battery.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100);
                int percent = scale > 0 ? Math.round(level * 100f / scale) : level;
                int status = battery.getIntExtra(android.os.BatteryManager.EXTRA_STATUS, -1);
                boolean charging = status == android.os.BatteryManager.BATTERY_STATUS_CHARGING
                        || status == android.os.BatteryManager.BATTERY_STATUS_FULL;
                return "Battery is at " + percent + " percent. "
                        + (charging ? "The phone is charging." : "The phone is not charging.");

            case SEARCH_WEB:
                return searchWeb(context, intent.value);

            case SEARCH_YOUTUBE:
                return searchYouTube(context, intent.value);

            case HELP:
                return "I can open apps, control volume and media playback, navigate, scroll, read visible text on request, "
                        + "tap or type on screen, set alarms and timers, check battery, and search.";

            case REPEAT_LAST:
                return "There is no previous command to repeat.";

            case UNKNOWN:
            default:
                return unknownMessage(intent.value);
        }
    }

    private static String dispatchMediaKey(AudioManager audio, int keyCode, String message) {
        if (audio == null) return "The media controller is unavailable.";
        try {
            long now = android.os.SystemClock.uptimeMillis();
            audio.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0));
            audio.dispatchMediaKeyEvent(new KeyEvent(now, android.os.SystemClock.uptimeMillis(),
                    KeyEvent.ACTION_UP, keyCode, 0));
            return message;
        } catch (RuntimeException error) {
            return "Android could not send the media control command.";
        }
    }

    private static String openInstalledApp(Context context, String rawName) {
        String wanted = normalizeAppName(rawName);
        if (wanted.isEmpty()) return "I need the app name. For example, open YouTube.";

        Intent launcher = new Intent(Intent.ACTION_MAIN);
        launcher.addCategory(Intent.CATEGORY_LAUNCHER);
        PackageManager pm = context.getPackageManager();
        List<ResolveInfo> apps = pm.queryIntentActivities(
                launcher, PackageManager.MATCH_DEFAULT_ONLY);

        ResolveInfo best = null;
        int bestScore = 0;

        for (ResolveInfo info : apps) {
            if (info.activityInfo == null) continue;

            String label = normalizeAppName(
                    String.valueOf(info.loadLabel(pm)));
            String packageName = info.activityInfo.packageName.toLowerCase(Locale.US);
            String simplePackage = normalizeAppName(
                    packageName.substring(packageName.lastIndexOf('.') + 1)
                            .replace('_', ' ').replace('-', ' '));

            int score = Math.max(scoreName(wanted, label),
                    scoreName(wanted, simplePackage));
            if (score > bestScore) {
                bestScore = score;
                best = info;
            }
        }

        if (best == null || bestScore < 60) {
            return "I couldn't find an installed app matching " + rawName + ".";
        }

        Intent launch = pm.getLaunchIntentForPackage(best.activityInfo.packageName);
        if (launch == null) return "Android found the app, but it has no launch shortcut.";

        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            context.startActivity(launch);
            return "Opening " + String.valueOf(best.loadLabel(pm)) + ".";
        } catch (Exception error) {
            return "Android couldn't open " + rawName + ".";
        }
    }

    private static String normalizeAppName(String input) {
        String name = NidaSpeechText.normalize(input)
                .toLowerCase(Locale.US).trim();
        switch (name) {
            case "you tube":
            case "you toob":
            case "youtub":
            case "yt":
                return "youtube";
            case "what s app":
            case "what's app":
            case "wa":
                return "whatsapp";
            case "face book":
                return "facebook";
            case "tick tock":
                return "tiktok";
            case "insta":
                return "instagram";
            case "google chrome":
                return "chrome";
            case "google map":
            case "maps":
                return "google maps";
            default:
                return name;
        }
    }

    private static int scoreName(String wanted, String candidate) {
        if (wanted.equals(candidate)) return 100;
        if (candidate.startsWith(wanted) || wanted.startsWith(candidate)) return 86;
        if (candidate.contains(wanted) || wanted.contains(candidate)) return 76;
        int distance = levenshtein(wanted, candidate);
        int length = Math.max(wanted.length(), candidate.length());
        if (length >= 4 && distance <= 1) return 72;
        if (length >= 7 && distance <= 2) return 62;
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

    private static String access(Context context, String action, String result) {
        NidaAccessibilityService service = NidaAccessibilityService.getInstance();
        if (service == null) {
            return "Please enable NIDA Accessibility in Android Settings for this action.";
        }
        boolean success = action.startsWith("tap:") || action.startsWith("type:")
                ? service.perform(action)
                : service.perform(action);
        return success ? result : "I couldn't complete that screen action. Make sure the target is visible.";
    }

    private static String openSettings(Context context, String action, String result) {
        try {
            Intent intent = new Intent(action);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
            return result;
        } catch (Exception error) {
            return "I couldn't open that Settings page.";
        }
    }

    private static String setAlarm(Context context, int hour, int minute) {
        if (hour < 0 || hour > 23 || minute < 0 || minute > 59) {
            return "Please say a valid alarm time, such as 7:30 AM.";
        }
        try {
            Intent intent = new Intent(AlarmClock.ACTION_SET_ALARM);
            intent.putExtra(AlarmClock.EXTRA_HOUR, hour);
            intent.putExtra(AlarmClock.EXTRA_MINUTES, minute);
            intent.putExtra(AlarmClock.EXTRA_MESSAGE, "NIDA alarm");
            intent.putExtra(AlarmClock.EXTRA_SKIP_UI, false);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
            return "I opened the alarm screen for " + String.format(Locale.US,
                    "%02d:%02d", hour, minute) + ". Review and save it there.";
        } catch (Exception error) {
            return "I couldn't open the Clock app to set the alarm.";
        }
    }

    private static String setTimer(Context context, int seconds) {
        try {
            Intent intent = new Intent(AlarmClock.ACTION_SET_TIMER);
            intent.putExtra(AlarmClock.EXTRA_LENGTH, seconds);
            intent.putExtra(AlarmClock.EXTRA_MESSAGE, "NIDA timer");
            intent.putExtra(AlarmClock.EXTRA_SKIP_UI, false);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
            return "I opened the timer for " + seconds + " seconds. Review and start it there.";
        } catch (Exception error) {
            return "I couldn't open the Clock app to set the timer.";
        }
    }

    private static String searchWeb(Context context, String query) {
        try {
            Intent intent = new Intent(Intent.ACTION_WEB_SEARCH);
            intent.putExtra(SearchManager.QUERY, query);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
            return "Searching the web for " + query + ".";
        } catch (Exception error) {
            return "I couldn't open web search.";
        }
    }

    private static String searchYouTube(Context context, String query) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW,
                    android.net.Uri.parse("https://www.youtube.com/results?search_query="
                            + android.net.Uri.encode(query)));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
            return "Searching YouTube for " + query + ".";
        } catch (Exception error) {
            return "I couldn't open YouTube search.";
        }
    }

    private static String describe(NidaIntent intent) {
        return intent.type.name() + " " + intent.value;
    }

    private static String unknownMessage(String text) {
        if (text == null || text.trim().isEmpty()) {
            return "I didn't understand. Try: open YouTube, volume up, or go back.";
        }
        return "I heard " + text + ", but I don't know how to perform that yet. "
                + "Try saying help to hear available commands.";
    }
}
