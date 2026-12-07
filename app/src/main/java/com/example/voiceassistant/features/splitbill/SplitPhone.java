package com.example.voiceassistant.features.splitbill;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;

import com.example.voiceassistant.assist.MessagingApps;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.features.api.JsonStore;
import com.example.voiceassistant.features.profile.OwnerProfile;
import com.example.voiceassistant.models.Contact;
import com.example.voiceassistant.services.AssistantAccessibilityService;
import com.example.voiceassistant.utils.ContactAliases;
import com.example.voiceassistant.utils.ContactHelper;
import com.example.voiceassistant.utils.Conversation;

import java.util.List;
import java.util.Locale;

/**
 * The real phone behind split bills: the ledger in the feature's own store, the owner's UPI ID
 * (saved here, else the profile's "upi", else the one saved with the pay feature as "my UPI"), and
 * sending a request on WhatsApp (SMS when WhatsApp isn't installed): the chat opens with the text
 * and accessibility presses Send. Only ever sends after the user's yes to that exact text.
 */
final class SplitPhone implements SplitFlow.Env {
    static final String STORE = "splitbill";
    private static final String KEY_LEDGER = "ledger";
    private static final String KEY_UPI = "owner_upi";

    private final Context ctx;

    SplitPhone(Context context) {
        this.ctx = context.getApplicationContext();
    }

    private JsonStore store() {
        return JsonStore.of(ctx, STORE);
    }

    @Override
    public synchronized List<SplitLedger.Entry> ledger() {
        return SplitLedger.decode(store().string(KEY_LEDGER, ""));
    }

    @Override
    public synchronized void saveLedger(List<SplitLedger.Entry> entries) {
        store().put(KEY_LEDGER, SplitLedger.encode(entries));
    }

    @Override
    public String ownerUpi() {
        String v = store().string(KEY_UPI, "");
        if (!v.isEmpty()) return v;
        for (String key : new String[]{"upi", "upi_id", "upi id"}) {
            v = OwnerProfile.get(ctx, key);
            if (v.contains("@")) return v;
        }
        JsonStore pay = JsonStore.of(ctx, "pay");
        String owner = Jarvis.ownerName(ctx).toLowerCase(Locale.ROOT).trim();
        for (String key : new String[]{"vpa_my", "vpa_me", "vpa_mine", "vpa_" + owner}) {
            v = pay.string(key, "");
            if (v != null && v.contains("@")) return v;
        }
        return "";
    }

    @Override
    public void saveOwnerUpi(String vpa) {
        store().put(KEY_UPI, vpa);
    }

    private MessagingApps.App app() {
        return MessagingApps.installed(ctx).contains(MessagingApps.App.WHATSAPP) ? MessagingApps.App.WHATSAPP : MessagingApps.App.SMS;
    }

    @Override
    public String channel() {
        return app().english;
    }

    @Override
    public long now() {
        return System.currentTimeMillis();
    }

    @Override
    public void send(Conversation c, String person, String text, Runnable next) {
        // Contacts are read off the main thread; the chat is opened back on it.
        new Thread(() -> {
            Contact contact = find(person);
            MainThread.get().post(() -> sendTo(c, person, contact, text, next));
        }, "splitbill-send").start();
    }

    private void sendTo(Conversation c, String person, Contact contact, String text, Runnable next) {
        String number = contact == null || contact.getPhoneNumber() == null ? "" : contact.getPhoneNumber().trim();
        if (number.replaceAll("[^0-9]", "").length() < 6) {
            c.say(c.t(person + " எண் காண்டாக்ட்டில் இல்லை, அதனால் அனுப்ப முடியவில்லை.",
                    "I couldn't find " + person + "'s number in your contacts, so I skipped that one."), true, next);
            return;
        }
        MessagingApps.App app = app();
        String pkg = MessagingApps.openChat(ctx, app, number, contact.getId(), text);
        if (pkg == null) {
            c.say(c.t(app.label(true) + " திறக்க முடியவில்லை.", "I couldn't open " + app.english + "."), true, next);
            return;
        }
        if (pkg.isEmpty() || !AssistantAccessibilityService.isRunning()) {
            c.say(c.t("மெசேஜை தட்டச்சு செய்துள்ளேன்; Send அழுத்துங்கள்.", "I've typed it in " + app.english + ". Please tap send."), true, next);
            return;
        }
        boolean armed = AssistantAccessibilityService.pressSendWhenReady(pkg, ok -> MainThread.get().post(() -> {
            AssistantAccessibilityService.performGlobal(AccessibilityService.GLOBAL_ACTION_HOME);
            c.say(ok ? c.t(person + " அவர்களுக்கு அனுப்பினேன்.", "Sent to " + person + ".")
                    : c.t("Send பட்டன் கிடைக்கவில்லை; நீங்களே அழுத்துங்கள்.", "I couldn't find the send button, so please tap it."), true, next);
        }));
        if (!armed) {
            c.say(c.t("மெசேஜ் தயார்; Send அழுத்துங்கள்.", "Your message is ready in " + app.english + ". Please tap send."), true, next);
        }
    }

    private Contact find(String person) {
        if (!ContactHelper.hasPermission(ctx)) return null;
        String alias = ContactAliases.resolve(ctx, person);
        return ContactHelper.findContactByName(ctx, alias != null ? alias : person);
    }
}
