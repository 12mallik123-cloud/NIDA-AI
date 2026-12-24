package com.nida.ai;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;

import org.json.JSONArray;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Runtime Vosk phrase grammar built from supported commands and installed app labels.
 * The [unk] token leaves a fallback route for free-form search and typing commands.
 */
public final class NidaSpeechGrammar {
    private NidaSpeechGrammar() { }

    public static String build(Context context) {
        Set<String> phrases = new LinkedHashSet<>();

        String[] wake = {
                "hey nida", "hi nida", "hello nida", "hey nido", "hi nido",
                "hey needa", "hey need a", "okay nida", "ok nida", "hey nina",
                "okay nina", "hi need a", "hey nido", "hey nida"
        };
        for (String phrase : wake) {
            add(phrases, phrase);
            add(phrases, phrase + " [unk]");
        }

        String[] commonCommands = {
                "open youtube", "open whatsapp", "open chrome", "open google maps",
                "open instagram", "open facebook", "open tiktok", "open settings",
                "open camera", "open gallery", "open calculator",
                "volume up", "volume down", "turn the volume up", "turn the volume down",
                "mute", "unmute", "set volume to forty percent", "volume to fifty percent",
                "set volume to thirty percent", "set volume to twenty percent",
                "set volume to sixty percent", "set volume to eighty percent",
                "set volume to one hundred percent",
                "go back", "go home", "show recent apps", "show notifications",
                "open quick settings", "scroll down", "scroll up",
                "read this screen", "read the screen", "what is on my screen",
                "take a screenshot", "take screenshot", "capture screenshot",
                "lock my phone", "lock the phone", "lock screen",
                "show power menu", "open power menu",
                "tap search", "tap back", "type [unk]", "search for [unk]",
                "search youtube for [unk]", "set alarm for seven am",
                "set timer for ten minutes", "set timer for five minutes",
                "set timer for fifteen minutes", "set a timer for one minute",
                "what time is it", "what is the date",
                "what is my battery level", "help", "repeat that", "stop listening"
        };

        for (String phrase : commonCommands) {
            add(phrases, phrase);
            for (String wakePhrase : wake) {
                add(phrases, wakePhrase + " " + phrase);
            }
        }

        // Bias app recognition towards the actual installed launcher labels.
        Intent launcher = new Intent(Intent.ACTION_MAIN);
        launcher.addCategory(Intent.CATEGORY_LAUNCHER);
        PackageManager pm = context.getPackageManager();
        List<ResolveInfo> installed = pm.queryIntentActivities(
                launcher, PackageManager.MATCH_DEFAULT_ONLY);

        int addedApps = 0;
        for (ResolveInfo info : installed) {
            if (info.activityInfo == null || addedApps >= 90) continue;
            String label = String.valueOf(info.loadLabel(pm)).toLowerCase(Locale.US)
                    .replaceAll("[^a-z0-9 ]", " ")
                    .replaceAll("\\s+", " ").trim();
            if (label.isEmpty() || label.length() > 35) continue;
            add(phrases, "open " + label);
            add(phrases, "launch " + label);
            add(phrases, "start " + label);
            add(phrases, "take me to " + label);
            add(phrases, "bring up " + label);
            add(phrases, "hey nida open " + label);
            add(phrases, "hi nido open " + label);
            addedApps++;
        }

        JSONArray json = new JSONArray();
        for (String phrase : phrases) json.put(phrase);
        return json.toString();
    }

    private static void add(Set<String> set, String phrase) {
        if (phrase != null && !phrase.trim().isEmpty()) set.add(phrase.trim());
    }
}
