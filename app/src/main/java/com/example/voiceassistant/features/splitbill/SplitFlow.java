package com.example.voiceassistant.features.splitbill;

import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.TextMatcher;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * The split-bill conversations: work out the shares (asking for the amount or the people when they
 * weren't said), note who owes what, then offer payment requests and send each one only after its
 * own yes. Also "who owes me?" and "Ravi paid me back". Android-free through {@link Env}, so the
 * whole flow is unit-tested with a scripted user.
 */
public final class SplitFlow {
    private SplitFlow() {}

    /** The phone side: storage, the owner's UPI ID and sending. */
    public interface Env {
        List<SplitLedger.Entry> ledger();

        void saveLedger(List<SplitLedger.Entry> entries);

        /** The owner's UPI ID, "" when unknown. */
        String ownerUpi();

        void saveOwnerUpi(String vpa);

        /** "WhatsApp" or "SMS": where the requests go. */
        String channel();

        /** Sends {@code text} to {@code person} (only ever called after the user's yes); runs {@code next} when done. */
        void send(Conversation c, String person, String text, Runnable next);

        long now();
    }

    private static final Pattern NONE = TextMatcher.keywords("none", "nobody", "don't send any", "dont send any", "not now",
            "later", "stop", "cancel", "forget it", "no thanks", "வேண்டாம்");
    private static final Pattern SKIP = TextMatcher.keywords("skip", "no upi", "without upi", "leave it out", "don't add",
            "dont add", "no need");

    public static void split(Conversation c, SplitParser.Request r, Env env) {
        if (r.total <= 0) {
            c.ask(c.t("மொத்தம் எவ்வளவு?", "How much was it in total?"), reply -> {
                double amount = SplitParser.amountIn(reply);
                if (amount <= 0) {
                    if (c.isNo(reply)) {
                        c.reply(c.t("சரி.", "Okay, leaving it."));
                        return true;
                    }
                    return false;
                }
                r.total = amount;
                split(c, r, env);
                return true;
            });
            return;
        }
        if (!r.hasPeople()) {
            c.ask(c.t("யார் யாருக்குப் பிரிக்க வேண்டும்? உதாரணமாக, ரவி, பிரியா மற்றும் நான்.",
                    "Who's sharing it? Say the names, like Ravi, Priya and me."), reply -> {
                if (c.isNo(reply)) {
                    c.reply(c.t("சரி.", "Okay, leaving it."));
                    return true;
                }
                String said = c.original() != null && !c.original().trim().isEmpty() ? c.original() : reply;
                SplitParser.addNames(r, said, said.contains(","));
                applyCount(r, reply);
                if (!r.hasPeople()) return false;
                if (r.count <= 1 && r.me() == null) r.parts.add(0, new SplitParser.Part("", true));
                split(c, r, env);
                return true;
            });
            return;
        }
        boolean ta = c.tamil();
        if (r.namedOthers() == 0 && r.count > 1) {
            c.reply(SplitText.ways(r.total, r.count, ta));
            return;
        }
        SplitMath.Result res = SplitMath.compute(r.total, r.parts, r.payer);
        if (res.error != null) {
            c.reply("fixed".equals(res.error)
                    ? c.t("சொன்ன பங்குகள் மொத்தத் தொகையுடன் பொருந்தவில்லை. மீண்டும் சொல்லுங்கள்.",
                    "Those shares don't add up to the bill. Could you say it again?")
                    : c.t("கூடுதல் தொகைகள் மொத்தத்தை விட அதிகம். மீண்டும் சொல்லுங்கள்.",
                    "The extras come to more than the bill. Could you say it again?"));
            return;
        }
        List<SplitLedger.Entry> add = SplitLedger.fromSplit(res.shares, r.payer, r.label, env.now());
        if (!add.isEmpty()) {
            List<SplitLedger.Entry> all = new ArrayList<>(env.ledger());
            all.addAll(add);
            env.saveLedger(all);
        }
        String summary = SplitText.summary(res.shares, r.payer, r.label, ta);
        List<SplitMath.Share> debtors = new ArrayList<>();
        if (r.payer == null) for (SplitMath.Share s : res.shares) if (!s.me && s.amount > 0) debtors.add(s);
        if (debtors.isEmpty()) {
            String noted = add.isEmpty() ? "" : c.t(" குறித்துக்கொண்டேன்.", " I've noted it.");
            String payHint = r.payer != null && !add.isEmpty()
                    ? c.t(" பணம் அனுப்பும்போது '" + r.payer + "க்கு பணம் அனுப்பு' என்று சொல்லுங்கள்.",
                    " When you're ready, say \"pay " + r.payer + " " + Math.round(-add.get(0).amount) + "\".") : "";
            c.reply(summary + noted + payHint);
            return;
        }
        List<String> names = new ArrayList<>();
        for (SplitMath.Share s : debtors) names.add(s.name);
        String who = debtors.size() == 1 ? names.get(0) : c.t("அவர்களுக்கு", "them");
        c.ask(summary + c.t(" குறித்துக்கொண்டேன். " + env.channel() + " இல் பணம் கேட்டு மெசேஜ் அனுப்பட்டுமா?",
                " I've noted it. Shall I send " + who + " a payment request on " + env.channel() + "?"), reply -> {
            if (c.isYes(reply)) {
                withUpi(c, env, () -> next(c, env, debtors, 0, r.label));
                return true;
            }
            if (c.isNo(reply) || TextMatcher.contains(reply, NONE)) {
                c.reply(c.t("சரி, எதுவும் அனுப்பவில்லை. 'யார் எனக்குத் தர வேண்டும்' என்று கேட்டால் சொல்கிறேன்.",
                        "Okay, nothing sent. Ask me \"who owes me?\" any time."));
                return true;
            }
            return false;
        });
    }

    /** "Four of us" said as the answer to "who's sharing it?". */
    private static void applyCount(SplitParser.Request r, String reply) {
        SplitParser.Request probe = SplitParser.parse("split 1 " + reply);
        if (probe.count > 1 && r.namedOthers() == 0) r.count = probe.count;
    }

    /** Asks once for the owner's UPI ID when it isn't saved; "skip" sends the requests without it. */
    static void withUpi(Conversation c, Env env, Runnable then) {
        if (!env.ownerUpi().isEmpty()) {
            then.run();
            return;
        }
        c.ask(c.t("உங்கள் UPI ID என்ன? உதாரணமாக, arun at okaxis. வேண்டாம் என்றால் 'skip' என்று சொல்லுங்கள்.",
                "What's your UPI ID, so I can add it? Say it like: arun at okaxis. Or say skip."), reply -> {
            String said = c.original() != null && c.original().contains("@") ? c.original() : reply;
            String vpa = spokenVpa(said);
            if (vpa != null) {
                env.saveOwnerUpi(vpa);
                then.run();
                return true;
            }
            if (TextMatcher.contains(reply, SKIP) || c.isNo(reply)) {
                then.run();
                return true;
            }
            return false;
        });
    }

    /** One person at a time: the draft read out, sent only on yes. */
    static void next(Conversation c, Env env, List<SplitMath.Share> debtors, int i, String label) {
        if (i >= debtors.size()) {
            c.reply(c.t("முடிந்தது. பணம் வந்ததும் 'ரவி பணம் தந்துவிட்டார்' என்று சொல்லுங்கள்.",
                    "All done. When someone pays you back, just tell me, like \"Ravi paid me back\"."));
            return;
        }
        SplitMath.Share s = debtors.get(i);
        String text = SplitText.draft(s.name, s.amount, label, env.ownerUpi(), c.tamil());
        c.ask(c.t(s.name + " அவர்களுக்கு: \"" + text + "\" " + env.channel() + " இல் அனுப்பட்டுமா?",
                "For " + s.name + ": \"" + text + "\" Send it on " + env.channel() + "?"), reply -> {
            if (TextMatcher.contains(reply, NONE) && !c.isYes(reply)) {
                c.reply(c.t("சரி, மீதியை அனுப்பவில்லை.", "Okay, I won't send the rest."));
                return true;
            }
            if (c.isYes(reply)) {
                env.send(c, s.name, text, () -> next(c, env, debtors, i + 1, label));
                return true;
            }
            if (c.isNo(reply) || TextMatcher.contains(reply, SKIP)) {
                if (i + 1 < debtors.size()) c.say(c.t("சரி, " + s.name + " அவர்களுக்கு வேண்டாம்.", "Okay, not to " + s.name + "."), true, null);
                next(c, env, debtors, i + 1, label);
                return true;
            }
            return false;
        });
    }

    // ------------------------------------------------------------------ the ledger

    public static void owed(Conversation c, Env env) {
        c.reply(SplitText.owed(env.ledger(), c.tamil()));
    }

    public static void owedBy(Conversation c, Env env, String who) {
        c.reply(SplitText.owedBy(env.ledger(), who, c.tamil()));
    }

    /** "Ravi paid me back (500)" or, with {@code userPaid}, "I paid Ravi back". */
    public static void settled(Conversation c, Env env, String who, double amount, boolean userPaid) {
        List<SplitLedger.Entry> entries = env.ledger();
        double before = SplitLedger.balance(entries, who);
        String name = SplitLedger.known(entries, who);
        boolean owedTheRightWay = userPaid ? before < -0.5 : before > 0.5;
        if (!owedTheRightWay) {
            c.reply(userPaid ? c.t("என் குறிப்பில் நீங்கள் " + name + " அவர்களுக்கு எதுவும் தர வேண்டியதில்லை.",
                    "In my notes you didn't owe " + name + " anything.")
                    : c.t("என் குறிப்பில் " + name + " உங்களுக்கு எதுவும் தர வேண்டியதில்லை.",
                    "In my notes " + name + " didn't owe you anything."));
            return;
        }
        List<SplitLedger.Entry> after = SplitLedger.settle(entries, who, amount, userPaid, env.now());
        env.saveLedger(after);
        double left = SplitLedger.balance(after, who);
        if (Math.abs(left) < 0.5) {
            c.reply(userPaid ? c.t("சரி, " + name + " கணக்கு முடிந்தது.", "Done, you and " + name + " are all square.")
                    : c.t("சூப்பர், " + name + " கணக்கு முடிந்தது.", "Great, " + name + " is all square now."));
            return;
        }
        boolean ta = c.tamil();
        c.reply(left > 0
                ? c.t(name + " இடமிருந்து " + SplitText.money(amount, true) + " குறித்தேன். இன்னும் " + SplitText.money(left, true) + " தர வேண்டும்.",
                "Noted " + SplitText.money(amount, false) + " from " + name + ". " + name + " still owes you " + SplitText.money(left, false) + ".")
                : ta ? "குறித்தேன். நீங்கள் இன்னும் " + name + " அவர்களுக்கு " + SplitText.money(-left, true) + " தர வேண்டும்."
                : "Noted. You still owe " + name + " " + SplitText.money(-left, false) + ".");
    }

    /** "arun at okaxis", "arun dot k at ybl" -> "arun@okaxis", "arun.k@ybl"; null if it isn't one. */
    static String spokenVpa(String spoken) {
        if (spoken == null) return null;
        String s = spoken.toLowerCase(Locale.ROOT).trim()
                .replaceAll("^(?:it's|its|it is|my upi(?: id)? is|upi(?: id)? is|my upi id|it is)\\s+", "")
                .replaceAll("\\s+dot\\s+", ".").replaceAll("\\s+underscore\\s+", "_")
                .replaceAll("\\s+(?:at the rate|at)\\s+", "@").replaceAll("[.!?]+$", "");
        int at = s.indexOf('@');
        if (at <= 0) return null;
        String vpa = s.substring(0, at).replaceAll("\\s+", "") + "@" + s.substring(at + 1).replaceAll("\\s+", "");
        return vpa.matches("[a-z0-9._-]{2,}@[a-z]{2,}") ? vpa : null;
    }
}
