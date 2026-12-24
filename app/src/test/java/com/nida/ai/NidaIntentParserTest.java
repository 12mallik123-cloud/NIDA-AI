package com.nida.ai;

import org.junit.Test;
import java.util.List;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class NidaIntentParserTest {
    @Test
    public void understandsTwoActionsInOneSentence() {
        List<NidaIntent> plan = NidaIntentParser.parse(
                "Hey NIDA, open YouTube and then set volume to forty percent", "");
        assertEquals(2, plan.size());
        assertEquals(NidaIntent.Type.OPEN_APP, plan.get(0).type);
        assertEquals("youtube", plan.get(0).value);
        assertEquals(NidaIntent.Type.VOLUME_SET, plan.get(1).type);
        assertEquals(40, plan.get(1).number);
    }

    @Test
    public void understandsSpokenTimerNumbers() {
        List<NidaIntent> plan = NidaIntentParser.parse("set a timer for ten minutes", "");
        assertEquals(1, plan.size());
        assertEquals(NidaIntent.Type.SET_TIMER, plan.get(0).type);
        assertEquals(600, plan.get(0).number);
    }

    @Test
    public void understandsScreenshotRequest() {
        List<NidaIntent> plan = NidaIntentParser.parse("take a screenshot", "");
        assertEquals(1, plan.size());
        assertEquals(NidaIntent.Type.SCREENSHOT, plan.get(0).type);
    }

    @Test
    public void understandsLockPhoneRequest() {
        List<NidaIntent> plan = NidaIntentParser.parse("lock my phone", "");
        assertEquals(1, plan.size());
        assertEquals(NidaIntent.Type.LOCK_SCREEN, plan.get(0).type);
    }

    @Test
    public void remembersLastAppForFollowUp() {
        List<NidaIntent> plan = NidaIntentParser.parse("open it again", "whatsapp");
        assertEquals(1, plan.size());
        assertEquals(NidaIntent.Type.OPEN_APP, plan.get(0).type);
        assertEquals("whatsapp", plan.get(0).value);
    }

    @Test
    public void understandsNaturalAppNavigation() {
        List<NidaIntent> plan = NidaIntentParser.parse("take me to YouTube", "");
        assertEquals(1, plan.size());
        assertEquals(NidaIntent.Type.OPEN_APP, plan.get(0).type);
        assertEquals("youtube", plan.get(0).value);
    }

    @Test
    public void supportsThreeSequentialActions() {
        List<NidaIntent> plan = NidaIntentParser.parse(
                "open WhatsApp and then go home and then open YouTube", "");
        assertEquals(3, plan.size());
        assertEquals(NidaIntent.Type.OPEN_APP, plan.get(0).type);
        assertEquals(NidaIntent.Type.GO_HOME, plan.get(1).type);
        assertEquals(NidaIntent.Type.OPEN_APP, plan.get(2).type);
    }

    @Test
    public void understandsNaturalVolumePhrasing() {
        List<NidaIntent> plan = NidaIntentParser.parse("Would you turn up the volume", "");
        assertEquals(1, plan.size());
        assertEquals(NidaIntent.Type.VOLUME_UP, plan.get(0).type);
    }

    @Test
    public void parsesCompoundSpokenNumbersForVolume() {
        List<NidaIntent> plan = NidaIntentParser.parse(
                "set volume to one hundred and twenty percent", "");
        assertEquals(1, plan.size());
        assertEquals(NidaIntent.Type.VOLUME_SET, plan.get(0).type);
        assertEquals(100, plan.get(0).number);
    }

    @Test
    public void understandsMediaPlaybackCommands() {
        assertEquals(NidaIntent.Type.MEDIA_PAUSE,
                NidaIntentParser.parse("pause the music", "").get(0).type);
        assertEquals(NidaIntent.Type.MEDIA_PLAY,
                NidaIntentParser.parse("resume playback", "").get(0).type);
        assertEquals(NidaIntent.Type.MEDIA_NEXT,
                NidaIntentParser.parse("play the next song", "").get(0).type);
        assertEquals(NidaIntent.Type.MEDIA_PREVIOUS,
                NidaIntentParser.parse("previous song", "").get(0).type);
    }

    @Test
    public void supportsCompoundTimerNumberWords() {
        List<NidaIntent> plan = NidaIntentParser.parse(
                "set timer for one hundred and twenty seconds", "");
        assertEquals(1, plan.size());
        assertEquals(NidaIntent.Type.SET_TIMER, plan.get(0).type);
        assertEquals(120, plan.get(0).number);
    }

    @Test
    public void supportsHalfHourCountdown() {
        List<NidaIntent> plan = NidaIntentParser.parse(
                "set a timer for half an hour", "");
        assertEquals(1, plan.size());
        assertEquals(NidaIntent.Type.SET_TIMER, plan.get(0).type);
        assertEquals(1800, plan.get(0).number);
    }

    @Test
    public void understandsSearchAndNavigationSynonyms() {
        assertEquals(NidaIntent.Type.SEARCH_WEB,
                NidaIntentParser.parse("look for weather tomorrow", "").get(0).type);
        assertEquals(NidaIntent.Type.GO_HOME,
                NidaIntentParser.parse("take me home", "").get(0).type);
        assertEquals(NidaIntent.Type.GO_BACK,
                NidaIntentParser.parse("return to previous screen", "").get(0).type);
    }

    @Test
    public void handlesNaturalAppLaunchPhrasing() {
        List<NidaIntent> plan = NidaIntentParser.parse("Could you bring up YouTube please", "");
        assertEquals(1, plan.size());
        assertEquals(NidaIntent.Type.OPEN_APP, plan.get(0).type);
        assertEquals("youtube", plan.get(0).value);
    }

    @Test
    public void splitsCommandsBeforeMediaActions() {
        List<NidaIntent> plan = NidaIntentParser.parse(
                "open YouTube and then pause the music", "");
        assertEquals(2, plan.size());
        assertEquals(NidaIntent.Type.OPEN_APP, plan.get(0).type);
        assertEquals(NidaIntent.Type.MEDIA_PAUSE, plan.get(1).type);
    }

    @Test
    public void spokenNumberParserHandlesHundreds() {
        assertEquals(120, NidaIntentParser.parseSpokenNumber("one hundred and twenty"));
        assertEquals(305, NidaIntentParser.parseSpokenNumber("three hundred and five"));
        assertEquals(-1, NidaIntentParser.parseSpokenNumber("a purple elephant"));
    }

    @Test
    public void understandsSpokenWordAlarmHour() {
        List<NidaIntent> plan = NidaIntentParser.parse("set an alarm for seven am", "");
        assertEquals(1, plan.size());
        assertEquals(NidaIntent.Type.SET_ALARM, plan.get(0).type);
        assertEquals(7, plan.get(0).hour);
        assertEquals(0, plan.get(0).minute);
    }


    @Test
    public void parsesSpokenVolumeWordsWithAndWithoutPercentSuffix() {
        List<NidaIntent> withPercent = NidaIntentParser.parse(
                "set volume to forty percent", "");
        assertEquals(NidaIntent.Type.VOLUME_SET, withPercent.get(0).type);
        assertEquals(40, withPercent.get(0).number);

        List<NidaIntent> withoutPercent = NidaIntentParser.parse(
                "set volume to fifty five", "");
        assertEquals(NidaIntent.Type.VOLUME_SET, withoutPercent.get(0).type);
        assertEquals(55, withoutPercent.get(0).number);
    }

    @Test
    public void opensAnAppWhenUserSaysPlayAppName() {
        List<NidaIntent> plan = NidaIntentParser.parse("play YouTube", "");
        assertEquals(1, plan.size());
        assertEquals(NidaIntent.Type.OPEN_APP, plan.get(0).type);
        assertEquals("youtube", plan.get(0).value);
    }

    @Test
    public void recognizesMaximumVolume() {
        List<NidaIntent> plan = NidaIntentParser.parse("set the volume to maximum", "");
        assertEquals(NidaIntent.Type.VOLUME_SET, plan.get(0).type);
        assertEquals(100, plan.get(0).number);
    }

}
