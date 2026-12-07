package com.example.voiceassistant.features.vocabulary;

import com.example.voiceassistant.utils.Conversation;

import java.util.List;
import java.util.regex.Pattern;

/**
 * The spoken side of teaching words: learn a word and check its spelling ("Got it: Kaushik,
 * K, A, U, S, H, I, K. Is that right?"), take a corrected spelling letter by letter, list what was
 * learned, and forget a word after a yes. Replies that aren't answers return false so they run as
 * new commands. Depends only on {@link Conversation} and {@link WordBook}, so it's tested on the JVM.
 */
final class LearnFlow {
    private LearnFlow() {}

    /** How many learned words "what words have you learned" reads out. */
    static final int READ_AT_MOST = 10;

    /** "That's not right": contains "right", which the app's yes words would take as a yes. */
    private static final Pattern WRONG = Pattern.compile(
            "(?i)\\b(?:not (?:right|correct|quite|exactly|it)|isn'?t (?:right|correct|it)|wrong|incorrect|mistake|mistaken)\\b");
    /** "never mind" while spelling: keep the word as it is. */
    private static final Pattern KEEP = Pattern.compile("(?i).*\\b(?:never ?mind|forget it|leave it|it'?s fine|it is fine|keep it)\\b.*");
    /** "yes", "okay sure": a yes with nothing after it, which isn't a word to learn. */
    private static final Pattern YES_WORD = Pattern.compile(
            "(?i)^(?:(?:yes|yeah|yep|yup|ok|okay|sure|alright|all right|fine|please|go ahead|right)\\b[\\s,.!]*)+");
    /** "yes, forget it", "remove it": the forget question answered with its own verb. */
    private static final Pattern FORGET_IT = Pattern.compile(
            "(?i)^(?:(?:yes|yeah|ok|okay|sure|please)\\b[\\s,.!]*)*(?:forget|remove|delete|unlearn|drop)"
                    + "(?: (?:it|that|the word|the name|this))?(?:[\\s,.!]+(?:please|now))*[\\s.!]*$");

    /** "learn the name Thiruvalluvar": saves it, then checks the spelling. */
    static void learn(Conversation c, WordBook book, String spoken) {
        String word = Spelling.word(spoken);
        if (word == null) {
            askForWord(c, book, c.t("மன்னிக்கவும், அந்த வார்த்தை சரியாகக் கேட்கவில்லை. மீண்டும் சொல்லுங்கள், அல்லது எழுத்து எழுத்தாகச் சொல்லுங்கள்.",
                    "Sorry, I didn't catch the word. Say it again, or spell it letter by letter."));
            return;
        }
        CustomWords.Added added = book.add(word);
        if (added == CustomWords.Added.INVALID) {
            c.reply(c.t("அது ஒரு பெயருக்கு மிக நீளம். ஒரு பெயரையோ வார்த்தையையோ மட்டும் சொல்லுங்கள்.",
                    "That's too long for a name. Please say just the name or word."));
            return;
        }
        if (added == CustomWords.Added.ALREADY) {
            c.reply(c.t(word + " ஏற்கனவே எனக்குத் தெரியும்: " + Spelling.spellOut(word) + ".",
                    "I already know " + word + ": " + Spelling.spellOut(word) + "."));
            return;
        }
        checkSpelling(c, book, word);
    }

    /** "teach you a new name": asks which one. */
    static void ask(Conversation c, WordBook book) {
        askForWord(c, book, c.t("சரி. எந்தப் பெயரை அல்லது வார்த்தையைக் கற்றுக்கொள்ளட்டும்? எழுத்து எழுத்தாகவும் சொல்லலாம்.",
                "Sure. Which name or word should I learn? You can also spell it letter by letter."));
    }

    /** "what words have you learned". */
    static void list(Conversation c, WordBook book) {
        List<String> words = book.words();
        List<String> auto = withoutWakeWord(book.automatic());
        List<String> ex = auto.subList(0, Math.min(3, auto.size()));
        String also = ex.isEmpty() ? "" : c.t(" உங்கள் தொடர்புகள், ஆப்கள் மற்றும் பட்டியல்களிலிருந்து " + auto.size() + " பெயர்களையும் கவனிக்கிறேன், உதாரணமாக " + join(ex, "மற்றும்") + ".",
                " I also listen out for " + auto.size() + " names from your contacts, apps and lists, like " + join(ex, "and") + ".");
        if (words.isEmpty()) {
            c.ask(c.t("நீங்கள் இன்னும் எந்த வார்த்தையும் கற்றுத் தரவில்லை." + also + " இப்போது ஒன்று கற்றுத் தருகிறீர்களா?",
                    "You haven't taught me any words yet." + also + " Want to teach me one now?"), reply -> {
                if (c.isYes(reply)) {
                    ask(c, book);
                    return true;
                }
                if (c.isNo(reply)) {
                    c.reply(c.t("சரி. எப்போது வேண்டுமானாலும் 'learn the name' என்று சொல்லி பெயரைச் சொல்லுங்கள்.",
                            "Okay. Whenever you like, say 'learn the name' and then the name."));
                    return true;
                }
                return false;
            });
            return;
        }
        int n = words.size();
        List<String> said = words.subList(0, Math.min(READ_AT_MOST, n));
        String more = n > said.size() ? c.t(", இன்னும் " + (n - said.size()) + " வார்த்தைகள்", ", and " + (n - said.size()) + " more") : "";
        c.reply(c.t("நீங்கள் கற்றுத் தந்த " + n + " வார்த்தைகள்: " + join(said, "மற்றும்") + more + "." + also,
                "You've taught me " + n + (n == 1 ? " word: " : " words: ") + join(said, "and") + more + "." + also));
    }

    /** "forget the word Kaushik": asks first, since it deletes something. */
    static void forget(Conversation c, WordBook book, String spoken) {
        String found = book.find(spoken);
        if (found == null) {
            String shown = Spelling.word(spoken);
            c.reply(c.t((shown == null ? spoken : shown) + " என்ற வார்த்தையை நான் கற்றுக்கொள்ளவில்லை.",
                    "I haven't learned " + (shown == null ? spoken : shown) + ". Say 'what words have you learned' to hear them."));
            return;
        }
        c.ask(c.t(found + " ஐ மறந்துவிடட்டுமா?", "Shall I forget " + found + "?"), reply -> {
            // "yes, forget it" holds "forget it", one of the app's no words.
            if (FORGET_IT.matcher(reply.trim()).matches() || c.isYes(reply)) {
                book.remove(found);
                c.reply(c.t("சரி, " + found + " ஐ நீக்கிவிட்டேன்.", "Okay, I've forgotten " + found + "."));
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி, அப்படியே வைத்திருக்கிறேன்.", "Okay, I'll keep it."));
                return true;
            }
            return false;
        });
    }

    // ------------------------------------------------------------------ steps

    private static void askForWord(Conversation c, WordBook book, String question) {
        askForWord(c, book, question, false);
    }

    private static void askForWord(Conversation c, WordBook book, String question, boolean askedAgain) {
        c.ask(question, reply -> {
            if (c.isNo(reply) && words(reply) <= 3) {
                c.reply(c.t("சரி, பிறகு பார்க்கலாம்.", "Okay, maybe later."));
                return true;
            }
            // "yes" or "okay" is not the word; "yes, Ezhil" is Ezhil.
            String rest = Spelling.stripLeadIn(YES_WORD.matcher(reply.trim()).replaceFirst(""));
            if (rest.isEmpty() || (words(rest) <= 2 && c.isYes(rest))) { // also a Tamil "சரி"
                if (askedAgain) {
                    c.reply(c.t("சரி, பிறகு பார்க்கலாம்.", "Okay, maybe later."));
                } else {
                    askForWord(c, book, c.t("சொல்லுங்கள், எந்தப் பெயர்? உதாரணமாக, கௌஷிக்.",
                            "Go ahead, which name? For example, Kaushik."), true);
                }
                return true;
            }
            String spoken = VocabularyCommands.phraseAsSpoken(c.original(), rest);
            if (Spelling.spelledWord(spoken) == null && words(spoken) > 3) return false; // a new request, not a name
            String word = Spelling.word(spoken);
            if (word == null) return false;
            learn(c, book, word);
            return true;
        });
    }

    private static void checkSpelling(Conversation c, WordBook book, String word) {
        c.ask(c.t("சரி: " + word + ", " + Spelling.spellOut(word) + ". சரியா?",
                "Got it: " + word + ", spelled " + Spelling.spellOut(word) + ". Is that right?"), reply -> {
            String spoken = VocabularyCommands.phraseAsSpoken(c.original(), reply);
            String spelled = Spelling.spelledWord(spoken);
            if (spelled != null) { // "no, it's k o u s h i k"
                fix(c, book, word, spelled);
                return true;
            }
            if (WRONG.matcher(reply).find()) { // "that's not right" holds the yes word "right"
                askSpelling(c, book, word, false);
                return true;
            }
            if (c.isYes(reply)) {
                c.reply(c.t("அருமை, இனிமேல் " + word + " ஐ கவனமாகக் கேட்பேன்.", "Great, I'll listen out for " + word + " from now on."));
                return true;
            }
            if (c.isNo(reply)) {
                askSpelling(c, book, word, false);
                return true;
            }
            return false;
        });
    }

    private static void askSpelling(Conversation c, WordBook book, String word, boolean askedAgain) {
        String question = askedAgain
                ? c.t("ஒவ்வொரு எழுத்தாகச் சொல்லுங்கள், உதாரணமாக K, A, U.", "Say each letter on its own, like K, A, U.")
                : c.t("அதை எழுத்து எழுத்தாகச் சொல்லுங்கள்.", "Please spell it for me, letter by letter.");
        c.ask(question, reply -> {
            String spoken = VocabularyCommands.phraseAsSpoken(c.original(), reply);
            String spelled = Spelling.spelledWord(spoken);
            if (spelled != null) {
                fix(c, book, word, spelled);
                return true;
            }
            // "never mind", or "yes, it's right" after all: keep the word rather than learn "Yes".
            if (c.isNo(reply) || KEEP.matcher(reply).matches() || (c.isYes(reply) && !WRONG.matcher(reply).find())) {
                c.reply(c.t("சரி, " + word + " என்றே வைத்திருக்கிறேன்.", "Okay, I'll keep it as " + word + "."));
                return true;
            }
            if (WRONG.matcher(reply).find()) { // "wrong" again: one more try, then keep the word
                if (askedAgain) {
                    c.reply(c.t("சரி, இப்போதைக்கு " + word + " என்றே வைத்திருக்கிறேன்.", "Okay, I'll keep it as " + word + " for now."));
                } else {
                    askSpelling(c, book, word, true);
                }
                return true;
            }
            if (words(spoken) <= 2) { // said the word again instead of spelling it
                String again = Spelling.word(spoken);
                if (again != null) {
                    fix(c, book, word, again);
                    return true;
                }
            }
            return false;
        });
    }

    private static void fix(Conversation c, WordBook book, String old, String word) {
        CustomWords.Added r = book.replace(old, word);
        if (r == CustomWords.Added.INVALID) {
            c.reply(c.t("மன்னிக்கவும், அதைச் சேமிக்க முடியவில்லை. " + old + " என்றே வைத்திருக்கிறேன்.",
                    "Sorry, I couldn't use that. I'll keep it as " + old + "."));
            return;
        }
        c.reply(c.t("நன்றி. " + word + " என்று சேமித்தேன்: " + Spelling.spellOut(word) + ".",
                "Thanks. I've saved it as " + word + ": " + Spelling.spellOut(word) + "."));
    }

    // ------------------------------------------------------------------ text

    /** The automatic phrases worth naming and counting (the wake word goes without saying). */
    private static List<String> withoutWakeWord(List<String> auto) {
        List<String> out = new java.util.ArrayList<>();
        if (auto == null) return out;
        for (String w : auto) if (!w.equalsIgnoreCase("jarvis")) out.add(w);
        return out;
    }

    static String join(List<String> items, String and) {
        if (items.size() <= 1) return items.isEmpty() ? "" : items.get(0);
        return String.join(", ", items.subList(0, items.size() - 1)) + " " + and + " " + items.get(items.size() - 1);
    }

    private static int words(String s) {
        String t = s == null ? "" : s.trim();
        return t.isEmpty() ? 0 : t.split("\\s+").length;
    }
}
