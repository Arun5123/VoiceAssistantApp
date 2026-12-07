package com.example.voiceassistant.features.pay;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.comms.ContactPicker;
import com.example.voiceassistant.features.comms.PickerMemory;
import com.example.voiceassistant.features.money.Rupees;
import com.example.voiceassistant.features.payguard.PayGuard;
import com.example.voiceassistant.models.Contact;
import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.TextMatcher;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "Pay Ravi 200": opens a UPI app with the payee and amount filled in, after a yes. The user
 * checks it and enters the UPI PIN there; Jarvis never completes a payment. Payees' UPI IDs are
 * remembered by voice: "save Ravi's UPI ID as ravi at okaxis".
 */
public class UpiPayFeature implements Feature {
    private static final String PREFS = "feature_pay";
    private static final String[][] APPS = {{"google pay|gpay|g pay", "com.google.android.apps.nbu.paisa.user", "Google Pay"},
            {"phonepe|phone pe", "com.phonepe.app", "PhonePe"}, {"paytm", "net.one97.paytm", "Paytm"},
            {"bhim", "in.org.npci.upiapp", "BHIM"}};

    /** "pay ravi 200", "pay 200 to ravi", "send 500 rupees to amma", "transfer 1000 to ravi on phonepe" */
    static final Pattern PAY = Pattern.compile("^(?:please )?(?:pay|send|transfer)\\s+(?:(\\d[\\d,]*(?:\\.\\d{1,2})?)\\s*(?:rs|rupees|inr|₹)?\\s+to\\s+(.+?)"
            + "|(?!\\d)(.+?)\\s+(?:rs\\.?\\s*|₹\\s*)?(\\d[\\d,]*(?:\\.\\d{1,2})?)\\s*(?:rs|rupees|inr)?)"
            + "(?:\\s+(?:on|using|via|through|with)\\s+(google pay|gpay|g pay|phonepe|phone pe|paytm|bhim))?$");
    /** "save ravi's upi id as ravi at okaxis", "ravi's upi is ravi@okaxis" */
    static final Pattern SAVE = Pattern.compile("^(?:save|remember|set|add)?\\s*(.+?)'?s? upi(?: id)?(?: is| as|:)?\\s+(.+)$");
    static final Pattern ASK = Pattern.compile("^(?:what is|what's|whats|tell me)\\s+(.+?)'?s? upi(?: id)?$");

    @Override
    public String id() {
        return "pay";
    }

    /** Words that make "send ... 5" a message, a file or a time, never a payee ("send a message to Ravi saying meet at 5"). */
    private static final Pattern NOT_PAYEE = Pattern.compile("\\b(?:message|messages|msg|text|sms|whatsapp|email|e mail|mail|"
            + "saying|say|tell|that|about|location|sos|photo|photos|picture|pictures|file|files|video|videos|document|"
            + "link|number|otp|code|room|at|by|in|on|around|after|before|till|until|minutes|hours|the|your|this|it)\\b");

    /** The PAY matcher when this is really a payment: a short payee name and an amount above zero. */
    static Matcher payment(String command) {
        Matcher m = PAY.matcher(command);
        if (!m.matches()) return null;
        String name = (m.group(2) != null ? m.group(2) : m.group(3)).trim();
        if (name.isEmpty() || name.split("\\s+").length > 3 || !name.matches("[\\p{L} .']+")) return null;
        if (NOT_PAYEE.matcher(name).find()) return null;
        return m;
    }

    /** SAVE only when the value sounds like a UPI ID ("ravi at okaxis"), so "how to set up upi payments" stays a question. */
    static Matcher save(String command) {
        Matcher m = SAVE.matcher(command);
        if (!m.matches() || PAY.matcher(command).matches()) return null;
        return m.group(2).matches(".*(?:@| at ).*") ? m : null;
    }

    /** "1,500" -> 1500; 0 when it isn't a number. */
    static double amountOf(String text) {
        try {
            return Double.parseDouble(text.replace(",", ""));
        } catch (NumberFormatException | NullPointerException e) {
            return 0;
        }
    }

    /** "What is the meaning of X", "define X", "translate X to Tamil": word questions for the dictionary. */
    static final java.util.regex.Pattern WORD_QUESTION = java.util.regex.Pattern.compile(
            "\\b(?:meaning|define|definition|spell|spelling|synonyms?|antonyms?|translate|pronounce|pronunciation)\\b");

    @Override
    public boolean matches(String command) {
        if (WORD_QUESTION.matcher(command).find()) return false;
        return payment(command) != null || save(command) != null || ASK.matcher(command).matches();
    }

    @Override
    public boolean overridesBuiltIns() {
        return true; // before the expense tracker ("pay ..." isn't an expense yet) and messaging ("send")
    }

    @Override
    public void handle(Conversation c, String command) {
        Matcher ask = ASK.matcher(command);
        if (ask.matches()) {
            String name = capitalize(ask.group(1).trim());
            String vpa = vpaOf(c.context(), name);
            c.reply(vpa == null ? c.t(name + " அவர்களின் UPI ID சேமிக்கப்படவில்லை.", "I don't have " + name + "'s UPI ID yet.")
                    : c.t(name + " அவர்களின் UPI ID " + vpa, name + "'s UPI ID is " + vpa + "."));
            return;
        }
        Matcher save = save(command);
        if (save != null) {
            confirmSave(c, capitalize(save.group(1).trim()), spokenVpa(save.group(2)), null);
            return;
        }
        Matcher m = payment(command);
        if (m == null) {
            c.reply(c.t("புரியவில்லை.", "Sorry, I didn't get that."));
            return;
        }
        String amountText = m.group(1) != null ? m.group(1) : m.group(4);
        String name = capitalize((m.group(2) != null ? m.group(2) : m.group(3)).trim());
        double amount = amountOf(amountText);
        if (amount <= 0) {
            c.reply(c.t("எவ்வளவு அனுப்ப வேண்டும்? உதாரணமாக, ரவிக்கு 200 அனுப்பு என்று சொல்லுங்கள்.",
                    "How much should I send? Say something like: pay Ravi 200."));
            return;
        }
        payTo(c, name, amount, appNamed(m.group(5)));
    }

    /** A seam for tests: the address-book read used to pick the payee. */
    static ContactPicker.Lookup contactLookup = ContactPicker::lookupAsync;

    /**
     * A11: the payee is resolved against the address book before any UPI ID is used or any payment is confirmed. Two
     * contacts called Ravi ask "Which Ravi?" once, with the last four digits as the hint; only the answer pays.
     */
    private void payTo(Conversation c, String spoken, double amount, String[] app) {
        // Without contacts permission the lookup returns nothing, so the saved-UPI-ID path below still works.
        contactLookup.find(c.context(), spoken, matches -> {
            if (matches == null || matches.isEmpty()) {
                proceed(c, spoken, spoken, amount, app);
                return;
            }
            ContactPicker.Decision decision = ContactPicker.decide(spoken, matches,
                    PickerMemory.recallNumber(c.context(), spoken));
            if (decision.one != null) {
                PickerMemory.remember(c.context(), spoken, decision.one);
                proceed(c, spoken, decision.one.getName(), amount, app);
                return;
            }
            c.ask(ContactPicker.question(spoken, decision.options, c.tamil()), reply -> {
                if (ContactPicker.either(reply)) {
                    c.reply(c.t("இரண்டு பேரில் ஒருவரை மட்டும் சொல்லுங்கள்; யாருக்கும் பணம் அனுப்பவில்லை.",
                            "Say which one of them; I haven't sent money to anyone."));
                    return true;
                }
                Contact chosen = ContactPicker.pick(reply, decision.options);
                if (chosen == null) {
                    if (c.isNo(reply)) {
                        c.reply(c.t("சரி, பணம் அனுப்பவில்லை.", "Okay, no payment."));
                        return true;
                    }
                    return false;
                }
                PickerMemory.remember(c.context(), spoken, chosen);
                proceed(c, spoken, chosen.getName(), amount, app);
                return true;
            });
        });
    }

    /** The old pay path, now against the full contact name the user chose (with the spoken name as a VPA fallback). */
    private void proceed(Conversation c, String spoken, String name, double amount, String[] app) {
        String vpa = vpaOf(c.context(), name);
        if (vpa == null && !name.equalsIgnoreCase(spoken)) vpa = vpaOf(c.context(), spoken);
        if (vpa == null) {
            c.ask(c.t(name + " அவர்களின் UPI ID என்ன? உதாரணமாக, ravi at okaxis.",
                    "What's " + name + "'s UPI ID? For example: ravi at okaxis."), reply -> {
                String said = spokenVpa(c.original() != null && c.original().contains("@") ? c.original() : reply);
                if (said == null) {
                    if (c.isNo(reply)) {
                        c.reply(c.t("சரி.", "Okay."));
                        return true;
                    }
                    c.reply(c.t("அது UPI ID போல இல்லை. பிறகு முயற்சிக்கவும்.", "That doesn't sound like a UPI ID. Please try again later."));
                    return true;
                }
                confirmSave(c, name, said, () -> confirmPay(c, name, said, amount, app));
                return true;
            });
            return;
        }
        confirmPay(c, name, vpa, amount, app);
    }

    private void confirmSave(Conversation c, String name, String vpa, Runnable then) {
        if (vpa == null) {
            c.reply(c.t("அது UPI ID போல இல்லை.", "That doesn't sound like a UPI ID. Say it like: ravi at okaxis."));
            return;
        }
        c.ask(c.t(name + " அவர்களின் UPI ID " + vpa + " என்று சேமிக்கட்டுமா?", "Save " + name + "'s UPI ID as " + vpa + "?"), reply -> {
            if (c.isYes(reply)) {
                prefs(c.context()).edit().putString(key(name), vpa).apply();
                if (then != null) then.run();
                else c.reply(c.t("சேமித்தேன்.", "Saved."));
            } else if (c.isNo(reply)) {
                c.reply(c.t("சரி, சேமிக்கவில்லை.", "Okay, not saved."));
            } else {
                return false;
            }
            return true;
        });
    }

    private void confirmPay(Conversation c, String name, String vpa, double amount, String[] app) {
        String money = Rupees.speak(amount, c.tamil());
        String via = app == null ? c.t("UPI ஆப்", "your UPI app") : app[2];
        c.ask(c.t(name + " (" + vpa + ") அவர்களுக்கு " + money + ". " + via + " திறக்கட்டுமா? PIN நீங்களே போடுங்கள்.",
                "Pay " + money + " to " + name + " (" + vpa + ")? I'll open " + via + "; you check it and enter your PIN."), reply -> {
            if (c.isYes(reply)) {
                PayGuard.beforeUpiLaunch(c.context(), app == null ? null : app[1], app == null ? null : app[2]);
                c.launchAndEnd(open(c.context(), vpa, name, amount, app), c.t("திறக்கிறேன்.", "Opening it. Enter your PIN to pay."));
            } else if (c.isNo(reply)) {
                c.reply(c.t("சரி, பணம் அனுப்பவில்லை.", "Okay, no payment."));
            } else {
                return false;
            }
            return true;
        });
    }

    private static boolean open(Context context, String vpa, String name, double amount, String[] app) {
        Uri uri = new Uri.Builder().scheme("upi").authority("pay")
                .appendQueryParameter("pa", vpa)
                .appendQueryParameter("pn", name)
                .appendQueryParameter("am", String.format(Locale.ROOT, "%.2f", amount))
                .appendQueryParameter("cu", "INR")
                .appendQueryParameter("tn", "Paid via Jarvis")
                .build();
        Intent pay = new Intent(Intent.ACTION_VIEW, uri);
        if (app != null) pay.setPackage(app[1]);
        Intent intent = app != null ? pay : Intent.createChooser(pay, "Pay with");
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            context.startActivity(intent);
            return true;
        } catch (ActivityNotFoundException e) {
            return false;
        }
    }

    private static String[] appNamed(String spoken) {
        if (spoken == null) return null;
        for (String[] a : APPS) if (spoken.matches(a[0])) return a;
        return null;
    }

    /** "ravi at ok axis", "Ravi dot Kumar at ybl" -> "ravi@okaxis", "ravi.kumar@ybl"; null if it isn't one. */
    static String spokenVpa(String spoken) {
        if (spoken == null) return null;
        String s = spoken.toLowerCase(Locale.ROOT).trim()
                .replaceAll("\\s+dot\\s+", ".").replaceAll("\\s+underscore\\s+", "_")
                .replaceAll("\\s+(?:at the rate|at)\\s+", "@").replaceAll("[.!?]+$", "");
        int at = s.indexOf('@');
        if (at <= 0) return null;
        String vpa = s.substring(0, at).replaceAll("\\s+", "") + "@" + s.substring(at + 1).replaceAll("\\s+", "");
        return vpa.matches("[a-z0-9._-]{2,}@[a-z]{2,}") ? vpa : null;
    }

    private static String capitalize(String name) {
        StringBuilder out = new StringBuilder();
        for (String w : name.split("\\s+")) {
            if (w.isEmpty()) continue;
            if (out.length() > 0) out.append(' ');
            out.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        return out.toString();
    }

    private static String vpaOf(Context context, String name) {
        return prefs(context).getString(key(name), null);
    }

    private static String key(String name) {
        return "vpa_" + name.toLowerCase(Locale.ROOT).trim();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
