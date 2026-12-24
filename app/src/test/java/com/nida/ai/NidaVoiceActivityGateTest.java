package com.nida.ai;

import org.junit.Test;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class NidaVoiceActivityGateTest {
    @Test
    public void ignoresLongSilenceButKeepsSpeechFrames() {
        NidaVoiceActivityGate gate = new NidaVoiceActivityGate();
        short[] silence = new short[1024];
        short[] speech = new short[1024];
        for (int i = 0; i < speech.length; i++) speech[i] = 1200;

        assertFalse(gate.shouldFeedRecognizer(silence, silence.length, 0L));
        assertTrue(gate.shouldFeedRecognizer(speech, speech.length, 200L));
    }

    @Test
    public void keepsShortSilenceTailForUtteranceEndpointing() {
        NidaVoiceActivityGate gate = new NidaVoiceActivityGate();
        short[] speech = new short[1024];
        short[] silence = new short[1024];
        for (int i = 0; i < speech.length; i++) speech[i] = 1400;

        assertTrue(gate.shouldFeedRecognizer(speech, speech.length, 1000L));
        assertTrue(gate.shouldFeedRecognizer(silence, silence.length, 1600L));
        assertFalse(gate.shouldFeedRecognizer(silence, silence.length, 2300L));
    }

    @Test
    public void resetsItsNoiseAndSpeechHistory() {
        NidaVoiceActivityGate gate = new NidaVoiceActivityGate();
        short[] speech = new short[512];
        for (int i = 0; i < speech.length; i++) speech[i] = 1600;
        assertTrue(gate.shouldFeedRecognizer(speech, speech.length, 500L));
        gate.reset();
        short[] silence = new short[512];
        assertFalse(gate.shouldFeedRecognizer(silence, silence.length, 600L));
    }
}
