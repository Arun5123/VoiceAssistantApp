package com.example.voiceassistant.assist;

import android.content.Context;

import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.models.Contact;
import com.example.voiceassistant.services.AssistantAccessibilityService;
import com.example.voiceassistant.utils.ContactAliases;
import com.example.voiceassistant.utils.ContactHelper;
import com.example.voiceassistant.utils.ConfigManager;
import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.TextMatcher;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Sending a message by voice: which app -> text or voice (WhatsApp) -> what to say -> Tamil or
 * English (translated if needed) -> polished into a clean, grammatical message and read back
 * ("Here's your message to Ravi: "..." Shall I send it?") -> one "yes" opens the chat with the
 * text and presses Send.
 *
 * <p>At the read-back the user can say: "yes" / "send it"; "use my words" (or "send the
 * original", which sends their own words at once); "rephrase" (the on-device AI when installed,
 * otherwise the rules); "make it polite" / "make it casual"; "add see you soon" / "also tell him
 * ..."; "change the message"; "send it to Priya instead" / "someone else"; "send it on WhatsApp";
 * "in Tamil" / "in English"; "no" / "cancel".
 */
public final class MessageFlow {
    private static final Pattern POLITE = TextMatcher.keywords("polite", "formal", "respectful", "மரியாதையாக", "மரியாதை");
    private static final Pattern CASUAL = TextMatcher.keywords("casual", "friendly", "informal", "சாதாரணமாக");
    // Not plain "correct": "correct" on its own is how many people say yes.
    private static final Pattern REPHRASE = TextMatcher.keywords("rephrase", "reword", "rewrite", "improve", "better",
            "fix", "fix it", "correct it", "correct the grammar", "grammar", "proper", "another way", "paraphrase",
            "மாற்றி எழுது", "சரி செய்", "திருத்து", "இலக்கணம்");
    private static final Pattern UNDO = TextMatcher.keywords("original", "undo", "as i said", "my words", "my own words",
            "what i said", "as it is", "my version", "go back", "previous", "first one", "நான் சொன்னபடி", "பழையபடி", "முதலில்");
    private static final Pattern CHANGE = TextMatcher.keywords("change", "edit", "new message", "different message",
            "start over", "மாற்று", "மாத்து", "புதிய");
    private static final Pattern SEND = TextMatcher.keywords("send", "send it", "send now", "அனுப்பு", "அனுப்புங்க");
    private static final Pattern VOICE = TextMatcher.keywords("voice", "voice message", "voice note", "audio", "record",
            "குரல்", "வாய்ஸ்", "ஆடியோ");
    private static final Pattern TEXT = TextMatcher.keywords("text", "type", "typed", "written", "text message",
            "டெக்ஸ்ட்", "எழுத்து", "டைப்");
    private static final Pattern ADD = Pattern.compile("(?i)^(?:(?:no|yes|okay|ok|and|also|please|can you|could you|just)[,]? )*"
            + "(?:add|append|also say|and say|say also|(?:also |and )?tell (?:him|her|them) (?:also |too )?|also mention|mention)\\s+(?:that\\s+)?(.+)$");
    /** "add more", "add something": the user hasn't said what yet. */
    private static final Pattern VAGUE_ADD = Pattern.compile("(?i)(?:some )?(?:more|something|something more|something else|"
            + "a line|another line|a sentence|one more thing|a few words|few more words|more words|more details)[.!?]*");
    private static final Pattern TAMIL = TextMatcher.keywords("tamil", "தமிழ்");
    private static final Pattern ENGLISH = TextMatcher.keywords("english", "ஆங்கிலம்", "இங்கிலீஷ்");
    private static final Pattern SAME_LANGUAGE = TextMatcher.keywords("same", "as it is", "as i said", "either", "any",
            "doesn't matter", "whatever", "அப்படியே");
    /** "send it to Priya instead", "to Priya", "change the recipient to Priya", "it's for Priya". */
    private static final Pattern RECIPIENT = Pattern.compile("(?i)^(?:no,?\\s+|yes,?\\s+|okay,?\\s+|ok,?\\s+|actually,?\\s+|sorry,?\\s+)*(?:"
            + "(?:please\\s+)?send (?:it|this|that|the message|this message)\\s+to|send to|to|"
            + "change (?:the )?(?:recipient|contact|person|name) to|it'?s for|make it for)\\s+(.+?)(?:\\s+instead)?[.!?]*$");
    private static final Pattern RECIPIENT_ONLY = TextMatcher.keywords("change the recipient", "change recipient",
            "change the contact", "change the person", "different person", "someone else", "another person",
            "wrong person", "different contact", "வேறு ஒருவருக்கு", "வேறு ஆளுக்கு");
    private static final Pattern APP_SWITCH = Pattern.compile("(?i)\\b(?:on|via|through|using|use|in|by|over|with|to)\\s+"
            + "(?:the\\s+)?(whatsapp business|whatsapp|telegram|signal|teams|sms|text message|normal message)\\b");
    /** "send it to him": the person already chosen. */
    private static final Set<String> PRONOUNS = new HashSet<>(java.util.Arrays.asList("him", "her", "them", "me", "it",
            "the same person", "same person", "this person"));

    // ---- Seams so the conversation can be tested on the JVM; the real ones need Android. ----

    /** Finds a contact by spoken name; calls {@code done} on the main thread (null when not found). */
    interface ContactLookup {
        void find(Context context, String name, Consumer<Contact> done);
    }

    /** The on-device AI rewrite; calls {@code done} on the main thread with null when it can't. */
    interface Rewriter {
        boolean ready(Context context);

        void rewrite(Context context, String text, Consumer<String> done);
    }

    /** Opens the chat and presses Send. Only ever called after a yes to this exact text. */
    interface Delivery {
        void deliver(Conversation c, MessagingApps.App app, Contact contact, String text);
    }

    static ContactLookup contacts = MessageFlow::findContact;
    /** A11: "send it to Ravi instead" gets the same one-question picker as a call, so two Ravis are never guessed. */
    static com.example.voiceassistant.features.comms.ContactPicker.Lookup lookups =
            com.example.voiceassistant.features.comms.ContactPicker::lookupAsync;
    static Rewriter ai = new LocalRewriter();
    static Delivery delivery = MessageFlow::deliver;

    private final Conversation c;
    private Contact contact;
    private MessagingApps.App app;
    private boolean intoTamil;
    /** The dictated message (translated when needed), before any grammar fixes, for "use my words". */
    private String asSpoken;
    /** Which rephrasing "rephrase" gives next: 0 polite, 1 casual. */
    private int nextVariant;
    private int unclear;
    /** The on-device AI is asked once per message; after that "rephrase" uses the rules. */
    private boolean aiTried;

    private MessageFlow(Conversation c, Contact contact) {
        this.c = c;
        this.contact = contact;
    }

    public static void start(Conversation c, Contact contact, String body, MessagingApps.App preferredApp) {
        if (contact == null) {
            c.reply(c.t("அந்தத் தொடர்பு கிடைக்கவில்லை.", "I couldn't find that contact."));
            return;
        }
        MessageFlow flow = new MessageFlow(c, contact);
        flow.chooseApp(body, preferredApp);
    }

    /** The app named in the command itself ("send a WhatsApp message to ..."), or null. */
    public static MessagingApps.App appNamedIn(Conversation c, String command) {
        List<MessagingApps.App> installed = MessagingApps.installed(c.context());
        for (MessagingApps.App a : installed) {
            if (a != MessagingApps.App.SMS && MessagingApps.match(command, java.util.Collections.singletonList(a)) != null) {
                return a;
            }
        }
        return null;
    }

    private void chooseApp(String body, MessagingApps.App preferred) {
        if (preferred != null) {
            app = preferred;
            askKind(body);
            return;
        }
        List<MessagingApps.App> apps = MessagingApps.installed(c.context());
        if (apps.size() == 1) {
            app = apps.get(0);
            askKind(body);
            return;
        }
        StringBuilder q = new StringBuilder(c.t("எந்த ஆப்பில் அனுப்ப வேண்டும்? ", "Which app should I use: "));
        for (int i = 0; i < apps.size(); i++) {
            if (i > 0) q.append(i == apps.size() - 1 ? c.t(" அல்லது ", " or ") : ", ");
            q.append(apps.get(i).label(c.tamil()));
        }
        c.ask(q.append("?").toString(), reply -> {
            MessagingApps.App chosen = MessagingApps.match(reply, apps);
            if (chosen == null) {
                if (!c.isNo(reply)) return false;
                cancelled();
                return true;
            }
            app = chosen;
            askKind(body);
            return true;
        });
    }

    private void cancelled() {
        c.reply(c.t("சரி, அனுப்பவில்லை.", "Okay, I won't send anything."));
    }

    private static boolean isWhatsApp(MessagingApps.App app) {
        return app == MessagingApps.App.WHATSAPP || app == MessagingApps.App.WHATSAPP_BUSINESS;
    }

    /** WhatsApp can take a voice message instead of text. */
    private void askKind(String body) {
        if (!isWhatsApp(app) || (body != null && !body.trim().isEmpty())) {
            askBody(body);
            return;
        }
        c.ask(c.t(contact.getName() + " அவர்களுக்கு டெக்ஸ்ட் மெசேஜா, குரல் செய்தியா?",
                "Would you like to send " + contact.getName() + " a text message or a voice message?"), reply -> {
            if (has(reply, VOICE)) {
                WhatsAppVoice.record(c, contact, app);
            } else if (has(reply, TEXT) || c.isYes(reply)) {
                askBody(null);
            } else if (c.isNo(reply)) {
                cancelled();
            } else if (TextMatcher.wordCount(reply) >= 3) {
                // They just said the message.
                askLanguage(original(reply));
            } else {
                return false;
            }
            return true;
        });
    }

    private void askBody(String body) {
        if (body != null && !body.trim().isEmpty()) {
            askLanguage(body);
            return;
        }
        c.ask(c.t(contact.getName() + " அவர்களுக்கு என்ன அனுப்ப வேண்டும்?", "What's the message for " + contact.getName() + "?"),
                reply -> {
                    String said = original(reply);
                    if (said == null || said.trim().isEmpty()) return false;
                    // "cancel", "no, never mind": not a message.
                    if (c.isNo(reply) && TextMatcher.wordCount(reply) <= 3) {
                        cancelled();
                        return true;
                    }
                    // BUG-B14-1: a feature's command said here ("is call answering on") is not the message: ask which it is.
                    if (com.example.voiceassistant.utils.Confirm.commandOrDraft(c, reply, said, this::askLanguage)) return true;
                    askLanguage(said);
                    return true;
                });
    }

    /** Dictated text as the user spoke it (Tamil stays Tamil), not the English used for commands. */
    private String original(String translated) {
        String spoken = c.original();
        return spoken == null || spoken.isEmpty() ? translated : spoken;
    }

    private boolean has(String reply, Pattern words) {
        return TextMatcher.contains(reply, words) || (c.original() != null && TextMatcher.contains(c.original(), words));
    }

    private void askLanguage(String body) {
        c.ask(c.t("தமிழிலா ஆங்கிலத்திலா அனுப்ப வேண்டும்?", "Should I send it in English or Tamil?"), reply -> {
            boolean spokenTamil = TextMatcher.isMostlyTamil(body);
            if (has(reply, TAMIL)) {
                intoTamil = true;
            } else if (has(reply, ENGLISH)) {
                intoTamil = false;
            } else if (c.isNo(reply) && TextMatcher.wordCount(reply) <= 3) {
                cancelled();
                return true;
            } else if (has(reply, SAME_LANGUAGE) || c.isYes(reply)) {
                intoTamil = spokenTamil; // "same", "as it is", "okay": the language they spoke
            } else {
                return false;
            }
            prepare(body);
            return true;
        });
    }

    /** Translates when the spoken language differs from the chosen one, then polishes it. */
    private void prepare(String body) {
        boolean spokenTamil = TextMatcher.isMostlyTamil(body);
        if (spokenTamil != intoTamil) {
            c.progress(c.t("மொழிபெயர்க்கிறேன்...", "Translating..."), null);
            LanguageTools.translate(body, intoTamil, (text, ok) -> {
                String lead = ok ? "" : c.t("மொழிபெயர்ப்பு இப்போது கிடைக்கவில்லை, சொன்னபடியே வைக்கிறேன். ",
                        "Translation isn't available right now, so I've kept it as you said it. ");
                firstReview(ok ? text : body, lead);
            });
        } else {
            firstReview(body, "");
        }
    }

    private void firstReview(String text, String lead) {
        asSpoken = text;
        nextVariant = 0;
        aiTried = false;
        String fixed = TextPolisher.correct(text, contact.getName());
        if (fixed.isEmpty()) {
            c.ask(c.t("செய்தி காலியாக உள்ளது. என்ன அனுப்ப வேண்டும்?", "I didn't get the message. What should I say?"),
                    again -> {
                        if (again == null || again.trim().isEmpty()) return false;
                        if (c.isNo(again) && TextMatcher.wordCount(again) <= 3) {
                            cancelled();
                            return true;
                        }
                        prepare(original(again));
                        return true;
                    });
            return;
        }
        boolean changed = !sameWords(fixed, text);
        review(fixed, lead + (changed ? c.t("வார்த்தைகளைச் சீர் செய்தேன். ", "I've tidied up the wording. ") : ""));
    }

    /** Same words, ignoring capitals and punctuation. */
    static boolean sameWords(String a, String b) {
        return norm(a).equals(norm(b));
    }

    private static String norm(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }

    /** Batch 12 (decisions 5, 6): the read-back is a confirm claim; only a fresh spoken yes to it sends. */
    static final String OWNER = "message";

    private com.example.voiceassistant.utils.ConversationState.Spec confirmClaim() {
        return com.example.voiceassistant.utils.ConversationState.Spec.confirm(OWNER)
                // The review also takes changes ("make it polite", "send it to Priya"); any other sentence is a new request
                // (batch 12 fuzz: "call amma" or "set an alarm" said here used to be eaten as an unclear answer).
                .leaves(w -> !reviewWords(w))
                .onStop("சரி, அனுப்பவில்லை.", "Okay, I won't send it.");
    }

    /** The review's own vocabulary (a change, the send words, a recipient), or a one-word answer it re-asks about. */
    static boolean reviewWords(String reply) {
        String r = reply == null ? "" : reply.trim();
        if (TextMatcher.wordCount(r) <= 1) return true;
        // "add milk to my shopping list" is the list's, not words for the message (batch 12 fuzz).
        if (r.toLowerCase(Locale.ROOT).matches(".*\\bto (?:my|the) (?:[a-z]+ )?(?:list|cart|basket|notes?|calendar)$")) return false;
        if (ADD.matcher(r).matches() || RECIPIENT.matcher(r).matches()) return true;
        if (TextMatcher.wordCount(r) > 6) return false;
        return APP_SWITCH.matcher(r).find() || TextMatcher.contains(r, UNDO) || TextMatcher.contains(r, SEND)
                || TextMatcher.contains(r, CHANGE) || TextMatcher.contains(r, POLITE) || TextMatcher.contains(r, CASUAL)
                || TextMatcher.contains(r, REPHRASE) || TextMatcher.contains(r, RECIPIENT_ONLY)
                // "in Tamil" changes the message's language; "speak in Tamil" is the reply-language command (batch 12 fuzz).
                || (TextMatcher.contains(r, TAMIL) || TextMatcher.contains(r, ENGLISH)) && !r.toLowerCase(Locale.ROOT).matches("^(?:speak|talk|reply|answer)\\b.*");
    }

    /** " on WhatsApp" (the read-back names the app unless it is a plain text message). */
    private String onApp() {
        if (app == null || app == MessagingApps.App.SMS) return "";
        return c.t(" (" + app.label(true) + ")", " on " + app.english);
    }

    /** "Here's your message to Amma on WhatsApp: "I am coming at 6." Shall I send it?" (amounts also in words). */
    private void review(String text, String lead) {
        unclear = 0;
        String quoted = "\"" + text + "\"";
        String amounts = com.example.voiceassistant.utils.ReadBack.amountsNote(text, c.tamil());
        c.ask(lead + c.t(contact.getName() + " அவர்களுக்கான செய்தி" + onApp() + ": " + quoted + amounts + " அனுப்பட்டுமா?",
                "Here's your message to " + contact.getName() + onApp() + ": " + quoted + amounts + " Shall I send it?"),
                reply -> onReview(text, reply), confirmClaim());
    }

    /** Reads a variant back: "Here's a more polite version: "..." Shall I send it?" */
    private void reviewAs(String text, String lead) {
        unclear = 0;
        String amounts = com.example.voiceassistant.utils.ReadBack.amountsNote(text, c.tamil());
        c.ask(lead + "\"" + text + "\"" + amounts + c.t(" அனுப்பட்டுமா?", " Shall I send it?"), reply -> onReview(text, reply), confirmClaim());
    }

    /** Decision 6: the one door to delivery. Sends only with the permit of a fresh, live, unexpired yes to the read-back. */
    private void send(String text) {
        com.example.voiceassistant.utils.ConversationState.Permit permit = com.example.voiceassistant.utils.ConversationState.get().permit(OWNER);
        if (permit == null || !permit.use()) {
            c.reply(com.example.voiceassistant.utils.ConversationState.noPermitLine().in(c.tamil()));
            return;
        }
        delivery.deliver(c, app, contact, text);
    }

    private boolean onReview(String text, String reply) {
        Matcher add = ADD.matcher(reply.trim());
        Matcher to = RECIPIENT.matcher(reply.trim());
        Matcher appSwitch = APP_SWITCH.matcher(reply);
        // Changes first: "no, make it polite" is a change, not a cancel.
        if (add.matches()) {
            addToMessage(text, add.group(1));
        } else if (has(reply, UNDO) && has(reply, SEND) && !c.isNo(reply)) {
            send(TextPolisher.tidy(asSpoken)); // "send the original": a clear send
        } else if (has(reply, UNDO)) {
            reviewAs(TextPolisher.tidy(asSpoken), c.t("சரி, நீங்கள் சொன்னபடியே: ", "Okay, in your own words: "));
        } else if (appSwitch.find() && switchApp(appSwitch.group(1))) {
            review(text, c.t("சரி, " + app.label(true) + " இல் அனுப்புகிறேன். ", "Okay, I'll send it on " + app.english + ". "));
        } else if (to.matches() && !PRONOUNS.contains(to.group(1).toLowerCase(Locale.ROOT))
                && TextMatcher.wordCount(to.group(1)) <= 4) {
            changeRecipient(text, to.group(1), has(reply, SEND) && !c.isNo(reply));
        } else if (has(reply, RECIPIENT_ONLY)) {
            c.ask(c.t("யாருக்கு அனுப்ப வேண்டும்?", "Who should I send it to?"), name -> {
                if (c.isNo(name) && TextMatcher.wordCount(name) <= 2) {
                    review(text, c.t("சரி, " + contact.getName() + " அவர்களுக்கே. ", "Okay, still to " + contact.getName() + ". "));
                } else {
                    changeRecipient(text, name.replaceFirst("(?i)^(?:to|send it to)\\s+", ""), false);
                }
                return true;
            });
        } else if (has(reply, POLITE)) {
            offerVariant(text, TextPolisher.polite(text), c.t("மரியாதையான வடிவம்: ", "Here's a more polite version: "));
        } else if (has(reply, CASUAL)) {
            offerVariant(text, TextPolisher.casual(text), c.t("சாதாரண வடிவம்: ", "Here's a more casual version: "));
        } else if (has(reply, TAMIL) && !intoTamil || has(reply, ENGLISH) && intoTamil && TextMatcher.isMostlyTamil(text)) {
            intoTamil = !intoTamil;
            prepare(text);
        } else if (has(reply, CHANGE)) {
            c.ask(c.t("சரி, புதிய செய்தியைச் சொல்லுங்கள்.", "Sure. What would you like it to say?"), again -> {
                if (c.isNo(again) && TextMatcher.wordCount(again) <= 3) {
                    cancelled();
                    return true;
                }
                prepare(original(again));
                return true;
            });
        } else if (has(reply, REPHRASE)) {
            rephrase(text);
        } else if (c.isNo(reply)) {
            c.reply(c.t("சரி, அனுப்பவில்லை.", "Okay, I won't send it."));
        } else if (c.isYes(reply) || has(reply, SEND)) {
            send(text);
        } else if (unclear++ == 0) {
            c.ask(c.t("மன்னிக்கவும், அனுப்பட்டுமா? 'அனுப்பு', 'நான் சொன்னபடி', 'ரீஃப்ரேஸ்', 'மாற்று' அல்லது 'வேண்டாம்' என்று சொல்லுங்கள்.",
                    "Sorry, shall I send it? You can say send, use my words, rephrase, make it polite, change the message, "
                            + "send it to someone else, or cancel."), r -> onReview(text, r), confirmClaim());
        } else {
            return false;
        }
        return true;
    }

    /**
     * "add see you soon": the added words are polished and appended as a new sentence; the rest
     * stays as it was (the user may have chosen their own words).
     */
    private void addToMessage(String text, String words) {
        if (VAGUE_ADD.matcher(words.trim()).matches()) {
            // "add more", "add something": ask what.
            c.ask(c.t("என்ன சேர்க்க வேண்டும்?", "Sure. What should I add?"), more -> {
                if (more == null || more.trim().isEmpty()) return false;
                if (c.isNo(more) && TextMatcher.wordCount(more) <= 3) {
                    reviewAs(text, c.t("சரி, அப்படியே: ", "Okay, it stays as: "));
                    return true;
                }
                String said = original(more).trim().replaceFirst("(?i)^(?:add|say|that)\\s+", "");
                addToMessage(text, said);
                return true;
            });
            return;
        }
        String extra = TextPolisher.correct(words, contact.getName());
        if (extra.isEmpty()) {
            reviewAs(text, "");
            return;
        }
        String joined = (text.matches("(?s).*[.!?।]$") ? text : text + ".") + " " + extra;
        asSpoken = (asSpoken.matches("(?s).*[.!?।]$") ? asSpoken : asSpoken + ".") + " " + words.trim();
        reviewAs(joined, c.t("சேர்த்தேன். இப்போது: ", "Added. It now reads: "));
    }

    private boolean switchApp(String spoken) {
        List<MessagingApps.App> options = c.context() == null
                ? java.util.Arrays.asList(MessagingApps.App.values()) : MessagingApps.installed(c.context());
        String name = spoken.toLowerCase(Locale.ROOT).matches("text message|normal message") ? "sms" : spoken;
        MessagingApps.App chosen = MessagingApps.match(name, options);
        if (chosen == null || chosen == app) return false;
        app = chosen;
        return true;
    }

    /**
     * "send it to Priya instead": finds Priya, then reads the message back for her. "send it to
     * Ravi" when Ravi is already the person is a plain yes ({@code sendNow}).
     */
    private void changeRecipient(String text, String name, boolean sendNow) {
        String who = name.trim().replaceAll("[.!?]+$", "");
        if (who.isEmpty()) {
            review(text, "");
            return;
        }
        c.progress(c.t("தேடுகிறேன்...", "Looking up " + who + "..."), null);
        lookups.find(c.context(), who, matches -> {
            if (matches == null || matches.isEmpty()) {
                // No address book: a name that is already the recipient cannot be a different person.
                if (sameName(who, contact.getName())) {
                    keepRecipient(text, sendNow);
                    return;
                }
                c.ask(c.t(who + " உங்கள் தொடர்புகளில் இல்லை. " + contact.getName() + " அவர்களுக்கே அனுப்பட்டுமா?",
                        "I couldn't find " + who + " in your contacts. Shall I still send it to " + contact.getName() + "?"),
                        reply -> onReview(text, reply), confirmClaim());
                return;
            }
            com.example.voiceassistant.features.comms.ContactPicker.Decision decision =
                    com.example.voiceassistant.features.comms.ContactPicker.decide(who, matches,
                            com.example.voiceassistant.features.comms.PickerMemory.recallNumber(c.context(), who));
            if (decision.one != null) {
                if (sameName(who, contact.getName())) keepRecipient(text, sendNow);
                else useRecipient(text, who, decision.one);
                return;
            }
            c.ask(com.example.voiceassistant.features.comms.ContactPicker.question(who, decision.options, c.tamil()),
                    reply -> {
                        if (com.example.voiceassistant.features.comms.ContactPicker.either(reply)) {
                            c.reply(c.t("இரண்டு பேரில் ஒருவரை மட்டும் சொல்லுங்கள்; " + contact.getName() + " அவர்களுக்கே அனுப்பட்டும்.",
                                    "Say which one; for now the message stays with " + contact.getName() + "."));
                            review(text, "");
                            return true;
                        }
                        Contact chosen = com.example.voiceassistant.features.comms.ContactPicker.pick(reply, decision.options);
                        if (chosen == null) {
                            if (c.isNo(reply)) {
                                review(text, "");
                                return true;
                            }
                            return false;
                        }
                        com.example.voiceassistant.features.comms.PickerMemory.remember(c.context(), who, chosen);
                        useRecipient(text, who, chosen);
                        return true;
                    });
        });
    }

    /** "send it to Ravi instead" when Ravi is already the person: a plain yes, or the same read-back. */
    private void keepRecipient(String text, boolean sendNow) {
        if (sendNow) {
            send(text);
        } else {
            review(text, c.t("சரி, " + contact.getName() + " அவர்களுக்கே. ", "Okay, still to " + contact.getName() + ". "));
        }
    }

    private void useRecipient(String text, String spoken, Contact found) {
        contact = found;
        review(text, c.t("சரி, " + found.getName() + " அவர்களுக்கு. ", "Okay, it's for " + found.getName() + " now. "));
    }

    /** "Ravi" or "Ravi Kumar" for the contact "Ravi Kumar". */
    static boolean sameName(String said, String name) {
        if (said == null || name == null) return false;
        String s = said.trim().toLowerCase(Locale.ROOT);
        String n = name.trim().toLowerCase(Locale.ROOT);
        return !s.isEmpty() && (s.equals(n) || n.startsWith(s + " "));
    }

    /**
     * "rephrase": the on-device AI's version when it's installed (English messages), otherwise the
     * polite version, then the casual one, or says the message already reads well.
     */
    private void rephrase(String text) {
        Context ctx = c.context() == null ? null : c.context().getApplicationContext();
        if (!aiTried && !TextMatcher.isMostlyTamil(text) && ai.ready(ctx)) {
            aiTried = true;
            c.progress(c.t("மாற்றி எழுதுகிறேன்...", "Let me rephrase that..."), null);
            ai.rewrite(ctx, text, better -> {
                String cleaned = cleanAi(better, text);
                if (cleaned != null) {
                    reviewAs(cleaned, c.t("மாற்றி எழுதினேன்: ", "Here's another way to say it: "));
                } else {
                    ruleRephrase(text);
                }
            });
            return;
        }
        ruleRephrase(text);
    }

    /**
     * The AI's answer without quotes or "Here's the rewritten message:", or null when it is empty,
     * the same, far longer, or brings in numbers the message didn't have (it must not add facts).
     */
    static String cleanAi(String answer, String text) {
        if (answer == null) return null;
        String a = answer.trim();
        int nl = a.indexOf('\n');
        if (a.matches("(?is)^(?:here(?:'s| is)|sure|rewritten|rephrased|message)[^\\n:]*:\\s*.+")) {
            a = a.substring(a.indexOf(':') + 1).trim();
            nl = a.indexOf('\n');
        }
        if (nl > 0) a = a.substring(0, nl).trim();
        a = a.replaceAll("^[\"'“”‘’]+|[\"'“”‘’]+$", "").trim();
        if (a.isEmpty() || sameWords(a, text) || a.length() > text.length() * 3 + 40) return null;
        if (!numbers(text).containsAll(numbers(a))) return null;
        return a;
    }

    private static Set<String> numbers(String s) {
        Set<String> out = new HashSet<>();
        Matcher m = Pattern.compile("\\d+").matcher(s);
        while (m.find()) out.add(m.group());
        return out;
    }

    private void ruleRephrase(String text) {
        for (int tries = 0; tries < 2; tries++) {
            String variant = nextVariant++ % 2 == 0 ? TextPolisher.polite(text) : TextPolisher.casual(text);
            if (!sameWords(variant, text)) {
                reviewAs(variant, c.t("மாற்றி எழுதினேன்: ", "Here's another way to say it: "));
                return;
            }
        }
        reviewAs(text, c.t("செய்தி ஏற்கனவே நன்றாக உள்ளது: ", "It already reads well: "));
    }

    private void offerVariant(String text, String variant, String lead) {
        if (sameWords(variant, text)) {
            reviewAs(text, c.t("இது ஏற்கனவே அப்படித்தான் உள்ளது: ", "It already sounds that way: "));
        } else {
            reviewAs(variant, lead);
        }
    }

    // ---- The real seams ----

    private static void findContact(Context context, String name, Consumer<Contact> done) {
        Context ctx = context.getApplicationContext();
        new Thread(() -> {
            Contact found = null;
            try {
                String aliased = ContactAliases.resolve(ctx, name);
                List<Contact> matches = ContactHelper.findMatches(ctx, aliased != null ? aliased : name,
                        ConfigManager.getMinSimilarity(ctx));
                if (!matches.isEmpty()) found = matches.get(0);
            } catch (RuntimeException e) {
                found = null;
            }
            Contact result = found;
            MainThread.get().post(() -> done.accept(result));
        }, "message-contact").start();
    }

    private static final class LocalRewriter implements Rewriter {
        @Override
        public boolean ready(Context context) {
            return context != null && com.example.voiceassistant.features.ai.LocalAi.isReady(context);
        }

        @Override
        public void rewrite(Context context, String text, Consumer<String> done) {
            new Thread(() -> {
                String better = null;
                try {
                    better = com.example.voiceassistant.features.ai.LocalAi.generate(context,
                            "You rewrite chat messages. Keep the exact meaning and the person's voice. Fix grammar and make "
                                    + "it clear, natural and friendly. Do not add any new facts, names, times or numbers. "
                                    + "Reply with only the rewritten message, nothing else.", text);
                } catch (RuntimeException e) {
                    better = null;
                }
                String result = better;
                MainThread.get().post(() -> done.accept(result));
            }, "rephrase").start();
        }
    }

    /** Opens the chat with the text and presses Send: the user already said yes to this exact text. */
    private static void deliver(Conversation c, MessagingApps.App app, Contact contact, String text) {
        String phone = contact.getPhoneNumber() == null ? "" : contact.getPhoneNumber().trim();
        boolean needsNumber = app != MessagingApps.App.TELEGRAM && app != MessagingApps.App.TEAMS;
        if (needsNumber && phone.replaceAll("[^0-9]", "").length() < 3) {
            c.reply(c.t(contact.getName() + " அவர்களுக்கு தொலைபேசி எண் இல்லை, அதனால் அனுப்ப முடியவில்லை.",
                    "I don't have a phone number for " + contact.getName() + ", so I can't send it on " + app.english + "."));
            return;
        }
        String pkg = MessagingApps.openChat(c.context(), app, phone, contact.getId(), text);
        if (pkg == null) {
            c.reply(c.t(app.label(true) + " திறக்க முடியவில்லை.", "I couldn't open " + app.english + "."));
            return;
        }
        if (!MessagingApps.opensChatDirectly(c.context(), app, contact.getId())) {
            c.say(c.t(app.label(true) + " திறந்துள்ளது. " + contact.getName() + " அவர்களைத் தேர்ந்தெடுத்து அனுப்புங்கள்.",
                    app.english + " is open with your message. Pick " + contact.getName() + " and tap send."), false, null);
            return;
        }
        if (pkg.isEmpty() || !AssistantAccessibilityService.isRunning()) {
            c.say(c.t("செய்தியை " + app.label(true) + " இல் தட்டச்சு செய்துள்ளேன். அனுப்பு பட்டனை அழுத்துங்கள். அடுத்த முறை நானே அனுப்ப, அமைப்புகளில் ஜார்விஸ் அணுகல் (Accessibility) அனுமதியை இயக்குங்கள்.",
                    "I've typed your message in " + app.english + ". Please tap the send button. To let me press send "
                            + "for you next time, turn on Jarvis under Accessibility in the app's Settings."), false, null);
            return;
        }
        c.progress(c.t("அனுப்புகிறேன்...", "Sending it..."), null);
        boolean armed = AssistantAccessibilityService.pressSendWhenReady(pkg, sent -> c.say(sent
                        ? c.t(contact.getName() + " அவர்களுக்கு அனுப்பப்பட்டது.", "Done. It's sent to " + contact.getName() + ".")
                        : c.t("அனுப்பு பட்டன் கிடைக்கவில்லை, நீங்களே அழுத்துங்கள்.", "I couldn't find the send button. Please tap it."),
                false, null));
        if (!armed) {
            c.say(c.t("செய்தி தயார், அனுப்பு பட்டனை அழுத்துங்கள்.", "Your message is ready in " + app.english
                    + ". Please tap send."), false, null);
        }
    }
}
