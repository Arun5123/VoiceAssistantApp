package com.example.voiceassistant.features.followups;

import android.content.Context;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.utils.Conversation;

import java.time.LocalDateTime;

/**
 * Follow-up tracker by voice. Jarvis notices promises in incoming messages on its own ("I'll send
 * the document by Friday" from Ravi on WhatsApp, Telegram, Teams, Gmail, Outlook or SMS) and asks at
 * the deadline if nothing came. What the user can say:
 * <ul>
 *   <li>"Remind me if Ravi doesn't send the document by Friday", "remind me if I don't hear from Ravi by tomorrow",
 *       "Ravi said he'll pay me by the 5th", "I promised Amma I'd call her tonight";</li>
 *   <li>"What am I waiting for?", "any pending follow-ups", "who owes me", "what did I promise", "what did Ravi promise";</li>
 *   <li>"Ravi sent it", "Ravi paid", "I got the document from Ravi", "I called Amma";</li>
 *   <li>"Forget that", "forget the Ravi one", "stop tracking Ravi";</li>
 *   <li>"Stop tracking promises in my messages" / "turn on follow-up tracking".</li>
 * </ul>
 * Runs before the built-ins so "remind me if ..." doesn't become a plain timed reminder.
 */
public final class FollowUpFeature implements Feature {
    @Override
    public String id() {
        return "followups";
    }

    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public boolean matches(String command) {
        return accepts(VoiceCommand.parse(command, LocalDateTime.now()), System.currentTimeMillis());
    }

    /** Commands about a person need an open promise with them; "forget that" needs one just talked about. */
    static boolean accepts(VoiceCommand.Parsed v, long nowMs) {
        if (v == null) return false;
        switch (v.type) {
            case DONE:
                return Recent.knows(v.who);
            case FORGET:
                return v.who.isEmpty() ? !Recent.lastId(nowMs).isEmpty() : Recent.knows(v.who);
            case LIST:
                return v.who.isEmpty() || Recent.knows(v.who);
            default:
                return true;
        }
    }

    @Override
    public void handle(Conversation c, String command) {
        VoiceCommand.Parsed v = VoiceCommand.parse(command, LocalDateTime.now());
        if (v == null) {
            c.reply(c.t("மன்னிக்கவும், புரியவில்லை.", "Sorry, I didn't catch that."));
            return;
        }
        Context context = c.context().getApplicationContext();
        FollowUps.post(() -> {
            if (v.type == VoiceCommand.Type.ON || v.type == VoiceCommand.Type.OFF) {
                boolean on = v.type == VoiceCommand.Type.ON;
                FollowUpStore.setOn(context, on);
                MainThread.get().post(() -> c.reply(on
                        ? c.t("சரி, மெசேஜ்களில் வரும் வாக்குறுதிகளைக் கவனிக்கிறேன்.", "Okay, I'll watch your messages for promises again.")
                        : c.t("சரி, மெசேஜ்களில் வாக்குறுதிகளைக் கவனிப்பதை நிறுத்தினேன். நீங்கள் சொல்வதை மட்டும் நினைவில் வைப்பேன்.",
                        "Okay, I've stopped watching your messages for promises. I'll still track the ones you tell me about.")));
                return;
            }
            FollowUpBook book = FollowUps.load(context);
            FollowUpFlow.Actions a = FollowUps.actions(context, book, c.tamil());
            LocalDateTime now = LocalDateTime.now();
            MainThread.get().post(() -> {
                switch (v.type) {
                    case WATCH:
                        FollowUpFlow.watch(c, book, v, now, a);
                        break;
                    case LIST:
                        FollowUpFlow.list(c, book, v);
                        break;
                    case DONE:
                        FollowUpFlow.done(c, book, v, now, a);
                        break;
                    default:
                        FollowUpFlow.forget(c, book, v, now, a);
                }
            });
        });
    }
}
