package com.example.voiceassistant.features.inbox;

import com.example.voiceassistant.utils.Conversation;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * The conversation: the summary (counts, people newest first, groups, then "You also have 14
 * promotional messages, want me to list them?"), then chat by chat: Jarvis opens the chat, reads
 * what came in after the owner's last message, offers two or three human replies, and sends the one
 * the user picks (or their own words) only after reading it back and hearing a clear yes. At any
 * point: "skip" / "next", "read it again", "change it", "stop". One chat at a time; nothing is
 * deleted, archived or marked.
 */
final class InboxFlow {

    /** What the walk needs from the phone (a fake in tests). */
    interface Phone {
        /** Two or three human replies to {@code message}; {@code ready} on the main thread. */
        void suggest(String message, String sender, boolean tamil, Consumer<List<String>> ready);

        /** Opens the chat or email and reads it; {@code read} gets null when it couldn't be opened. */
        void open(InboxItem item, Consumer<ChatReader.Result> read);

        /** Types {@code text} into the open chat (or the email's reply) and presses Send. */
        void send(InboxItem item, String text, Consumer<Boolean> done);

        /** Goes back to the app's list. */
        void close(InboxItem item);

        /** Spelling and capitals of a reply the user dictated. */
        String polish(String text);
    }

    private static final Pattern SEND_YES = Pattern.compile(
            "(?i)^(?:(?:yes|yeah|yep|ok|okay|sure|please)\\s+)*(?:send|send it|send that|send this|go ahead|do it|yes send it)(?:\\s+(?:now|please))*$"
                    + "|அனுப்பு");

    private final Conversation c;
    private final InboxDigest d;
    private final Phone phone;
    private final boolean ta;
    private final List<InboxItem> walk;
    private int sent;

    private InboxFlow(Conversation c, InboxDigest d, Phone phone) {
        this.c = c;
        this.d = d;
        this.phone = phone;
        this.ta = c.tamil();
        this.walk = new ArrayList<>(d.walk());
    }

    static void start(Conversation c, InboxDigest d, Phone phone) {
        new InboxFlow(c, d, phone).begin();
    }

    // ------------------------------------------------------------------ the summary

    private void begin() {
        String summary = InboxSpeech.summary(d, ta);
        String promo = InboxSpeech.promoQuestion(d, ta);
        if (walk.isEmpty()) {
            if (promo == null) {
                c.reply(com.example.voiceassistant.utils.ReplyPost.tag(com.example.voiceassistant.utils.ReplyPost.Area.INBOX, summary)); // decision 22: 2-sentence budget, warnings kept
                return;
            }
            String lead = d.people.isEmpty() && d.groups.isEmpty() && d.mutedGroups == 0 ? "" : summary + " ";
            c.ask(lead + promo, reply -> {
                if (InboxAnswers.wantsPromoList(reply) || c.isYes(reply)) {
                    c.reply(InboxSpeech.promoList(d, ta));
                    return true;
                }
                if (c.isNo(reply) || InboxAnswers.isStop(reply) || InboxAnswers.isSkip(reply)) {
                    c.reply(c.t("சரி.", "Okay."));
                    return true;
                }
                return false;
            });
            return;
        }
        if (promo == null) {
            askStart(summary + " ");
            return;
        }
        c.ask(summary + " " + promo, reply -> {
            if (InboxAnswers.isStop(reply)) {
                c.reply(c.t("சரி, பிறகு பார்க்கலாம்.", "Okay, we'll leave them for now."));
                return true;
            }
            if (InboxAnswers.wantsStart(reply)) {
                open(0, "");
                return true;
            }
            if (InboxAnswers.wantsPromoList(reply) || c.isYes(reply)) {
                askStart(InboxSpeech.promoList(d, ta) + " ");
                return true;
            }
            if (c.isNo(reply) || InboxAnswers.isSkip(reply)) {
                askStart("");
                return true;
            }
            return false;
        });
    }

    private void askStart(String lead) {
        String first = FollowUpWriter.firstName(walk.get(0).name());
        String q = walk.get(0).role == InboxItem.Role.FOLLOW_UP
                ? c.t("பின்தொடர்தல் செய்தி எழுதட்டுமா? " + first + "-இலிருந்து தொடங்குகிறேன்.",
                "Shall I help you follow up? I'll start with " + first + ".")
                : c.t("ஒவ்வொன்றாகப் பதில் சொல்லலாமா? " + first + "-இலிருந்து தொடங்குகிறேன்.",
                "Shall we reply to them one by one? I'll start with " + first + ".");
        c.ask(lead + q, reply -> {
            if (InboxAnswers.isStop(reply) || c.isNo(reply)) {
                c.reply(c.t("சரி, பிறகு பார்க்கலாம்.", "Okay, they'll be there when you're ready."));
                return true;
            }
            if (c.isYes(reply) || InboxAnswers.wantsStart(reply) || SEND_YES.matcher(reply.trim()).matches()) {
                open(0, "");
                return true;
            }
            if (InboxAnswers.isSkip(reply)) {
                open(1, "");
                return true;
            }
            return false;
        });
    }

    // ------------------------------------------------------------------ one chat

    private void open(int i, String lead) {
        if (i >= walk.size()) {
            finish(lead);
            return;
        }
        InboxItem item = walk.get(i);
        String what = d.app.email ? c.t(item.name() + " அனுப்பிய மின்னஞ்சலைத் திறக்கிறேன்.", "Opening " + item.name() + "'s email.")
                : c.t(item.name() + " அரட்டையைத் திறக்கிறேன்.", "Opening " + item.name() + "'s chat.");
        c.progress((lead.isEmpty() ? "" : lead + " ") + what, () -> phone.open(item, result -> opened(i, result)));
    }

    private void opened(int i, ChatReader.Result result) {
        InboxItem item = walk.get(i);
        String lead = "";
        if (result == null) {
            lead = c.t("அதைத் திறக்க முடியவில்லை, முன்னோட்டத்தை வைத்துச் சொல்கிறேன். ",
                    "I couldn't open it, so I'll go by what the list showed. ");
        } else if (item.role == InboxItem.Role.UNREPLIED && result.lastIsMine) {
            phone.close(item);
            open(i + 1, c.t(item.name() + "-க்கு நீங்கள் ஏற்கனவே பதில் சொல்லிவிட்டீர்கள்.",
                    "You've already replied to " + item.name() + "."));
            return;
        } else if (item.role == InboxItem.Role.FOLLOW_UP) {
            if (!result.lastIsMine) {
                phone.close(item);
                open(i + 1, c.t(item.name() + " பதில் சொல்லிவிட்டார்.", item.name() + " has answered since."));
                return;
            }
            if (result.myLast != null) item.myLast = result.myLast;
        } else {
            item.latest.clear();
            item.latest.addAll(result.unanswered);
        }
        String said = lead + InboxSpeech.opened(item, d.app, ta);
        if (item.role == InboxItem.Role.FOLLOW_UP) {
            present(i, FollowUpWriter.suggest(item.name(), item.myLast, ta), said, true);
            return;
        }
        String sender = item.group() && item.lastSender() != null ? item.name() + ": " + item.lastSender() : item.name();
        phone.suggest(item.messageForReply(), sender, ta, replies -> {
            if (replies == null || replies.isEmpty()) {
                askOwn(i, new ArrayList<>(), said + " " + c.t("என்ன பதில் சொல்லட்டும்?", "What should I say?"));
                return;
            }
            present(i, replies, said, true);
        });
    }

    private void present(int i, List<String> replies, String lead, boolean first) {
        InboxItem item = walk.get(i);
        String options = InboxSpeech.options(replies, ta, first);
        c.ask((lead.isEmpty() ? "" : lead + " ") + options, reply -> {
            if (InboxAnswers.isStop(reply)) {
                stop(item);
                return true;
            }
            if (InboxAnswers.isSkip(reply)) {
                next(i, c.t("சரி.", "Okay."));
                return true;
            }
            if (InboxAnswers.isAgain(reply)) {
                present(i, replies, InboxSpeech.opened(item, d.app, ta), false);
                return true;
            }
            int pick = InboxAnswers.pick(reply, replies.size());
            if (pick >= 0) {
                confirm(i, replies, replies.get(pick));
                return true;
            }
            String own = InboxAnswers.dictated(spoken(reply), item.name());
            if (own != null) {
                confirm(i, replies, phone.polish(own));
                return true;
            }
            if (InboxAnswers.isChange(reply)) {
                askOwn(i, replies, c.t(item.name() + "-க்கு என்ன சொல்லட்டும்?", "What would you like to say to "
                        + FollowUpWriter.firstName(item.name()) + "?"));
                return true;
            }
            if (c.isNo(reply)) {
                next(i, c.t("சரி.", "Okay."));
                return true;
            }
            if (c.isYes(reply)) {
                present(i, replies, c.t("எதை அனுப்பட்டும்?", "Which one should I send?"), false);
                return true;
            }
            return false;
        });
    }

    private void askOwn(int i, List<String> replies, String question) {
        InboxItem item = walk.get(i);
        c.ask(question, reply -> {
            if (InboxAnswers.isStop(reply)) {
                stop(item);
                return true;
            }
            if (InboxAnswers.isSkip(reply) || c.isNo(reply) && reply.trim().split("\\s+").length <= 2) {
                next(i, c.t("சரி.", "Okay."));
                return true;
            }
            int pick = replies.isEmpty() ? -1 : InboxAnswers.pick(reply, replies.size());
            if (pick >= 0) {
                confirm(i, replies, replies.get(pick));
                return true;
            }
            String own = InboxAnswers.dictated(spoken(reply), item.name());
            String text = own != null ? own : spoken(reply).trim();
            if (text.isEmpty()) return false;
            confirm(i, replies, phone.polish(text));
            return true;
        });
    }

    private void confirm(int i, List<String> replies, String text) {
        InboxItem item = walk.get(i);
        String to = FollowUpWriter.firstName(item.name());
        c.ask(c.t(to + "-க்கு உங்கள் பதில்: " + text + ". அனுப்பட்டுமா?", "Your reply to " + to + ": " + text + " Shall I send it?"), reply -> {
            if (InboxAnswers.isStop(reply)) {
                stop(item);
                return true;
            }
            if (InboxAnswers.isSkip(reply)) {
                next(i, c.t("சரி, அனுப்பவில்லை.", "Okay, not sending it."));
                return true;
            }
            if (InboxAnswers.isChange(reply)) {
                askOwn(i, replies, c.t("என்ன சொல்லட்டும்?", "Okay, what should it say?"));
                return true;
            }
            int pick = InboxAnswers.pick(reply, replies.size());
            if (pick >= 0 && !replies.isEmpty()) {
                confirm(i, replies, replies.get(pick));
                return true;
            }
            String own = InboxAnswers.dictated(spoken(reply), item.name());
            if (own != null && !SEND_YES.matcher(reply.trim()).matches()) {
                confirm(i, replies, phone.polish(own));
                return true;
            }
            if (InboxAnswers.isAgain(reply)) {
                confirm(i, replies, text);
                return true;
            }
            if (SEND_YES.matcher(reply.trim()).matches() || c.isYes(reply)) {
                send(i, text);
                return true;
            }
            if (c.isNo(reply)) {
                if (replies.isEmpty()) askOwn(i, replies, c.t("சரி, என்ன சொல்லட்டும்?", "Okay, what should I say instead?"));
                else present(i, replies, c.t("சரி, அது வேண்டாம்.", "Okay, not that one."), false);
                return true;
            }
            return false;
        });
    }

    private void send(int i, String text) {
        InboxItem item = walk.get(i);
        c.progress(c.t("அனுப்புகிறேன்.", "Sending."), () -> phone.send(item, text, ok -> {
            if (Boolean.TRUE.equals(ok)) {
                if (item.row.subject != null) com.example.voiceassistant.features.mailsweep.MailSweepHooks.acted(c.context(), item.name(), item.row.subject);
                sent++;
                next(i, c.t("அனுப்பிவிட்டேன்.", "Sent."));
            } else {
                next(i, c.t("மன்னிக்கவும், அதை அனுப்ப முடியவில்லை. உரை அங்கேயே இருக்கலாம், சரிபார்த்துக்கொள்ளுங்கள்.",
                        "Sorry, I couldn't send that one. The text may still be in the box, so please check it."));
            }
        }));
    }

    private void next(int i, String lead) {
        phone.close(walk.get(i));
        if (i + 1 >= walk.size()) {
            finish(lead);
            return;
        }
        open(i + 1, lead); // "Sent. Opening Anitha's chat."
    }

    private void stop(InboxItem item) {
        phone.close(item);
        c.reply(sent == 0 ? c.t("சரி, இங்கே நிறுத்துகிறேன்.", "Okay, I'll stop here.")
                : c.t("சரி, நிறுத்துகிறேன். " + sent + " பதில்கள் அனுப்பினேன்.", "Okay, stopping here. I sent " + replies(sent) + "."));
    }

    private void finish(String lead) {
        String end = sent == 0 ? c.t("அவ்வளவுதான்.", "That's all of them.")
                : c.t("அவ்வளவுதான். " + sent + " பதில்கள் அனுப்பினேன்.", "That's everyone. I sent " + replies(sent) + ".");
        c.reply((lead == null || lead.isEmpty() ? "" : lead.trim() + " ") + end);
    }

    private static String replies(int n) {
        return n == 1 ? "one reply" : n + " replies";
    }

    /** The reply as the user said it (capitals kept), falling back to the routed text. */
    private String spoken(String reply) {
        String o = c.original();
        return o != null && !o.trim().isEmpty() ? o : reply;
    }
}
