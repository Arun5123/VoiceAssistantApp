package com.example.voiceassistant.features.delivery;

import android.content.Context;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.cards.Card;
import com.example.voiceassistant.features.cards.DetailCard;
import com.example.voiceassistant.features.delivery.DeliveryRules.Bucket;
import com.example.voiceassistant.features.delivery.DeliveryRules.Summary;
import com.example.voiceassistant.features.lockscreen.LockGate;
import com.example.voiceassistant.features.sms.SmsInsights;
import com.example.voiceassistant.services.NotificationReaderService;
import com.example.voiceassistant.utils.Conversation;

import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Order tracking from the phone's own messages (SMS, saved WhatsApp, Gmail and notification texts). "Any deliveries today",
 * "what's being delivered today" and "where is my order" / "track my Flipkart order" answer by voice and show a pop-up list.
 * "delivery heads up at 8 am" turns on the morning line. Nothing is sent, paid or opened; a delivery code is said only on an
 * unlocked phone and is never spoken on the lock screen.
 */
public class DeliveryFeature implements Feature {
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();

    @Override
    public String id() {
        return "delivery";
    }

    @Override
    public boolean overridesBuiltIns() {
        return true; // "where is my order" would otherwise open an app
    }

    @Override
    public boolean matches(String command) {
        return DeliveryCommand.parse(command) != null;
    }

    @Override
    public void handle(Conversation c, String command) {
        DeliveryCommand cmd = DeliveryCommand.parse(command);
        if (cmd == null) {
            c.reply(c.t("புரியவில்லை.", "Sorry, I didn't get that."));
            return;
        }
        Context ctx = c.context().getApplicationContext();
        switch (cmd.kind) {
            case HEADS_UP_ON:
                DeliverySchedule.set(ctx, true, cmd.hour, cmd.minute);
                c.reply(c.t("சரி, தினமும் காலை " + clock(cmd.hour, cmd.minute) + "க்கு இன்றைய டெலிவரிகளைச் சொல்வேன்.",
                        "Okay, every morning at " + clock(cmd.hour, cmd.minute) + " I'll tell you what's expected today."));
                return;
            case HEADS_UP_OFF:
                DeliverySchedule.set(ctx, false, 8, 0);
                c.reply(c.t("சரி, காலை டெலிவரி நினைவூட்டல் நிறுத்தப்பட்டது.", "Okay, I've turned off the morning delivery heads-up."));
                return;
            default:
                lookUp(c, ctx, cmd);
        }
    }

    private void lookUp(Conversation c, Context ctx, DeliveryCommand cmd) {
        boolean tamil = c.tamil();
        boolean locked = LockGate.isLocked(ctx);
        boolean canRead = SmsInsights.canReadInbox(ctx) || NotificationReaderService.isEnabled(ctx);
        String appLabel = title(cmd.app);
        c.progress(c.t("டெலிவரிகளைப் பார்க்கிறேன்...", "Checking your deliveries..."), null);
        IO.execute(() -> {
            try {
                long now = System.currentTimeMillis();
                TimeZone tz = TimeZone.getDefault();
                List<DeliveryItem> merged = DeliverySource.orders(DeliverySource.gather(ctx, now), now, tz);
                if (cmd.kind == DeliveryCommand.Kind.TODAY) {
                    Summary s = DeliveryRules.summarize(merged, now, tz);
                    String text = withCodes(DeliveryText.today(s, now, tz, tamil, locked), s, tamil, locked);
                    if (!canRead && merged.isEmpty()) text = noAccess(tamil);
                    String finalText = text;
                    MainThread.get().post(() -> {
                        c.reply(finalText);
                        if (DeliveryRules.isToday(s) || !s.get(Bucket.UPCOMING).isEmpty()) DetailCard.show(ctx, DeliveryCards.list(s, now, tz, tamil));
                    });
                } else {
                    List<DeliveryItem> items = DeliveryRules.forApp(merged, cmd.app);
                    Summary s = DeliveryRules.summarize(items, now, tz);
                    String text = withCodes(DeliveryText.track(items, now, tz, tamil, locked, appLabel), s, tamil, locked);
                    if (!canRead && merged.isEmpty()) text = noAccess(tamil);
                    String finalText = text;
                    Card card = items.isEmpty() ? null : DeliveryCards.list(s, now, tz, tamil);
                    MainThread.get().post(() -> {
                        c.reply(finalText);
                        if (card != null) DetailCard.show(ctx, card);
                    });
                }
            } catch (RuntimeException e) {
                MainThread.get().post(() -> c.reply(c.t("மன்னிக்கவும், டெலிவரி மெசேஜ்களைப் படிக்க முடியவில்லை.",
                        "Sorry, I couldn't read your delivery messages.")));
            }
        });
    }

    /** Adds the codes of today's arrivals to the answer, on an unlocked phone only. */
    private static String withCodes(String text, Summary s, boolean tamil, boolean locked) {
        if (locked) return text;
        String codes = DeliveryText.codes(s.get(Bucket.ARRIVING_TODAY), tamil);
        return codes.isEmpty() ? text : text + " " + codes;
    }

    private static String noAccess(boolean tamil) {
        return tamil ? "மெசேஜ்களைப் படிக்க அனுமதி இல்லை. அமைப்புகளில் அனுமதிகளை இயக்குங்கள்."
                : "I can't read your messages yet. Turn on the feature permissions and notification access in Settings.";
    }

    /** "flipkart" -> "Flipkart", "blue dart" -> "Blue Dart"; "" stays "". */
    static String title(String app) {
        if (app == null || app.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (String w : app.split(" ")) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1).toLowerCase(Locale.ROOT));
        }
        return sb.toString();
    }

    static String clock(int hour, int minute) {
        int h12 = hour % 12 == 0 ? 12 : hour % 12;
        return h12 + (minute == 0 ? "" : ":" + (minute < 10 ? "0" : "") + minute) + (hour < 12 ? " AM" : " PM");
    }
}
