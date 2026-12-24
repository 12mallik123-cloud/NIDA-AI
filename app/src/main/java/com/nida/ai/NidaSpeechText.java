package com.nida.ai;

import java.util.Locale;

/**
 * Speech transcript cleanup shared by the wake-word gate and command parser.
 * Vosk can transcribe the brand name NIDA in several near-sounding ways.
 */
public final class NidaSpeechText {
    private NidaSpeechText() { }

    public static final class WakeResult {
        public final boolean detected;
        public final String command;
        public final String normalizedTranscript;

        WakeResult(boolean detected, String command, String normalizedTranscript) {
            this.detected = detected;
            this.command = command;
            this.normalizedTranscript = normalizedTranscript;
        }
    }

    public static String normalize(String input) {
        if (input == null) return "";
        return input.toLowerCase(Locale.US)
                .replace("you tube", "youtube")
                .replace("you toob", "youtube")
                .replace("what's app", "whatsapp")
                .replace("what s app", "whatsapp")
                .replace("face book", "facebook")
                .replace("tick tock", "tiktok")
                .replaceAll("[^a-z0-9% ]", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    /**
     * Accept common ASR variants:
     * "hey/hi/hello NIDA", "hey Nido", "hi need a", "okay Nina".
     * A greeting alone is never treated as the wake word.
     */
    public static WakeResult detectWakePhrase(String transcript) {
        String normalized = normalize(transcript);
        if (normalized.isEmpty()) {
            return new WakeResult(false, "", normalized);
        }

        String[] words = normalized.split(" ");
        int cursor = 0;
        boolean greeting = false;

        if (words.length > 0 && isGreeting(words[0])) {
            greeting = true;
            cursor = 1;
        }

        int nameCount = matchNidaName(words, cursor);
        if (nameCount > 0) {
            int commandStart = cursor + nameCount;
            String command = join(words, commandStart);
            return new WakeResult(true, command, normalized);
        }

        // Some recognizers omit "hey" and return only the brand-like token.
        if (!greeting && words.length > 0 && isNidaToken(words[0])) {
            return new WakeResult(true, join(words, 1), normalized);
        }

        return new WakeResult(false, normalized, normalized);
    }

    public static String stripWakePhrase(String transcript) {
        WakeResult result = detectWakePhrase(transcript);
        return result.detected ? result.command : normalize(transcript);
    }


    /**
     * KWS has already confirmed the wake phrase, so the ASR may be allowed to
     * misspell or omit the brand name. In that case, recover the command from
     * the first recognizable action verb near the beginning of the transcript.
     */
    public static String stripProbableWakePrefix(String transcript) {
        String normalized = normalize(transcript);
        if (normalized.isEmpty()) return "";

        WakeResult exact = detectWakePhrase(normalized);
        if (exact.detected) return exact.command;

        String[] words = normalized.split(" ");
        int scanLimit = Math.min(words.length, 5);
        for (int i = 0; i < scanLimit; i++) {
            if (isCommandStart(words, i)) return join(words, i);
        }
        return normalized;
    }

    private static boolean isCommandStart(String[] words, int at) {
        String word = words[at];
        if (word.equals("open") || word.equals("launch") || word.equals("start")
                || word.equals("switch") || word.equals("bring")
                || word.equals("take") || word.equals("go")
                || word.equals("volume") || word.equals("increase")
                || word.equals("decrease") || word.equals("turn")
                || word.equals("mute") || word.equals("unmute")
                || word.equals("scroll") || word.equals("show")
                || word.equals("set") || word.equals("put")
                || word.equals("search") || word.equals("google")
                || word.equals("look") || word.equals("tap")
                || word.equals("click") || word.equals("press")
                || word.equals("type") || word.equals("read")
                || word.equals("lock") || word.equals("capture")
                || word.equals("create") || word.equals("stop")
                || word.equals("play") || word.equals("pause")
                || word.equals("resume") || word.equals("next")
                || word.equals("previous") || word.equals("skip")) {
            return true;
        }
        return false;
    }

    private static int matchNidaName(String[] words, int at) {
        if (at >= words.length) return 0;

        String word = words[at];

        // Common ASR spellings observed for "NIDA".
        if (isNidaToken(word)) return 1;

        // Vosk sometimes splits "needa" into two tokens.
        if (word.equals("need") && at + 1 < words.length
                && (words[at + 1].equals("a") || words[at + 1].equals("to"))) {
            return 2;
        }

        // "N I D A" or "N E E D A" can occasionally be tokenized separately.
        if (word.equals("n") && at + 3 < words.length
                && words[at + 1].equals("i")
                && words[at + 2].equals("d")
                && words[at + 3].equals("a")) {
            return 4;
        }

        return 0;
    }

    private static boolean isNidaToken(String word) {
        if (word == null || word.isEmpty()) return false;
        if (word.equals("nida") || word.equals("needa") || word.equals("nido")
                || word.equals("neda") || word.equals("neeta") || word.equals("nita")
                || word.equals("nina") || word.equals("needah") || word.equals("nieter")) {
            return true;
        }
        return levenshtein(word, "nida") <= 1 && word.length() >= 3 && word.length() <= 5;
    }

    private static boolean isGreeting(String word) {
        return word.equals("hey") || word.equals("hi") || word.equals("hello")
                || word.equals("okay") || word.equals("ok") || word.equals("yo");
    }

    private static int levenshtein(String a, String b) {
        int[][] d = new int[a.length() + 1][b.length() + 1];
        for (int i = 0; i <= a.length(); i++) d[i][0] = i;
        for (int j = 0; j <= b.length(); j++) d[0][j] = j;

        for (int i = 1; i <= a.length(); i++) {
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                d[i][j] = Math.min(
                        Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1),
                        d[i - 1][j - 1] + cost);
            }
        }
        return d[a.length()][b.length()];
    }

    private static String join(String[] words, int start) {
        if (start >= words.length) return "";
        StringBuilder value = new StringBuilder();
        for (int i = start; i < words.length; i++) {
            if (value.length() > 0) value.append(' ');
            value.append(words[i]);
        }
        return value.toString().trim();
    }
}
