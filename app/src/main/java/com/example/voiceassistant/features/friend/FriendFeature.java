package com.example.voiceassistant.features.friend;

import com.example.voiceassistant.utils.JarvisClock;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.FeatureRegistry;
import com.example.voiceassistant.features.ai.LocalAi;
import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.features.lists.MemoryStore;
import com.example.voiceassistant.models.Contact;
import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.ContactAliases;
import com.example.voiceassistant.utils.ContactHelper;

import java.time.LocalDate;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/**
 * Jarvis as a friend. What the user can say:
 * <ul>
 *   <li>Feelings, with or without a reason: "I'm sad", "I'm worried about my exam tomorrow", "my boss shouted at me", "I feel lonely",
 *       "I'm so proud of my son": a warm reply and one next step (breathing, call someone, soft music, or just talking).</li>
 *   <li>Self-harm words ("I want to die"): a caring reply with Tele-MANAS 14416 and Sneha, and an offer to open the dialer.</li>
 *   <li>Life events said in passing ("I have an interview tomorrow", "my mother is in hospital", "I'm starting gym from Monday"):
 *       kept, wished luck on the morning, asked about afterwards; "my mother is better now", "forget about my interview",
 *       "what's going on in my life", "stop asking about my life".</li>
 *   <li>Wins: "I got promoted", "I passed my exam", "I got the job".</li>
 *   <li>"Talk to me", "I'm bored", "tell me something", "cheer me up": a back-and-forth chat that uses what Jarvis knows.</li>
 *   <li>Tone and names: "be more casual", "be formal", "talk normally", "call me Chief", "call me by my name".</li>
 *   <li>Nudges: "stop friend nudges" / "turn on friend nudges" (past midnight, long stretch on the phone), "my work anniversary is 15 June".</li>
 * </ul>
 * "I'm stressed" stays with health (breathing) and "I'm feeling bored" with games.
 */
public class FriendFeature implements Feature {
    @Override
    public String id() {
        return "friend";
    }

    @Override
    public boolean matches(String command) {
        if (INSIDE.get() == null) {
            if (chatInFlight) {
                // The chat is still thinking about the last answer: "that's enough" ends it, anything else is a new request.
                if (FriendChat.endsChat(command)) return true;
                chatSuperseded = true;
            }
        }
        return FriendIntent.parse(command, null, JarvisClock.today()) != null;
    }

    /**
     * True when the friend's own feelings flow answers this sentence. SmallTalk asks this before it offers a joke to
     * "I'm sad" (R1), so the real support, and the helplines when the words are heavy, always win.
     */
    public static boolean wouldAnswer(String command) {
        try {
            FriendIntent i = FriendIntent.parse(command, null, JarvisClock.today());
            return i != null && (i.type == FriendIntent.Type.FEELING || i.type == FriendIntent.Type.CRISIS
                    || i.type == FriendIntent.Type.SERIOUS || i.type == FriendIntent.Type.CHECK_IN);
        } catch (RuntimeException e) {
            return false;
        }
    }

    // ------------------------------------------------------------------ the chat's state between an answer and the next question

    /** The chat answers on a worker thread; until it asks again nothing is pending, so the next words arrive as plain commands. */
    private static volatile boolean chatInFlight;
    private static volatile boolean chatSuperseded;
    /** Set while this class asks the registry about a sentence, so asking is not mistaken for the user speaking. */
    private static final ThreadLocal<Boolean> INSIDE = new ThreadLocal<>();

    /**
     * True when the sentence said inside a chat is a command, not chat: a feature would take it or a built-in would answer it
     * ("what time is it", "be formal", "set a timer for 3 minutes", "what are my price alerts"). The chat then steps aside.
     */
    public static boolean leavesChat(String reply) {
        if (FriendChat.looksLikeCommand(reply)) return true;
        INSIDE.set(Boolean.TRUE);
        try {
            return FeatureRegistry.matchesAny(reply == null ? "" : reply.toLowerCase(Locale.ROOT).replaceAll("[.!?,]", "").trim());
        } catch (RuntimeException e) {
            return false;
        } finally {
            INSIDE.remove();
        }
    }

    /** Self-harm words and "I'm so sad ..." must not reach the joke offer, the quiz or the web search. */
    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public void handle(Conversation c, String command) {
        if (chatInFlight && FriendChat.endsChat(command)) {
            chatSuperseded = true;
            chatInFlight = false;
            c.reply(say(c, FriendChat.goodbye(command, FriendStore.name(c.context().getApplicationContext()), Pick.SHARED)));
            return;
        }
        FriendIntent i = FriendIntent.parse(command, c.original(), JarvisClock.today());
        if (i == null) {
            c.reply(c.t("புரியவில்லை.", "Sorry, I didn't get that."));
            return;
        }
        Context ctx = c.context().getApplicationContext();
        switch (i.type) {
            case CRISIS: crisis(c, command); break;
            case CHECK_IN: checkIn(c, command); break;
            case SERIOUS: serious(c, ctx, i.serious); break;
            case FEELING: feeling(c, ctx, i, command); break;
            case EVENT: event(c, ctx, i); break;
            case WIN: win(c, ctx, i); break;
            case CHAT: chatStart(c, ctx, i); break;
            case TONE: tone(c, ctx, i); break;
            case CALL_ME: {
                String nick = FriendIntent.nickFrom(c.original());
                if (nick == null) nick = i.nick;
                FriendStore.setNick(ctx, nick);
                final String n = nick;
                c.reply(say(c, Line.of("சரி, இனி உங்களை " + n + " என்று அழைக்கிறேன்.", "Okay, I'll call you " + n + " from now on.")));
                break;
            }
            case CALL_ME_RESET:
                FriendStore.setNick(ctx, "");
                c.reply(c.t("சரி, உங்கள் பெயரிலேயே அழைக்கிறேன்.", "Okay, back to your name."));
                break;
            case NICK_ASK: {
                String n = FriendStore.nick(ctx);
                c.reply(n.isEmpty() ? c.t("நான் உங்கள் பெயரைச் சொல்லித்தான் அழைக்கிறேன். புனைப்பெயர் வைக்க \"call me\" என்று சொல்லுங்கள்.", "I just use your name. Say \"call me\" and a nickname if you'd like one.")
                        : c.t("உங்களை " + n + " என்று அழைக்கிறேன்.", "I call you " + n + "."));
                break;
            }
            case NUDGES_ON:
            case NUDGES_OFF: {
                boolean on = i.type == FriendIntent.Type.NUDGES_ON;
                FriendStore.setNudges(ctx, on);
                FriendNudges.schedule(ctx);
                c.reply(on ? say(c, Line.of("சரி, நள்ளிரவு தாண்டியும் முழித்திருந்தால், நீண்ட நேரம் போன் பார்த்தால் மெதுவாக சொல்கிறேன்; ஒரு நாளைக்கு இரண்டுக்கு மேல் சொல்ல மாட்டேன்.",
                                "Okay, I'll give you a friendly nudge if you're up past midnight or on the phone for hours. Never more than two a day."))
                        : say(c, Line.of("சரி, இனி அப்படிச் சொல்ல மாட்டேன். மீண்டும் வேண்டுமானால் \"turn on friend nudges\" என்று சொல்லுங்கள்.",
                                "Okay, no more nudges from me. Say \"turn on friend nudges\" if you want them back.")));
                break;
            }
            case FOLLOWUPS_ON:
            case FOLLOWUPS_OFF: {
                boolean on = i.type == FriendIntent.Type.FOLLOWUPS_ON;
                FriendStore.setFollowUps(ctx, on);
                FriendNudges.schedule(ctx);
                c.reply(on ? say(c, Line.of("சரி, நீங்கள் சொல்லும் விஷயங்களை நினைவில் வைத்து பிறகு கேட்கிறேன்.", "Okay, I'll remember what you tell me and ask how it went."))
                        : say(c, Line.of("சரி, இனி அப்படிக் கேட்க மாட்டேன். மாலை டைரி கேள்வியை நிறுத்த \"stop the journal\" என்று சொல்லுங்கள்.",
                                "Okay, I won't ask how things went any more. The evening diary question is separate: say \"stop the journal\" for that.")));
                break;
            }
            case FORGET: forget(c, ctx, i); break;
            case COMING_UP: comingUp(c, ctx); break;
            case BETTER: better(c, ctx, i); break;
            case ANNIVERSARY: {
                FriendStore.setAnniversary(ctx, i.anniversary);
                String md = i.anniversary.length() > 5 ? i.anniversary.substring(5) : i.anniversary;
                LocalDate d = LocalDate.of(2000, Integer.parseInt(md.substring(0, 2)), Integer.parseInt(md.substring(3)));
                String en = d.getDayOfMonth() + " " + capitalize(d.getMonth().name().toLowerCase(Locale.ROOT));
                c.reply(c.t("சரி, உங்கள் வேலை ஆண்டுவிழா " + d.getDayOfMonth() + "-" + d.getMonthValue() + " அன்று வாழ்த்துகிறேன்.", "Got it. I'll wish you on your work anniversary, " + en + "."));
                break;
            }
            default:
                c.reply(c.t("புரியவில்லை.", "Sorry, I didn't get that."));
        }
    }

    // ------------------------------------------------------------------ helpers

    private static String say(Conversation c, Line l) {
        return FriendStore.text(c.context().getApplicationContext(), l, c.tamil());
    }

    private static String spoken(Conversation c, String reply) {
        return c.tamil() && c.original() != null && !c.original().isEmpty() ? c.original() : reply;
    }

    private static int hour() {
        return JarvisClock.calendar().get(Calendar.HOUR_OF_DAY);
    }

    private static String capitalize(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    /** Whatever the user says next, self-harm first. Returns true when it was one and has been answered. */
    private static boolean crisisGuard(Conversation c, String reply) {
        Crisis.Grade g = Crisis.grade(reply, c.original());
        if (g == Crisis.Grade.NONE) return false;
        safetyEntry(c, reply, g);
        return true;
    }

    /**
     * The entry the safety pre-router uses: graded reply to words about self-harm, said before any pending question or
     * other feature can take them. CLEAR leads with the helplines and asks whether to open the dialer; CHECK_IN asks one
     * gentle direct question first. Nothing is ever dialled without a yes, and even then only the dialer is opened.
     */
    public static void safetyEntry(Conversation c, String text, Crisis.Grade grade) {
        com.example.voiceassistant.features.guard.SafetyMark.run(() -> {
            if (grade == Crisis.Grade.CHECK_IN) checkIn(c, text);
            else crisis(c, text);
        });
    }

    /**
     * "Yes" to the check-in. "I am", "I have", "maybe" and "கொஞ்சம்" count only on their own: "I am just tired", "I have too
     * much work" and "கொஞ்சம் டென்ஷன் தான்" answer the stress half of the question ({@link #STRESS_READING}).
     */
    private static final java.util.regex.Pattern YES_WORDS = java.util.regex.Pattern.compile(
            "^(?:yes|yeah|yep|ya|yup|sometimes|kind of|kinda|sort of|a little|a bit|i think so|aama|aam|amam|ஆமா|ஆம்|ஆமாம்|சில நேரம்|சில சமயம்|சில நேரங்களில்)(?![\\p{L}\\p{M}]).*"
                    + "|^(?:i am|i do|i have|maybe|கொஞ்சம்)$");
    /** The thoughts half of the check-in said in words: "I am having thoughts", "yes I think about hurting myself". */
    private static final java.util.regex.Pattern THOUGHTS = java.util.regex.Pattern.compile(
            "\\b(?:thoughts?|thinking (?:of|about) (?:it|dying|hurting|ending)|hurt(?:ing)? myself|harm(?:ing)? myself|kill(?:ing)? myself|end(?:ing)? (?:it|my life)|want to die)\\b"
                    + "|எண்ணம்\\s?(?:வருது|வருகிறது|இருக்கு)|தோணுது|தோன்றுகிறது");
    /** The stress or tiredness half, anywhere in the answer: "yeah just stress", "I am just tired", "maybe it's work", "ஆமா சும்மா தான்". */
    private static final java.util.regex.Pattern STRESS_READING = java.util.regex.Pattern.compile(
            "\\b(?:tired|tiredness|exhausted|sleepy|stress|stressed|stressful|tension|work|workload|office|pressure|busy|overworked|venting|joking|kidding|frustrated|angry)\\b"
                    + "|சோர்வு|சோர்வா|சோர்வுல|டென்ஷன்|டென்சன்|சும்மா|வேலை|கோபத்துல|களைப்பு|\\b(?:summa|sorvu|tension|velai)\\b");
    private static final java.util.regex.Pattern NO_WORDS = java.util.regex.Pattern.compile(
            "^(?:no|nope|nah|not really|not like that|just (?:stress|stressed|tired|tiredness|joking|kidding|venting|angry|frustrated)|i'm fine|i am fine|ila|illa|illai|illa da|இல்ல|இல்லை|இல்லையே|சும்மா|கோபத்துல|சோர்வுல)(?![\\p{L}\\p{M}]).*");

    /** Heavy words that are not clearly a plan: one direct question, then the reply that fits the answer. */
    private static void checkIn(Conversation c, String text) {
        com.example.voiceassistant.features.guard.SafetyMark.run(() -> c.ask(Crisis.checkIn().in(c.tamil()), com.example.voiceassistant.features.guard.SafetyMark.reply(reply -> {
            CheckIn answer = checkInAnswer(reply, c.original(), c.isYes(reply), c.isNo(reply));
            if (answer == CheckIn.YES) {
                crisis(c, text + " " + reply);
                return true;
            }
            if (answer == CheckIn.NO) {
                c.reply(Crisis.checkInNo().in(c.tamil()));
                return true;
            }
            if (FriendChat.looksLikeCommand(reply)) return false;
            // They are telling what is going on: stay with them, and leave the number within reach.
            c.reply(Crisis.stay(Pick.SHARED).in(c.tamil()));
            return true;
        })));
    }

    /** How an answer to the check-in question reads. */
    enum CheckIn { YES, NO }

    /**
     * How the answer to the check-in question ("Is it just stress or tiredness talking, or are you having thoughts of hurting
     * yourself?") reads: {@link CheckIn#YES} (the thoughts half, clear words, or heavy words again), {@link CheckIn#NO}
     * (the stress half, or a no), or null (something else: a command, or them telling what is going on). Package-private
     * for the tests.
     */
    static CheckIn checkInAnswer(String reply, String original, boolean saysYes, boolean saysNo) {
        String r = reply == null ? "" : reply.toLowerCase(Locale.ROOT).replace('\u2019', '\'').replaceAll("[.!?,]+", " ").replaceAll("\\s+", " ").trim();
        Crisis.Grade g = Crisis.grade(reply, original);
        if (g == Crisis.Grade.CLEAR) return CheckIn.YES;
        if (NO_WORDS.matcher(r).matches()) return CheckIn.NO;
        if (THOUGHTS.matcher(r).find()) return CheckIn.YES;
        // Heavy words again in answer to the question ("I'm just a burden", "nobody would miss me"): the full reply, not the same question.
        if (g == Crisis.Grade.CHECK_IN) return CheckIn.YES;
        if (STRESS_READING.matcher(r).find()) return CheckIn.NO;
        if (YES_WORDS.matcher(r).matches() || saysYes) return CheckIn.YES;
        if (saysNo) return CheckIn.NO;
        return null;
    }

    /** Hands the words to another feature (breathing, music, a joke); says a short line when none takes them. */
    private static void dispatch(Conversation c, String phrase, Line otherwise) {
        boolean done;
        try {
            done = FeatureRegistry.dispatch(c, phrase, false);
        } catch (RuntimeException e) {
            done = false;
        }
        if (!done) c.reply(say(c, otherwise));
    }

    // ------------------------------------------------------------------ self-harm

    private static void crisis(Conversation c, String text) {
        com.example.voiceassistant.features.guard.SafetyMark.run(() -> crisisReply(c, text));
    }

    private static void crisisReply(Conversation c, String text) {
        Context ctx = c.context().getApplicationContext();
        People.Person p = People.find(text);
        String close = p != null && (p.group.equals("family") || p.group.equals("partner") || p.group.equals("friend")) ? p.in(c.tamil()) : "";
        Line l = Crisis.reply(FriendStore.name(ctx), close, Crisis.imminent(text, c.original()), Pick.SHARED);
        c.ask(l.in(c.tamil()), com.example.voiceassistant.features.guard.SafetyMark.reply(reply -> {
            if (c.isYes(reply)) {
                openDialer(c, Helplines.TELE_MANAS);
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(Crisis.stay(Pick.SHARED).in(c.tamil()));
                return true;
            }
            if (FriendChat.looksLikeCommand(reply)) return false;
            c.reply(Crisis.stay(Pick.SHARED).in(c.tamil()));
            return true;
        }));
    }

    private static void openDialer(Conversation c, String number) {
        Context ctx = c.context();
        // A locked phone starts the dialer behind the lock screen (or not at all on Android 14+): say so instead of "press the green button".
        if (com.example.voiceassistant.features.guard.SafetyDial.locked(ctx)) {
            c.reply(Crisis.dialingLocked().in(c.tamil()));
            try {
                startDialer(ctx, number);
            } catch (RuntimeException ignored) {
                // the line already says how to dial it by hand
            }
            return;
        }
        c.say(Crisis.dialing().in(c.tamil()), true, () -> com.example.voiceassistant.features.guard.SafetyMark.run(() -> {
            try {
                startDialer(ctx, number);
            } catch (RuntimeException e) {
                c.reply(Crisis.dialFailed().in(c.tamil()));
            }
        }));
    }

    private static void startDialer(Context ctx, String number) {
        Intent intent = new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(number)));
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        ctx.startActivity(intent);
    }

    // ------------------------------------------------------------------ serious news

    /**
     * Serious news ("I lost my job", "my grandfather passed away", "I failed my exam"): the supportive line, then a listening
     * line for whatever they say next (no helpline: crisis words are caught by the crisis guard first). The news is kept as a
     * life event so the friend asks gently how they are holding up the next evening (within the nudge budget and quiet hours).
     */
    private static void serious(Conversation c, Context ctx, ToneGate.Serious s) {
        keepHardNews(ctx, s);
        c.ask(say(c, ToneGate.reply(s, FriendStore.name(ctx), Pick.SHARED)), reply -> {
            if (crisisGuard(c, reply)) return true;
            if (FriendChat.looksLikeCommand(reply)) return false;
            c.reply(say(c, ToneGate.listening(s, Pick.SHARED)));
            return true;
        });
    }

    /** Package-private for the tests: stores the serious news as a HARD_NEWS life event unless follow-ups are off. */
    static void keepHardNews(Context ctx, ToneGate.Serious s) {
        try {
            if (!FriendStore.followUpsOn(ctx)) return;
            LifeBook b = FriendStore.book(ctx);
            b.add(LifeEvents.keep(LifeEvents.hardNews(s), JarvisClock.today(), JarvisClock.millis()));
            FriendStore.save(ctx, b);
        } catch (RuntimeException ignored) {
            // the kind words matter more than the note
        }
    }

    // ------------------------------------------------------------------ feelings

    private static void feeling(Conversation c, Context ctx, FriendIntent i, String command) {
        Feelings.Feeling f = i.feeling;
        Comfort.Support s = Comfort.support(f, FriendStore.name(ctx), hour(), Pick.SHARED);
        keepEventInReason(ctx, command);
        String text = say(c, s.line);
        if (s.next == Comfort.Next.NONE) {
            c.reply(text);
            return;
        }
        c.ask(text, reply -> {
            if (crisisGuard(c, reply)) return true;
            return nextStep(c, ctx, s, reply);
        });
    }

    /** "I'm nervous about my interview tomorrow": the worry is answered and the event is kept too. */
    private static void keepEventInReason(Context ctx, String command) {
        try {
            if (!FriendStore.followUpsOn(ctx)) return;
            String c = Feelings.norm(command);
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\b(?:about|for|before|because of|over) (.+)$").matcher(c);
            if (!m.find()) return;
            LifeEvents.Found f = LifeEvents.extract("i have " + m.group(1), JarvisClock.today());
            if (f == null || f.past || f.kind == LifeEvent.Kind.SICK || f.date == null) return;
            LifeBook b = FriendStore.book(ctx);
            b.add(LifeEvents.keep(f, JarvisClock.today(), JarvisClock.millis()));
            FriendStore.save(ctx, b);
        } catch (RuntimeException ignored) {
            // the comfort matters more than the note
        }
    }

    private static boolean nextStep(Conversation c, Context ctx, Comfort.Support s, String reply) {
        boolean yes = c.isYes(reply), no = c.isNo(reply) || FriendChat.endsChat(reply);
        switch (s.next) {
            case BREATHE:
                if (yes) {
                    dispatch(c, "guide me through a breathing exercise", Line.of("மூக்கு வழியாக நான்கு எண்ணும் வரை மூச்சை இழுங்கள், ஏழு வரை பிடியுங்கள், எட்டு வரை மெதுவாக விடுங்கள். நான்கு முறை செய்யுங்கள்.",
                            "Breathe in through your nose for four, hold for seven, and let it out slowly for eight. Do that four times."));
                    return true;
                }
                if (no) {
                    c.reply(say(c, Comfort.noThanks(Pick.SHARED)));
                    return true;
                }
                break;
            case MUSIC:
                if (yes) {
                    dispatch(c, "play relaxing music", Line.of("இசையைத் திறக்க முடியவில்லை. நீங்களே ஒரு பாட்டு போடுங்கள், நான் இங்கே இருக்கிறேன்.", "I couldn't start music. Put something soft on, I'm right here."));
                    return true;
                }
                if (no) {
                    c.reply(say(c, Comfort.noThanks(Pick.SHARED)));
                    return true;
                }
                break;
            case CALL:
                if (yes) {
                    callPerson(c, ctx, s.callName);
                    return true;
                }
                if (no) {
                    c.reply(say(c, Comfort.noThanks(Pick.SHARED)));
                    return true;
                }
                break;
            default:
                break;
        }
        if (FriendChat.endsChat(reply)) {
            c.reply(say(c, FriendChat.goodbye(reply, FriendStore.name(ctx), Pick.SHARED)));
            return true;
        }
        if (FriendChat.looksLikeCommand(reply)) return false;
        // They answered with more: listen, don't fix.
        Feelings.Feeling again = Feelings.find(reply);
        if (again != null) {
            c.reply(say(c, Comfort.support(again, FriendStore.name(ctx), hour(), Pick.SHARED).line));
        } else {
            c.reply(say(c, Comfort.listened(reply, FriendStore.name(ctx), Pick.SHARED)));
        }
        return true;
    }

    /** Opens the dialer with the contact's number (the user presses call). */
    private static void callPerson(Conversation c, Context ctx, String spokenName) {
        FriendNudges.WORK.execute(() -> {
            String number = null, shown = spokenName;
            try {
                if (ContactHelper.hasPermission(ctx)) {
                    String alias = ContactAliases.resolve(ctx, spokenName);
                    Contact ct = ContactHelper.findContactByName(ctx, alias != null ? alias : spokenName);
                    if (ct != null) {
                        number = ct.getPhoneNumber();
                        shown = ct.getName();
                    }
                }
            } catch (RuntimeException ignored) {
                // falls through to "couldn't find"
            }
            if (number == null || number.isEmpty()) {
                c.reply(c.t(spokenName + " என்ற பெயர் உங்கள் தொடர்புகளில் கிடைக்கவில்லை.", "I couldn't find " + spokenName + " in your contacts."));
                return;
            }
            String num = number, name = shown;
            Intent intent = new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(num)));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.say(c.t(name + " எண்ணுடன் டயலரைத் திறக்கிறேன்; அழைப்பு பொத்தானை அழுத்துங்கள்.", "Opening the dialer with " + name + "'s number. Tap call when you're ready."), false, () -> {
                try {
                    ctx.startActivity(intent);
                } catch (RuntimeException e) {
                    c.reply(c.t("டயலரைத் திறக்க முடியவில்லை.", "I couldn't open the dialer."));
                }
            });
        });
    }

    // ------------------------------------------------------------------ life events

    private static void event(Conversation c, Context ctx, FriendIntent i) {
        LifeEvents.Found f = i.event;
        LocalDate today = JarvisClock.today();
        String name = FriendStore.name(ctx);
        if (f.past) {
            LifeEvent tmp = LifeEvents.keep(f, today, JarvisClock.millis());
            c.ask(say(c, LifeEvents.followUp(tmp, name, Pick.SHARED)), reply -> {
                if (crisisGuard(c, reply)) return true;
                if (FriendChat.looksLikeCommand(reply)) return false;
                c.reply(say(c, LifeEvents.afterAnswer(tmp, spokenOrEnglish(c, reply), Pick.SHARED)));
                return true;
            });
            return;
        }
        boolean needsDate = f.date == null && (f.kind == LifeEvent.Kind.INTERVIEW || f.kind == LifeEvent.Kind.EXAM || f.kind == LifeEvent.Kind.SURGERY
                || f.kind == LifeEvent.Kind.PRESENTATION || f.kind == LifeEvent.Kind.MATCH || f.kind == LifeEvent.Kind.DOCTOR || f.kind == LifeEvent.Kind.FIRST_DAY
                || f.kind == LifeEvent.Kind.WEDDING || f.kind == LifeEvent.Kind.TRIP || f.kind == LifeEvent.Kind.RESULTS);
        if (needsDate) {
            c.ask(c.t(f.ta + " எப்போது?", "When is " + f.en + "?"), reply -> {
                if (crisisGuard(c, reply)) return true;
                if (FriendChat.looksLikeCommand(reply)) return false;
                LocalDate d = When.parse(reply, today);
                if (d == null) d = today.plusDays(1);
                keep(c, ctx, new LifeEvents.Found(f.kind, f.person, f.en, f.ta, d, false), today);
                return true;
            });
            return;
        }
        keep(c, ctx, f, today);
    }

    private static String spokenOrEnglish(Conversation c, String reply) {
        return reply;
    }

    private static void keep(Conversation c, Context ctx, LifeEvents.Found f, LocalDate today) {
        if (!FriendStore.followUpsOn(ctx)) {
            // "stop asking about my life" is on: nothing is kept or asked, but the answer still fits what they said.
            c.reply(say(c, LifeEvents.keptQuiet(f, today)) + " " + c.t("நீங்கள் கேட்க வேண்டாம் என்றதால் இதை குறித்துக்கொள்ளவில்லை; மீண்டும் வேண்டுமானால் \"ask me about my life again\" என்று சொல்லுங்கள்.",
                    "I haven't noted it down, since you asked me to stop. Say \"ask me about my life again\" if you want me to."));
            return;
        }
        LifeBook b = FriendStore.book(ctx);
        b.add(LifeEvents.keep(f, today, JarvisClock.millis()));
        FriendStore.save(ctx, b);
        c.reply(say(c, LifeEvents.kept(f, today, Pick.SHARED)));
    }

    /** The evening follow-up Jarvis starts itself ("How did your interview go?"). */
    static void followUp(Conversation c, LifeEvent e, String name) {
        Context ctx = c.context().getApplicationContext();
        c.ask(say(c, LifeEvents.followUp(e, name, Pick.SHARED)), reply -> {
            if (crisisGuard(c, reply)) return true;
            if (FriendChat.endsChat(reply) || reply.toLowerCase(Locale.ROOT).contains("later")) {
                c.reply(c.t("சரி, சொல்ல வேண்டும் என்று தோன்றும்போது சொல்லுங்கள்.", "No problem, tell me whenever you feel like it."));
                return true;
            }
            if (FriendChat.looksLikeCommand(reply)) return false;
            Line line = LifeEvents.afterAnswer(e, reply, Pick.SHARED);
            if (e.kind == LifeEvent.Kind.SICK && (Feelings.polarity(reply) > 0 || reply.toLowerCase(Locale.ROOT).matches(".*\\b(?:better|fine|ok|okay|discharged|recovering|good)\\b.*"))) {
                LifeBook b = FriendStore.book(ctx);
                b.forget(e.person);
                FriendStore.save(ctx, b);
            }
            try {
                LifeEvents.Found more = LifeEvents.extract(reply, JarvisClock.today());
                if (more != null && !more.past && more.date != null && more.kind != e.kind) {
                    LifeBook b = FriendStore.book(ctx);
                    b.add(LifeEvents.keep(more, JarvisClock.today(), JarvisClock.millis()));
                    FriendStore.save(ctx, b);
                }
            } catch (RuntimeException ignored) {
                // optional extra
            }
            c.reply(say(c, line));
            return true;
        });
    }

    private static void forget(Conversation c, Context ctx, FriendIntent i) {
        LifeBook b = FriendStore.book(ctx);
        if (i.word.isEmpty()) {
            if (b.all().isEmpty()) {
                c.reply(c.t("நினைவில் வைத்திருப்பது எதுவும் இல்லை.", "I'm not keeping anything right now."));
                return;
            }
            c.ask(c.t("நீங்கள் சொன்ன எல்லா விஷயங்களையும் மறந்துவிடட்டுமா?", "Shall I forget everything you've told me about what's coming up?"), reply -> {
                if (c.isYes(reply)) {
                    LifeBook nb = FriendStore.book(ctx);
                    nb.forget("");
                    FriendStore.save(ctx, nb);
                    c.reply(c.t("சரி, எல்லாவற்றையும் மறந்துவிட்டேன்.", "Done, I've forgotten all of it."));
                    return true;
                }
                if (c.isNo(reply)) {
                    c.reply(c.t("சரி, வைத்திருக்கிறேன்.", "Okay, I'll keep it."));
                    return true;
                }
                return false;
            });
            return;
        }
        int n = b.forget(i.word);
        FriendStore.save(ctx, b);
        c.reply(n == 0 ? c.t("அதைப் பற்றி நான் எதுவும் வைத்திருக்கவில்லை.", "I wasn't keeping anything about that.")
                : c.t("சரி, அதை மறந்துவிட்டேன்.", "Okay, I've forgotten about it."));
    }

    private static void comingUp(Conversation c, Context ctx) {
        LocalDate today = JarvisClock.today();
        List<LifeEvent> up = FriendStore.book(ctx).upcoming(today, 30);
        if (up.isEmpty()) {
            c.reply(c.t("இப்போது எதுவும் குறித்து வைக்கவில்லை. வரப்போகும் விஷயங்களைச் சொன்னால் நினைவில் வைப்பேன்.",
                    "Nothing at the moment. Tell me what's coming up and I'll keep it in mind."));
            return;
        }
        StringBuilder en = new StringBuilder(), ta = new StringBuilder();
        int shown = 0;
        for (LifeEvent e : up) {
            if (shown == 4) break;
            String whenEn = e.date.isEmpty() ? "" : " " + When.say(LocalDate.parse(e.date), today, false);
            String whenTa = e.date.isEmpty() ? "" : " " + When.say(LocalDate.parse(e.date), today, true);
            if (e.kind == LifeEvent.Kind.SICK) {
                en.append(shown > 0 ? "; " : "").append("how ").append(e.en).append(" is doing");
                ta.append(shown > 0 ? "; " : "").append(e.ta).append(" உடல்நிலை");
            } else {
                en.append(shown > 0 ? "; " : "").append(e.en).append(whenEn);
                ta.append(shown > 0 ? "; " : "").append(e.ta).append(whenTa);
            }
            shown++;
        }
        c.reply(c.t("நான் நினைவில் வைத்திருப்பவை: " + ta + ".", "Here's what I'm keeping in mind: " + en + "."));
    }

    private static void better(Conversation c, Context ctx, FriendIntent i) {
        LifeBook b = FriendStore.book(ctx);
        LifeEvent sick = b.sick(i.word);
        if (sick != null) {
            b.all().remove(sick);
            FriendStore.save(ctx, b);
        }
        c.reply(say(c, Pick.SHARED.of("better",
                Line.of("அது நல்ல செய்தி! நிம்மதியாக இருக்கிறது.", "That's good news, such a relief."),
                Line.of("சந்தோஷம்! சீக்கிரம் முழுவதும் குணமாகட்டும்.", "I'm really glad. Hope the recovery goes smoothly."))));
    }

    // ------------------------------------------------------------------ wins

    private static void win(Conversation c, Context ctx, FriendIntent i) {
        FriendStore.countWin(ctx);
        Line l = Cheers.cheer(i.win, FriendStore.name(ctx), Pick.SHARED);
        c.ask(say(c, l), reply -> {
            if (crisisGuard(c, reply)) return true;
            if (FriendChat.looksLikeCommand(reply)) return false;
            if (FriendChat.endsChat(reply)) {
                c.reply(say(c, FriendChat.goodbye(reply, FriendStore.name(ctx), Pick.SHARED)));
                return true;
            }
            c.reply(say(c, Feelings.polarity(reply) < 0 ? Comfort.listened(reply, FriendStore.name(ctx), Pick.SHARED) : Cheers.afterStory(reply, FriendStore.name(ctx), Pick.SHARED)));
            return true;
        });
    }

    // ------------------------------------------------------------------ chat

    private static FriendChat.Know know(Context ctx) {
        FriendChat.Know k = new FriendChat.Know();
        k.name = FriendStore.name(ctx);
        try {
            k.facts = MemoryStore.facts(ctx);
        } catch (RuntimeException ignored) {
            // no facts
        }
        k.today = JarvisClock.today();
        k.upcoming = FriendStore.book(ctx).upcoming(k.today, 3);
        k.hour = hour();
        return k;
    }

    private static void chatStart(Conversation c, Context ctx, FriendIntent i) {
        FriendChat.Know k = know(ctx);
        if (i.cheer) {
            c.ask(c.t("சரி, உங்களை உற்சாகப்படுத்துகிறேன். ஜோக் வேண்டுமா, இசை வேண்டுமா, அல்லது என்ன கவலை என்று சொல்கிறீர்களா?",
                    "Okay, mission: cheer you up. Want a joke, some music, or would you rather tell me what's bothering you?"), reply -> {
                if (crisisGuard(c, reply)) return true;
                String r = reply.toLowerCase(Locale.ROOT);
                if (r.contains("joke") || r.contains("funny") || c.isYes(reply) && r.length() < 6) {
                    dispatch(c, "tell me a joke", Line.of("இன்று என் ஜோக் சரியாக வரவில்லை. வேறு ஏதாவது பேசலாமா?", "My joke book is empty today. Want to just talk instead?"));
                    return true;
                }
                if (r.contains("music") || r.contains("song")) {
                    dispatch(c, "play some happy songs", Line.of("இசையைத் திறக்க முடியவில்லை.", "I couldn't start music."));
                    return true;
                }
                if (FriendChat.endsChat(reply)) {
                    c.reply(say(c, FriendChat.goodbye(reply, k.name, Pick.SHARED)));
                    return true;
                }
                if (leavesChat(reply)) return false;
                answerChat(c, ctx, k, reply, 1);
                return true;
            }, chatClaim(com.example.voiceassistant.utils.ConversationState.CHAT_MS));
            return;
        }
        chatAsk(c, ctx, k, say(c, FriendChat.opener(k, i.bored, Pick.SHARED)), 1);
    }

    private static void chatAsk(Conversation c, Context ctx, FriendChat.Know k, String question, int turn) {
        c.ask(question, reply -> {
            if (crisisGuard(c, reply)) return true;
            if (FriendChat.endsChat(reply)) {
                c.reply(say(c, FriendChat.goodbye(reply, k.name, Pick.SHARED)));
                return true;
            }
            if (leavesChat(reply)) return false;
            answerChat(c, ctx, k, reply, turn);
            return true;
        }, chatClaim(com.example.voiceassistant.utils.ConversationState.CHAT_MS));
    }

    /**
     * Batch 12 (decision 5): the chat owns the next sentence for a few minutes. A command (the same leavesChat test as before),
     * "stop" / "that's enough" / "never mind", the time, the date and "who are you" end it at once; so do lock and app switch.
     */
    /** Batch 12 fuzz: "what's the weather in Chennai", "what's the news today" are requests even though no feature claims them. */
    private static final java.util.regex.Pattern REQUEST_QUESTION = java.util.regex.Pattern.compile(
            "^(?:what's|whats|what is|what are|how's|hows|how is|tell me|show me|any|check|read)\\b.*\\b(?:weather|news|headlines?|calendar|schedule|"
                    + "rate|price|score|traffic|temperature|forecast|meetings?|appointments?|notifications?|messages?|emails?|balance|battery)\\b");

    static com.example.voiceassistant.utils.ConversationState.Spec chatClaim(long ttlMs) {
        return com.example.voiceassistant.utils.ConversationState.Spec.freeText("friend.chat", ttlMs)
                .leaves(w -> leavesChat(w) || REQUEST_QUESTION.matcher(w).find())
                .onStop("சரி, பிறகு பேசலாம். எப்போது வேண்டுமானாலும் கூப்பிடுங்கள்.", "Okay, let's talk later. I'm here whenever you want.");
    }

    private static void answerChat(Conversation c, Context ctx, FriendChat.Know k, String reply, int turn) {
        boolean tamil = c.tamil();
        String said = spoken(c, reply);
        chatSuperseded = false;
        chatInFlight = true;
        FriendNudges.WORK.execute(() -> {
            try {
                String text = null;
                boolean rulesKnow = Feelings.find(reply) != null || Cheers.win(reply) != null;
                if (!rulesKnow) text = aiText(ctx, k, tamil, said);
                if (text == null) text = say(c, FriendChat.respond(reply, k.name, turn, Pick.SHARED));
                boolean dropped = chatSuperseded;
                chatInFlight = false;
                if (dropped) return; // the user said something else meanwhile; it was handled as a command
                if (turn >= 4) {
                    wrap(c, ctx, k, text);
                } else {
                    chatAsk(c, ctx, k, text, turn + 1);
                }
            } catch (RuntimeException e) {
                c.reply(c.t("மன்னிக்கவும், ஒரு நிமிடம் குழம்பிவிட்டேன். மீண்டும் சொல்லுங்கள்.", "Sorry, I lost my train of thought. Say that again?"));
            } finally {
                chatInFlight = false;
            }
        });
    }

    /**
     * The on-device model's reply to a chat sentence, or null (not installed, failed, or it made things up).
     * Only ever used for chat, after the sentence was found not to be a command, and never for a feature's answer.
     */
    private static String aiText(Context ctx, FriendChat.Know k, boolean tamil, String said) {
        try {
            if (!LocalAi.isReady(ctx)) return null;
            // Batch 12 C1 (perf NEEDS 2): the model chat switch (off by default); never for command/health/money/family sentences.
            if (!com.example.voiceassistant.features.ai.AiPolicy.mayConsult(ctx, said)) return null;
            String out = FriendChat.cleanAi(Jarvis.ai(ctx, FriendChat.aiSystem(k, tamil), said), said); // invented-fact filter
            return com.example.voiceassistant.features.ai.AiPolicy.filterReply(out, said, k.name);     // second filter: digits, names, places
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    private static void wrap(Conversation c, Context ctx, FriendChat.Know k, String lastReply) {
        String q = lastReply + " " + say(c, FriendChat.wrapUp(k.name, Pick.SHARED));
        c.ask(q, reply -> {
            if (crisisGuard(c, reply)) return true;
            String r = reply.toLowerCase(Locale.ROOT);
            if (r.contains("joke") || c.isYes(reply) && !r.contains("quiz")) {
                dispatch(c, "tell me a joke", Line.of("இன்று ஜோக் ஏதும் நினைவுக்கு வரவில்லை.", "I can't think of a joke right now."));
                return true;
            }
            if (r.contains("quiz")) {
                dispatch(c, "quiz me", Line.of("வினாடி வினாவைத் தொடங்க முடியவில்லை.", "I couldn't start the quiz."));
                return true;
            }
            if (leavesChat(reply)) return false;
            c.reply(say(c, FriendChat.goodbye(reply, k.name, Pick.SHARED)));
            return true;
        }, chatClaim(com.example.voiceassistant.utils.ConversationState.OFFER_MS));
    }

    // ------------------------------------------------------------------ tone

    private static void tone(Conversation c, Context ctx, FriendIntent i) {
        Tone.Level now = FriendStore.tone(ctx);
        Tone.Level next = i.relative ? Tone.step(now, i.step) : i.level;
        FriendStore.setTone(ctx, next);
        String en, ta;
        switch (next) {
            case CASUAL:
                en = next == now ? "I'm already as casual as it gets. Hey, what's up?" : "Cool, I'll keep it relaxed. Just talk to me like you would a friend.";
                ta = next == now ? "நான் ஏற்கனவே நண்பனைப் போலத்தான் பேசுகிறேன்." : "சரி, இனி நண்பனைப் போல இயல்பாகப் பேசுகிறேன்.";
                break;
            case FORMAL:
                en = next == now ? "I am already speaking formally." : "Understood. I will keep my replies formal from now on.";
                ta = next == now ? "நான் ஏற்கனவே மரியாதையாகத்தான் பேசுகிறேன்." : "சரி, இனி மரியாதையான முறையில் பேசுகிறேன்.";
                break;
            default:
                en = "Okay, back to my normal way of talking.";
                ta = "சரி, வழக்கமான முறையில் பேசுகிறேன்.";
        }
        c.reply(c.tamil() ? ta : Tone.apply(en, next));
    }
}
