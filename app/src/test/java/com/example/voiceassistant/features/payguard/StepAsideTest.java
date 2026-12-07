package com.example.voiceassistant.features.payguard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class StepAsideTest {
    private static final String GPAY = "com.google.android.apps.nbu.paisa.user";
    private static final String OWN = "com.example.voiceassistant";

    @Test
    public void enteringPaymentAppHidesAndPausesButDoesNotDisableByDefault() {
        StepAside.Plan p = StepAside.onWindow(null, GPAY, true, false, false, true);
        assertEquals(StepAside.Action.ENTER, p.action);
        assertEquals(GPAY, p.payPackage);
        assertEquals("Google Pay", p.payLabel);
        assertTrue(p.hideOverlays);
        assertTrue(p.pauseMic);
        assertFalse(p.resumeMic);
        assertFalse(p.disableSelf);
        assertFalse(p.notifyTurnBack);
    }

    @Test
    public void stepAsideSettingWithScreenReadingOnDisablesServiceAndNotifies() {
        StepAside.Plan p = StepAside.onWindow(null, GPAY, true, false, true, true);
        assertTrue(p.disableSelf);
        assertTrue(p.notifyTurnBack);
    }

    @Test
    public void stepAsideSettingWithScreenReadingAlreadyOffDoesNotDisable() {
        StepAside.Plan p = StepAside.onWindow(null, GPAY, true, false, true, false);
        assertEquals(StepAside.Action.ENTER, p.action);
        assertFalse(p.disableSelf);
        assertFalse(p.notifyTurnBack);
    }

    @Test
    public void unknownPaymentAppGetsGenericLabel() {
        StepAside.Plan p = StepAside.onWindow(null, "com.example.somebank.mobile", true, false, false, true);
        assertEquals("the payment app", p.payLabel);
    }

    @Test
    public void movingBetweenPaymentAppsChangesNothing() {
        StepAside.Plan p = StepAside.onWindow(GPAY, "com.phonepe.app", true, false, true, true);
        assertEquals(StepAside.Action.NONE, p.action);
        assertFalse(p.disableSelf);
        assertFalse(p.pauseMic);
    }

    @Test
    public void leavingPaymentAppResumesMic() {
        StepAside.Plan p = StepAside.onWindow(GPAY, "com.whatsapp", false, false, false, true);
        assertEquals(StepAside.Action.LEAVE, p.action);
        assertTrue(p.resumeMic);
        assertFalse(p.hideOverlays);
        assertFalse(p.disableSelf);
        assertNull(p.payPackage);
    }

    @Test
    public void ordinaryAppsWithoutPaymentDoNothing() {
        assertEquals(StepAside.Action.NONE,
                StepAside.onWindow(null, "com.whatsapp", false, false, true, true).action);
    }

    @Test
    public void ignorableWindowsNeverChangeState() {
        // Jarvis itself, the keyboard and the system UI do not count as leaving a payment app.
        assertEquals(StepAside.Action.NONE, StepAside.onWindow(GPAY, OWN, false, true, true, true).action);
        assertEquals(StepAside.Action.NONE, StepAside.onWindow(GPAY, "com.android.systemui", false, true, true, true).action);
        assertEquals(StepAside.Action.NONE, StepAside.onWindow(null, null, false, false, true, true).action);
    }

    @Test
    public void ignorableDetection() {
        assertTrue(StepAside.isIgnorable(OWN, OWN));
        assertTrue(StepAside.isIgnorable("com.android.systemui", OWN));
        assertTrue(StepAside.isIgnorable("com.google.android.inputmethod.latin", OWN));
        assertTrue(StepAside.isIgnorable("com.samsung.android.honeyboard", OWN));
        assertTrue(StepAside.isIgnorable("com.google.android.permissioncontroller", OWN));
        assertTrue(StepAside.isIgnorable("", OWN));
        assertFalse(StepAside.isIgnorable(GPAY, OWN));
        assertFalse(StepAside.isIgnorable("com.android.launcher3", OWN));
    }

    @Test
    public void upiLaunchStepsAsideBeforeOpeningTheApp() {
        StepAside.Plan p = StepAside.beforeUpi(null, GPAY, "Google Pay", true, true);
        assertEquals(StepAside.Action.ENTER, p.action);
        assertEquals(GPAY, p.payPackage);
        assertTrue(p.hideOverlays);
        assertTrue(p.pauseMic);
        assertTrue(p.disableSelf);
        assertTrue(p.notifyTurnBack);
    }

    @Test
    public void upiChooserUsesSentinelAndOnlyStepsAsideMicAndBubbleByDefault() {
        StepAside.Plan p = StepAside.beforeUpi(null, null, null, false, true);
        assertEquals(StepAside.UPI_CHOOSER, p.payPackage);
        assertEquals("your UPI app", p.payLabel);
        assertFalse(p.disableSelf);
        assertTrue(p.pauseMic);
    }

    @Test
    public void upiLaunchWhileAlreadySteppingAsideChangesNothing() {
        assertEquals(StepAside.Action.NONE, StepAside.beforeUpi(GPAY, GPAY, "Google Pay", true, true).action);
    }
}
