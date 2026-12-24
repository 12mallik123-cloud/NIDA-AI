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
                "okay nina", "hi need a", "hey nido", "hey nida",
                "hello nido", "hello needa", "okay needa", "hey needah",
                "hi needah", "hey nina", "yo nida"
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
                "raise the volume", "lower the volume", "turn up the sound", "turn down the sound",
                "make it louder", "make it quieter", "mute", "unmute", "silence the phone",
                "set volume to forty percent", "volume to fifty percent",
                "set volume to thirty percent", "set volume to twenty percent",
                "set volume to sixty percent", "set volume to eighty percent",
                "set volume to one hundred percent", "set volume to fifty five percent",
                "maximum volume", "minimum volume", "half volume", "volume halfway",
                "play media", "pause media", "play music", "pause music", "resume playback",
                "start playing music", "stop music", "start music", "pause playback",
                "next track", "next song", "previous track", "previous song", "skip this song",
                "go back", "go back one screen", "go home", "return home", "take me home",
                "show recent apps", "show recent applications", "open app switcher",
                "show notifications", "show notification panel", "pull down notifications",
                "open quick settings", "scroll down", "scroll up", "scroll to the bottom",
                "scroll to the top", "read this screen", "read the screen", "what is on my screen",
                "take a screenshot", "take screenshot", "capture screenshot", "capture my screen",
                "lock my phone", "lock the phone", "lock screen",
                "show power menu", "open power menu",
                "tap search", "tap back", "type [unk]", "search for [unk]",
                "search the web for [unk]", "look for [unk]", "find me [unk]",
                "search youtube for [unk]", "set alarm for seven am",
                "set timer for ten minutes", "set timer for five minutes",
                "set timer for fifteen minutes", "set a timer for one minute",
                "set a timer for half an hour", "countdown for ten seconds",
                "what time is it", "what is the date", "what is my battery level",
                "check my battery", "help", "repeat that", "do it again", "stop listening"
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
