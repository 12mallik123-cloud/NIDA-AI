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
}
