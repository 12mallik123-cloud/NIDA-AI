package com.nida.ai;

/**
 * Lightweight adaptive voice-activity gate for the command recognizer.
 *
 * Wake-word spotting still receives every microphone frame. This gate only
 * controls how often the larger full-sentence recognizer is fed audio, avoiding
 * repeated decoding of long stretches of silence while preserving a short
 * silence tail so Vosk can finalize an utterance.
 */
public final class NidaVoiceActivityGate {
    private static final float MIN_THRESHOLD = 0.0042f;
    private static final float MAX_THRESHOLD = 0.016f;
    private static final float NOISE_MULTIPLIER = 1.25f;
    private static final float NOISE_OFFSET = 0.0023f;
    private static final long SILENCE_TAIL_MS = 1100L;

    private float noiseFloor = 0.0015f;
    private long lastSpeechAtMs = -1L;

    public synchronized boolean shouldFeedRecognizer(short[] pcm, int count, long nowMs) {
        if (pcm == null || count <= 0) return false;
        int size = Math.min(count, pcm.length);
        double energy = 0.0;
        for (int i = 0; i < size; i++) {
            double sample = pcm[i] / 32768.0;
            energy += sample * sample;
        }
        float rms = (float) Math.sqrt(energy / size);
        return shouldFeedRecognizer(rms, nowMs);
    }

    /** Reuse RMS already computed by the microphone loop to avoid a second PCM scan. */
    public synchronized boolean shouldFeedRecognizer(float rms, long nowMs) {
        float level = Math.max(0f, rms);
        float threshold = Math.max(MIN_THRESHOLD,
                Math.min(MAX_THRESHOLD, noiseFloor * NOISE_MULTIPLIER + NOISE_OFFSET));

        if (level >= threshold) {
            lastSpeechAtMs = nowMs;
            return true;
        }

        // Update the ambient estimate only after the previous speech tail ended.
        if (lastSpeechAtMs < 0L || nowMs - lastSpeechAtMs > SILENCE_TAIL_MS) {
            noiseFloor = clamp(noiseFloor * 0.94f + level * 0.06f, 0.0005f, 0.010f);
            return false;
        }

        return true;
    }

    public synchronized void reset() {
        noiseFloor = 0.0015f;
        lastSpeechAtMs = -1L;
    }

    public synchronized float getNoiseFloor() {
        return noiseFloor;
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
