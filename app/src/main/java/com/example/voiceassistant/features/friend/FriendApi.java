package com.example.voiceassistant.features.friend;

import com.example.voiceassistant.utils.JarvisClock;
import android.content.Context;

import com.example.voiceassistant.utils.Conversation;

import java.time.LocalDate;
import java.util.Calendar;

/**
 * The small public face of the friend feature, for the places that are not in this package: the
 * evening check-in (gate and reaction), a reply passed through the user's tone, what to call the user.
 */
public final class FriendApi {
    private FriendApi() {}

    /** Whether Jarvis may start a conversation by itself now (not driving, busy, focus, in a call, DND or at night). */
    public static boolean mayStartConversation(Context context) {
        try {
            return FriendGate.blocker(context.getApplicationContext(), false) == null;
        } catch (RuntimeException e) {
            return true;
        }
    }

    /** The English reply in the tone the user chose ("be more casual" / "be formal"); unchanged by default. */
    public static String applyTone(Context context, String english) {
        try {
            return Tone.apply(english, FriendStore.tone(context.getApplicationContext()));
        } catch (RuntimeException e) {
            return english;
        }
    }

    /** What to call the user: the nickname they asked for, else the name in Settings, else "". Never "sir". */
    public static String name(Context context) {
        try {
            return FriendStore.name(context.getApplicationContext());
        } catch (RuntimeException e) {
            return "";
        }
    }

    /**
     * The spoken reaction to the answer of the evening "how was your day?": a sentence about what they
     * said, good luck for anything coming up they mentioned (kept, to ask about later), the streak
     * counted, and "saved in your diary". Returns {@code fallback} when anything goes wrong.
     */
    public static String checkInReaction(Conversation c, String answer, String fallback) {
        try {
            Context ctx = c.context().getApplicationContext();
            LocalDate today = JarvisClock.today();
            DayReaction.Result r = DayReaction.react(answer, FriendStore.name(ctx), JarvisClock.calendar().get(Calendar.HOUR_OF_DAY), today, Pick.SHARED);
            if (FriendStore.followUpsOn(ctx) && !r.events.isEmpty()) {
                LifeBook b = FriendStore.book(ctx);
                for (LifeEvents.Found f : r.events) b.add(LifeEvents.keep(f, today, JarvisClock.millis()));
                FriendStore.save(ctx, b);
            }
            FriendStore.checkedInToday(ctx, today);
            return FriendStore.text(ctx, r.line, c.tamil()) + c.t(" டைரியில் சேர்த்தேன்.", " I've saved it in your diary.");
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    /** App start / boot: books the friend's daily alarms. */
    public static void schedule(Context context) {
        FriendNudges.schedule(context);
    }
}
