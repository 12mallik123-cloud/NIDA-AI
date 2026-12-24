package com.nida.ai;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Offline NLU: normalizes transcript, detects intents, and extracts useful slots. */
public final class NidaIntentParser {
    private NidaIntentParser() { }

    public static List<NidaIntent> parse(String transcript, String lastApp) {
        String clean = NidaSpeechText.stripWakePhrase(transcript);
        String text = normalize(clean);
        List<NidaIntent> plan = new ArrayList<>();
        if (text.isEmpty()) return plan;

        if (isRepeat(text)) {
            plan.add(new NidaIntent(NidaIntent.Type.REPEAT_LAST));
            return plan;
        }
        if (text.equals("open it") || text.equals("open it again") || text.equals("launch it") || text.equals("go back to it")
                || text.equals("open that again") || text.equals("reopen it")
                || text.equals("open the same app") || text.equals("open last app")
                || text.equals("go back to the last app")) {
            if (lastApp != null && !lastApp.isEmpty()) {
                plan.add(new NidaIntent(NidaIntent.Type.OPEN_APP, lastApp));
            }
            return plan;
        }

        // Split compound requests only when "and" is followed by another action.
        String[] steps = text.split("(?i)\\s+(?:and then|then|after that|and)\\s+"
                + "(?=(?:please )?(?:open|launch|start|switch to|take me to|bring up|go to|"
                + "go back|go home|turn|volume|increase|decrease|mute|unmute|scroll|show|"
                + "set|put|tap|click|press|type|search|read|take|capture|lock|unlock|silence|"
                + "play|pause|resume|skip|next|previous))");

        for (String step : steps) {
            NidaIntent intent = parseOne(step.trim());
            if (intent.type != NidaIntent.Type.UNKNOWN) plan.add(intent);
            else if (plan.isEmpty()) plan.add(intent);
        }
        return plan;
    }

    private static NidaIntent parseOne(String text) {
        text = trimFiller(normalize(text));
        if (text.isEmpty()) return new NidaIntent(NidaIntent.Type.UNKNOWN, text);

        if (isHelp(text)) return new NidaIntent(NidaIntent.Type.HELP);
        if (isRepeat(text)) return new NidaIntent(NidaIntent.Type.REPEAT_LAST);

        // Navigation and accessibility actions.
        if (contains(text, "go back", "press back", "navigate back", "back")) return new NidaIntent(NidaIntent.Type.GO_BACK);
        if (contains(text, "go home", "go to home", "home screen", "open home screen")) return new NidaIntent(NidaIntent.Type.GO_HOME);
        if (contains(text, "recent apps", "open recents", "show recents", "switch apps")) return new NidaIntent(NidaIntent.Type.RECENTS);
        if (contains(text, "show notifications", "open notifications", "notification shade")) return new NidaIntent(NidaIntent.Type.NOTIFICATIONS);
        if (contains(text, "open quick settings", "show quick settings")) return new NidaIntent(NidaIntent.Type.QUICK_SETTINGS);
        if (contains(text, "scroll down", "swipe up", "move down")) return new NidaIntent(NidaIntent.Type.SCROLL_DOWN);
        if (contains(text, "scroll up", "swipe down", "move up")) return new NidaIntent(NidaIntent.Type.SCROLL_UP);

        if (text.startsWith("tap ") || text.startsWith("click ") || text.startsWith("press ")) {
            String target = text.replaceFirst("^(tap|click|press)\\s+", "").trim();
            if (!target.isEmpty()) return new NidaIntent(NidaIntent.Type.TAP_TEXT, target);
        }
        if (text.startsWith("type ") || text.startsWith("enter text ")) {
            String value = text.startsWith("type ")
                    ? text.substring(5).trim() : text.substring(11).trim();
            if (!value.isEmpty()) return new NidaIntent(NidaIntent.Type.TYPE_TEXT, value);
        }
        if (contains(text, "read this screen", "read the screen", "what is on my screen",
                "read what's on the screen", "describe this screen")) {
            return new NidaIntent(NidaIntent.Type.READ_SCREEN);
        }

        if (contains(text, "take screenshot", "take a screenshot", "capture screenshot",
                "screen capture", "screenshot")) return new NidaIntent(NidaIntent.Type.SCREENSHOT);
        if (contains(text, "lock my phone", "lock the phone", "lock phone", "lock my screen",
                "lock screen")) return new NidaIntent(NidaIntent.Type.LOCK_SCREEN);
        if (contains(text, "show power menu", "open power menu", "power menu")) {
            return new NidaIntent(NidaIntent.Type.POWER_MENU);
        }

        // Audio.
        if (contains(text, "maximum volume", "max volume", "volume maximum",
                "volume to maximum", "set volume to maximum", "set the volume to maximum",
                "volume all the way up")) {
            return new NidaIntent(NidaIntent.Type.VOLUME_SET, "", 100);
        }
        if (contains(text, "minimum volume", "min volume", "volume minimum",
                "volume to minimum", "set volume to minimum", "set the volume to minimum",
                "volume all the way down")) {
            return new NidaIntent(NidaIntent.Type.VOLUME_SET, "", 0);
        }
        if (contains(text, "half volume", "volume halfway", "volume at half")) {
            return new NidaIntent(NidaIntent.Type.VOLUME_SET, "", 50);
        }
        Matcher volume = Pattern.compile("(?:(?:set|put|make) )?(?:the )?(?:media )?volume(?: level)?(?: to| at| on)? "
                + "(\\d{1,3}|[a-z]+(?: and)?(?: [a-z]+)*?)(?:\\s*(?:percent|%))?").matcher(text);
        if (volume.matches()) {
            int percent = parseSpokenNumber(volume.group(1));
            if (percent >= 0) return new NidaIntent(NidaIntent.Type.VOLUME_SET, "", clamp(percent, 0, 100));
        }
        if (contains(text, "unmute", "turn sound on", "turn the sound on", "restore sound")) return new NidaIntent(NidaIntent.Type.UNMUTE);
        if (contains(text, "mute", "silence audio", "mute the sound")) return new NidaIntent(NidaIntent.Type.MUTE);
        if (contains(text, "volume up", "turn up volume", "increase volume", "make it louder", "louder", "turn the volume up")) return new NidaIntent(NidaIntent.Type.VOLUME_UP);
        if (contains(text, "volume down", "turn down volume", "decrease volume", "make it quieter", "quieter", "turn the volume down")) return new NidaIntent(NidaIntent.Type.VOLUME_DOWN);

        // Media transport controls. These use Android's standard media-key dispatch.
        if (text.equals("pause") || contains(text, "pause media", "pause music", "pause audio", "pause playback")) {
            return new NidaIntent(NidaIntent.Type.MEDIA_PAUSE);
        }
        if (text.equals("play") || contains(text, "play media", "play music", "resume media", "resume music",
                "resume playback", "continue playback")) {
            return new NidaIntent(NidaIntent.Type.MEDIA_PLAY);
        }
        if (text.equals("next") || contains(text, "next track", "next song", "skip track", "skip song")) {
            return new NidaIntent(NidaIntent.Type.MEDIA_NEXT);
        }
        if (text.equals("previous") || contains(text, "previous track", "previous song", "last track")) {
            return new NidaIntent(NidaIntent.Type.MEDIA_PREVIOUS);
        }

                // System settings.
        if (contains(text, "open wifi settings", "open wi fi settings", "wifi settings", "wi fi settings")) return new NidaIntent(NidaIntent.Type.OPEN_WIFI_SETTINGS);
        if (contains(text, "open bluetooth settings", "bluetooth settings")) return new NidaIntent(NidaIntent.Type.OPEN_BLUETOOTH_SETTINGS);
        if (contains(text, "open display settings", "display settings", "change brightness")) return new NidaIntent(NidaIntent.Type.OPEN_DISPLAY_SETTINGS);
        if (contains(text, "open sound settings", "sound settings")) return new NidaIntent(NidaIntent.Type.OPEN_SOUND_SETTINGS);
        if (contains(text, "open settings", "phone settings", "system settings")) return new NidaIntent(NidaIntent.Type.OPEN_SETTINGS);

        // Time, date and battery.
        if (contains(text, "what time", "current time", "tell me the time", "time now", "what's the time")) return new NidaIntent(NidaIntent.Type.GET_TIME);
        if (contains(text, "what date", "today's date", "what day", "what is today", "date today")) return new NidaIntent(NidaIntent.Type.GET_DATE);
        if (contains(text, "battery", "battery level", "how much battery", "is my phone charging", "charging status")) return new NidaIntent(NidaIntent.Type.GET_BATTERY);

        // Alarm: use Android Clock's public intent; keep the user in control of final save.
        Matcher alarm = Pattern.compile("(?:set|create) (?:an? )?alarm(?: for| at)? (?:at )?"
                + "(\\d{1,2}|[a-z]+(?: [a-z]+){0,2}?)(?::(\\d{2}))?\\s*(am|pm)?")
                .matcher(text);
        if (alarm.find()) {
            int h = parseSpokenNumber(alarm.group(1));
            int m = alarm.group(2) == null ? 0 : Integer.parseInt(alarm.group(2));
            String suffix = alarm.group(3);
            if (suffix != null) {
                if (suffix.equals("pm") && h < 12) h += 12;
                if (suffix.equals("am") && h == 12) h = 0;
            }
            if (h >= 0 && h <= 23 && m >= 0 && m <= 59) {
                return new NidaIntent(NidaIntent.Type.SET_ALARM, "", 0, h, m);
            }
        }

        // Timer and countdown language, including compound spoken numbers.
        if (contains(text, "set timer for half an hour", "timer for half an hour",
                "countdown for half an hour", "set a timer for thirty minutes")) {
            return new NidaIntent(NidaIntent.Type.SET_TIMER, "", 1800);
        }
        Matcher timer = Pattern.compile("(?:set )?(?:a )?(?:timer|countdown)(?: for)? "
                + "(\\d+|[a-z]+(?: [a-z]+){0,4})\\s*(seconds?|secs?|minutes?|mins?|hours?|hrs?)")
                .matcher(text);
        if (timer.find()) {
            int amount = parseSpokenNumber(timer.group(1));
            if (amount < 1) amount = 1;
            String unit = timer.group(2);
            int seconds = unit.startsWith("hour") || unit.startsWith("hr") ? amount * 3600
                    : unit.startsWith("min") ? amount * 60 : amount;
            return new NidaIntent(NidaIntent.Type.SET_TIMER, "", Math.max(1, Math.min(seconds, 86400)));
        }

        // Search.
        if (text.startsWith("search youtube for ") || text.startsWith("search YouTube for ")) {
            return new NidaIntent(NidaIntent.Type.SEARCH_YOUTUBE, text.substring(19).trim());
        }
        if (text.startsWith("search for ") || text.startsWith("google ")
                || text.startsWith("look up ")) {
            String q = text.startsWith("search for ") ? text.substring(11).trim()
                    : text.startsWith("google ") ? text.substring(7).trim()
                    : text.substring(8).trim();
            if (!q.isEmpty()) return new NidaIntent(NidaIntent.Type.SEARCH_WEB, q);
        }

        // "Play YouTube/Spotify" is commonly used to mean opening that app;
        // reserve play/pause media intents for explicit playback wording.
        if (text.startsWith("play ") && !text.equals("play media") && !text.equals("play music")) {
            String target = text.substring(5).trim();
            if (!target.isEmpty()) return new NidaIntent(NidaIntent.Type.OPEN_APP, alias(target));
        }

        // Open an app. Requiring an action verb prevents arbitrary sentences being treated as app names.
        String app = extractAppName(text);
        if (!app.isEmpty()) return new NidaIntent(NidaIntent.Type.OPEN_APP, alias(app));

        return new NidaIntent(NidaIntent.Type.UNKNOWN, text);
    }

    private static String extractAppName(String text) {
        String[] prefixes = {
                "could you please open ", "can you please open ", "would you please open ",
                "could you open ", "can you open ", "would you open ",
                "please open the app ", "please open app ", "please open ",
                "open the application ", "open the app ", "open app ", "open the ", "open ",
                "please launch ", "launch the app ", "launch app ", "launch the ", "launch ",
                "please start ", "start the app ", "start app ", "start the ", "start ",
                "switch over to ", "switch to ", "take me to ", "bring up ", "go to "
        };
        for (String prefix : prefixes) {
            if (text.startsWith(prefix)) {
                return text.substring(prefix.length()).replaceAll("\\s+(please|for me|now|thank you)$", "")
                        .replaceAll("\\s+(application|app)$", "").trim();
            }
        }
        return "";
    }

    private static String alias(String name) {
        String q = normalize(name);
        switch (q) {
            case "yt": case "you tube": case "you toob": case "youtub": return "youtube";
            case "whats app": case "what's app": case "wa": return "whatsapp";
            case "face book": return "facebook";
            case "tick tock": return "tiktok";
            case "insta": return "instagram";
            case "google map": case "maps": return "google maps";
            case "google chrome": return "chrome";
            case "google photos": return "photos";
            case "calculator app": return "calculator";
            default: return q;
        }
    }

    private static boolean isRepeat(String text) {
        return contains(text, "repeat that", "do it again", "repeat last command",
                "repeat that action", "same thing again")
                || text.equals("again");
    }

    private static boolean isHelp(String text) {
        return contains(text, "help", "what can you do", "show commands", "list commands");
    }

    private static String trimFiller(String text) {
        String[] prefixes = {"please ", "can you ", "could you ", "would you "};
        for (String prefix : prefixes) if (text.startsWith(prefix)) return text.substring(prefix.length()).trim();
        return text;
    }

    private static String normalize(String value) {
        return NidaLanguageUnderstanding.normalize(value);
    }

    private static boolean contains(String text, String... phrases) {
        for (String p : phrases) if (text.equals(p) || text.contains(p)) return true;
        return false;
    }

    static int parseSpokenNumber(String raw) {
        if (raw == null) return -1;
        String value = raw.trim().toLowerCase(Locale.US)
                .replaceAll("[^a-z0-9 ]", " ")
                .replaceAll("\\s+", " ").trim();
        if (value.isEmpty()) return -1;
        try { return Integer.parseInt(value); } catch (NumberFormatException ignored) { }

        int total = 0;
        int current = 0;
        for (String part : value.split(" ")) {
            if (part.equals("and")) continue;
            switch (part) {
                case "zero": break;
                case "one": current += 1; break;
                case "two": current += 2; break;
                case "three": current += 3; break;
                case "four": current += 4; break;
                case "five": current += 5; break;
                case "six": current += 6; break;
                case "seven": current += 7; break;
                case "eight": current += 8; break;
                case "nine": current += 9; break;
                case "ten": current += 10; break;
                case "eleven": current += 11; break;
                case "twelve": current += 12; break;
                case "thirteen": current += 13; break;
                case "fourteen": current += 14; break;
                case "fifteen": current += 15; break;
                case "sixteen": current += 16; break;
                case "seventeen": current += 17; break;
                case "eighteen": current += 18; break;
                case "nineteen": current += 19; break;
                case "twenty": current += 20; break;
                case "thirty": current += 30; break;
                case "forty": current += 40; break;
                case "fifty": current += 50; break;
                case "sixty": current += 60; break;
                case "seventy": current += 70; break;
                case "eighty": current += 80; break;
                case "ninety": current += 90; break;
                case "hundred":
                    current = Math.max(1, current) * 100;
                    break;
                case "thousand":
                    total += Math.max(1, current) * 1000;
                    current = 0;
                    break;
                default: return -1;
            }
        }
        long result = (long) total + current;
        return result > Integer.MAX_VALUE ? -1 : (int) result;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
