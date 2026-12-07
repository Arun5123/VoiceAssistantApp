package com.example.voiceassistant.features.vault;

import android.content.Context;
import android.content.Intent;

import com.example.voiceassistant.assist.ScreenGate;
import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.docscan.DocScanActivity;
import com.example.voiceassistant.utils.Conversation;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * The document vault: Aadhaar, PAN, driving licence, passport, vehicle RC, insurance policies and
 * warranty cards, read on the phone and kept encrypted on it. Nothing is ever sent anywhere, and
 * answers need an unlocked phone.
 *
 * <p>What the user can say:
 * <ul>
 *   <li>"Save my Aadhaar", "scan my PAN card", "save my car insurance policy", "save the warranty card
 *       for my fridge" (opens the scanner), "save my PAN number ABCDE1234F" (by voice)</li>
 *   <li>"What's my PAN number?", "tell me my Aadhaar number" (last four digits; "read the full
 *       Aadhaar number" for all of it), "what's my car insurance policy number?"</li>
 *   <li>"When does my car insurance expire?", "is my laptop still under warranty?", "when does my
 *       passport expire?"</li>
 *   <li>"What's my health insurance premium?", "who is my car insurer?", "my passport details"</li>
 *   <li>"My car insurance expires on 14 March 2027" (sets the date for the reminders)</li>
 *   <li>"What documents have I saved?", "delete my passport details" (after a yes)</li>
 * </ul>
 * Reminders come 30, 7 and 1 day before an expiry ({@link VaultReminders}).
 */
public class VaultFeature implements Feature {

    @Override
    public String id() {
        return "vault";
    }

    @Override
    public boolean matches(String command) {
        return VaultCommand.parse(command, LocalDate.now()) != null;
    }

    @Override
    public boolean overridesBuiltIns() {
        return true; // before memory ("remember my PAN number is ..."), notes, bills and the camera's "scan"
    }

    @Override
    public void handle(Conversation c, String command) {
        VaultCommand cmd = VaultCommand.parse(command, LocalDate.now());
        if (cmd == null) {
            c.reply(c.t("மன்னிக்கவும், புரியவில்லை.", "Sorry, I didn't catch that."));
            return;
        }
        Context ctx = c.context();
        if (ctx != null && ScreenGate.locked(ctx)) {
            c.reply(c.t("போன் லாக் ஆக இருக்கும்போது உங்கள் ஆவணங்களைச் சொல்ல மாட்டேன். அன்லாக் செய்து மீண்டும் கேளுங்கள்.",
                    "Your documents stay private while the phone is locked. Unlock it and ask me again."));
            return;
        }
        switch (cmd.action) {
            case SAVE:
                if (cmd.number != null) saveSpoken(c, cmd);
                else openScanner(c, cmd);
                break;
            case LIST:
                withDocs(c, docs -> c.reply(VaultSpeech.list(c::t, docs)));
                break;
            case DELETE:
                withDocs(c, docs -> delete(c, cmd, pick(docs, cmd)));
                break;
            case SET_EXPIRY:
                setExpiry(c, cmd);
                break;
            default:
                withDocs(c, docs -> answer(c, cmd, pick(docs, cmd), docs));
                break;
        }
    }

    // ------------------------------------------------------------------ saving

    private void openScanner(Conversation c, VaultCommand cmd) {
        Intent scan = new Intent(c.context(), DocScanActivity.class)
                .putExtra(DocScanActivity.EXTRA_VAULT, true)
                .putExtra(DocScanActivity.EXTRA_VAULT_TYPE, cmd.type.name())
                .putExtra(DocScanActivity.EXTRA_VAULT_QUALIFIER, cmd.qualifier)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        boolean ok;
        try {
            c.context().startActivity(scan);
            ok = true;
        } catch (RuntimeException e) {
            ok = false;
        }
        String what = cmd.qualifier != null && !cmd.type.single ? cmd.qualifier + " " + cmd.type.english : cmd.type.english;
        c.launchAndEnd(ok, c.t("ஸ்கேனரைத் திறக்கிறேன். " + cmd.type.tamil + "-ஐ சமமாக வைத்து ஸ்கேன் செய்து 'Done' அழுத்துங்கள்; போனிலேயே படித்து பூட்டி வைக்கிறேன்.",
                "Opening the scanner. Hold your " + what + " flat, scan it and tap Done. I'll read it on the phone and keep it locked here."));
    }

    private void saveSpoken(Conversation c, VaultCommand cmd) {
        if (cmd.type == DocType.AADHAAR && !Verhoeff.valid(cmd.number)) {
            c.reply(c.t("அது சரியான ஆதார் எண்ணாகத் தெரியவில்லை. மீண்டும் சொல்லுங்கள், அல்லது 'save my Aadhaar' என்று சொல்லி ஸ்கேன் செய்யுங்கள்.",
                    "That doesn't look like a valid Aadhaar number. Say it again, or say \"save my Aadhaar\" and I'll scan the card."));
            return;
        }
        Context app = c.context().getApplicationContext();
        VaultDoc doc = new VaultDoc(cmd.type);
        doc.number = cmd.number;
        VaultIntake.applyQualifier(doc, cmd.qualifier);
        VaultReminders.WORK.execute(() -> {
            VaultStore.Loaded loaded = VaultStore.open(app);
            if (!loaded.ok()) {
                MainThread.get().post(() -> c.reply(notOpened(c::t, loaded.state)));
                return;
            }
            List<VaultDoc> docs = loaded.docs;
            // Saying a PAN again keeps the name and dates read from the card earlier.
            for (VaultDoc old : docs) {
                if (old.type == doc.type && doc.type.single) {
                    doc.name = old.name;
                    doc.expiry = old.expiry;
                    doc.fields.putAll(old.fields);
                    doc.id = old.id;
                }
            }
            boolean ok = VaultStore.upsert(app, doc);
            if (ok) VaultReminders.reschedule(app);
            String said = VaultSpeech.spokenNumber(doc, false);
            MainThread.get().post(() -> c.reply(ok
                    ? c.t("உங்கள் " + VaultSpeech.tamilLabel(doc) + " சேமித்தேன்: " + said + ". இந்த போனில் மட்டும் பூட்டி வைத்துள்ளேன்.",
                    "Saved your " + doc.label + ": " + said + ". It stays locked on this phone.")
                    : c.t("மன்னிக்கவும், சேமிக்க முடியவில்லை.", "Sorry, I couldn't save it.")));
        });
    }

    private void setExpiry(Conversation c, VaultCommand cmd) {
        Context app = c.context().getApplicationContext();
        VaultReminders.WORK.execute(() -> {
            VaultStore.Loaded loaded = VaultStore.open(app);
            if (!loaded.ok()) {
                MainThread.get().post(() -> c.reply(notOpened(c::t, loaded.state)));
                return;
            }
            List<VaultDoc> docs = loaded.docs;
            List<VaultDoc> found = pick(docs, cmd);
            String line;
            if (found.size() > 1) {
                line = c.t("எதற்கு என்று சொல்லுங்கள்: " + labels(found) + ".",
                        "Which one? You have " + labels(found) + ". Say, for example, \"my " + found.get(0).label + " expires on\" and the date.");
            } else {
                VaultDoc doc = found.isEmpty() ? new VaultDoc(cmd.type) : found.get(0);
                if (found.isEmpty()) VaultIntake.applyQualifier(doc, cmd.qualifier);
                doc.expiry = cmd.date;
                boolean ok = VaultStore.upsert(app, doc);
                if (ok) VaultReminders.reschedule(app);
                boolean future = !cmd.date.isBefore(LocalDate.now());
                line = !ok ? c.t("மன்னிக்கவும், சேமிக்க முடியவில்லை.", "Sorry, I couldn't save that.")
                        : c.t("சரி, உங்கள் " + VaultSpeech.tamilLabel(doc) + " " + VaultSpeech.date(cmd.date) + " அன்று காலாவதியாகிறது என்று குறித்தேன்."
                                + (future ? " 30, 7, 1 நாள் முன் நினைவூட்டுகிறேன்." : ""),
                        "Got it: your " + doc.label + " expires on " + VaultSpeech.date(cmd.date) + "."
                                + (future ? " I'll remind you 30, 7 and 1 day before." : ""));
            }
            String say = line;
            MainThread.get().post(() -> c.reply(say));
        });
    }

    // ------------------------------------------------------------------ answers

    private void answer(Conversation c, VaultCommand cmd, List<VaultDoc> found, List<VaultDoc> all) {
        if (found.isEmpty()) {
            c.reply(missing(c, cmd, all));
            return;
        }
        LocalDate today = LocalDate.now();
        if (cmd.action == VaultCommand.Action.NUMBER && found.size() == 1 && found.get(0).type == DocType.AADHAAR
                && !cmd.full && !found.get(0).masked && found.get(0).number != null) {
            VaultDoc doc = found.get(0);
            c.ask(VaultSpeech.number(c::t, doc, false) + " " + c.t("முழு எண்ணையும் சொல்லட்டுமா?", "Shall I read the full number?"),
                    reply -> fullNumberReply(c, doc, reply));
            return;
        }
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < found.size() && i < 3; i++) {
            VaultDoc d = found.get(i);
            String line;
            switch (cmd.action) {
                case NUMBER: line = VaultSpeech.number(c::t, d, cmd.full); break;
                case EXPIRY: line = VaultSpeech.expiry(c::t, d, today); break;
                default: line = VaultSpeech.details(c::t, d, cmd.detail, today); break;
            }
            if (b.length() > 0) b.append(' ');
            b.append(line);
        }
        c.reply(b.toString());
    }

    private boolean fullNumberReply(Conversation c, VaultDoc doc, String reply) {
        String r = reply.toLowerCase(Locale.ROOT);
        if (c.isYes(reply) || r.matches(".*\\b(?:full|whole|read it|all of it|complete)\\b.*")) {
            if (ScreenGate.locked(c.context())) {
                c.reply(c.t("போன் லாக் ஆகிவிட்டது. அன்லாக் செய்து மீண்டும் கேளுங்கள்.", "Your phone is locked now. Unlock it and ask me again."));
            } else {
                c.reply(VaultSpeech.number(c::t, doc, true));
            }
            return true;
        }
        if (c.isNo(reply)) {
            c.reply(c.t("சரி.", "Okay."));
            return true;
        }
        return false;
    }

    private String missing(Conversation c, VaultCommand cmd, List<VaultDoc> all) {
        List<VaultDoc> sameType = new ArrayList<>();
        for (VaultDoc d : all) if (d.type == cmd.type) sameType.add(d);
        String asked = cmd.qualifier != null && !cmd.type.single ? cmd.qualifier + " " + cmd.type.english : cmd.type.english;
        if (!sameType.isEmpty()) {
            return c.t("உங்கள் " + asked + " சேமிக்கப்படவில்லை; என்னிடம் " + labels(sameType) + " உள்ளது.",
                    "I don't have your " + asked + " saved. I have " + labels(sameType) + ".");
        }
        return c.t("உங்கள் " + cmd.type.tamil + " இன்னும் சேமிக்கப்படவில்லை. 'save my " + cmd.type.english + "' என்று சொன்னால் ஸ்கேன் செய்கிறேன்.",
                "I don't have your " + asked + " saved yet. Say \"save my " + cmd.type.english + "\" and I'll scan it.");
    }

    // ------------------------------------------------------------------ deleting

    private void delete(Conversation c, VaultCommand cmd, List<VaultDoc> found) {
        if (found.isEmpty()) {
            c.reply(c.t("அந்த ஆவணம் என்னிடம் இல்லை.", "I don't have that document saved, so there's nothing to delete."));
            return;
        }
        if (found.size() == 1) {
            confirmDelete(c, found);
            return;
        }
        c.ask(c.t("எதை அழிக்கட்டும்: " + labels(found) + "?", "Which one should I delete: " + labels(found) + "?"), reply -> {
            String r = reply.toLowerCase(Locale.ROOT);
            if (c.isNo(reply) || r.matches(".*\\b(?:none|neither|cancel|never mind|leave it)\\b.*")) {
                c.reply(c.t("சரி, எதையும் அழிக்கவில்லை.", "Okay, I've kept them all."));
                return true;
            }
            if (r.matches(".*\\b(?:all|both|everything|all of them)\\b.*")) {
                confirmDelete(c, found);
                return true;
            }
            List<VaultDoc> chosen = new ArrayList<>();
            for (VaultDoc d : found) {
                for (String w : r.split("\\s+")) {
                    if (w.length() >= 2 && !w.matches("the|my|one|delete|remove|insurance|warranty|policy|card") && d.describedBy(w)) {
                        chosen.add(d);
                        break;
                    }
                }
            }
            if (chosen.size() != 1) return false;
            confirmDelete(c, chosen);
            return true;
        });
    }

    private void confirmDelete(Conversation c, List<VaultDoc> docs) {
        String what = labels(docs);
        c.ask(c.t(what + " விவரங்களை இந்த போனிலிருந்து அழிக்கட்டுமா?", "Delete your " + what + " details from this phone?"), reply -> {
            if (c.isYes(reply)) {
                Context app = c.context().getApplicationContext();
                VaultReminders.WORK.execute(() -> {
                    boolean ok = true;
                    for (VaultDoc d : docs) ok &= VaultStore.delete(app, d.id);
                    VaultReminders.reschedule(app);
                    boolean done = ok;
                    MainThread.get().post(() -> c.reply(done ? c.t("அழித்துவிட்டேன்.", "Done, I've deleted your " + what + " details.")
                            : c.t("மன்னிக்கவும், அழிக்க முடியவில்லை.", "Sorry, I couldn't delete it.")));
                });
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி, வைத்திருக்கிறேன்.", "Okay, I've kept it."));
                return true;
            }
            return false;
        });
    }

    // ------------------------------------------------------------------ helpers

    /** Loads the vault off the main thread, then runs {@code then} on it. */
    private void withDocs(Conversation c, Consumer<List<VaultDoc>> then) {
        Context app = c.context().getApplicationContext();
        VaultReminders.WORK.execute(() -> {
            VaultStore.Loaded loaded = VaultStore.open(app);
            MainThread.get().post(() -> {
                if (loaded.ok()) then.accept(loaded.docs);
                else c.reply(notOpened(c::t, loaded.state));
            });
        });
    }

    /**
     * Review S6: the vault's key works only on an unlocked phone, so a lock between the check in {@link #handle} and
     * the read (or a Keystore hiccup) ends here, politely, instead of answering "nothing saved".
     */
    static String notOpened(VaultSpeech.Lang lang, VaultStore.State state) {
        return state == VaultStore.State.LOCKED
                ? lang.t("உங்கள் ஆவணங்கள் போன் அன்லாக் ஆக இருக்கும்போது மட்டுமே திறக்கும். அன்லாக் செய்து மீண்டும் கேளுங்கள்.",
                "Your document vault opens only when the phone is unlocked. Unlock it and ask me again.")
                : lang.t("மன்னிக்கவும், இப்போது ஆவணங்களைத் திறக்க முடியவில்லை. சிறிது நேரத்தில் மீண்டும் முயலுங்கள்.",
                "Sorry, I couldn't open your documents just now. Try again in a moment.");
    }

    /** The saved documents the command is about (newest first). */
    static List<VaultDoc> pick(List<VaultDoc> docs, VaultCommand cmd) {
        List<VaultDoc> out = new ArrayList<>();
        for (int i = docs.size() - 1; i >= 0; i--) {
            VaultDoc d = docs.get(i);
            if (d.type == cmd.type && d.describedBy(cmd.qualifier)) out.add(d);
        }
        return out;
    }

    static String labels(List<VaultDoc> docs) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < docs.size(); i++) {
            if (i > 0) b.append(i == docs.size() - 1 ? " and " : ", ");
            b.append(docs.get(i).label);
        }
        return b.toString();
    }
}
