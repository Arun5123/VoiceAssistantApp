package com.example.voiceassistant.receivers;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.telephony.TelephonyManager;

import com.example.voiceassistant.assist.CallAnnouncer;
import com.example.voiceassistant.assist.CallAssistant;
import com.example.voiceassistant.utils.ConfigManager;

/** Feeds incoming-call state to the caller announcement and the text-back call assistant. */
public class CallStateReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (!TelephonyManager.ACTION_PHONE_STATE_CHANGED.equals(intent.getAction())) return;
        String state = intent.getStringExtra(TelephonyManager.EXTRA_STATE);
        // Call notes, follow-ups and family check-in hear when each call ends.
        CallEnd.onState(context, state, intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER));
        // Batch 14g: an answer or hang-up cancels a pending auto-answer.
        com.example.voiceassistant.features.callanswer.CallAnswer.onPhoneState(state);
        // Batch 12 (decision 5, conversation N1): a call starting (either direction) ends every open claim and disarms a send.
        if (TelephonyManager.EXTRA_STATE_OFFHOOK.equals(state)) {
            com.example.voiceassistant.utils.ConversationState.get().clear(com.example.voiceassistant.utils.ConversationState.Reason.CALL);
        }
        if (TelephonyManager.EXTRA_STATE_RINGING.equals(state)) {
            // "Decline calls till 5": ends the call and texts the caller, in the background.
            com.example.voiceassistant.features.callguard.CallGuard.onRinging(context, intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER));
            // Batch 14g: auto-answer with a spoken assistant after the owner's delay (off by default).
            com.example.voiceassistant.features.callanswer.CallAnswer.onRinging(context, intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER));
            // The number is only included when READ_CALL_LOG is granted.
            CallAnnouncer.onRinging(context, intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER));
        } else {
            CallAnnouncer.onCallEnded();
        }
        if (!ConfigManager.isCallAssistantEnabled(context)) return;
        if (TelephonyManager.EXTRA_STATE_RINGING.equals(state)) {
            // The number is only included when READ_CALL_LOG is granted.
            CallAssistant.onRinging(context, intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER));
        } else if (TelephonyManager.EXTRA_STATE_OFFHOOK.equals(state)) {
            CallAssistant.onOffhook(context);
        } else if (TelephonyManager.EXTRA_STATE_IDLE.equals(state)) {
            CallAssistant.onIdle(context);
        }
    }
}
