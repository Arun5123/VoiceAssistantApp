package com.example.voiceassistant.features.vault;

import android.content.Context;
import android.util.Log;

import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.utils.Conversation;

import java.time.LocalDate;
import java.util.Locale;

/**
 * After a vault scan: reads the document from the on-phone OCR text, tells the user what it found
 * and saves it on a yes. When Jarvis can't talk right now, it saves and says so in a notification
 * (it's only stored, encrypted, on this phone; "delete my ... details" removes it).
 */
public final class VaultIntake {
    private VaultIntake() {}

    private static final String TAG = "VaultIntake";
    static final int MAX_RAW = 4000;
    private static final int NOTIFICATION_ID = 0x7A02;

    /** Called on a background thread with the scanner's OCR text (may be empty). */
    public static void onScanned(Context context, DocType hint, String qualifier, String ocrText) {
        Context app = context.getApplicationContext();
        boolean tamil = Jarvis.tamil(app);
        VaultSpeech.Lang lang = (ta, en) -> tamil ? ta : en;
        VaultDoc doc = DocExtractor.extract(ocrText, hint);
        if (doc == null) {
            String what = hint == null ? lang.t("ஆவணத்தை", "the document") : lang.t(hint.tamil + "-ஐ", "your " + hint.english);
            Jarvis.announce(lang.t("மன்னிக்கவும், " + what + " படிக்க முடியவில்லை. நல்ல வெளிச்சத்தில், சமமாக வைத்து மீண்டும் ஸ்கேன் செய்யுங்கள்.",
                    "Sorry, I couldn't read " + what + ". Try again in good light, with it flat and filling the frame."));
            return;
        }
        applyQualifier(doc, qualifier);
        doc.rawText = ocrText.length() > MAX_RAW ? ocrText.substring(0, MAX_RAW) : ocrText;
        String found = foundLine(lang, doc, hint, LocalDate.now());
        MainThread.get().post(() -> {
            boolean talking = Jarvis.converse(c -> c.ask(found + " " + c.t("சேமிக்கட்டுமா?", "Shall I save it?"), reply -> answer(c, doc, reply)));
            if (!talking) VaultReminders.WORK.execute(() -> saveQuietly(app, lang, doc));
        });
    }

    /** "I read your PAN card: Ravi Kumar, number A B C ... (it looks like a PAN card, not a passport)". */
    static String foundLine(VaultSpeech.Lang lang, VaultDoc doc, DocType hint, LocalDate today) {
        StringBuilder b = new StringBuilder();
        if (hint != null && hint != doc.type) {
            b.append(lang.t("இது " + doc.type.tamil + " போல் உள்ளது. ", "That looks like a " + doc.type.english + ", not a " + hint.english + ". "));
        }
        b.append(lang.t("படித்தது: ", "I read: ")).append(VaultSpeech.summary(lang, doc, today, false));
        if (doc.uncertain) {
            b.append(lang.t(" எண்ணைச் சரியாகப் படித்தேனா என்று உறுதியில்லை, சரிபார்த்துக் கொள்ளுங்கள்.",
                    " I'm not fully sure I read the number right, so please check it."));
        }
        return b.toString();
    }

    static void applyQualifier(VaultDoc doc, String qualifier) {
        if (qualifier == null || qualifier.isEmpty()) return;
        if (doc.type == DocType.INSURANCE && doc.field(VaultDoc.KIND) == null) {
            doc.put(VaultDoc.KIND, qualifier);
            doc.label = qualifier + " insurance";
        } else if (doc.type == DocType.WARRANTY && doc.field(VaultDoc.ITEM) == null) {
            doc.put(VaultDoc.ITEM, qualifier);
            String brand = doc.field(VaultDoc.BRAND);
            doc.label = WarrantyExtractor.label(brand, qualifier.length() <= 3 ? qualifier.toUpperCase(Locale.ROOT) : qualifier);
        } else if (doc.type == DocType.VEHICLE_RC && doc.field(VaultDoc.KIND) == null) {
            doc.put(VaultDoc.KIND, qualifier);
            doc.label = qualifier + " RC";
        }
    }

    private static boolean answer(Conversation c, VaultDoc doc, String reply) {
        if (c.isYes(reply)) {
            Context app = c.context().getApplicationContext();
            VaultReminders.WORK.execute(() -> {
                boolean ok = VaultStore.upsert(app, doc);
                if (ok) VaultReminders.reschedule(app);
                MainThread.get().post(() -> c.reply(ok ? savedLine(c::t, doc) : c.t("மன்னிக்கவும், சேமிக்க முடியவில்லை.", "Sorry, I couldn't save it.")));
            });
            return true;
        }
        if (c.isNo(reply)) {
            c.reply(c.t("சரி, சேமிக்கவில்லை.", "Okay, I haven't saved it."));
            return true;
        }
        return false;
    }

    /** "Saved. I'll remind you 30, 7 and 1 day before it expires." / asks for the expiry when it's missing. */
    static String savedLine(VaultSpeech.Lang lang, VaultDoc doc) {
        String base = lang.t("சேமித்தேன்; இந்த போனில் மட்டும் பூட்டி வைத்துள்ளேன்.", "Saved, locked on this phone only.");
        if (doc.expiry != null && !doc.expiry.isBefore(LocalDate.now())) {
            return base + lang.t(" காலாவதிக்கு 30, 7, 1 நாள் முன் நினைவூட்டுகிறேன்.", " I'll remind you 30, 7 and 1 day before it expires.");
        }
        if (doc.type.expires() && doc.expiry == null) {
            return base + lang.t(" காலாவதி தேதியைப் படிக்க முடியவில்லை; 'my " + doc.label + " expires on' என்று தேதியுடன் சொல்லுங்கள்.",
                    " I couldn't read the expiry date. Tell me \"my " + doc.label + " expires on\" and the date, and I'll remind you before it.");
        }
        return base;
    }

    private static void saveQuietly(Context app, VaultSpeech.Lang lang, VaultDoc doc) {
        try {
            if (!VaultStore.upsert(app, doc)) return;
            VaultReminders.reschedule(app);
            Jarvis.notify(app, NOTIFICATION_ID, lang.t("ஆவணம் சேமிக்கப்பட்டது", "Document saved"),
                    lang.t("உங்கள் " + VaultSpeech.tamilLabel(doc) + " சேமிக்கப்பட்டது. தவறு என்றால் 'delete my " + doc.label + " details' என்று சொல்லுங்கள்.",
                            "Saved your " + doc.label + " in the vault. If it's wrong, say \"delete my " + doc.label + " details\"."));
        } catch (RuntimeException e) {
            Log.e(TAG, "Couldn't save the scan", e);
        }
    }
}
