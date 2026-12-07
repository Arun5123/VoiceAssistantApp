package com.example.voiceassistant.features.companion;

import android.content.Context;
import android.content.Intent;
import android.util.Log;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.companion.store.MsgLog;
import com.example.voiceassistant.features.companion.store.MsgRecord;
import com.example.voiceassistant.features.companion.store.MsgStore;
import com.example.voiceassistant.features.companion.store.Source;
import com.example.voiceassistant.features.companion.wadelete.WaDelete;
import com.example.voiceassistant.features.lockscreen.LockGate;
import com.example.voiceassistant.services.NotificationReaderService;
import com.example.voiceassistant.utils.Confirm;
import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.ConversationState;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/**
 * The companion: Jarvis keeps every incoming message (WhatsApp, Gmail per account, SMS, other mail) on the phone, encrypted, and
 * reports on request.
 * <ul>
 *   <li>"turn on / off companion mode": while on, a new important message is said once (never promotions, never on a locked
 *       phone, never in driving / busy / focus / call / Do Not Disturb / night);</li>
 *   <li>"companion report", "what's new" (mode on), "what came on Gmail", "SMS messages today", "check my WhatsApp new messages":
 *       grouped counts, promotions counted not read; "read them" reads them three at a time;</li>
 *   <li>"add this to promotional", "add Flipkart to promotional", "Flipkart is not promotional";</li>
 *   <li>"show my promotional messages": a one-line gist each, then "Shall I delete them?" and on a spoken yes the WhatsApp ones
 *       are deleted for me on the phone, SMS and mail only leave Jarvis's list;</li>
 *   <li>"full report" adds the money due this week and next.</li>
 *   <li>"delete everything older than a week": saved messages older than that go for good after a spoken yes; every message
 *       expires on its own after 30 days anyway (D4 / R9), so an age at or past that answers with the expiry;</li>
 *   <li>"keep my messages for two weeks": how long a saved message lives (30 days unless the owner says otherwise); a shorter
 *       window asks first because the older ones go.</li>
 * </ul>
 * Nothing leaves the phone.
 */
public class CompanionFeature implements Feature {
    private static final String TAG = "CompanionFeature";
    private static final String OWNER = "companion";
    private static final int BATCH = 3;
    private static final long NEW_WINDOW_MS = 3L * 24 * 3_600_000L;

    @Override
    public String id() {
        return "companion";
    }

    @Override
    public boolean overridesBuiltIns() {
        return true; // "what's new" and "any new messages" would otherwise reach the notification reader
    }

    @Override
    public boolean matches(String command) {
        CompanionCommand.Cmd cmd = CompanionCommand.parse(command, Companion.sessionOpen());
        if (cmd == null) return false;
        return !cmd.general || Companion.modeHint;
    }

    @Override
    public void handle(Conversation c, String command) {
        CompanionCommand.Cmd cmd = CompanionCommand.parse(command, Companion.sessionOpen());
        if (cmd == null) {
            c.reply(c.t("புரியவில்லை.", "Sorry, I didn't get that."));
            return;
        }
        Context ctx = c.context().getApplicationContext();
        try {
            switch (cmd.kind) {
                case MODE_ON: modeOn(c, ctx); break;
                case MODE_OFF:
                    Companion.setMode(ctx, false);
                    c.reply(c.t("கம்பானியன் மோட் நிறுத்தப்பட்டது. செய்திகளை இன்னும் சேமிப்பேன், ஆனால் சொல்ல மாட்டேன்.",
                            "Companion mode is off. I'll still save your messages quietly, but I won't announce them."));
                    break;
                case STATUS: status(c, ctx); break;
                case SAVE_ON:
                    Companion.setCapturing(ctx, true);
                    c.reply(c.t("செய்திகளை மீண்டும் சேமிக்கிறேன்.", "Okay, I'm saving your incoming messages again."));
                    break;
                case SAVE_OFF:
                    Companion.setCapturing(ctx, false);
                    c.reply(c.t("செய்திகளைச் சேமிப்பதை நிறுத்தினேன். ஏற்கனவே சேமித்தவை அப்படியே உள்ளன.",
                            "I've stopped saving incoming messages. What I already saved stays until you ask me to delete it."));
                    break;
                case FORGET_ALL: forgetAll(c, ctx); break;
                case FORGET_OLDER: forgetOlder(c, ctx, cmd.ageDays); break;
                case KEEP_DAYS: keep(c, ctx, cmd.ageDays); break;
                case REPORT: report(c, ctx, cmd); break;
                case READ_THEM:
                    if (Companion.sessionOpen()) readBatch(c, ctx);
                    else c.reply(c.t("படிக்க எதுவும் இல்லை. முதலில் புதியது என்ன என்று கேளுங்கள்.", "There's nothing waiting. Ask me what's new first."));
                    break;
                case ADD_PROMO: label(c, ctx, cmd.name, true); break;
                case NOT_PROMO: label(c, ctx, cmd.name, false); break;
                case SHOW_PROMO: showPromo(c, ctx); break;
                case WA_DELETE_ON:
                    WaDelete.setEnabled(ctx, true);
                    c.reply(c.t("சரி, வாட்ஸ்அப்பில் நீக்குவது இயங்குகிறது. ஒவ்வொரு முறையும் நீங்கள் ஆம் சொன்ன பிறகே, எனக்கு மட்டும் நீக்கு அல்லது அரட்டையை நீக்கு மட்டுமே அழுத்துவேன்.",
                            "Okay, WhatsApp delete is on. I'll still ask every time, and press only Delete for me or Delete chat after your yes."));
                    break;
                case WA_DELETE_OFF:
                    WaDelete.setEnabled(ctx, false);
                    c.reply(c.t("சரி, வாட்ஸ்அப்பில் நீக்குவதை அணைத்தேன். விளம்பரச் செய்திகள் என் பட்டியலிலிருந்து மட்டும் நீங்கும்.",
                            "Okay, WhatsApp delete is off. Promotional messages will only leave my list."));
                    break;
                case WA_DELETE_STATUS:
                    c.reply(WaDelete.enabled(ctx) ? c.t("ஆம், வாட்ஸ்அப்பில் நீக்குவது இயங்குகிறது.", "Yes, WhatsApp delete is on.") : WaDelete.offLine(c.tamil()));
                    break;
                default: c.reply(c.t("புரியவில்லை.", "Sorry, I didn't get that."));
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "Companion failed", e);
            c.reply(c.t("மன்னிக்கவும், அதைச் செய்ய முடியவில்லை.", "Sorry, I couldn't do that."));
        }
    }

    // ------------------------------------------------------------------ mode

    private static void modeOn(Conversation c, Context ctx) {
        Companion.setMode(ctx, true);
        String en = "Companion mode is on. I'll tell you once about important new messages and keep promotions quiet. "
                + "I save your messages on this phone, encrypted. For Gmail, keep notifications on for each account.";
        String ta = "கம்பானியன் மோட் ஆன். முக்கியமான புதிய செய்திகளை ஒருமுறை சொல்வேன், விளம்பரங்களைச் சொல்ல மாட்டேன். "
                + "செய்திகள் இந்த போனில் மட்டும் குறியாக்கத்துடன் சேமிக்கப்படும். ஜிமெயிலில் ஒவ்வொரு கணக்குக்கும் அறிவிப்புகள் ஆன் இருக்க வேண்டும்.";
        if (!NotificationReaderService.isEnabled(ctx)) {
            en += " But notification access is off, so I can't see any messages yet. Shall I open the settings?";
            ta += " ஆனால் அறிவிப்பு அணுகல் ஆஃப், அதனால் செய்திகளைப் பார்க்க முடியாது. அமைப்புகளைத் திறக்கட்டுமா?";
            c.ask(c.t(ta, en), reply -> {
                if (c.isYes(reply)) {
                    boolean opened;
                    try {
                        ctx.startActivity(NotificationReaderService.settingsIntent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                        opened = true;
                    } catch (RuntimeException e) {
                        opened = false;
                    }
                    c.launchAndEnd(opened, c.t("அங்கே ஜார்விஸை இயக்குங்கள்.", "Turn on Jarvis there."));
                    return true;
                }
                if (c.isNo(reply)) {
                    c.reply(c.t("சரி.", "Okay."));
                    return true;
                }
                return false;
            }, ConversationState.Spec.yesNo(OWNER));
            return;
        }
        c.reply(c.t(ta, en));
    }

    private static void status(Conversation c, Context ctx) {
        boolean on = Companion.isModeOn(ctx);
        boolean saving = Companion.isCapturing(ctx);
        int days = Companion.keepDays(ctx);
        Companion.background(() -> {
            int n = MsgStore.get(ctx).size();
            MainThread.get().post(() -> c.reply(statusLine(on, saving, n, days, c.tamil())));
        });
    }

    static String statusLine(boolean on, boolean saving, int n, int days, boolean tamil) {
        if (tamil) {
            return "கம்பானியன் மோட் " + (on ? "ஆன்" : "ஆஃப்") + ". கடந்த " + days + (days == 1 ? " நாளில் " : " நாட்களில் ")
                    + n + (n == 1 ? " செய்தி சேமிக்கப்பட்டுள்ளது." : " செய்திகள் சேமிக்கப்பட்டுள்ளன.")
                    + (saving ? "" : " புதியவற்றைச் சேமிப்பதில்லை.");
        }
        return "Companion mode is " + (on ? "on" : "off") + ". I've saved " + n + " messages from the last "
                + days + (days == 1 ? " day" : " days") + "."
                + (saving ? "" : " I'm not saving new ones right now.");
    }

    private static void forgetAll(Conversation c, Context ctx) {
        Confirm.ask(c, OWNER, c.t("சேமித்த எல்லா செய்திகளையும் அழிக்கட்டுமா? இது திரும்பப் பெற முடியாது.",
                "Shall I delete every message I've saved? This can't be undone."), true, permit -> {
            if (!permit.use()) {
                c.reply(ConversationState.noPermitLine().in(c.tamil()));
                return;
            }
            Companion.background(() -> {
                MsgStore.get(ctx).forgetAll();
                MainThread.get().post(() -> c.reply(c.t("எல்லா சேமித்த செய்திகளையும் அழித்துவிட்டேன்.", "Done. I've deleted everything I saved.")));
            });
        }, new ConversationState.Line("சரி, அழிக்கவில்லை.", "Okay, I'll keep them."));
    }

    /**
     * E7 / R9: "delete everything older than a week" — the messages older than that go for good after a spoken yes; the rest stay.
     * A message already expires after {@code keepDays} (D4), so an age at or past that is answered with the expiry rather than a bare
     * "nothing was deleted" (P24).
     */
    private static void forgetOlder(Conversation c, Context ctx, int days) {
        boolean ta = c.tamil();
        int keep = Companion.keepDays(ctx);
        String when = ageWords(days, ta);
        String keepW = ageWords(keep, ta);
        String question = days < keep
                ? c.t("சேமித்த செய்திகளில் " + when + " பழையவற்றை அழிக்கட்டுமா? இது திரும்பப் பெற முடியாது.",
                "Shall I delete every saved message older than " + when + "? This can't be undone.")
                : c.t("சேமித்த செய்திகள் " + keepW + " கழித்து தானாகவே அழிகின்றன, அதனால் " + when
                + " பழையவை எதுவும் இருக்க வாய்ப்பில்லை. இருந்தாலும் பார்த்து அழிக்கட்டுமா?",
                "Saved messages already expire after " + keepW + ", so nothing older than " + when
                        + " should be here. Shall I still check and delete any?");
        Confirm.ask(c, OWNER, question, true, permit -> {
            if (!permit.use()) {
                c.reply(ConversationState.noPermitLine().in(ta));
                return;
            }
            Companion.background(() -> {
                int n = MsgStore.get(ctx).forgetBefore(System.currentTimeMillis() - MsgLog.daysMs(days));
                String said = olderResult(n, days, keep, ta);
                MainThread.get().post(() -> c.reply(said));
            });
        }, new ConversationState.Line("சரி, அழிக்கவில்லை.", "Okay, I'll keep them."));
    }

    /**
     * What to say after "delete everything older than X" ran: how many went, or why none did — when X is at or past the expiry the
     * messages were already deleted by it, so the answer names the expiry instead of pretending the store had nothing (P24).
     */
    static String olderResult(int n, int days, int keepDays, boolean tamil) {
        if (n > 0) {
            return tamil
                    ? n + " செய்திகளை அழித்துவிட்டேன். மீதமுள்ளவை அப்படியே உள்ளன."
                    : "Deleted " + n + (n == 1 ? " message" : " messages") + " older than " + ageWords(days, false) + ". The rest stay.";
        }
        if (days >= keepDays) {
            return tamil
                    ? "சேமித்த செய்திகள் " + ageWords(keepDays, true) + " கழித்து தானாகவே அழிகின்றன. " + ageWords(days, true)
                    + " பழையவை எதுவும் இல்லை, எதையும் அழிக்கவில்லை."
                    : "Saved messages expire after " + ageWords(keepDays, false) + ", so nothing older than "
                    + ageWords(days, false) + " is kept. Nothing was deleted.";
        }
        return tamil
                ? ageWords(days, true) + " பழைய செய்திகள் எதுவும் இல்லை, அதனால் எதையும் அழிக்கவில்லை."
                : "I had no messages older than " + ageWords(days, false) + ", so nothing was deleted.";
    }

    /**
     * E7 / D4: "keep my messages for two weeks" — how long a saved message lives. A longer window changes nothing now; a shorter one
     * deletes the older messages for good, so it asks first.
     */
    private static void keep(Conversation c, Context ctx, int days) {
        boolean ta = c.tamil();
        int current = Companion.keepDays(ctx);
        String when = ageWords(days, ta);
        if (days >= current) {
            Companion.setKeepDays(ctx, days);
            c.reply(c.t("சரி, சேமித்த செய்திகளை " + when + " வைத்திருக்கிறேன்.",
                    "Okay, I'll keep saved messages for " + when + "."));
            return;
        }
        Confirm.ask(c, OWNER, c.t("சேமித்த செய்திகளை " + when + " மட்டும் வைத்துக்கொள்ளட்டுமா? " + when
                        + " பழையவை நிரந்தரமாக அழியும். இது திரும்பப் பெற முடியாது.",
                "Shall I keep saved messages for only " + when + "? Anything older is deleted for good. This can't be undone."),
                true, permit -> {
                    if (!permit.use()) {
                        c.reply(ConversationState.noPermitLine().in(ta));
                        return;
                    }
                    Companion.background(() -> {
                        int n = MsgStore.get(ctx).forgetBefore(System.currentTimeMillis() - MsgLog.daysMs(days));
                        Companion.setKeepDays(ctx, days);
                        String said = n == 0
                                ? c.t("சரி, இனி " + when + " வைத்திருக்கிறேன்.",
                                "Okay, from now on I'll keep saved messages for " + when + ".")
                                : c.t("சரி, இனி " + when + " வைத்திருக்கிறேன். " + n + " பழைய செய்திகளை அழித்துவிட்டேன்.",
                                "Okay, from now on I'll keep saved messages for " + when + ". I deleted " + n
                                        + (n == 1 ? " older message" : " older messages") + ".");
                        MainThread.get().post(() -> c.reply(said));
                    });
                }, new ConversationState.Line("சரி, " + ageWords(current, true) + " போலவே வைத்திருக்கிறேன்.",
                "Okay, I'll leave it at " + ageWords(current, false) + "."));
    }

    /** "a week", "2 weeks", "10 days", "a month" / "ஒரு வாரம்", "2 வாரங்கள்", "10 நாள்". */
    static String ageWords(int days, boolean tamil) {
        if (days % 365 == 0) return tamil ? (days / 365 == 1 ? "ஒரு வருடம்" : days / 365 + " வருடங்கள்") : (days / 365 == 1 ? "a year" : days / 365 + " years");
        if (days % 30 == 0) return tamil ? (days / 30 == 1 ? "ஒரு மாதம்" : days / 30 + " மாதங்கள்") : (days / 30 == 1 ? "a month" : days / 30 + " months");
        if (days % 7 == 0) return tamil ? (days / 7 == 1 ? "ஒரு வாரம்" : days / 7 + " வாரங்கள்") : (days / 7 == 1 ? "a week" : days / 7 + " weeks");
        return tamil ? days + " நாள்" : (days == 1 ? "a day" : days + " days");
    }

    // ------------------------------------------------------------------ report

    private static long startOfToday() {
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        return cal.getTimeInMillis();
    }

    private static void report(Conversation c, Context ctx, CompanionCommand.Cmd cmd) {
        boolean locked = LockGate.isLocked(ctx);
        long since = cmd.scope == CompanionReport.Scope.TODAY ? startOfToday() : System.currentTimeMillis() - NEW_WINDOW_MS;
        Companion.background(() -> {
            List<MsgRecord> messages = new ArrayList<>();
            int promos = 0;
            PromoRules rules = PromoRules.get(ctx);
            for (MsgRecord r : MsgStore.get(ctx).recent(since)) {
                if (!cmd.sources.isEmpty() && !cmd.sources.contains(r.source)) continue;
                if (cmd.scope == CompanionReport.Scope.NEW && r.has(MsgRecord.READ)) continue;
                if (rules.isPromo(r)) promos++;
                else messages.add(r);
            }
            String dues = cmd.full && !locked ? Wiring.dues().speakWeekly(ctx) : "";
            int promoCount = promos;
            MainThread.get().post(() -> deliver(c, messages, promoCount, cmd, locked, dues));
        });
    }

    private static void deliver(Conversation c, List<MsgRecord> messages, int promoCount, CompanionCommand.Cmd cmd, boolean locked, String dues) {
        String text = CompanionReport.summary(messages, promoCount, cmd.scope, c.tamil(), !locked);
        if (dues != null && !dues.isEmpty()) text += " " + c.t("பணம்: ", "Money: ") + dues;
        if (locked) {
            c.reply(text + c.t(" போன் லாக் ஆக இருப்பதால் செய்திகளைப் படிக்க மாட்டேன்.", " The phone is locked, so I won't read them out."));
            return;
        }
        if (messages.isEmpty()) {
            c.reply(text);
            return;
        }
        Companion.openSession(CompanionReport.readOrder(messages));
        c.ask(text + c.t(" படிக்கட்டுமா?", " Shall I read them?"), reply -> onReadAnswer(c, reply), readSpec());
    }

    private static ConversationState.Spec readSpec() {
        return ConversationState.Spec.freeText(OWNER, ConversationState.CHAT_MS);
    }

    private static boolean onReadAnswer(Conversation c, String reply) {
        if (c.isNo(reply)) {
            c.reply(c.t("சரி.", "Okay."));
            return true;
        }
        if (c.isYes(reply) || CompanionCommand.isMore(reply)) {
            readBatch(c, c.context().getApplicationContext());
            return true;
        }
        return false;
    }

    private static void readBatch(Conversation c, Context ctx) {
        if (LockGate.isLocked(ctx)) {
            c.reply(c.t("போன் லாக் ஆக இருக்கிறது. அன்லாக் செய்த பிறகு படிக்கிறேன்.", "The phone is locked. I'll read them once you unlock it."));
            return;
        }
        List<MsgRecord> next = Companion.takeNext(BATCH);
        if (next.isEmpty()) {
            c.reply(c.t("அவ்வளவுதான்.", "That's all."));
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (MsgRecord r : next) sb.append(CompanionReport.readLine(r, c.tamil())).append(". ");
        Companion.background(() -> MsgStore.get(ctx).labelAll(next, MsgRecord.READ, true));
        String text = sb.toString().trim();
        if (Companion.remaining() > 0) {
            c.ask(text + c.t(" அடுத்தவற்றைப் படிக்கட்டுமா?", " Want the next ones?"), reply -> onReadAnswer(c, reply), readSpec());
        } else {
            c.reply(text + c.t(" அவ்வளவுதான்.", " That's all."));
        }
    }

    // ------------------------------------------------------------------ promotional labels

    private static void label(Conversation c, Context ctx, String name, boolean promo) {
        MsgRecord last = Companion.lastRead();
        if (name == null && last == null) {
            c.reply(c.t("எந்த அனுப்புநர் என்று சொல்லுங்கள், எடுத்துக்காட்டாக: Flipkart-ஐ விளம்பரத்தில் சேர்.",
                    "Tell me which sender, for example: add Flipkart to promotional."));
            return;
        }
        Companion.background(() -> {
            MsgStore store = MsgStore.get(ctx);
            PromoRules rules = PromoRules.get(ctx);
            List<MsgRecord> saved = store.recent(0);
            String display = name == null ? PromoRules.keyOf(last) : resolve(name, saved);
            boolean ok = rules.set(display, promo);
            int affected = 0;
            if (ok) for (MsgRecord r : saved) if (rules.verdict(r) != null && rules.verdict(r) == promo) affected++;
            int count = affected;
            MainThread.get().post(() -> {
                if (!ok) {
                    c.reply(c.t("அந்தப் பெயர் புரியவில்லை.", "I didn't catch the name."));
                } else if (promo) {
                    c.reply(c.t(display + " இனி விளம்பரம். சேமித்த " + count + " செய்திகள் விளம்பரமாகக் கணக்கிடப்படும், புதியவற்றைச் சொல்லவோ படிக்கவோ மாட்டேன்.",
                            "Okay, " + display + " is promotional now. " + count + " saved " + (count == 1 ? "message counts" : "messages count")
                                    + " as promotions, and I won't announce or read its new ones."));
                } else {
                    c.reply(c.t(display + " விளம்பரம் அல்ல என்று குறித்தேன்.", "Okay, " + display + " is not promotional."));
                }
            });
        });
    }

    /** The name as saved on a message when one matches what was said, else what was said. */
    static String resolve(String said, List<MsgRecord> saved) {
        String key = PromoRules.norm(said);
        String contains = null;
        for (int i = saved.size() - 1; i >= 0; i--) {
            MsgRecord r = saved.get(i);
            for (String candidate : new String[]{PromoRules.keyOf(r), r.sender, r.thread}) {
                String n = PromoRules.norm(candidate);
                if (n.equals(key)) return candidate;
                if (contains == null && key.length() >= 3 && (" " + n + " ").contains(" " + key + " ")) contains = candidate;
            }
        }
        if (contains != null && PromoRules.norm(contains).length() <= key.length() + 12) return contains;
        StringBuilder sb = new StringBuilder();
        for (String w : said.trim().split("\\s+")) {
            if (w.isEmpty()) continue;
            sb.append(sb.length() > 0 ? " " : "").append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------ read the promotions, then delete

    private static void showPromo(Conversation c, Context ctx) {
        if (LockGate.isLocked(ctx)) {
            c.reply(c.t("போன் லாக் ஆக இருக்கிறது. அன்லாக் செய்த பிறகு விளம்பரச் செய்திகளைப் படிக்கிறேன்.",
                    "The phone is locked. Unlock it and I'll go through the promotional messages."));
            return;
        }
        Companion.background(() -> {
            PromoRules rules = PromoRules.get(ctx);
            List<MsgRecord> all = MsgStore.get(ctx).recent(0);
            List<MsgRecord> promos = new ArrayList<>();
            for (MsgRecord r : all) if (rules.isPromo(r)) promos.add(r);
            DeletePlan plan = DeletePlan.build(promos, all, rules);
            MainThread.get().post(() -> offerDelete(c, ctx, promos, plan));
        });
    }

    private static void offerDelete(Conversation c, Context ctx, List<MsgRecord> promos, DeletePlan full) {
        if (promos.isEmpty()) {
            c.reply(c.t("விளம்பரச் செய்திகள் எதுவும் சேமிக்கப்படவில்லை.", "I have no promotional messages saved."));
            return;
        }
        String list = CompanionReport.promoList(promos, c.tamil());
        // D6 (batch 15): with WhatsApp delete off, nothing is pressed in WhatsApp; its messages stay in my list too, and the owner hears why.
        boolean waOff = full.touchesWhatsApp() && !WaDelete.enabled(ctx);
        DeletePlan plan = waOff ? full.withoutWhatsApp() : full;
        if (waOff) {
            list = list + " " + WaDelete.offLine(c.tamil());
            if (plan.isEmpty()) {
                c.reply(list);
                return;
            }
        }
        String question = plan.touchesWhatsApp()
                ? c.t("நீக்கட்டுமா? வாட்ஸ்அப்பில் எனக்கு மட்டும் நீக்குவேன். SMS, மெயில் அந்தந்த ஆப்பில் இருக்கும்.",
                "Shall I delete them? On WhatsApp it's delete for me only. SMS and mail stay in their own apps and just leave my list.")
                : c.t("என் பட்டியலிலிருந்து நீக்கட்டுமா? அவை அந்தந்த ஆப்பில் இருக்கும்.",
                "Shall I delete them? They'll leave my list but stay in their own apps.");
        Confirm.ask(c, OWNER, list + " " + question, true, permit -> {
            if (!permit.use()) {
                c.reply(ConversationState.noPermitLine().in(c.tamil()));
                return;
            }
            Runnable go = () -> DeleteRunner.run(ctx, Wiring.deleter(), plan, outcome -> finishDelete(c, ctx, outcome));
            if (plan.touchesWhatsApp()) {
                c.progress(c.t("வாட்ஸ்அப்பில் நீக்குகிறேன், திரையைத் தொடாதீர்கள்.", "Deleting on WhatsApp. Please don't touch the screen."), go);
            } else {
                go.run();
            }
        }, new ConversationState.Line("சரி, நீக்கவில்லை.", "Okay, I won't delete them."));
    }

    private static void finishDelete(Conversation c, Context ctx, DeleteRunner.Outcome outcome) {
        Companion.background(() -> {
            MsgStore.get(ctx).labelAll(outcome.gone, MsgRecord.DELETED, true);
            dismiss(outcome.gone);
            MainThread.get().post(() -> c.reply(DeleteRunner.speak(outcome, c.tamil())));
        });
    }

    /** Takes the removed messages' notifications off Jarvis's unread list (the status-bar notification itself is the app's). */
    private static void dismiss(List<MsgRecord> gone) {
        try {
            for (NotificationReaderService.Item item : NotificationReaderService.unread()) {
                for (MsgRecord r : gone) {
                    if (r.source != Source.OTHER && !r.notifKey.isEmpty() && r.notifKey.equals(item.key)) {
                        NotificationReaderService.markRead(item);
                        break;
                    }
                }
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "Couldn't update the unread list", e);
        }
    }

    /** For tests and the help text. */
    static String lower(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT);
    }
}
