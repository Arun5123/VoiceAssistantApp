package com.example.voiceassistant.features.understand;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.utils.Conversation;

import java.util.List;
import java.util.regex.Pattern;

/** Voice commands about understanding itself: what Jarvis has learned from the user, forgetting it, and turning the guessing off or on. */
public final class UnderstandFeature implements Feature {
    /** "forget what I taught you" and friends: the learned-phrase store, not the memory book (BUG-29). */
    public static boolean isForgetTaught(String command) {
        return command != null && FORGET.matcher(command).matches();
    }

    private static final Pattern FORGET = Pattern.compile(
            "^(?:please )?(?:forget|clear|delete|erase|reset) (?:everything |all |what )?(?:i |you |i've |ive |you've |youve )?(?:have |had )?(?:taught|learned|learnt)(?: you| from me)?(?: so far)?$"
                    + "|^(?:forget|clear|reset|delete) (?:my|the|all my|all the) (?:phrases|learned phrases|taught phrases|learned words|words i taught you|phrases i taught you)$");
    private static final Pattern WHAT_LEARNED = Pattern.compile(
            "^(?:what|which) (?:phrases |words |things )?(?:have you|did you|do you) (?:learned|learnt|learn)(?: from me)?$"
                    + "|^what (?:did|have) i (?:teach|taught) you$|^how many (?:phrases|things|words) have you (?:learned|learnt)$");
    private static final Pattern GUESS_OFF = Pattern.compile(
            "^(?:stop|do not|don't|dont) (?:guessing|guess)(?: what i mean)?$|^(?:turn off|disable|stop) (?:did you mean|guessing)$");
    private static final Pattern GUESS_ON = Pattern.compile(
            "^(?:start|resume) guessing(?: what i mean)?(?: again)?$|^(?:turn on|enable) (?:did you mean|guessing)$|^guess what i mean$");

    @Override
    public String id() {
        return "understand";
    }

    @Override
    public boolean matches(String command) {
        return FORGET.matcher(command).matches() || WHAT_LEARNED.matcher(command).matches()
                || GUESS_OFF.matcher(command).matches() || GUESS_ON.matcher(command).matches();
    }

    @Override
    public void handle(Conversation c, String command) {
        Learned l = Understand.learnedFor(c.context());
        if (FORGET.matcher(command).matches()) {
            int n = l.size();
            l.clear();
            c.reply(n == 0 ? c.t("நீங்கள் கற்றுக்கொடுத்தது எதுவும் இல்லை.", "I hadn't learned any phrases from you.")
                    : c.t("நீங்கள் கற்றுக்கொடுத்த " + n + " சொற்றொடர்களையும் மறந்துவிட்டேன்.", "Done. I've forgotten the " + n + " phrase" + (n == 1 ? "" : "s") + " you taught me."));
        } else if (WHAT_LEARNED.matcher(command).matches()) {
            int n = l.size();
            if (n == 0) {
                c.reply(c.t("இன்னும் எதுவும் கற்றுக்கொள்ளவில்லை. நான் தவறாகப் புரிந்துகொண்டால் \"no, I meant\" என்று சொல்லுங்கள், நினைவில் வைத்துக்கொள்கிறேன்.",
                        "Nothing yet. When I get it wrong, say \"no, I meant\" and what you wanted, and I'll remember your way of saying it."));
            } else {
                List<String> ex = l.examples(3);
                c.reply(c.t("நான் " + n + " சொற்றொடர்களைக் கற்றுக்கொண்டேன். உதாரணம்: " + String.join("; ", ex) + ".",
                        "I've learned " + n + " of your phrases. For example: " + String.join("; ", ex) + "."));
            }
        } else if (GUESS_OFF.matcher(command).matches()) {
            Understand.setEnabled(c.context(), false);
            c.reply(c.t("சரி, இனி நீங்கள் சொன்னதை ஊகிக்க மாட்டேன். மீண்டும் வேண்டுமானால் \"start guessing\" என்று சொல்லுங்கள்.",
                    "Okay, I'll stop guessing what you mean. Say \"start guessing\" to turn it back on."));
        } else {
            Understand.setEnabled(c.context(), true);
            c.reply(c.t("சரி, நீங்கள் சொன்னது புரியாவிட்டால் ஊகித்துக் கேட்கிறேன்.", "Okay, if I don't quite get you I'll guess and ask \"Did you mean...\"."));
        }
    }
}
