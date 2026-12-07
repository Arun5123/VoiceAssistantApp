package com.example.voiceassistant.assist;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;

import com.example.voiceassistant.features.friend.FriendFeature;
import com.example.voiceassistant.features.profile.OwnerProfile;
import com.example.voiceassistant.features.profile.ProfileText;
import com.example.voiceassistant.features.profile.WhereNow;

import com.example.voiceassistant.utils.ConfigManager;
import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.TextMatcher;

import java.time.ZoneId;
import java.util.Calendar;
import java.util.regex.Pattern;

/**
 * Being personable: who Jarvis is (always "created by Arun", the author), who the user is (name,
 * mobile number and where they are, from features/profile), asking how the user is and answering
 * their mood like a friend.
 */
public final class SmallTalk {
    private SmallTalk() {}

    private static final String PREFS = "SmallTalk";

    /** The app's author. Fixed: the owner name in Settings is the user's own name, not the creator's. */
    public static final String CREATOR = "Arun";

    private static final Pattern WHO_ARE_YOU = TextMatcher.keywords("who are you", "your name", "what are you",
            "introduce yourself", "நீ யார்", "நீங்கள் யார்", "உன் பெயர்", "உங்கள் பெயர்", "உன் பேர்");
    private static final Pattern CREATOR_Q = TextMatcher.keywords("who created you", "who made you", "who built you",
            "who developed you", "who designed you", "who programmed you", "who is your creator", "your creator",
            "who is your developer", "who is your owner", "உன்னை யார் உருவாக்கினார்", "உன்னை உருவாக்கியது யார்",
            "உன்னை யார் செய்தது");
    private static final Pattern WHO_AM_I = TextMatcher.keywords("who am i", "what is my name", "what's my name",
            "whats my name", "do you know me", "do you know my name", "tell me my name", "நான் யார்",
            "என் பெயர் என்ன", "என் பேர் என்ன", "என்னைத் தெரியுமா");
    /** "What's my name" wants just the name; "who am I" gets the number and place too. */
    private static final Pattern NAME_ONLY = TextMatcher.keywords("what is my name", "what's my name", "whats my name",
            "do you know my name", "tell me my name", "என் பெயர் என்ன", "என் பேர் என்ன");
    private static final Pattern HOW_ARE_YOU = TextMatcher.keywords("how are you", "how do you do", "how's it going",
            "how is it going", "how are you doing", "எப்படி இருக்க", "நலமா", "எப்படி இருக்கீங்க");
    private static final Pattern I_FEEL = Pattern.compile(
            "^(?:i'm|i am|im|i feel|i'm feeling|i am feeling|feeling|i'm so|i am so|i'm very|i am very)\\b.*");

    enum Mood { GOOD, TIRED, SAD, SICK, STRESSED, BORED, BUSY }

    private static final Pattern NOT_BAD = TextMatcher.keywords("not bad", "not too bad");
    private static final Pattern SICK = TextMatcher.keywords("sick", "fever", "headache", "cold", "cough", "unwell",
            "not well", "not feeling well", "ill", "pain", "body pain", "stomach ache", "காய்ச்சல்", "தலைவலி",
            "உடம்பு சரியில்ல", "சளி", "இருமல்", "வலி");
    private static final Pattern SAD = TextMatcher.keywords("sad", "upset", "lonely", "down", "unhappy", "depressed",
            "not good", "not great", "not fine", "not okay", "bad", "terrible", "awful", "hurt", "crying",
            "சோகமா", "வருத்தமா", "கவலை", "சரியில்லை", "கஷ்டமா");
    private static final Pattern STRESSED = TextMatcher.keywords("stressed", "stress", "anxious", "worried", "tense",
            "nervous", "pressure", "panic", "டென்ஷன்", "பதட்டம்", "மன அழுத்தம்");
    private static final Pattern TIRED = TextMatcher.keywords("tired", "sleepy", "exhausted", "worn out", "drained",
            "களைப்பா", "சோர்வா", "தூக்கமா", "களைப்பு", "சோர்வு");
    private static final Pattern BORED = TextMatcher.keywords("bored", "boring", "nothing to do", "போரடிக்குது", "சலிப்பு");
    private static final Pattern BUSY = TextMatcher.keywords("busy", "lot of work", "lots of work", "working", "பிஸி");
    private static final Pattern GOOD = TextMatcher.keywords("fine", "good", "great", "well", "awesome", "happy", "nice",
            "fantastic", "superb", "okay", "ok", "all good", "excellent", "wonderful", "amazing", "perfect", "cool",
            "நல்லா", "நன்றாக", "நல்லது", "சூப்பர்", "சந்தோஷம்", "மகிழ்ச்சி", "நலம்");
    private static final Pattern JOKE = TextMatcher.keywords("joke", "ஜோக்");
    private static final Pattern GAME = TextMatcher.keywords("quiz", "game", "play", "riddle", "விளையாட்டு");

    /** Whether {@link #handle} would answer this (for routing: it isn't a web search). */
    public static boolean isSmallTalk(String command) {
        int words = TextMatcher.wordCount(command);
        if (words <= 7 && (TextMatcher.contains(command, CREATOR_Q) || TextMatcher.contains(command, WHO_AM_I))) return true;
        if (words <= 6 && (TextMatcher.contains(command, WHO_ARE_YOU) || TextMatcher.contains(command, HOW_ARE_YOU))) return true;
        if (words > 8 || !I_FEEL.matcher(command).matches()) return false;
        // R1: a sad sentence is the friend's (real support, and the helplines when it is heavy), not small talk.
        if (TextMatcher.contains(command, SAD) && FriendFeature.wouldAnswer(command)) return false;
        return TextMatcher.contains(command, NOT_BAD) || TextMatcher.contains(command, SICK)
                || TextMatcher.contains(command, SAD) || TextMatcher.contains(command, TIRED)
                || TextMatcher.contains(command, GOOD);
    }

    /**
     * Identity, the user's name, "how are you" and "I'm feeling sad". Stress and boredom said out of
     * the blue are left to the health and games features, which have exercises and games for them.
     */
    public static boolean handle(Conversation c, String command, GreetingFlow.CommandRunner runner) {
        int words = TextMatcher.wordCount(command);
        if (words <= 7 && has(c, command, CREATOR_Q)) {
            c.reply(c.t("என்னை உருவாக்கியவர் " + CREATOR + ". உங்களுக்கு ஒரு நண்பனைப் போல உதவுவதற்காக என்னை உருவாக்கினார்.",
                    "I was created by " + CREATOR + ", to be a friendly personal assistant for you."));
            return true;
        }
        if (words <= 7 && has(c, command, WHO_AM_I)) {
            String name = name(c);
            if (!name.isEmpty() && has(c, command, NAME_ONLY)) {
                c.reply(c.t("நீங்கள் " + name + "!", "You're " + name + "! If you'd like me to call you something else, "
                        + "just say: my name is, followed by the name."));
            } else {
                whoAmI(c);
            }
            return true;
        }
        if (words <= 6 && has(c, command, WHO_ARE_YOU)) {
            String name = name(c);
            c.reply(c.t("வணக்கம்! நான் ஜார்விஸ், " + CREATOR + " உருவாக்கிய AI உதவியாளர். அழைப்பு, செய்திகள், அறிவிப்புகள், "
                            + "மெயில், நினைவூட்டல்கள், உங்கள் கேள்விகள் என எல்லாவற்றிலும் உதவுவேன். என்ன செய்யட்டும்"
                            + (name.isEmpty() ? "" : ", " + name) + "?",
                    "Hi, I am Jarvis, the AI assistant created by " + CREATOR + ". I can make calls, send messages, read "
                            + "your notifications and emails, set reminders, remember things about you, and answer your "
                            + "questions. How can I help you"
                            + (name.isEmpty() ? "" : ", " + name) + "?"));
            return true;
        }
        if (words <= 6 && has(c, command, HOW_ARE_YOU)) {
            String name = name(c);
            markAsked(c.context());
            c.ask(c.t("நான் நன்றாக இருக்கிறேன், கேட்டதற்கு நன்றி! நீங்கள் எப்படி இருக்கிறீர்கள்"
                            + (name.isEmpty() ? "" : ", " + name) + "?",
                    "I'm doing great, thanks for asking! How about you" + (name.isEmpty() ? "" : ", " + name) + "?"),
                    reply -> answerMood(c, reply, runner, null));
            return true;
        }
        if (words <= 8 && I_FEEL.matcher(command).matches()) {
            Mood m = mood(c, command);
            // R1: "I'm sad" goes to the friend instead of a joke offer here.
            boolean friends = m == Mood.SAD && FriendFeature.wouldAnswer(command);
            if (m != null && !friends && m != Mood.STRESSED && m != Mood.BORED && m != Mood.BUSY) {
                respond(c, m, runner, null);
                return true;
            }
        }
        return false;
    }

    /** "hi" / "hello": asks how the user is once a day, otherwise offers help. */
    public static void greet(Conversation c, GreetingFlow.CommandRunner runner) {
        String name = name(c);
        String hello = c.t("வணக்கம்" + (name.isEmpty() ? "" : ", " + name) + "!",
                "Hello" + (name.isEmpty() ? "" : ", " + name) + "!");
        if (askedToday(c.context())) {
            c.say(hello + c.t(" என்ன செய்யட்டும்?", " How can I help you?"), true, null);
        } else {
            askHowAreYou(c, hello, runner, null);
        }
    }

    private static boolean askedToday(Context context) {
        return today().equals(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("asked_day", ""));
    }

    private static void markAsked(Context context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("asked_day", today()).apply();
    }

    private static String today() {
        Calendar now = Calendar.getInstance();
        return now.get(Calendar.YEAR) + "-" + now.get(Calendar.DAY_OF_YEAR);
    }

    /**
     * Asks how the user is (the greeting's first question), answers their mood, then runs
     * {@code then} (null: just keep listening).
     */
    public static void askHowAreYou(Conversation c, String lead, GreetingFlow.CommandRunner runner, Runnable then) {
        markAsked(c.context());
        String name = name(c);
        // "Good afternoon, Arun! How are you doing today?": the name once.
        String n = name.isEmpty() || lead.contains(name) ? "" : ", " + name;
        c.ask(lead + c.t(" இன்று எப்படி இருக்கிறீர்கள்?", " How are you doing today" + n + "?"),
                reply -> answerMood(c, reply, runner, then));
    }

    private static boolean answerMood(Conversation c, String reply, GreetingFlow.CommandRunner runner, Runnable then) {
        Mood m = mood(c, reply);
        if (m == null) {
            // "call Ravi" instead of an answer: run it as a command.
            if (TextMatcher.wordCount(reply) > 4 || looksLikeRequest(reply)) return false;
            say(c, c.t("சரி! எப்போதும் உங்களுக்காக இங்கே இருக்கிறேன்.", "Alright! I'm always here for you."), then);
            return true;
        }
        respond(c, m, runner, then);
        return true;
    }

    private static void respond(Conversation c, Mood m, GreetingFlow.CommandRunner runner, Runnable then) {
        String name = name(c);
        String n = name.isEmpty() ? "" : ", " + name;
        switch (m) {
            case GOOD:
                say(c, c.t("கேட்க மகிழ்ச்சியாக இருக்கிறது" + n + "!", "That's great to hear" + n + "!"), then);
                return;
            case TIRED:
                say(c, c.t("நீண்ட நாளாக இருந்திருக்கும்" + n + ". கொஞ்சம் ஓய்வெடுத்து, தண்ணீர் குடியுங்கள்.",
                        "Sounds like a long day" + n + ". Take a short break and drink some water. You've earned it."), then);
                return;
            case BUSY:
                say(c, c.t("சரி, சுருக்கமாகவே உதவுகிறேன்.", "Got it, I'll keep things quick for you."), then);
                return;
            case SAD:
                c.ask(c.t("அதைக் கேட்க வருத்தமாக இருக்கிறது" + n + ". நான் உங்களுடன் இருக்கிறேன். மனம் லேசாக ஒரு ஜோக் சொல்லட்டுமா?",
                                "I'm sorry to hear that" + n + ". I'm here for you. Shall I tell you a joke to cheer you up?"),
                        r -> offerReply(c, r, () -> JokeFlow.start(c),
                                c.t("சரி. பேச வேண்டுமென்றால் நான் இங்கேயே இருக்கிறேன்.", "Okay. Whenever you want to talk, I'm right here."), then));
                return;
            case SICK:
                c.ask(c.t("அடடா, உடம்பைப் பார்த்துக்கொள்ளுங்கள்" + n + ". நன்றாக ஓய்வெடுத்து, வெந்நீர் குடியுங்கள். மருந்து எடுக்க நினைவூட்டல் வைக்கட்டுமா?",
                                "Oh no, please take care of yourself" + n + ". Rest well and drink warm water. Shall I set a reminder to take your medicine?"),
                        r -> offerReply(c, r, () -> runner.run("remind me to take my medicine"),
                                c.t("சரி. சீக்கிரம் குணமாகுங்கள்!", "Okay. Get well soon!"), then));
                return;
            case STRESSED:
                c.ask(c.t("கஷ்டமாகத்தான் இருக்கும்" + n + ". மெதுவாக மூச்சு விடுவது உதவும். மூச்சுப் பயிற்சி சொல்லித் தரட்டுமா?",
                                "That sounds tough" + n + ". A minute of slow breathing can really help. Shall I guide you through a breathing exercise?"),
                        r -> offerReply(c, r, () -> runner.run("guide me through breathing"),
                                c.t("சரி. நான் இங்கேயே இருக்கிறேன்.", "Okay. I'm right here if you need me."), then));
                return;
            case BORED:
            default:
                c.ask(c.t("அதைச் சரி செய்வோம்! ஒரு ஜோக் சொல்லட்டுமா, அல்லது ஒரு குவிஸ் விளையாடலாமா?",
                                "Let's fix that! Shall I tell you a joke, or shall we play a quiz?"),
                        r -> {
                            if (has(c, r, JOKE)) {
                                JokeFlow.start(c);
                                return true;
                            }
                            return offerReply(c, r, () -> runner.run("let's play a quiz"),
                                    c.t("சரி. எப்போது வேண்டுமானாலும் சொல்லுங்கள்.", "Okay. Just say the word whenever you like."), then);
                        });
        }
    }

    /** Yes runs {@code accept}; no says {@code declined}, then continues with {@code then}. */
    private static boolean offerReply(Conversation c, String reply, Runnable accept, String declined, Runnable then) {
        if (c.isYes(reply) || has(c, reply, JOKE) || has(c, reply, GAME)) {
            accept.run();
            return true;
        }
        if (c.isNo(reply)) {
            say(c, declined, then);
            return true;
        }
        return false;
    }

    private static void say(Conversation c, String text, Runnable then) {
        if (then == null) c.say(text + c.t(" என்ன செய்யட்டும்?", " What can I do for you?"), true, null);
        else c.say(text, true, then);
    }

    /**
     * "Who am I": the owner's name, mobile number and where they are right now ("You're Arun! Your
     * mobile number is 98765 43210, and right now you're near Anna Nagar, Chennai."). Location is
     * looked up off the main thread with a short deadline; when Location is off the last place
     * Jarvis saw is used. Missing details are named with how to add them by voice.
     */
    private static void whoAmI(Conversation c) {
        WhereNow.find(c.context(), c.tamil(), where -> answerWhoAmI(c, where));
    }

    private static void answerWhoAmI(Conversation c, ProfileText.Whereabouts where) {
        Context ctx = c.context();
        String name = name(c);
        String mobile = OwnerProfile.mobile(ctx);
        String sim = mobile.isEmpty() ? OwnerProfile.simNumber(ctx) : null;
        // When the SIM knows the number it is offered below instead of "I don't have your number".
        String text = ProfileText.whoAmI(name, mobile, where, System.currentTimeMillis(), ZoneId.systemDefault(),
                c.tamil(), sim == null && !name.isEmpty());
        if (name.isEmpty()) {
            askName(c, c.t("உங்கள் பெயர் இன்னும் எனக்குத் தெரியாது. ", "I don't know your name yet. ") + text
                    + c.t(" உங்களை எப்படி அழைக்கட்டும்?", " What should I call you?"));
            return;
        }
        if (sim != null) {
            c.ask(text + c.t(" உங்கள் சிம் கார்டில் எண் " + sim + " என்று உள்ளது. அதை உங்கள் எண்ணாகச் சேமிக்கட்டுமா?",
                    " Your SIM says your number is " + sim + ". Shall I save it as your mobile number?"), reply -> {
                if (c.isYes(reply)) {
                    OwnerProfile.set(ctx, OwnerProfile.MOBILE, sim);
                    c.reply(c.t("சேமித்துவிட்டேன்.", "Saved. I'll remember " + sim + " as your number."));
                    return true;
                }
                if (c.isNo(reply)) {
                    c.reply(c.t("சரி, சேமிக்கவில்லை.", "Okay, I haven't saved it."));
                    return true;
                }
                return false;
            });
            return;
        }
        ProfileText.Whereabouts.State state = where == null ? null : where.state;
        if (state == ProfileText.Whereabouts.State.LOCATION_OFF || state == ProfileText.Whereabouts.State.NO_PERMISSION) {
            boolean off = state == ProfileText.Whereabouts.State.LOCATION_OFF;
            c.ask(text + (off ? c.t(" இருப்பிட அமைப்புகளைத் திறக்கட்டுமா?", " Shall I open Location settings so you can turn it on?")
                            : c.t(" அனுமதி கொடுக்க Jarvis அமைப்புகளைத் திறக்கட்டுமா?", " Shall I open Jarvis's app settings so you can allow Location?")),
                    reply -> {
                        if (c.isYes(reply)) {
                            c.launchAndEnd(openSettings(ctx, off), off
                                    ? c.t("இருப்பிட அமைப்புகளைத் திறக்கிறேன்.", "Opening Location settings.")
                                    : c.t("அமைப்புகளைத் திறக்கிறேன். Permissions-ல் Location-ஐ அனுமதியுங்கள்.",
                                    "Opening app settings. Tap Permissions, then Location, and allow it."));
                            return true;
                        }
                        if (c.isNo(reply)) {
                            c.reply(c.t("சரி.", "Alright."));
                            return true;
                        }
                        return false;
                    });
            return;
        }
        c.reply(text);
    }

    private static boolean openSettings(Context ctx, boolean location) {
        Intent i = location ? new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                : new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.getPackageName()));
        // We may be running from the background service.
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            ctx.startActivity(i);
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            return false;
        }
    }

    /** Asks the user's name and saves it after a yes. */
    private static void askName(Conversation c, String question) {
        c.ask(question, reply -> {
            if (c.isNo(reply)) {
                c.reply(c.t("சரி. \"என் பெயர் ...\" என்று எப்போது வேண்டுமானாலும் சொல்லலாம்.",
                        "Okay. Whenever you like, just say: my name is, followed by your name."));
                return true;
            }
            String spoken = reply.replaceAll("(?i)^(?:you can |just )?(?:call me|my name is|i am|i'm|it's|its|this is)\\s+", "")
                    .replaceAll("[.!?]+$", "").trim();
            if (spoken.isEmpty() || TextMatcher.wordCount(spoken) > 3) return false;
            String newName = Character.toUpperCase(spoken.charAt(0)) + spoken.substring(1);
            c.ask(c.t(newName + " என்று உங்கள் பெயரைச் சேமிக்கட்டுமா?", "Shall I save " + newName + " as your name?"), r -> {
                if (c.isYes(r)) {
                    ConfigManager.setOwnerName(c.context(), newName);
                    c.reply(c.t("உங்களைச் சந்தித்ததில் மகிழ்ச்சி, " + newName + "!",
                            "Nice to meet you, " + newName + "! I'll remember that."));
                } else if (c.isNo(r)) {
                    c.reply(c.t("சரி, சேமிக்கவில்லை.", "Okay, I haven't saved it."));
                } else {
                    return false;
                }
                return true;
            });
            return true;
        });
    }

    /** The name registered in Settings, or "" when none is set. */
    public static String name(Conversation c) {
        // The nickname from "call me ..." wins over the name in Settings.
        return com.example.voiceassistant.features.friend.FriendApi.name(c.context());
    }

    /** Leading words of a question or command ("who am I", "call Amma", "what's the time"). */
    private static final Pattern REQUEST = Pattern.compile("(?i)^\\s*(?:hey jarvis\\s+)?(?:who|what|what's|whats|when|where|why|how|which|"
            + "is|are|can|could|will|would|do|does|did|should|call|open|play|send|message|text|set|remind|tell|read|show|"
            + "turn|switch|start|stop|find|search|check|take|give|add|make|note|remember|navigate|book|pay|translate)\\b");

    /** A short reply that is really a new request, not an answer to "how are you?". */
    static boolean looksLikeRequest(String reply) {
        return reply != null && REQUEST.matcher(reply).find() && !reply.trim().matches("(?i)how about you\\??|what about you\\??");
    }

    static Mood mood(Conversation c, String reply) {
        if (has(c, reply, NOT_BAD)) return Mood.GOOD;
        if (has(c, reply, SICK)) return Mood.SICK;
        if (has(c, reply, SAD)) return Mood.SAD;
        if (has(c, reply, STRESSED)) return Mood.STRESSED;
        if (has(c, reply, TIRED)) return Mood.TIRED;
        if (has(c, reply, BORED)) return Mood.BORED;
        if (has(c, reply, BUSY)) return Mood.BUSY;
        if (has(c, reply, GOOD)) return Mood.GOOD;
        return null;
    }

    /** Checks the English the reply was translated to and the words as spoken (Tamil). */
    private static boolean has(Conversation c, String reply, Pattern words) {
        return TextMatcher.contains(reply, words) || (c.original() != null && TextMatcher.contains(c.original(), words));
    }
}
