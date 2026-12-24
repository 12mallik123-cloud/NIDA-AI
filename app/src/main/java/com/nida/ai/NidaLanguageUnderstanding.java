package com.nida.ai;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Lightweight offline language front-end for NIDA.
 *
 * It expands common spoken variants into stable command vocabulary before
 * intent parsing. It deliberately does not infer an action from arbitrary
 * nouns: action phrases remain explicit so accidental activations are limited.
 */
public final class NidaLanguageUnderstanding {
    private NidaLanguageUnderstanding() { }

    public static String normalize(String input) {
        String text = NidaSpeechText.normalize(input == null ? "" : input)
                .toLowerCase(Locale.US)
                .replace("what s app", "whatsapp")
                .replace("you tube", "youtube")
                .replace("you toob", "youtube")
                .replace("face book", "facebook")
                .replace("tick tock", "tiktok")
                .replaceAll("\\s+", " ")
                .trim();
        if (text.isEmpty()) return text;

        // Remove a leading courtesy phrase before matching command synonyms.
        String[] leadingFillers = {
                "could you please ", "can you please ", "would you please ",
                "could you ", "can you ", "would you ", "please ", "kindly ",
                "hey can you ", "i want you to "
        };
        for (String filler : leadingFillers) {
            if (text.startsWith(filler)) {
                text = text.substring(filler.length()).trim();
                break;
            }
        }

        // Normalize compound words that ASR commonly splits or misspells.
        text = text.replaceAll("\\bwi fi\\b", "wifi")
                .replaceAll("\\bblue tooth\\b", "bluetooth")
                .replaceAll("\\bquick setting\\b", "quick settings")
                .replaceAll("\\bnotification shade\\b", "notifications")
                .replaceAll("\\brecent application\\b", "recent apps")
                .replaceAll("\\bapp switcher\\b", "recent apps");

        // Navigation variants.
        text = replace(text, "take me home|go to the home screen|return to home|return home|back to home|go back home",
                "go home");
        text = replace(text, "go back one screen|return to previous screen|previous screen|go to previous page|back one page",
                "go back");
        text = replace(text, "show the recent apps|show recent applications|show running apps|open app switcher|switch applications",
                "show recent apps");
        text = replace(text, "pull down notifications|open notification panel|show notification panel|show my notifications",
                "show notifications");
        text = replace(text, "pull down quick settings|show the quick settings panel|open quick panel",
                "open quick settings");
        text = replace(text, "scroll to the bottom|go to the bottom|move to the bottom|page down",
                "scroll down");
        text = replace(text, "scroll to the top|go to the top|move to the top|page up",
                "scroll up");

        // Volume and sound variants.
        text = replace(text, "turn up the volume|turn the sound up|raise the volume|increase the sound|make the audio louder|make sound louder|boost the volume",
                "volume up");
        text = replace(text, "turn down the volume|turn the sound down|lower the volume|decrease the sound|make the audio quieter|make sound quieter|turn it down|turn that down|make it softer",
                "volume down");
        text = replace(text, "turn it up|turn that up|make it louder|boost sound",
                "volume up");
        text = replace(text, "silence the phone|silence audio|turn audio off|turn the sound off|mute audio",
                "mute");
        text = replace(text, "restore the sound|restore audio|turn audio on|turn the sound on|unmute audio",
                "unmute");

        // Media controls.
        text = replace(text, "pause the music|pause playback|stop the music|stop playback|stop music",
                "pause media");
        text = replace(text, "resume the music|resume playback|continue the music|continue playback|start playback|start playing music|start the music|start music",
                "play media");
        text = replace(text, "skip this song|skip the song|next song|next track|play the next song",
                "next track");
        text = replace(text, "previous song|previous track|go to the previous song|play the previous song",
                "previous track");

        // Screen and device information.
        text = replace(text, "capture my screen|capture the screen|take a screen capture|take screenshot of this|save a screenshot",
                "take a screenshot");
        text = replace(text, "read what is on my screen|tell me what is on my screen|describe what is on screen",
                "read the screen");
        text = replace(text, "how much charge do i have|how much battery do i have|what is my battery percentage|check my battery",
                "battery level");
        text = replace(text, "what time is it right now|tell me what time it is|what is the current time",
                "what time is it");
        text = replace(text, "what is today's date|tell me today's date|what day is it today",
                "what is the date");

        text = replace(text, "do the same thing|do the same|same thing again|repeat the previous action",
                "repeat that");

        // Timer language.
        text = rewritePrefix(text, "remind me in ", "set timer for ");
        text = rewritePrefix(text, "start a countdown for ", "set timer for ");
        text = rewritePrefix(text, "countdown for ", "set timer for ");

        // Search phrasing. Only command prefixes are rewritten; the query itself stays intact.
        text = rewritePrefix(text, "look for ", "search for ");
        text = rewritePrefix(text, "find me ", "search for ");
        text = rewritePrefix(text, "google search for ", "search for ");
        text = rewritePrefix(text, "search the web for ", "search for ");
        text = rewritePrefix(text, "search online for ", "search for ");

        // Opening phrasing. The app name is preserved as the slot.
        text = rewritePrefix(text, "open up ", "open ");
        text = rewritePrefix(text, "open my ", "open ");
        text = rewritePrefix(text, "launch my ", "open ");
        text = rewritePrefix(text, "launch the ", "open the ");
        text = rewritePrefix(text, "launch ", "open ");
        text = rewritePrefix(text, "start the app ", "open ");
        text = rewritePrefix(text, "start app ", "open ");
        text = rewritePrefix(text, "start ", "open ");
        text = rewritePrefix(text, "bring up ", "open ");
        text = rewritePrefix(text, "fire up ", "open ");
        text = rewritePrefix(text, "switch over to ", "open ");
        text = rewritePrefix(text, "switch to ", "open ");
        text = rewritePrefix(text, "take me to ", "open ");
        text = rewritePrefix(text, "jump to ", "open ");

        // Remove conversational padding, without changing content after the action.
        String[] fillers = {
                "could you please ", "can you please ", "would you please ",
                "could you ", "can you ", "would you ", "please ", "kindly ",
                "hey can you ", "i want you to "
        };
        for (String filler : fillers) {
            if (text.startsWith(filler)) {
                text = text.substring(filler.length()).trim();
                break;
            }
        }
        text = text.replaceAll("\\s+(please|for me|right now|now|thanks|thank you)$", "").trim();
        return text;
    }

    private static String replace(String text, String alternatives, String replacement) {
        String[] variants = alternatives.split("\\|");
        for (String variant : variants) {
            text = text.replaceAll("(?<![a-z0-9])" + Pattern.quote(variant)
                    + "(?![a-z0-9])", replacement);
        }
        return text;
    }

    private static String rewritePrefix(String text, String from, String to) {
        return text.startsWith(from) ? to + text.substring(from.length()).trim() : text;
    }
}
