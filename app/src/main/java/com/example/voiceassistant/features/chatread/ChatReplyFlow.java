package com.example.voiceassistant.features.chatread;

import com.example.voiceassistant.utils.Conversation;

import java.util.function.Predicate;

/**
 * Reads the parsed chat aloud and, for a one-to-one chat, asks "Shall I reply?". "Yes", "reply",
 * "tell him I'm coming" hand over to the existing messaging command ("send a whatsapp message to
 * Ravi saying …"), which shows the message and asks before sending. "Again" reads it once more.
 */
final class ChatReplyFlow {
    private ChatReplyFlow() {}

    static final int LAST = 8;

    /**
     * @param name   who the chat is with (contact name when Jarvis opened it), or null to use the screen's title
     * @param opened true when Jarvis opened the chat itself (changes the "nothing to read" wording)
     * @param runner runs a command as if the user said it; null when the integrator didn't wire one
     */
    static void present(Conversation c, ChatScreen screen, String name, boolean opened, ChatScreen.App app,
                        Predicate<String> runner) {
        String who = name != null ? name : screen.title;
        if (screen.notOnApp) {
            c.reply(c.t((who == null ? "இந்த எண்" : who) + " வாட்ஸ்அப்பில் இல்லை போல.",
                    (who == null ? "That number" : who) + " doesn't seem to be on WhatsApp."));
            return;
        }
        if (screen.chatList) {
            c.reply(c.t("இது அரட்டைகளின் பட்டியல். ஒரு அரட்டையைத் திறந்து, \"இந்த அரட்டையைப் படி\" என்று சொல்லுங்கள்.",
                    "That's the list of chats. Open one chat, then say \"read this chat\"."));
            return;
        }
        if (screen.messages.isEmpty()) {
            c.reply(opened
                    ? c.t(who + " உடனான அரட்டை திறந்துள்ளது, ஆனால் செய்திகள் எதுவும் தெரியவில்லை.",
                    "Your chat with " + who + " is open, but I can't see any messages in it yet.")
                    : c.t("திரையில் செய்திகள் எதுவும் தெரியவில்லை. அரட்டையைத் திறந்து மீண்டும் கேளுங்கள்.",
                    "I can't see any messages on the screen. Open the chat first, then say \"read this chat\"."));
            return;
        }
        read(c, screen, who, app == null || app == ChatScreen.App.UNKNOWN ? screen.app : app, runner);
    }

    private static void read(Conversation c, ChatScreen screen, String who, ChatScreen.App app, Predicate<String> runner) {
        String speech = ChatSpeech.speak(screen, who, LAST, c.tamil());
        if (screen.group || who == null) {
            c.reply(speech);
            return;
        }
        c.ask(speech + c.t(" பதில் அனுப்பட்டுமா?", " Shall I reply?"), reply -> {
            if (ChatCommand.isAgainOnly(reply)) {
                read(c, screen, who, app, runner);
                return true;
            }
            if (ChatCommand.toSomeoneElse(reply, who)) return false; // "send a message to Priya ...": a new command
            if (ChatCommand.wantsReply(reply, who) || (c.isYes(reply) && !c.isNo(reply))) {
                String command = ChatCommand.sendCommand(who, app, ChatCommand.replyBody(reply, who));
                if (runner == null) {
                    sayInstead(c, command);
                    return true;
                }
                // The messaging command shows the message and asks before it sends anything.
                c.progress(c.t("சரி.", "Okay."), () -> {
                    if (!runner.test(command)) sayInstead(c, command);
                });
                return true;
            }
            if (ChatCommand.wantsAgain(reply)) {
                read(c, screen, who, app, runner);
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி.", "Okay."));
                return true;
            }
            return false;
        });
    }

    /** When the command can't be run for the user: tell them what to say. */
    static void sayInstead(Conversation c, String command) {
        c.reply(c.t("\"" + command + "\" என்று சொல்லுங்கள்.", "Say: \"" + command + "\"."));
    }
}
