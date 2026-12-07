package com.example.voiceassistant.features.voicenote;

import android.content.Context;

import com.example.voiceassistant.assist.MessagingApps;
import com.example.voiceassistant.features.wishes.Occasion;
import com.example.voiceassistant.features.wishes.People;
import com.example.voiceassistant.features.wishes.Target;
import com.example.voiceassistant.features.wishes.WishWriter;
import com.example.voiceassistant.models.Contact;
import com.example.voiceassistant.utils.Confirm;
import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.TextMatcher;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A voice note in Jarvis's voice: the personal text read back -> "yes" -> spoken into a file on
 * the phone -> "play it" / "send it" -> shared into the person's WhatsApp or Telegram chat and sent
 * after that clear yes -> the file deleted afterwards. Asked "whose voice is it?", Jarvis says it's
 * its own voice, not the user's.
 */
public final class VoiceNoteFlow {
    private VoiceNoteFlow() {}

    /** The phone side; replaced in tests. */
    public interface Env {
        List<MessagingApps.App> apps(Context context);

        void synth(Context context, String text, boolean tamil, JarvisVoice.Done done);

        void play(File file, Runnable after);

        /** Shares into the chat and presses Send (only after a yes); deletes the file later. */
        void send(Conversation c, MessagingApps.App app, Contact contact, File file);

        void discard(File file);

        /** Removes leftovers from earlier notes. */
        void clearOld(Context context);
    }

    public static Env env = new VoiceNoteEnv();

    private static final Pattern WHOSE_VOICE = TextMatcher.keywords("whose voice", "your voice", "my voice", "is it you",
            "is this you", "who is speaking", "who's speaking", "real voice", "sound like me", "own voice", "is it my voice",
            "யார் குரல்", "என் குரல்", "உன் குரல்");
    private static final Pattern ANOTHER = TextMatcher.keywords("another", "another one", "different", "something else",
            "one more", "other one", "வேறு", "இன்னொன்று");
    private static final Pattern CHANGE = TextMatcher.keywords("change it", "change the words", "change the message",
            "my own words", "let me say", "i'll tell you", "redo", "make it again", "மாற்று", "மாத்து");
    private static final Pattern PLAY = TextMatcher.keywords("play", "play it", "listen", "hear it", "let me hear",
            "ப்ளே", "கேட்க", "போட்டு காட்டு");
    private static final Pattern GO = TextMatcher.keywords("send", "send it", "make it", "record it", "go ahead",
            "create it", "அனுப்பு", "அனுப்புங்க", "செய்");
    private static final Pattern TAMIL = TextMatcher.keywords("tamil", "தமிழ்");
    private static final Pattern ENGLISH = TextMatcher.keywords("english", "ஆங்கிலம்", "இங்கிலீஷ்");
    private static final Pattern SAY = Pattern.compile("(?i)^(?:no,? )?(?:say|make it say|change it to|instead say|just say)\\s+(.{4,})$");
    private static final Pattern SAYING_ORIGINAL = Pattern.compile(
            "(?i)\\s(?:saying|that says|which says|to say|and say|with the words)\\s+(.+)$");

    // ------------------------------------------------------------------ entry points

    /** From the voice command. */
    public static void start(Conversation c, VoiceNoteCommands.Parsed p) {
        env.clearOld(c.context());
        MessagingApps.App app = appFor(p.app);
        if (p.app != null && app == null) {
            c.reply(c.t("குரல் செய்திகளை வாட்ஸ்அப் அல்லது டெலிகிராமில் தான் அனுப்ப முடியும்.",
                    "I can send voice notes on WhatsApp or Telegram, not " + p.app + "."));
            return;
        }
        String words = p.text == null ? null : spokenWords(c, p.text);
        Boolean tamil = p.tamil != null ? p.tamil : words != null && TextMatcher.isMostlyTamil(words) ? Boolean.TRUE : null;
        if (p.name == null) {
            c.ask(c.t("குரல் செய்தி யாருக்கு?", "Who's the voice note for?"), reply -> {
                if (c.isNo(reply) && TextMatcher.wordCount(reply) <= 3) {
                    c.reply(c.t("சரி.", "Okay."));
                    return true;
                }
                String name = com.example.voiceassistant.features.wishes.WishCommands.cleanName(reply);
                if (name == null) return false;
                find(c, name, p.occasion, words, tamil, app);
                return true;
            });
            return;
        }
        find(c, p.name, p.occasion, words, tamil, app);
    }

    /** From a wish already written ("send it as a voice note"). */
    public static void fromText(Conversation c, Target target, String text, boolean tamil, MessagingApps.App app) {
        env.clearOld(c.context());
        Note n = new Note(c, target, null, isVoiceApp(app) ? app : null, tamil);
        n.variants = new ArrayList<>(Collections.singletonList(text));
        n.readBack();
    }

    private static void find(Conversation c, String name, Occasion occasion, String words, Boolean tamil, MessagingApps.App app) {
        People.finder.find(c.context(), name, matches -> {
            if (matches.isEmpty()) {
                c.reply(c.t(name + " என்ற பெயரில் தொடர்பு கிடைக்கவில்லை.", "I couldn't find " + name + " in your contacts."));
                return;
            }
            if (matches.size() == 1) {
                begin(c, matches.get(0), occasion, words, tamil, app);
                return;
            }
            List<String> names = new ArrayList<>();
            for (Contact m : matches) names.add(m.getName());
            c.ask(c.t("எந்த " + name + ": " + String.join(" அல்லது ", names) + "?",
                    "Which " + name + ": " + String.join(" or ", names) + "?"), reply -> {
                int pick = People.pick(reply, names);
                if (pick >= 0) {
                    begin(c, matches.get(pick), occasion, words, tamil, app);
                    return true;
                }
                if (c.isNo(reply)) {
                    c.reply(c.t("சரி.", "Okay."));
                    return true;
                }
                return false;
            });
        });
    }

    private static void begin(Conversation c, Contact contact, Occasion occasion, String words, Boolean tamil, MessagingApps.App app) {
        List<String> aliases;
        try {
            aliases = People.finder.aliases(c.context(), contact.getName());
        } catch (RuntimeException e) {
            aliases = Collections.emptyList();
        }
        Target t = Target.of(contact, aliases, -1);
        Note n = new Note(c, t, occasion, app, tamil != null ? tamil : c.tamil());
        if (words != null) {
            n.variants = new ArrayList<>(Collections.singletonList(sentence(words)));
            n.readBack();
        } else if (occasion != null) {
            n.redraft();
            n.readBack();
        } else {
            n.askWords();
        }
    }

    // ------------------------------------------------------------------ one note

    private static final class Note {
        final Conversation c;
        final Target t;
        final Occasion occasion;
        MessagingApps.App app;
        boolean tamil;
        List<String> variants = new ArrayList<>();
        int index;
        boolean hinted;

        Note(Conversation c, Target t, Occasion occasion, MessagingApps.App app, boolean tamil) {
            this.c = c;
            this.t = t;
            this.occasion = occasion;
            this.app = app;
            this.tamil = tamil;
        }

        String text() {
            return variants.get(index % variants.size());
        }

        void redraft() {
            variants = new ArrayList<>(WishWriter.drafts(occasion, t.recipient(tamil), tamil));
            index = 0;
        }

        void askWords() {
            c.ask(c.t(t.address(true) + " அவர்களுக்கு குரல் செய்தியில் என்ன சொல்ல வேண்டும்?",
                    "What should the voice note to " + t.address + " say?"), reply -> {
                if (c.isNo(reply) && TextMatcher.wordCount(reply) <= 3) {
                    cancelled();
                    return true;
                }
                String words = c.original() == null || c.original().trim().isEmpty() ? reply : c.original();
                if (words.trim().isEmpty()) return false;
                // BUG-B14-1 (P2): a feature's command said here is not the voice note; ask which it is first.
                if (Confirm.commandOrDraft(c, reply, words, this::useWords)) return true;
                useWords(words);
                return true;
            });
        }

        private void useWords(String words) {
            variants = new ArrayList<>(Collections.singletonList(sentence(words)));
            index = 0;
            if (TextMatcher.isMostlyTamil(words)) tamil = true;
            readBack();
        }

        void readBack() {
            String hint = hinted ? "" : occasion != null
                    ? c.t(" வேறு வேண்டுமானால் 'இன்னொன்று' அல்லது தமிழ்/ஆங்கிலம் என்று சொல்லுங்கள்.", " You can also say another one, in Tamil, or change it.")
                    : c.t(" மாற்ற 'மாற்று' என்று சொல்லுங்கள்.", " Or say change it.");
            hinted = true;
            c.ask(c.t(t.address(true) + " அவர்களுக்கு என் குரலில் குரல் செய்தி: \"" + text() + "\". உருவாக்கட்டுமா?" + hint,
                    "Here's the voice note for " + t.address + ", in my voice: \"" + text() + "\". Shall I make it?" + hint), this::onText);
        }

        boolean onText(String reply) {
            if (TextMatcher.contains(reply, WHOSE_VOICE)) {
                explainVoice(this::readBack);
                return true;
            }
            String spoken = c.original() == null || c.original().isEmpty() ? reply : c.original();
            Matcher say = SAY.matcher(spoken.trim());
            if (say.find()) {
                variants = new ArrayList<>(Collections.singletonList(sentence(say.group(1))));
                index = 0;
                readBack();
                return true;
            }
            if (TextMatcher.contains(reply, TAMIL) != TextMatcher.contains(reply, ENGLISH)) {
                boolean want = TextMatcher.contains(reply, TAMIL);
                if (want != tamil) {
                    tamil = want;
                    if (occasion != null) redraft();
                }
                readBack();
                return true;
            }
            if (TextMatcher.contains(reply, ANOTHER) && occasion != null) {
                index++;
                readBack();
                return true;
            }
            if (TextMatcher.contains(reply, CHANGE)) {
                askWords();
                return true;
            }
            MessagingApps.App named = MessagingApps.match(reply, voiceApps());
            if (named != null) app = named;
            if (c.isNo(reply)) {
                cancelled();
                return true;
            }
            if (c.isYes(reply) || TextMatcher.contains(reply, GO) || named != null) {
                make();
                return true;
            }
            return false;
        }

        void make() {
            c.progress(c.t("என் குரலில் பதிவு செய்கிறேன்...", "Making it in my voice..."), null);
            String text = text();
            env.synth(c.context(), text, tamil, (file, seconds) -> {
                if (file == null) {
                    c.reply(c.t("மன்னிக்கவும், குரல் செய்தியை உருவாக்க முடியவில்லை. போனில் Text-to-speech குரல் நிறுவப்பட்டுள்ளதா என்று பாருங்கள்.",
                            "Sorry, I couldn't make the voice note. Please check that a text-to-speech voice is installed"
                                    + (tamil ? " for Tamil" : "") + " in the phone's settings."));
                    return;
                }
                review(file, seconds);
            });
        }

        void review(File file, int seconds) {
            String where = app == null ? "" : c.t(" " + app.label(true) + " இல்", " on " + app.english);
            c.ask(c.t(t.address(true) + " அவர்களுக்கு " + seconds + " வினாடி குரல் செய்தி தயார்." + where + " அனுப்பட்டுமா? கேட்க 'ப்ளே' என்று சொல்லுங்கள்.",
                    "Ready: a " + seconds + "-second voice note for " + t.address + ". Shall I send it" + where + "? Or say play it."), reply -> {
                if (TextMatcher.contains(reply, WHOSE_VOICE)) {
                    explainVoice(() -> review(file, seconds));
                    return true;
                }
                if (TextMatcher.contains(reply, PLAY)) {
                    c.progress(c.t("இதோ.", "Here it is."), () -> env.play(file, () -> review(file, seconds)));
                    return true;
                }
                if (TextMatcher.contains(reply, CHANGE) || TextMatcher.contains(reply, ANOTHER)) {
                    env.discard(file);
                    if (TextMatcher.contains(reply, ANOTHER) && occasion != null) {
                        index++;
                        readBack();
                    } else {
                        askWords();
                    }
                    return true;
                }
                MessagingApps.App named = MessagingApps.match(reply, voiceApps());
                if (c.isNo(reply)) {
                    env.discard(file);
                    c.reply(c.t("சரி, அனுப்பவில்லை. அதை நீக்கிவிட்டேன்.", "Okay, I won't send it. I've deleted it."));
                    return true;
                }
                boolean send = c.isYes(reply) || TextMatcher.contains(reply, GO);
                if (named != null) {
                    app = named;
                    if (!send) {
                        review(file, seconds);
                        return true;
                    }
                }
                if (send) {
                    chooseAppThenSend(file);
                    return true;
                }
                return false;
            });
        }

        void chooseAppThenSend(File file) {
            if (app != null) {
                env.send(c, app, t.contact, file);
                return;
            }
            List<MessagingApps.App> apps = voiceApps();
            if (apps.isEmpty()) {
                env.discard(file);
                c.reply(c.t("குரல் செய்தி அனுப்ப வாட்ஸ்அப் அல்லது டெலிகிராம் தேவை.",
                        "I need WhatsApp or Telegram on the phone to send a voice note."));
                return;
            }
            if (apps.size() == 1) {
                app = apps.get(0);
                env.send(c, app, t.contact, file);
                return;
            }
            List<String> labels = new ArrayList<>();
            for (MessagingApps.App a : apps) labels.add(a.label(c.tamil()));
            c.ask(c.t("எந்த ஆப்பில்: " + String.join(", ", labels) + "?",
                    "Which app: " + String.join(" or ", labels) + "?"), reply -> {
                MessagingApps.App chosen = MessagingApps.match(reply, apps);
                if (chosen != null) {
                    app = chosen;
                    env.send(c, app, t.contact, file);
                    return true;
                }
                if (c.isNo(reply)) {
                    env.discard(file);
                    cancelled();
                    return true;
                }
                return false;
            });
        }

        List<MessagingApps.App> voiceApps() {
            List<MessagingApps.App> out = new ArrayList<>();
            for (MessagingApps.App a : env.apps(c.context())) if (isVoiceApp(a)) out.add(a);
            return out;
        }

        void explainVoice(Runnable then) {
            c.say(c.t("இது என் குரல், ஜார்விஸின் குரல். உங்கள் போனிலேயே உருவாக்கப்பட்டது, உங்கள் குரல் அல்ல.",
                    "It's my voice, Jarvis's, made right here on your phone. It isn't your recorded voice."), true, then);
        }

        void cancelled() {
            c.reply(c.t("சரி, குரல் செய்தி வேண்டாம்.", "Okay, no voice note."));
        }
    }

    // ------------------------------------------------------------------ helpers

    static boolean isVoiceApp(MessagingApps.App app) {
        return app == MessagingApps.App.WHATSAPP || app == MessagingApps.App.WHATSAPP_BUSINESS || app == MessagingApps.App.TELEGRAM;
    }

    static MessagingApps.App appFor(String key) {
        if (key == null) return null;
        switch (key) {
            case "whatsapp": return MessagingApps.App.WHATSAPP;
            case "whatsapp business": return MessagingApps.App.WHATSAPP_BUSINESS;
            case "telegram": return MessagingApps.App.TELEGRAM;
            default: return null;
        }
    }

    /** The "saying ..." words as the user spoke them (case and Tamil kept), else the parsed ones. */
    static String spokenWords(Conversation c, String parsed) {
        String original = c.original();
        if (original != null) {
            Matcher m = SAYING_ORIGINAL.matcher(original);
            if (m.find()) {
                String w = m.group(1).trim().replaceAll("(?i)\\s+(?:on|via|in)\\s+(?:whatsapp business|whatsapp|telegram)[.!?]*$", "").trim();
                if (!w.isEmpty()) return w;
            }
        }
        return parsed;
    }

    /** "i'll be late" -> "I'll be late." */
    static String sentence(String words) {
        String w = words.trim();
        if (w.isEmpty()) return w;
        w = Character.toUpperCase(w.charAt(0)) + w.substring(1);
        w = w.replaceAll("\\bi\\b", "I");
        if (!w.matches("(?s).*[.!?।]$")) w += TextMatcher.isMostlyTamil(w) ? "." : ".";
        return w;
    }

    static String lower(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT);
    }
}
