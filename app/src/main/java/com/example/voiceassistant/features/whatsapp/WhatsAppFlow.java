package com.example.voiceassistant.features.whatsapp;

import com.example.voiceassistant.utils.Confirm;
import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.ConversationState;

import java.util.ArrayList;
import java.util.List;

/**
 * The conversation after the summary: walks the important chats in order (people, then groups).
 * "Shall I suggest a reply to Ravi?" -> two or three replies, numbered -> the user says a number or
 * their own words -> Jarvis reads back the exact text -> it is sent only after a clear yes, through
 * the notification's own reply action -> the next chat. At any point: "skip" / "next", "stop",
 * "read the promotions", "read it" (the whole chat), "open it", "say them again". Nothing is ever
 * deleted or dismissed; a chat that was answered or skipped is marked read in Jarvis's own list.
 */
final class WhatsAppFlow {

    /** What the flow needs from the phone (a fake in tests). */
    interface Phone {
        /** Two or three human replies to {@code message}; {@code ready} on the main thread. */
        void suggest(String message, String sender, boolean tamil, java.util.function.Consumer<List<String>> ready);

        /** Sends {@code text} through the chat's notification reply action; false when it can't. */
        boolean send(Chat chat, String text);

        /** Takes the chat off Jarvis's unread list (never dismisses the notification). */
        void markRead(Chat chat);

        /** Opens the chat in WhatsApp; false when it can't. */
        boolean open(Chat chat);

        /** Spelling and capitals of a reply the user dictated. */
        String polish(String text);
    }

    private final Conversation c;
    private final Digest d;
    private final Phone phone;
    private final boolean ta;
    private final List<Chat> walk;
    private boolean promosRead;

    private WhatsAppFlow(Conversation c, Digest d, Phone phone) {
        this.c = c;
        this.d = d;
        this.phone = phone;
        this.ta = c.tamil();
        this.walk = new ArrayList<>(d.replyable());
    }

    /** Speaks the summary, then offers replies chat by chat. */
    static void start(Conversation c, Digest d, Phone phone) {
        new WhatsAppFlow(c, d, phone).begin();
    }

    private void begin() {
        String summary = DigestSpeech.summary(d, ta);
        if (walk.isEmpty()) {
            if (d.promos.isEmpty()) {
                c.reply(summary);
                return;
            }
            boolean onlyPromos = d.people.isEmpty() && d.groups.isEmpty();
            String tail = onlyPromos ? c.t(" அவற்றைப் படிக்கட்டுமா?", " Shall I read them?")
                    : c.t(" இந்த அறிவிப்புகளில் இருந்து பதில் அனுப்ப முடியாது. விளம்பரங்களைப் படிக்கட்டுமா?",
                    " I can't reply to these from their notifications. Shall I read the promotions?");
            askPromotionsAtEnd(summary + tail);
            return;
        }
        offer(0, summary + " ");
    }

    // ------------------------------------------------------------------ one chat: shall I suggest a reply?

    private void offer(int i, String lead) {
        if (i >= walk.size()) {
            finish();
            return;
        }
        Chat chat = walk.get(i);
        c.ask(lead + DigestSpeech.offer(chat, d.describedInSummary(chat), ta), reply -> onOffer(i, chat, reply));
    }

    private boolean onOffer(int i, Chat chat, String reply) {
        if (WhatsAppCommand.isStop(reply)) {
            stop();
            return true;
        }
        if (WhatsAppCommand.wantsPromotions(reply)) {
            readPromotions(() -> c.ask(c.t("மீண்டும் ", "Back to ") + who(chat) + c.t(": பதில் பரிந்துரைக்கட்டுமா?", ": shall I suggest a reply?"),
                    r -> onOffer(i, chat, r)));
            return true;
        }
        if (WhatsAppCommand.isSkip(reply)) {
            next(i, chat);
            return true;
        }
        if (WhatsAppCommand.wantsOpen(reply) && !WhatsAppCommand.wantsSuggestions(reply)) {
            open(chat);
            return true;
        }
        if (WhatsAppCommand.wantsChat(reply)) {
            c.ask(DigestSpeech.fullChat(chat, ta) + c.t(" பதில் பரிந்துரைக்கட்டுமா?", " Shall I suggest a reply?"), r -> onOffer(i, chat, r));
            return true;
        }
        String own = WhatsAppCommand.dictated(spoken(reply), chat.name);
        if (own != null) {
            confirm(i, chat, phone.polish(own));
            return true;
        }
        if (c.isYes(reply) || WhatsAppCommand.wantsSuggestions(reply)) {
            suggest(i, chat);
            return true;
        }
        if (c.isNo(reply)) {
            next(i, chat);
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ the options

    private void suggest(int i, Chat chat) {
        phone.suggest(messageFor(chat), senderFor(chat), ta, replies -> {
            if (replies == null || replies.isEmpty()) {
                askOwn(i, chat, c.t("என்ன பதில் சொல்லட்டும்?", "What shall I say to " + who(chat) + "?"));
            } else {
                options(i, chat, new ArrayList<>(replies.subList(0, Math.min(3, replies.size()))));
            }
        });
    }

    private void options(int i, Chat chat, List<String> replies) {
        c.ask(DigestSpeech.options(replies, ta), reply -> onOption(i, chat, replies, reply));
    }

    private boolean onOption(int i, Chat chat, List<String> replies, String reply) {
        int picked = WhatsAppCommand.pick(reply, replies.size());
        if (picked >= 0 && picked < replies.size()) {
            confirm(i, chat, replies.get(picked));
            return true;
        }
        if (WhatsAppCommand.isStop(reply)) {
            stop();
            return true;
        }
        if (WhatsAppCommand.wantsPromotions(reply)) {
            readPromotions(() -> options(i, chat, replies));
            return true;
        }
        if (WhatsAppCommand.isSkip(reply)) {
            next(i, chat);
            return true;
        }
        if (WhatsAppCommand.wantsAgain(reply)) {
            options(i, chat, replies);
            return true;
        }
        if (WhatsAppCommand.wantsChat(reply)) {
            c.say(DigestSpeech.fullChat(chat, ta), true, () -> options(i, chat, replies));
            return true;
        }
        // "yes", "okay send it", "yes please": a yes without a choice is not a reply to send.
        if (c.isYes(reply) && reply.trim().split("\\s+").length <= 3 && WhatsAppCommand.dictated(spoken(reply), chat.name) == null) {
            c.ask(c.t("எது? ஒன்று, இரண்டு அல்லது மூன்று என்று சொல்லுங்கள்.", "Which one? Say one, two or three."),
                    r -> onOption(i, chat, replies, r));
            return true;
        }
        if (WhatsAppCommand.rejectsAll(reply)) {
            askOwn(i, chat, c.t("சரி, என்ன சொல்லட்டும்?", "Okay, what shall I say?"));
            return true;
        }
        String own = WhatsAppCommand.dictated(spoken(reply), chat.name);
        String text = own != null ? own : spoken(reply);
        if (text.trim().isEmpty()) return false;
        // BUG-B14-1: "answer everyone after 20 seconds" here is a command, not the reply: ask which it is first.
        if (Confirm.commandOrDraft(c, reply, text.trim(), t -> confirm(i, chat, phone.polish(t)))) return true;
        confirm(i, chat, phone.polish(text.trim())); // their own words, read back before anything is sent
        return true;
    }

    private void askOwn(int i, Chat chat, String question) {
        c.ask(question, reply -> {
            if (WhatsAppCommand.isStop(reply)) {
                stop();
                return true;
            }
            if (WhatsAppCommand.isSkip(reply)) {
                next(i, chat);
                return true;
            }
            if (WhatsAppCommand.wantsPromotions(reply)) {
                readPromotions(() -> askOwn(i, chat, question));
                return true;
            }
            String own = WhatsAppCommand.dictated(spoken(reply), chat.name);
            String text = own != null ? own : spoken(reply);
            if (text.trim().isEmpty()) return false;
            if (Confirm.commandOrDraft(c, reply, text.trim(), t -> confirm(i, chat, phone.polish(t)))) return true;
            confirm(i, chat, phone.polish(text.trim()));
            return true;
        });
    }

    // ------------------------------------------------------------------ read back, then send on a clear yes

    /** Permit owner of the WhatsApp reply send (N4): only a fresh, live, spoken yes to the read-back sends. */
    static final String OWNER = "whatsapp.reply";

    private void confirm(int i, Chat chat, String text) {
        c.ask(DigestSpeech.readBack(chat, text, ta), reply -> onConfirm(i, chat, text, reply), sendClaim());
    }

    private static ConversationState.Spec sendClaim() {
        return ConversationState.Spec.confirm(OWNER).onStop("சரி, அனுப்பவில்லை. மீதியை விட்டுவிடுகிறேன்.", "Okay, not sent. I'll leave the rest.");
    }

    /** The answer to "Shall I send it?": only a short, plain yes sends; anything doubtful asks again. */
    private boolean onConfirm(int i, Chat chat, String text, String reply) {
        if (WhatsAppCommand.isStop(reply)) {
            c.reply(c.t("சரி, அனுப்பவில்லை. மீதியை விட்டுவிடுகிறேன்.", "Okay, not sent. I'll leave the rest."));
            return true;
        }
        String changed = WhatsAppCommand.dictated(spoken(reply), chat.name);
        if (changed != null) {
            confirm(i, chat, phone.polish(changed));
            return true;
        }
        if (WhatsAppCommand.isSkip(reply)) {
            c.say(c.t("சரி, அனுப்பவில்லை.", "Okay, not sent."), true, () -> next(i, chat));
            return true;
        }
        if (WhatsAppCommand.wantsAgain(reply)) {
            confirm(i, chat, text);
            return true;
        }
        if (WhatsAppCommand.wantsChange(reply)) {
            askOwn(i, chat, c.t("சரி, அதற்குப் பதிலாக என்ன சொல்லட்டும்?", "Okay, what shall I say instead?"));
            return true;
        }
        if (c.isYes(reply)) {
            if (!WhatsAppCommand.isClearYes(reply) || !WhatsAppCommand.isClearYes(spoken(reply))) {
                // "okay but...", "is that right?": a clear yes or no first, nothing is sent on a maybe.
                c.ask(c.t("அப்படியே அனுப்பட்டுமா? ஆம் அல்லது இல்லை என்று சொல்லுங்கள், அல்லது புதிய வார்த்தைகளைச் சொல்லுங்கள்.",
                                "Shall I send it exactly as I read it? Say yes or no, or tell me the new words."),
                        r -> onConfirm(i, chat, text, r), sendClaim());
                return true;
            }
            // N4: the send needs the single-use permit of a fresh, live yes (not replayed, queued, resumed or expired).
            ConversationState.Permit permit = ConversationState.get().permit(OWNER);
            if (permit == null || !permit.use()) {
                c.reply(ConversationState.noPermitLine().in(ta));
                return true;
            }
            if (phone.send(chat, text)) {
                phone.markRead(chat);
                String sent = c.t("அனுப்பிவிட்டேன்.", "Sent.");
                if (i + 1 < walk.size()) offer(i + 1, sent + " ");
                else c.reply(sent + endWords());
            } else {
                c.launchAndEnd(phone.open(chat), c.t("இந்த அறிவிப்பிலிருந்து பதில் அனுப்ப முடியவில்லை, WhatsApp-ஐத் திறக்கிறேன்.",
                        "I couldn't reply from the notification, so I'm opening the chat in WhatsApp."));
            }
            return true;
        }
        if (c.isNo(reply)) {
            c.say(c.t("சரி, அனுப்பவில்லை.", "Okay, not sent."), true, () -> next(i, chat));
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ moving on, promotions, the end

    private void next(int i, Chat chat) {
        phone.markRead(chat);
        offer(i + 1, "");
    }

    private void open(Chat chat) {
        c.launchAndEnd(phone.open(chat), c.t("அந்த அரட்டையைத் திறக்க முடியவில்லை.", "I couldn't open that chat."));
    }

    private void stop() {
        c.reply(c.t("சரி, மீதியை விட்டுவிடுகிறேன்.", "Okay, I'll leave the rest."));
    }

    private void readPromotions(Runnable then) {
        promosRead = true;
        if (d.promos.isEmpty()) {
            c.say(c.t("விளம்பரச் செய்திகள் எதுவும் இல்லை.", "There are no promotional messages."), true, then);
            return;
        }
        c.say(DigestSpeech.promoList(d.promos, ta), true, then);
    }

    private void finish() {
        if (!d.promos.isEmpty() && !promosRead) {
            askPromotionsAtEnd(c.t("அரட்டைகள் அவ்வளவுதான். விளம்பரங்களைப் படிக்கட்டுமா?",
                    "That's all your chats. Shall I read the promotions?"));
            return;
        }
        c.reply(c.t("உங்கள் WhatsApp செய்திகள் அவ்வளவுதான்.", "That's all your WhatsApp messages."));
    }

    private void askPromotionsAtEnd(String question) {
        c.ask(question, reply -> {
            if (c.isYes(reply) || WhatsAppCommand.wantsPromotions(reply)) {
                promosRead = true;
                c.reply(DigestSpeech.promoList(d.promos, ta));
                return true;
            }
            if (c.isNo(reply) || WhatsAppCommand.isStop(reply) || WhatsAppCommand.isSkip(reply)) {
                c.reply(c.t("சரி.", "Okay."));
                return true;
            }
            return false;
        });
    }

    private String endWords() {
        if (!d.promos.isEmpty() && !promosRead) {
            return c.t(" அரட்டைகள் அவ்வளவுதான்; விளம்பரங்களைத் தவிர்த்தேன்.", " That's all your chats; I skipped the promotions.");
        }
        return c.t(" அவ்வளவுதான்.", " That's all.");
    }

    // ------------------------------------------------------------------ helpers

    /** The user's words as spoken (capitals, Tamil kept), else the cleaned reply. */
    private String spoken(String reply) {
        String o = c.original();
        return o != null && !o.trim().isEmpty() ? o.trim() : reply == null ? "" : reply.trim();
    }

    private String who(Chat chat) {
        return DigestSpeech.who(chat, ta);
    }

    /** What a reply answers: the latest sender's last few lines (a person often sends one thought in pieces). */
    static String messageFor(Chat chat) {
        Line latest = chat.latest();
        if (latest == null) return "";
        List<String> parts = new ArrayList<>();
        for (int k = chat.lines.size() - 1; k >= 0 && parts.size() < 3; k--) {
            Line l = chat.lines.get(k);
            if (!l.sender.equalsIgnoreCase(latest.sender)) break;
            if (!l.text.isEmpty()) parts.add(0, l.text);
        }
        return String.join(" ", parts);
    }

    /** "Ravi", or for a group "Family: Priya" (the contract's group line). */
    static String senderFor(Chat chat) {
        Line latest = chat.latest();
        String from = latest == null ? "" : DigestSpeech.speakable(latest.sender);
        if (ChatBuilder.looksLikeNumber(from)) from = "";
        if (!chat.group) return ChatBuilder.looksLikeNumber(chat.name) ? "" : DigestSpeech.speakable(chat.name);
        return from.isEmpty() ? DigestSpeech.speakable(chat.name) : DigestSpeech.speakable(chat.name) + ": " + from;
    }
}
