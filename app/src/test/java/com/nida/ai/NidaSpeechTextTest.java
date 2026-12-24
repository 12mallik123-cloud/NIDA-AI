package com.nida.ai;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Regression tests for speech transcripts that previously became fake app names. */
public class NidaSpeechTextTest {
    @Test
    public void acceptsHiNidoAsWakePhrase() {
        NidaSpeechText.WakeResult result =
                NidaSpeechText.detectWakePhrase("Hi Nido, open YouTube");
        assertTrue(result.detected);
        assertEquals("open youtube", result.command);
    }

    @Test
    public void acceptsHeyNidoAsWakePhrase() {
        NidaSpeechText.WakeResult result =
                NidaSpeechText.detectWakePhrase("Hey Nido open YouTube");
        assertTrue(result.detected);
        assertEquals("open youtube", result.command);
    }

    @Test
    public void acceptsSplitNeedAPronunciation() {
        NidaSpeechText.WakeResult result =
                NidaSpeechText.detectWakePhrase("Hey need a, open WhatsApp");
        assertTrue(result.detected);
        assertEquals("open whatsapp", result.command);
    }

    @Test
    public void acceptsOkayNinaAsWakePhrase() {
        NidaSpeechText.WakeResult result =
                NidaSpeechText.detectWakePhrase("Okay Nina launch Chrome");
        assertTrue(result.detected);
        assertEquals("launch chrome", result.command);
    }

    @Test
    public void acceptsWakeWordWithoutGreeting() {
        NidaSpeechText.WakeResult result =
                NidaSpeechText.detectWakePhrase("Nido open YouTube");
        assertTrue(result.detected);
        assertEquals("open youtube", result.command);
    }

    @Test
    public void wakeOnlyReturnsEmptyCommand() {
        NidaSpeechText.WakeResult result =
                NidaSpeechText.detectWakePhrase("Hey NIDA");
        assertTrue(result.detected);
        assertEquals("", result.command);
    }

    @Test
    public void doesNotTreatACommandAsWakePhrase() {
        NidaSpeechText.WakeResult result =
                NidaSpeechText.detectWakePhrase("Open YouTube");
        assertFalse(result.detected);
        assertEquals("open youtube", result.command);
    }

    @Test
    public void normalizesAppNamesCommonlySplitBySpeechRecognition() {
        assertEquals("open youtube", NidaSpeechText.normalize("Open you tube"));
        assertEquals("open whatsapp", NidaSpeechText.normalize("Open what's app"));
        assertEquals("open facebook", NidaSpeechText.normalize("Open face book"));
    }

    @Test
    public void stripsMisspelledWakePrefixAfterKwsHasConfirmedWake() {
        assertEquals("open youtube",
                NidaSpeechText.stripProbableWakePrefix("Hey Nadia, open YouTube"));
    }

    @Test
    public void stripsWakePrefixBeforeVolumeCommandAfterKwsWake() {
        assertEquals("volume up",
                NidaSpeechText.stripProbableWakePrefix("Hi Nadia, volume up"));
    }

    @Test
    public void doesNotStripNormalCommandWhenNoWakeTokensExist() {
        assertEquals("open whatsapp",
                NidaSpeechText.stripProbableWakePrefix("open WhatsApp"));
    }

    @Test
    public void recoversMediaActionAfterKwsWakeAndAsrNameError() {
        assertEquals("pause the music",
                NidaSpeechText.stripProbableWakePrefix("Hey Nadia, pause the music"));
    }

    @Test
    public void recoversNextTrackCommandAfterKwsWake() {
        assertEquals("next track",
                NidaSpeechText.stripProbableWakePrefix("Hi Nadia, next track"));
    }

}
