package com.example.voiceassistant.features.safety;

import static org.junit.Assert.assertEquals;

import com.example.voiceassistant.features.safety.SmsDelivery.Status;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

/** Turning the radio's per-part results into "sent", "no signal" or "failed". Nothing is sent. */
public class SmsDeliveryTest {
    private static final int OK = -1;          // Activity.RESULT_OK
    private static final int GENERIC = 1;      // SmsManager.RESULT_ERROR_GENERIC_FAILURE
    private static final int RADIO_OFF = 2;    // SmsManager.RESULT_ERROR_RADIO_OFF
    private static final int NO_SERVICE = 4;   // SmsManager.RESULT_ERROR_NO_SERVICE

    @Test public void allPartsOk() {
        assertEquals(Status.SENT, SmsDelivery.statusOf(Arrays.asList(OK, OK), 2));
        assertEquals(Status.SENT, SmsDelivery.statusOf(Collections.singletonList(OK), 1));
    }

    @Test public void waitingForParts() {
        assertEquals(Status.UNCONFIRMED, SmsDelivery.statusOf(Collections.singletonList(OK), 2));
        assertEquals(Status.UNCONFIRMED, SmsDelivery.statusOf(Collections.emptyList(), 0));
    }

    @Test public void noSignal() {
        assertEquals(Status.NO_SIGNAL, SmsDelivery.statusOf(Arrays.asList(OK, NO_SERVICE), 2));
        assertEquals(Status.NO_SIGNAL, SmsDelivery.statusOf(Collections.singletonList(RADIO_OFF), 3));
    }

    @Test public void otherFailure() {
        assertEquals(Status.FAILED, SmsDelivery.statusOf(Arrays.asList(OK, GENERIC), 2));
        assertEquals(Status.FAILED, SmsDelivery.statusOf(Collections.singletonList(GENERIC), 3));
    }
}
