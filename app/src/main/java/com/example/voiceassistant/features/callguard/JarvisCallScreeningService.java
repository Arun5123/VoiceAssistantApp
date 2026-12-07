package com.example.voiceassistant.features.callguard;

import android.net.Uri;
import android.os.Build;
import android.telecom.Call;
import android.telecom.CallScreeningService;
import android.telecom.Connection;
import android.util.Log;

/**
 * Android's call-screening hook. The phone binds it only after the user made Jarvis the call
 * screening app (Settings -> "Call screening", which shows Android's own role dialog), and on most
 * phones only for numbers that aren't in the contacts. For each incoming call it asks
 * {@link CallGuard} and answers within a few seconds: let it ring, ring silently (spam, when the
 * user turned that on) or reject it (an auto-decline window covers it). It never answers the call
 * or talks to the caller; Android doesn't allow that.
 */
public class JarvisCallScreeningService extends CallScreeningService {
    private static final String TAG = "CallScreening";

    @Override
    public void onScreenCall(Call.Details details) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                    && details.getCallDirection() != Call.Details.DIRECTION_INCOMING) {
                respondToCall(details, new CallResponse.Builder().build());
                return;
            }
            Uri handle = details.getHandle();
            String number = handle == null ? "" : handle.getSchemeSpecificPart();
            boolean failed = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                    && details.getCallerNumberVerificationStatus() == Connection.VERIFICATION_STATUS_FAILED;
            CallGuard.screen(this, number == null ? "" : number, failed, verdict -> respond(details, verdict));
        } catch (RuntimeException e) {
            Log.e(TAG, "Screening failed; letting the call ring", e);
            respond(details, CallGuard.Verdict.ALLOW);
        }
    }

    private void respond(Call.Details details, CallGuard.Verdict verdict) {
        CallResponse.Builder b = new CallResponse.Builder();
        if (verdict == CallGuard.Verdict.REJECT) {
            b.setDisallowCall(true).setRejectCall(true).setSkipCallLog(false).setSkipNotification(false);
        } else if (verdict == CallGuard.Verdict.SILENCE && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            b.setSilenceCall(true);
        }
        try {
            respondToCall(details, b.build());
        } catch (RuntimeException e) {
            Log.w(TAG, "Couldn't answer the screening request", e);
        }
    }
}
