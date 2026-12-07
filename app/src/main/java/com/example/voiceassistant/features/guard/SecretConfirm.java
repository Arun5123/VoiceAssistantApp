package com.example.voiceassistant.features.guard;

import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.Secrets;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Decision 2 mitigation: confirm before refusing an ambiguous long number. When the only thing private about a sentence
 * is a bare 12 to 19 digit run (it passes a card or Aadhaar check digit, or is card-length, but nothing names it), Jarvis
 * asks "is that a card or Aadhaar number?" instead of refusing at once. Until the answer, the words are held in memory
 * only: not routed, searched, translated, logged or kept. "Yes" (or "card", "aadhaar") refuses as before; "no" (or "order",
 * "parcel", "tracking", "ticket") runs the sentence normally; anything else is a new request and the number is dropped.
 * The question never reads the number back. Pure apart from the conversation.
 */
public final class SecretConfirm {
    private SecretConfirm() {}

    private static final Pattern IS_SECRET = Pattern.compile(
            "\\b(?:card|debit|credit|aadhaar|aadhar|adhaar|adhar|account|bank|otp|pin|password)\\b|கார்டு|ஆதார்|அக்கவுண்ட்|ரகசிய");
    private static final Pattern NOT_SECRET = Pattern.compile(
            "\\b(?:order|parcel|courier|tracking|track|shipment|consignment|awb|ticket|pnr|booking|invoice|bill|reference|ref|"
                    + "transaction id|complaint|policy|serial|imei|model|product|it's not|it is not|not a card|neither|none)\\b"
                    + "|ஆர்டர்|பார்சல்|டிக்கெட்|கூரியர்|இல்லை");
    /** "not a card", "it isn't my aadhaar", "கார்டு இல்லை": names the secret only to say it is not one. */
    private static final Pattern NEGATED = Pattern.compile(
            "\\b(?:not|isn't|isnt|nor)\\s+(?:a |an |my |the |it's |its )?(?:card|debit|credit|aadhaar|aadhar|adhaar|adhar|account|bank)"
                    + "|(?:கார்டு|ஆதார்|அக்கவுண்ட்)\\s*(?:இல்லை|அல்ல)");

    /** The question (never the number itself). */
    public static String question(boolean tamil) {
        return tamil
                ? "அது ஒரு நீண்ட எண். அது கார்டு அல்லது ஆதார் எண்ணா? ஆர்டர் அல்லது பார்சல் எண் என்றால் இல்லை என்று சொல்லுங்கள்."
                : "That's a long number. Is it a card or Aadhaar number? If it's an order or parcel number, say no.";
    }

    /**
     * Asks, when the text is an ambiguous number; true when it asked (the caller stops there). {@code runAnyway} runs the
     * sentence on a "no" (the caller marks the number cleared first, so its own secret check lets it through once).
     */
    public static boolean ask(Conversation c, String text, Runnable runAnyway) {
        if (!Secrets.isAmbiguousNumber(text)) return false;
        c.ask(question(c.tamil()), reply -> {
            String r = reply == null ? "" : reply.toLowerCase(Locale.ROOT).trim();
            boolean secret = IS_SECRET.matcher(r).find() && !NEGATED.matcher(r).find();
            boolean notSecret = !secret && NOT_SECRET.matcher(r).find();
            if (secret || (!notSecret && c.isYes(r))) {
                c.reply(Secrets.refusal(c.tamil()));
                return true;
            }
            if (notSecret || c.isNo(r)) {
                runAnyway.run();
                return true;
            }
            // Something else: a new request. The number was never sent or kept; it is simply dropped.
            return false;
        });
        return true;
    }
}
