package com.example.voiceassistant.features.plan;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.telephony.TelephonyManager;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.money.Rupees;
import com.example.voiceassistant.features.sms.SmsInsights;
import com.example.voiceassistant.utils.Conversation;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * BUG-26: the SIM plan's own balance ("what's my data balance", "how much data is left", "my talktime"). Android gives apps no way to read it,
 * so this reads the latest operator SMS (Jio / Airtel / Vi / BSNL), says how old it is, and otherwise gives the operator's USSD code.
 * The dialer opens only after a yes, with the code typed in; the call itself is the user's to press. Bank "my balance" is untouched.
 */
public class PlanFeature implements Feature {
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();

    @Override
    public String id() {
        return "plan";
    }

    @Override
    public boolean matches(String command) {
        return PlanIntent.classify(command) != null;
    }

    @Override
    public void handle(Conversation c, String command) {
        PlanIntent.Kind kind = PlanIntent.classify(command);
        Context ctx = c.context().getApplicationContext();
        String simOp = simOperator(ctx);
        if (!SmsInsights.canReadInbox(ctx)) {
            offerCode(c, simOp, c.t("மெசேஜ்களைப் படிக்க அனுமதி இல்லை, அதனால் உங்கள் ஆபரேட்டர் மெசேஜைப் பார்க்க முடியவில்லை. ", "I can't read your operator's messages without permission. "));
            return;
        }
        c.progress(c.t("மெசேஜ்களைப் பார்க்கிறேன்...", "Checking your messages..."), null);
        EXECUTOR.execute(() -> {
            PlanSms.Info found = null;
            try {
                List<SmsInsights.Message> inbox = SmsInsights.inbox(ctx, 45);
                for (SmsInsights.Message m : inbox) { // newest first
                    PlanSms.Info i = PlanSms.parse(m.sender, m.body, m.at);
                    if (i == null) continue;
                    if (kind == PlanIntent.Kind.DATA && i.dataLeft == null) continue;
                    if (kind == PlanIntent.Kind.TALKTIME && i.mainBalance == null) continue;
                    if (kind == PlanIntent.Kind.VALIDITY && i.validity == null) continue;
                    found = i;
                    break;
                }
            } catch (RuntimeException e) {
                found = null;
            }
            final PlanSms.Info info = found;
            MainThread.get().post(() -> answer(c, kind, info, simOp));
        });
    }

    private void answer(Conversation c, PlanIntent.Kind kind, PlanSms.Info i, String simOp) {
        if (i == null) {
            offerCode(c, simOp, c.t("உங்கள் ஆபரேட்டரிடமிருந்து சமீபத்திய பேலன்ஸ் மெசேஜ் எதுவும் இல்லை, SIM பேலன்ஸை நேரடியாகப் படிக்கவும் முடியாது. ",
                    "I don't see a recent balance message from your operator, and I can't read the SIM balance myself. "));
            return;
        }
        String label = PlanSms.operatorLabel(i.operator);
        String ago = PlanSms.ago(System.currentTimeMillis(), i.at, c.tamil());
        String what;
        if (kind == PlanIntent.Kind.DATA) {
            what = i.dataLeft.startsWith("0 ") ? c.t("இன்றைய டேட்டா தீர்ந்துவிட்டது", "your data is used up")
                    : c.t(i.dataLeft + " டேட்டா மீதம் உள்ளது", i.dataLeft + " of data was left");
        } else if (kind == PlanIntent.Kind.TALKTIME) {
            what = c.t("மெயின் பேலன்ஸ் " + Rupees.speak(Double.parseDouble(i.mainBalance), true), "the main balance was " + Rupees.speak(Double.parseDouble(i.mainBalance), false));
        } else {
            what = c.t("பிளான் " + i.validity + " வரை செல்லும்", "the plan is valid till " + i.validity);
        }
        String text = c.t(label + " மெசேஜ் (" + ago + ") சொல்கிறது: " + what + ". இது அந்த நேரத்தின் தகவல்; இப்போதைய எண்ணுக்கு ",
                "Your " + label + " message from " + ago + " says " + what + ". That is as of then; for the live number ");
        String code = PlanSms.ussd(i.operator);
        offerCode(c, i.operator, text);
    }

    /** Says the code and asks before opening the dialer with it. */
    private void offerCode(Conversation c, String op, String lead) {
        String code = PlanSms.ussd(op);
        if (code == null) {
            c.reply(lead + c.t("Jio *333#, Airtel *123#, Vi *199#, BSNL *123# டயல் செய்யலாம்.",
                    "You can dial *333# on Jio, *123# on Airtel, *199# on Vi or *123# on BSNL."));
            return;
        }
        String label = PlanSms.operatorLabel(op);
        c.ask(lead + c.t(label + " க்கு " + code + " டயல் செய்யலாம். டயலரைத் திறக்கட்டுமா?", "dial " + code + " for " + label + ". Shall I open the dialer with it?"), reply -> {
            if (c.isYes(reply)) {
                boolean ok;
                try {
                    Intent in = new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(code)));
                    in.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    c.context().startActivity(in);
                    ok = true;
                } catch (RuntimeException e) {
                    ok = false;
                }
                c.launchAndEnd(ok, c.t("டயலரைத் திறக்கிறேன். அழைப்பை நீங்கள் அழுத்துங்கள்.", "Opening the dialer. Press call yourself."));
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி.", "Okay."));
                return true;
            }
            return false;
        });
    }

    private static String simOperator(Context ctx) {
        try {
            TelephonyManager tm = (TelephonyManager) ctx.getSystemService(Context.TELEPHONY_SERVICE);
            return tm == null ? null : PlanSms.operatorOfName(tm.getSimOperatorName());
        } catch (RuntimeException e) {
            return null;
        }
    }
}
