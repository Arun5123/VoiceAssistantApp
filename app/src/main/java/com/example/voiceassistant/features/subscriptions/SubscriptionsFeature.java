package com.example.voiceassistant.features.subscriptions;

import android.content.Context;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.sms.SmsInsights;
import com.example.voiceassistant.utils.Conversation;

import java.time.LocalDate;
import java.util.List;

/**
 * Subscriptions found in bank, card and UPI messages. What the user can say:
 * <ul>
 *   <li>"What subscriptions do I have?", "list my recurring payments", "my auto debits"</li>
 *   <li>"How much do I spend on subscriptions?", "what do my subscriptions cost a month"</li>
 *   <li>"When does Netflix renew?", "any renewals this week", "upcoming renewals"</li>
 *   <li>"Stop tracking Netflix", "I cancelled Spotify", "Gym isn't a subscription",
 *       "start tracking Netflix again"</li>
 *   <li>"Cancel my Netflix subscription" (Jarvis can't; it says where, and offers to stop tracking)</li>
 *   <li>"Stop subscription alerts" / "turn on renewal alerts" (the heads-up two days before a renewal)</li>
 * </ul>
 * SIPs, EMIs and insurance premiums are found too but kept apart. All on the phone.
 */
public class SubscriptionsFeature implements Feature {
    @Override
    public String id() {
        return "subscriptions";
    }

    @Override
    public boolean matches(String command) {
        return SubIntent.parse(command) != null;
    }

    /** Before the spending feature, which would read "spend on subscriptions" as a payee. */
    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public void handle(Conversation c, String command) {
        SubIntent i = SubIntent.parse(command);
        Context ctx = c.context().getApplicationContext();
        if (i == null) {
            c.reply(c.t("புரியவில்லை.", "Sorry, I didn't get that."));
            return;
        }
        switch (i.type) {
            case ALERTS_ON:
            case ALERTS_OFF: {
                boolean on = i.type == SubIntent.Type.ALERTS_ON;
                SubscriptionAlerts.WORK.execute(() -> SubscriptionAlerts.setAlerts(ctx, on));
                c.reply(on ? c.t("சரி, சப்ஸ்கிரிப்ஷன் புதுப்பிக்க இரண்டு நாள் முன்பு சொல்கிறேன்.",
                        "Okay, I'll tell you two days before a subscription renews.")
                        : c.t("சரி, புதுப்பிப்பு நினைவூட்டல்களை நிறுத்திவிட்டேன்.", "Okay, no more renewal alerts."));
                return;
            }
            case STOP_TRACKING:
                stopTracking(c, ctx, i.name);
                return;
            case RESUME_TRACKING:
                SubscriptionAlerts.WORK.execute(() -> SubscriptionAlerts.setIgnored(ctx, i.name, false));
                c.reply(c.t("சரி, " + i.name + " மீண்டும் கணக்கில் சேர்க்கிறேன்.", "Okay, I'm tracking " + i.name + " again."));
                return;
            case CANCEL:
                c.ask(c.t(i.name + " ஐ என்னால் ரத்து செய்ய முடியாது; அதன் ஆப் அல்லது வெப்சைட்டில் Account பகுதியில் ரத்து செய்யலாம். "
                                + "ரத்து செய்த பிறகு இங்கே கணக்கில் இருந்து நீக்கட்டுமா?",
                        "I can't cancel " + i.name + " for you; that's done in its app or website, under your account settings. "
                                + "Once you have, shall I stop tracking it here?"), reply -> {
                    if (c.isYes(reply)) {
                        stopTracking(c, ctx, i.name);
                        return true;
                    }
                    if (c.isNo(reply)) {
                        c.reply(c.t("சரி, கணக்கில் வைத்திருக்கிறேன்.", "Okay, I'll keep tracking it."));
                        return true;
                    }
                    return false;
                });
                return;
            default:
                break;
        }
        if (!SmsInsights.canReadInbox(ctx)) {
            c.reply(c.t("மெசேஜ்களைப் படிக்க அனுமதி இல்லை. அமைப்புகளில் 'Allow feature permissions' அழுத்துங்கள்.",
                    "I need permission to read your messages first. In Settings, tap Allow feature permissions."));
            return;
        }
        c.progress(c.t("வங்கி மெசேஜ்களில் தொடர் கட்டணங்களைத் தேடுகிறேன்...", "Looking for recurring charges in your bank messages..."), null);
        boolean ta = c.tamil();
        SubscriptionAlerts.WORK.execute(() -> {
            String text;
            try {
                LocalDate today = LocalDate.now();
                text = answer(i, SubscriptionAlerts.scan(ctx, today), today, ta);
            } catch (RuntimeException e) {
                text = ta ? "மன்னிக்கவும், மெசேஜ்களைப் படிக்க முடியவில்லை." : "Sorry, I couldn't read your messages.";
            }
            String reply = text;
            MainThread.get().post(() -> c.reply(reply));
        });
    }

    /** The spoken answer for LIST / TOTAL / NEXT. */
    static String answer(SubIntent i, List<Subscription> subs, LocalDate today, boolean ta) {
        switch (i.type) {
            case TOTAL:
                return SubText.total(subs, ta);
            case NEXT: {
                if (!i.name.isEmpty()) {
                    Subscription s = SubscriptionDetector.find(subs, i.name);
                    if (s == null) {
                        return ta ? "உங்கள் மெசேஜ்களில் " + i.name + " கட்டணம் எதுவும் தொடர்ந்து வருவதாகத் தெரியவில்லை."
                                : "I don't see a recurring " + i.name + " charge in your bank messages.";
                    }
                    return SubText.next(s, today, ta);
                }
                int days = i.days > 0 ? i.days : 30;
                return SubText.upcoming(SubscriptionDetector.renewingBetween(subs, today, today.plusDays(days)), days, today, ta);
            }
            default:
                return SubText.list(subs, today, ta);
        }
    }

    private static void stopTracking(Conversation c, Context ctx, String name) {
        if (name == null || name.isEmpty()) {
            c.reply(c.t("எதை நிறுத்த வேண்டும்? உதாரணமாக, Netflix கணக்கிடுவதை நிறுத்து என்று சொல்லுங்கள்.",
                    "Which one? Say something like: stop tracking Netflix."));
            return;
        }
        SubscriptionAlerts.WORK.execute(() -> SubscriptionAlerts.setIgnored(ctx, name, true));
        c.reply(c.t("சரி, " + name + " ஐ இனி சப்ஸ்கிரிப்ஷனாகக் கணக்கிட மாட்டேன். வேண்டுமென்றால் '" + name + " மீண்டும் கணக்கிடு' என்று சொல்லுங்கள்.",
                "Okay, I've stopped tracking " + name + ". Say \"start tracking " + name + " again\" if you change your mind."));
    }
}
