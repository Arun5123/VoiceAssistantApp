package com.example.voiceassistant.utils;

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import android.util.Log;

import androidx.core.content.ContextCompat;

import com.example.voiceassistant.answers.AnswerEngine;
import com.example.voiceassistant.answers.Calculator;
import com.example.voiceassistant.answers.QueryRewriter;
import com.example.voiceassistant.assist.CalendarFlow;
import com.example.voiceassistant.assist.ConversationLog;
import com.example.voiceassistant.assist.EmailFlow;
import com.example.voiceassistant.assist.DateParser;
import com.example.voiceassistant.assist.GreetingFlow;
import com.example.voiceassistant.assist.JokeFlow;
import com.example.voiceassistant.assist.LanguageTools;
import com.example.voiceassistant.assist.MessageFlow;
import com.example.voiceassistant.assist.NotificationFlow;
import com.example.voiceassistant.assist.SmallTalk;
import com.example.voiceassistant.features.FeatureRegistry;
import com.example.voiceassistant.features.flight.Flight;
import com.example.voiceassistant.features.flight.FlightRecord;
import com.example.voiceassistant.services.NotificationReaderService;
import com.example.voiceassistant.models.Contact;
import com.example.voiceassistant.services.VoiceAssistantService;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns a recognised utterance into an action and a spoken reply.
 *
 * Every command ends in exactly one spoken reply. When that reply finishes playing the
 * {@link Listener} is told whether the conversation should stay open for a follow-up, so the
 * service never listens while the assistant is talking.
 */
public class SpeechProcessor implements Conversation {
    private static final String TAG = "SpeechProcessor";
    private static final Locale TAMIL = new Locale("ta", "IN");
    private static final String INTERIM_PREFIX = "interim_";
    /** How long work announced with progress() may take before listening resumes anyway. */
    private static final long PROGRESS_TIMEOUT_MS = 90_000;

    public interface Listener {
        /** A reply has started; stop the recognizer so it doesn't hear the assistant. */
        void onSpeakingStarted();

        /** The reply finished playing. keepConversation: listen for a follow-up without the wake word. */
        void onTurnFinished(boolean keepConversation);

        /** {@code text} has started playing (barge-in listens over it unless it says the wake word). */
        default void onSpeechOutput(String text) {}
    }

    // --- Intent keywords (English: whole words; Tamil: substrings, see TextMatcher) ---
    // People say yes in many ways; the question's own verb counts too (see echoesQuestion).
    private static final Pattern YES = TextMatcher.keywords("yes", "yeah", "yep", "yup", "ya", "yah", "ok", "okay",
            "sure", "confirm", "go ahead", "do it", "do that", "please do", "yes please", "of course", "absolutely",
            "definitely", "certainly", "alright", "all right", "fine", "correct", "right", "proceed", "go on", "carry on",
            "let's go", "lets go", "why not", "sounds good", "perfect", "great", "sure thing", "go for it", "please",
            "needed", "need it", "i need it",
            "ஆம்", "ஆமா", "சரி", "ஓகே", "பண்ணு", "செய்", "கண்டிப்பா", "கண்டிப்பாக", "அனுப்பு", "போடு", "ஆமாம்",
            "வேணும்", "வேண்டும்",
            // Tanglish, as the English recogniser writes it.
            "seri", "sari", "aama", "aamam", "aamaa", "anuppu", "anupu", "pannu", "kandippa", "venum", "venuma");
    private static final Pattern NO = TextMatcher.keywords("no", "nope", "nah", "cancel", "don't", "dont", "do not",
            "stop", "not now", "not yet", "later", "leave it", "never mind", "nevermind", "not needed", "no need",
            "skip it", "forget it", "வேண்டாம்", "வேணாம்", "இல்லை", "இல்ல", "நிறுத்து", "கேன்சல்", "பிறகு", "அப்புறம்",
            "venam", "venaam", "vendam", "vendaam", "illa", "illai", "apram", "aprom", "podhum", "pothum");
    /** "Shall I send it?" -> "send": the action a yes/no question asks about. */
    private static final Pattern QUESTION_VERB = Pattern.compile("(?i)(?:^|[.!?]\\s+|\\b(?:shall|should|can|may) (?:i|we)\\s+"
            + "|\\b(?:do you want|would you like|want) me to\\s+)(send|add|save|call|play|open|read|answer|set|delete|pay|book|"
            + "remind|tell|start|count|check|reply|text|record|share|scan|download|translate|go through|explain|switch|"
            + "turn on|turn off|try|keep|search|navigate|text back|note|import|forward)\\b");
    private static final Pattern STOP = TextMatcher.keywords("stop", "cancel", "bye", "goodbye",
            "that's all", "thats all", "nothing", "no thanks", "exit", "quit", "never mind",
            "நிறுத்து", "போதும்", "ஒன்றும் இல்லை", "ஒன்னும் இல்ல", "வேண்டாம்", "பை", "podhum", "pothum", "venam", "venaam");
    private static final Pattern THANKS = TextMatcher.keywords("thank you", "thanks", "நன்றி");
    private static final Pattern GREETING = TextMatcher.keywords("hi", "hello", "hey", "vanakkam",
            "vanakam", "good morning", "good afternoon", "good evening", "வணக்கம்", "ஹலோ", "ஹாய்");
    /** "No" / "okay" when nothing was asked: the user is done, or just acknowledging the answer. */
    private static final Pattern DONE = Pattern.compile(
            "^(?:no|nope|nah|no sir|no thanks|no thank you|nothing else|that's it|thats it|that's all for now)$");
    private static final Pattern ACKNOWLEDGE = Pattern.compile(
            "^(?:ok|okay|fine|alright|all right|cool|nice|great|good|super|wow|i see|got it|oh|oh okay|oh ok|"
                    + "understood|correct|right|very good|good job|well done|awesome|interesting)(?: sir| jarvis)?$");
    private static final Pattern HEAR_ME = TextMatcher.keywords("hear me", "are you there", "are you listening",
            "you there");
    private static final Pattern JOKE = TextMatcher.keywords("joke", "something funny", "make me laugh", "ஜோக்",
            "நகைச்சுவை", "சிரிக்க");
    private static final Pattern GOOD_NIGHT = TextMatcher.keywords("good night", "goodnight", "இனிய இரவு", "குட் நைட்");
    private static final Pattern HELP = TextMatcher.keywords("what can you do", "help", "உதவி",
            "என்ன செய்ய முடியும்");

    private static final Pattern CALL = TextMatcher.keywords("call", "dial", "ring", "அழை", "கால்",
            "டயல்", "கூப்பிடு", "போன் பண்ணு", "போன் போடு");
    private static final Pattern LANG_TAMIL = TextMatcher.keywords("speak in tamil", "talk in tamil", "reply in tamil",
            "answer in tamil", "change language to tamil", "switch to tamil", "tamil mode", "தமிழில் பேசு", "தமிழில் சொல்லு");
    private static final Pattern LANG_ENGLISH = TextMatcher.keywords("speak in english", "talk in english", "reply in english",
            "answer in english", "change language to english", "switch to english", "english mode", "ஆங்கிலத்தில் பேசு");
    private static final Pattern SLOWER = TextMatcher.keywords("speak slower", "talk slower", "slow down", "speak slowly", "more slowly");
    private static final Pattern FASTER = TextMatcher.keywords("speak faster", "talk faster", "speed up", "speak quickly", "more quickly");
    private static final Pattern HIGHER = TextMatcher.keywords("higher voice", "higher pitch", "raise your pitch", "higher tone");
    private static final Pattern LOWER = TextMatcher.keywords("lower voice", "deeper voice", "lower pitch", "lower tone", "deeper");
    private static final Pattern CHANGE_VOICE = TextMatcher.keywords("change your voice", "change voice", "different voice",
            "another voice", "change the voice", "change your tone", "change tone");
    private static final Pattern RESET_VOICE = TextMatcher.keywords("normal voice", "reset voice", "default voice", "reset your voice");
    /** "speak normally", "normal speed": the speed and pitch go back to the defaults (the chosen voice stays). */
    private static final Pattern RESET_SPEED = TextMatcher.keywords("speak normally", "talk normally", "normal speed",
            "reset your speed", "reset the speed", "reset speed", "default speed", "usual speed", "normal pace",
            "normal pitch", "reset your pitch", "reset the pitch", "reset pitch", "default pitch");
    /** "cancel my 6 am alarm", "turn off the alarm": never sets one. */
    private static final Pattern ALARM_CANCEL = Pattern.compile(
            "\\b(?:cancel|delete|remove|dismiss|turn off|switch off|disable|stop|clear|get rid of|don't wake|dont wake|do not wake)\\b"
                    + "|ரத்து|நீக்கு|அணை|நிறுத்து|வேண்டாம்");
    private static final Pattern TIMER_CANCEL = Pattern.compile(
            "\\b(?:cancel|stop|delete|remove|dismiss|turn off|switch off)\\b|நிறுத்து");
    private static final String TIMER_PREFS = "jarvis_timer";
    private static final Pattern NOTIFICATIONS = TextMatcher.keywords("notification", "notifications", "any messages",
            "new messages", "read my messages", "unread messages", "what messages", "new telegram messages",
            "நோட்டிபிகேஷன்", "அறிவிப்பு");
    private static final Pattern SEND = TextMatcher.keywords("send", "அனுப்பு");
    private static final Pattern REPEAT_THAT = TextMatcher.keywords("repeat that", "say that again", "what did you say",
            "come again", "pardon", "repeat it", "say it again");
    private static final Pattern CHAT_APPS = TextMatcher.keywords("whatsapp", "telegram", "teams", "signal");
    private static final Pattern MESSAGE = TextMatcher.keywords("message", "msg", "sms",
            "மெசேஜ்", "மசேஜ்", "குறுஞ்செய்தி", "செய்தி அனுப்பு");
    /** Questions go to the AI even if they mention "call", "open", "mail", ... */
    private static final Pattern QUESTION_START = Pattern.compile(
            "^(?:what|what's|whats|who|who's|why|how|when|where|which|is|are|can|could|does|do|did|should|explain|tell me about)\\b");
    private static final Pattern TAMIL_QUESTION = TextMatcher.keywords("என்ன", "யார்", "ஏன்", "எப்படி",
            "எப்போது", "எங்கே", "எவ்வளவு");
    private static final Pattern CHECK = TextMatcher.keywords("check", "read", "show", "any new", "new",
            "பாரு", "பார்", "செக்", "படி");
    private static final Pattern MESSAGE_BODY = Pattern.compile(
            "\\s(?:saying|that says|says|to say|that)\\s|\\s(?:என்று|னு)\\s");
    // "remain me": how the recogniser often hears "remind me".
    private static final Pattern REMINDER = TextMatcher.keywords("remind me", "reminder", "remind", "remain me",
            "நினைவூட்டு", "ஞாபகப்படுத்து", "ஞாபகம் படுத்து", "ரிமைண்டர்");
    private static final Pattern TIMER = TextMatcher.keywords("timer", "timers", "டைமர்");
    private static final Pattern BACKUP = TextMatcher.keywords("back up my data", "backup my data", "back up my phone data",
            "take a backup", "create a backup", "make a backup", "backup jarvis", "back up jarvis", "பேக்கப்");
    private static final Pattern ALARM = TextMatcher.keywords("alarm", "wake me", "அலாரம்", "எழுப்பு");
    private static final Pattern NOTE_CLEAR = TextMatcher.keywords("clear my notes", "delete my notes",
            "delete all notes", "clear notes", "குறிப்புகளை அழி", "நோட்ஸ் அழி");
    private static final Pattern NOTE_READ = TextMatcher.keywords("read my notes", "read notes",
            "my notes", "show notes", "list notes", "what are my notes", "குறிப்புகளை படி",
            "என் குறிப்புகள்", "நோட்ஸ் படி", "நோட்ஸ் சொல்லு");
    private static final Pattern NOTE_ADD = TextMatcher.keywords("note down", "take a note", "make a note",
            "write down", "note that", "remember that", "save a note", "add a note", "குறிப்பு எடு",
            "குறித்துக்கொள்", "குறிச்சுக்க", "நோட் பண்ணு", "ஞாபகம் வச்சுக்க");
    private static final Pattern TORCH = TextMatcher.keywords("torch", "flashlight", "flash light",
            "light", "டார்ச்", "லைட்", "விளக்கு");
    private static final Pattern ON = TextMatcher.keywords("on", "enable", "ஆன்", "போடு", "எரி", "ஏற்று");
    private static final Pattern OFF = TextMatcher.keywords("off", "disable", "ஆஃப்", "ஆப்", "அணை", "நிறுத்து");
    private static final Pattern WIFI = TextMatcher.keywords("wifi", "wi-fi", "wi fi", "வைஃபை", "வைபை");
    private static final Pattern BLUETOOTH = TextMatcher.keywords("bluetooth", "ப்ளூடூத்", "புளூடூத்");
    private static final Pattern MOBILE_DATA = TextMatcher.keywords("mobile data", "internet settings",
            "மொபைல் டேட்டா");
    private static final Pattern VOLUME_UP = TextMatcher.keywords("volume up", "increase volume",
            "increase the volume", "louder", "turn up the volume", "raise the volume", "சத்தம் கூட்டு",
            "சத்தத்தை கூட்டு", "வால்யூம் கூட்டு", "வால்யூம் அப்", "சவுண்ட் கூட்டு");
    private static final Pattern VOLUME_DOWN = TextMatcher.keywords("volume down", "decrease volume",
            "decrease the volume", "lower the volume", "quieter", "turn down the volume", "சத்தம் குறை",
            "சத்தத்தை குறை", "வால்யூம் குறை", "வால்யூம் டவுன்", "சவுண்ட் குறை");
    private static final Pattern MUTE = TextMatcher.keywords("mute", "மியூட்");
    private static final Pattern BATTERY = TextMatcher.keywords("battery", "charge level", "பேட்டரி", "சார்ஜ்");
    private static final Pattern TIME = TextMatcher.keywords("what time", "what's the time", "whats the time",
            "time now", "current time", "time is it", "tell me the time", "what is the time", "the time please",
            "மணி என்ன", "நேரம் என்ன",
            "டைம் என்ன", "என்ன நேரம்", "என்ன மணி", "மணி எத்தனை");
    private static final Pattern DATE = TextMatcher.keywords("what's the date", "whats the date", "what date",
            "today's date", "todays date", "what day", "date today", "what is the date", "what is today's date", "தேதி", "என்ன நாள்", "என்ன கிழமை");
    private static final Pattern EMAIL = TextMatcher.keywords("email", "emails", "e-mail", "mail", "mails",
            "inbox", "gmail", "outlook", "ஈமெயில்", "மெயில்", "அவுட்லுக்", "ஜிமெயில்");
    private static final Pattern WEBSITE = TextMatcher.keywords("website", "browse", "open site",
            "தளம்", "வெப்சைட்");
    private static final Pattern DOMAIN = Pattern.compile(
            "\\b[a-z0-9][a-z0-9-]*(?:\\.[a-z0-9-]+)*\\.(?:com|in|org|net|io|co|gov|edu|app|dev)(?:\\.[a-z]{2})?\\b");
    private static final Pattern OPEN = TextMatcher.keywords("open", "launch", "start", "run", "திற",
            "திறந்து", "ஓபன்");
    /** "search for X", "google X", "look up X", "X தேடு": only at the start (or the end, in Tamil). */
    private static final Pattern SEARCH = Pattern.compile(
            "^(?:search for|search|google|look up)\\b|(?:தேடு|தேடுங்க|சர்ச் பண்ணு)$");
    private static final Pattern DIGITS = Pattern.compile("\\+?\\d[\\d\\s-]{6,}\\d");
    /** A whole answer that calls the request off: "never mind", "no, cancel it", "வேண்டாம்", "venam". */
    private static final Pattern CANCEL = Pattern.compile("^(?:(?:oh|ok|okay|um|uh|actually|just|no|please|sorry)\\s+)*"
            + "(?:no|nope|nah|cancel|stop|nothing|never ?mind|forget it|forget about it|leave it|skip|skip it|not now|"
            + "no thanks|no thank you|none|none of them|nobody|no one|don't|dont|not needed|no need|that's all|thats all|"
            + "exit|quit|later|வேண்டாம்|வேணாம்|இல்லை|இல்ல|நிறுத்து|கேன்சல்|போதும்|ஒன்றும் இல்லை|ஒன்னும் இல்ல|"
            + "venam|venaam|vendam|vendaam|illa|illai|podhum|pothum)"
            + "(?:\\s+(?:it|that|this|please|thanks|thank you|jarvis|sir|then|for now|now))*$");
    /** The whole answer asks for a moment: "wait", "hold on", "one second", "ஒரு நிமிஷம்". */
    private static final Pattern HOLD_ON = Pattern.compile("^(?:(?:oh|ok|okay|um|uh|sorry|please|just|jarvis)\\s+)*"
            + "(?:wait|hold on|hang on|one (?:second|sec|minute|moment)|a (?:second|sec|minute|moment)|"
            + "give me a (?:second|sec|minute|moment)|just a (?:second|sec|minute|moment)|wait a (?:second|sec|minute|moment|bit)|"
            + "let me think|ஒரு நிமிஷம்|ஒரு நிமிடம்|ஒரு நொடி|இரு|இருங்க|கொஞ்சம் இரு|கொஞ்சம் இருங்க|"
            + "konjam iru|konjam irunga|iru|irunga|oru nimisham|oru nimidam)"
            + "(?:\\s+(?:please|jarvis|a bit|a little))*$");

    /** "cancel the timer", "how much time is left": the running timer, not a new one. */
    private static final Pattern TIMER_MANAGE = Pattern.compile(
            "\\b(?:cancel|stop|delete|remove|dismiss|turn off|switch off|show|check|see|pause|how much|how long|left|remaining)\\b"
                    + "|நிறுத்து|எவ்வளவு");

    private static final String[] CALL_FILLERS = {"to", "please", "now", "my", "the", "a", "phone", "mobile",
            "பண்ணு", "போடு", "செய்", "பண்ணுங்க", "செய்யவும்", "ப்ளீஸ்", "கொஞ்சம்"};
    private static final String[] MESSAGE_FILLERS = {"send", "a", "an", "to", "please", "new", "write", "whatsapp",
            "telegram", "teams", "signal", "on", "via", "using", "in", "open", "and", "the", "app",
            "அனுப்பு", "அனுப்புங்க", "அனுப்பவும்", "ஒரு", "போடு"};
    private static final String[] APP_FILLERS = {"the", "app", "application", "please", "up", "my",
            "ஆப்", "அப்ளிகேஷன்", "செயலி", "பண்ணு", "ஐ", "ப்ளீஸ்"};

    private final Context context;
    private final Listener listener;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final AnswerEngine answers;
    private TextToSpeech tts;
    private boolean ttsReady = false;
    private boolean ttsFailed = false;
    private boolean tamilVoiceAvailable = false;
    private android.media.AudioAttributes speechAttributes;

    // Reply waiting for TTS initialisation.
    private String queuedText;
    /** The last dated request, for "and the next day?". */
    private final com.example.voiceassistant.answers.ConversationMemory memory = new com.example.voiceassistant.answers.ConversationMemory();
    /** The question Jarvis is waiting on, for "send it"-style answers and asking again. */
    private String lastQuestion;
    private boolean reAsked;
    private boolean replayingQueued;
    /** What to run when an interim (progress) utterance has been spoken, by utterance id. */
    private final java.util.Map<String, Runnable> interimAfter = new java.util.HashMap<>();
    private final Runnable progressTimeout = this::onProgressTimeout;
    private boolean queuedKeep;
    private Runnable queuedAfter;

    // Current reply: the utterance id whose completion ends the turn.
    private String finalUtteranceId;
    private boolean finalKeep;
    private Runnable finalAfter;

    private Conversation.Reply pending;
    /** Batch 12 (decisions 5, 6): who owns the next utterance, until when; and the spoken-yes permits. */
    private final ConversationState convState = ConversationState.get();
    /** The claim opened for {@link #pending} (to notice when it was cleared from outside). */
    private ConversationState.Claim pendingClaim;
    /** Batch 14b (askpop): the question the owner did not answer, kept so a tap in the pop-up can answer it. id -> {Reply, Spec, question}. Main thread. */
    private final java.util.Map<String, Object[]> parkedQuestions = new java.util.HashMap<>();

    /** Forgets the open question (its claim has ended). */
    private void dropPending() {
        pending = null;
        pendingClaim = null;
        lastQuestion = null;
        offerOpen = false;
        heardCheck = null;
        safetyPending = null;
    }

    /**
     * Batch 14b (askpop): the conversation ends with a question still open (the listening window ran out): keep the handler and post ONE
     * "Jarvis asked: ..." notification. A tap comes back through {@link #answerFromPopup}. Not for "Did you say ...?", safety questions
     * or callfollow (it posts its own pop-up). A newer parked question replaces the older one.
     */
    private void parkUnanswered() {
        try {
            ConversationState.Claim claim = pending == null ? null : convState.claimFor(pending);
            if (claim == null || claim.legacy || lastQuestion == null || pending == heardCheck || pending == safetyPending) return;
            if (claim.owner().startsWith("callfollow")) return;
            com.example.voiceassistant.features.askpop.AskPop.Question q = com.example.voiceassistant.features.askpop.QuestionMapper.forClaim(
                    "claim:" + claim.openedAt + ":" + System.nanoTime(), "claim", claim.kind(), claim.spec.outsideEffect(), lastQuestion,
                    lastQuestion, System.currentTimeMillis());
            if (q == null) return;
            parkedQuestions.clear();
            parkedQuestions.put(q.id, new Object[]{pending, claim.spec, lastQuestion});
            com.example.voiceassistant.features.askpop.AskPop.post(context, q);
        } catch (RuntimeException e) {
            Log.w(TAG, "Could not park the unanswered question", e);
        }
    }

    /**
     * Batch 14b (askpop): a tap in the pop-up. The parked question is opened again (same handler, same claim kind, fresh expiry) and the
     * tapped words go through {@link #route} exactly like a spoken answer: the gate, the owner's handler and, for a confirm, the
     * live-yes permit (AskPop already refused: locked phone, older than 10 minutes, another question's tap). Only while no other question is open.
     */
    private boolean answerFromPopup(Context ctx, com.example.voiceassistant.features.askpop.AskPop.Question q,
            com.example.voiceassistant.features.askpop.AskPop.Answer a) {
        Object[] parked = parkedQuestions.remove(q.id);
        if (parked == null || pending != null) return false;
        Conversation.Reply r = (Conversation.Reply) parked[0];
        convState.prepare((ConversationState.Spec) parked[1]);
        pending = r;
        pendingClaim = convState.open(r, (String) parked[2]);
        lastQuestion = (String) parked[2];
        reAsked = false;
        if (VoiceAssistantService.submitText(a.text)) return true;
        // The assistant is not running: the question is over.
        dropPending();
        return false;
    }

    /**
     * The router's test for "these words are a command for someone else" (decision 5: another feature's anchored phrase or a
     * built-in command), used for claims that did not give their own {@code leaves} test.
     */
    private boolean isOtherCommand(String words) {
        String c = commandText(words);
        return !c.isEmpty() && isSpecificCommand(c);
    }
    /** The "Did you say ...?" question for an unsure risky command, while it is the pending one. */
    private Conversation.Reply heardCheck;
    /**
     * The command came from the recogniser's second guess, not its best one ("cool ravi" taken as
     * "call ravi"): calls ask first even when confirmations are switched off.
     */
    private boolean fromAlternative;
    /** Reply language, from settings ("speak in Tamil" / "speak in English"). */
    private boolean replyTamil;
    /** The last utterance as spoken, before translation to English (used for message text). */
    private String lastOriginal = "";
    /**
     * The open question when a safety flow asked it (the check-in, the crisis dialer offer, the 1930 / 112 offer): its answer
     * goes to it before the safety band runs again. Which replies are safety replies (no tone, no "speak simply" trimming,
     * decision 11) is marked by the flows themselves with {@link com.example.voiceassistant.features.guard.SafetyMark}, so
     * the crisis reply after a check-in "yes" and the dialer lines are covered too, not only the router's own call.
     */
    private Conversation.Reply safetyPending;
    /** The last full reply, for "repeat that". */
    private String lastReply;
    /**
     * Incremented whenever a conversation ends or a new command arrives, so late async answers
     * (a slow web search, a translation) are dropped instead of interrupting what came after.
     */
    private int generation = 0;

    public SpeechProcessor(Context context, Listener listener) {
        this.context = context;
        this.listener = listener;
        this.answers = new AnswerEngine(context);
        this.replyTamil = ConfigManager.isTamilReplies(context);
        com.example.voiceassistant.features.askpop.AskPop.register("claim", this::answerFromPopup);
        initializeTTS();
        LanguageTools.prepare();
    }

    private void initializeTTS() {
        tts = new TextToSpeech(context, status -> {
            if (status == TextToSpeech.SUCCESS) {
                int tamil = tts.isLanguageAvailable(TAMIL);
                tamilVoiceAvailable = tamil >= TextToSpeech.LANG_AVAILABLE;
                if (!tamilVoiceAvailable) Log.w(TAG, "Tamil TTS voice not installed");
                // Batch 12 (C2 tamil): once ever, say how to install the Tamil voice when Tamil replies are on and it is missing.
                String notice = com.example.voiceassistant.features.understand.TamilVoiceCheck.afterInit(context, tamilVoiceAvailable,
                        ConfigManager.isTamilReplies(context));
                if (notice != null) mainHandler.postDelayed(() -> speak(notice, false, null), 8000);
                ttsReady = true;
            } else {
                Log.e(TAG, "TTS initialization failed: " + status);
                ttsFailed = true;
            }
            if (queuedText != null) {
                String text = queuedText;
                queuedText = null;
                replayingQueued = true; // already logged and shown when it was queued
                speak(text, queuedKeep, queuedAfter);
                replayingQueued = false;
            }
        });
        tts.setAudioAttributes(AudioFocusHelper.speechAttributes(false));
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override
            public void onStart(String utteranceId) {
                com.example.voiceassistant.features.listenviz.ListenState.set(com.example.voiceassistant.features.listenviz.ListenState.S.SPEAKING);
            }

            @Override
            public void onDone(String utteranceId) {
                mainHandler.post(() -> onUtteranceFinished(utteranceId));
            }

            @Override
            public void onError(String utteranceId) {
                Log.e(TAG, "TTS error: " + utteranceId);
                mainHandler.post(() -> onUtteranceFinished(utteranceId));
            }
        });
    }

    @Override
    public Context context() {
        return context;
    }

    @Override
    public boolean tamil() {
        return replyTamil;
    }

    @Override
    public String t(String tamil, String english) {
        return tamil() ? tamil : english;
    }

    @Override
    public void say(String text, boolean keepConversation, Runnable after) {
        speak(text, keepConversation, after);
    }

    @Override
    public void ask(String question, Conversation.Reply handler) {
        askFor(question, handler);
    }

    @Override
    public void progress(String text, Runnable afterSpoken) {
        ConversationLog.add(context, false, humanize(text));
        mainHandler.removeCallbacks(progressTimeout);
        mainHandler.postDelayed(progressTimeout, PROGRESS_TIMEOUT_MS);
        String id = speakInterim(text);
        if (afterSpoken == null) return;
        if (id == null) mainHandler.post(afterSpoken);
        else interimAfter.put(id, afterSpoken);
    }

    /** Work announced with progress() never replied: listen again rather than stay deaf. */
    private void onProgressTimeout() {
        if (finalUtteranceId == null && queuedText == null) {
            Log.w(TAG, "No reply after progress; listening again");
            listener.onTurnFinished(true);
        }
    }

    @Override
    public boolean isYes(String reply) {
        return isYes(reply, lastQuestion);
    }

    /** Yes to {@code question}: a yes-word, or the question's own verb ("call him" to "Call Ravi?"). */
    static boolean isYes(String reply, String question) {
        if (reply == null || TextMatcher.contains(reply, NO)) return false;
        return TextMatcher.contains(reply, YES) || echoesQuestion(reply, question);
    }

    /** A short "say that again" / "what did you say": the user wants the last line again. */
    static boolean asksToRepeat(String reply) {
        if (reply == null) return false;
        String r = TextMatcher.normalize(reply);
        return TextMatcher.wordCount(r) <= 5 && TextMatcher.contains(r, REPEAT_THAT);
    }

    /** The whole answer asks for a moment ("hold on", "one second"): the question stays open. */
    static boolean asksToWait(String reply) {
        if (reply == null) return false;
        return HOLD_ON.matcher(TextMatcher.normalize(reply)).matches();
    }

    /** The whole answer calls the request off ("never mind", "no, cancel it"); dictation like "don't forget the keys" doesn't. */
    static boolean isCancel(String reply) {
        if (reply == null) return false;
        String r = TextMatcher.normalize(reply);
        return CANCEL.matcher(r).matches();
    }

    /**
     * The question to ask again: the last sentence(s) ending in "?" ("Would you like to hear more
     * about X?"), not the whole answer or explanation before it.
     */
    static String questionToRepeat(String prompt) {
        if (prompt == null) return "";
        String p = prompt.trim();
        int end = p.lastIndexOf('?');
        if (end < 0) return p;
        int start = end;
        while (true) {
            int prev = sentenceStart(p, start);
            start = prev;
            // Keep "Which one? Ravi, Ravi S or Ravi Teja?" together: an earlier question sentence joins.
            int before = start - 1;
            while (before >= 0 && Character.isWhitespace(p.charAt(before))) before--;
            if (before < 0 || p.charAt(before) != '?') break;
            start = before;
        }
        return p.substring(start, end + 1).trim();
    }

    /** Index where the sentence containing {@code at} begins (after the previous ". ", "! " or "? "). */
    private static int sentenceStart(String p, int at) {
        for (int i = at - 1; i > 0; i--) {
            char c = p.charAt(i - 1);
            if ((c == '.' || c == '!' || c == '?' || c == ':') && Character.isWhitespace(p.charAt(i))) return i;
        }
        return 0;
    }

    /** A yes/no question somewhere in the prompt ("... Shall I send it? You can also say ..."). */
    private static final Pattern YES_NO_QUESTION = Pattern.compile("(?i)(?:^|[.!?]\\s+)(?:shall|should|can|could|may|do|does|did|"
            + "would|will|is|are|was|have|has|want|ready|okay|ok|pay|add|save|call|send|play|delete)\\b[^.?!]*\\?");

    /** Jarvis is waiting on a yes/no question: a short answer is expected, so it can be taken quickly. */
    public boolean expectsShortAnswer() {
        return pending != null && lastQuestion != null && YES_NO_QUESTION.matcher(lastQuestion).find();
    }

    /** "yes", "no", "send it", "okay go ahead": a complete answer on its own (three words or fewer). */
    public boolean isQuickAnswer(String text) {
        if (text == null || TextMatcher.wordCount(text) > 3) return false;
        String t = TextMatcher.normalize(text);
        return isYes(t) || isNo(t);
    }

    /** A short answer that repeats the question's action: "send it" to "Shall I send it?". */
    private static boolean echoesQuestion(String reply, String lastQuestion) {
        if (lastQuestion == null || TextMatcher.wordCount(reply) > 5) return false;
        Matcher m = QUESTION_VERB.matcher(lastQuestion);
        String verb = null;
        while (m.find()) verb = m.group(1).toLowerCase(Locale.ROOT); // the last question in the prompt
        return verb != null && (" " + reply.toLowerCase(Locale.ROOT) + " ").contains(" " + verb + " ")
                || verb != null && reply.toLowerCase(Locale.ROOT).startsWith(verb);
    }

    @Override
    public boolean isNo(String reply) {
        return saysNo(reply);
    }

    static boolean saysNo(String reply) {
        return TextMatcher.contains(reply, NO);
    }

    @Override
    public String original() {
        return lastOriginal;
    }

    // People don't end every answer with "anything else?": often Jarvis just keeps listening.
    private final PhraseRotator followUps = new PhraseRotator(
            new String[]{"", " Anything else?", "", " What else is on your mind?", "", " Need anything else?",
                    " I'm here if you need anything.", ""},
            new String[]{"", " வேறு என்ன?", "", " வேறு ஏதாவது வேண்டுமா?", "", " தேவைப்பட்டால் சொல்லுங்கள்."});
    private final PhraseRotator thanks = new PhraseRotator(
            new String[]{"You're welcome!", "Anytime!", "My pleasure.", "Happy to help!", "No problem at all."},
            new String[]{"பரவாயில்லை!", "எப்போது வேண்டுமானாலும்!", "மகிழ்ச்சி!"});
    private final PhraseRotator acks = new PhraseRotator(
            new String[]{"Glad to help.", "Great!", "Okay!", "Sure thing."},
            new String[]{"சரி.", "சூப்பர்!", "நல்லது."});
    /** Batch 12 (decision 22): the "one sir in three becomes the owner's name" turn, kept by the one reply post-processor. */
    private final ReplyPost.Nick nick = new ReplyPost.Nick();
    /** The pop-up card for the next reply when it differs from what is spoken (a cut reply: the card carries all of it). */
    private String cardOverride;
    /** The utterance whose "say that again slowly" was already honoured (the slow rate is for one reply only). */
    private String slowServed;
    /** Set by the route for "say that again slowly": the next reply is spoken slower. */
    private boolean slowNext;
    /** Web answers since Jarvis last offered "want to hear more?". */
    private int answersSinceOffer;
    private final PhraseRotator interims = new PhraseRotator(
            new String[]{"Let me check.", "One moment.", "Looking that up.", "Give me a second.", "Let me find out."},
            new String[]{"ஒரு நொடி.", "பார்க்கிறேன்.", "தேடிப் பார்க்கிறேன்.", "கொஞ்சம் பொறுங்கள்."});
    /** The recogniser heard something but no words. */
    private final PhraseRotator notCaught = new PhraseRotator(
            new String[]{"Sorry, I didn't catch that. Could you say it again?", "I missed that. One more time?",
                    "Sorry, could you repeat that?", "I didn't quite hear you. Say it again?"},
            new String[]{"மன்னிக்கவும், சரியாகக் கேட்கவில்லை. மீண்டும் சொல்லுங்கள்?", "இன்னொரு முறை சொல்லுங்களேன்?",
                    "புரியவில்லை, மீண்டும் சொல்ல முடியுமா?"});
    /** An answer to Jarvis's question that it couldn't understand: said before the question again. */
    private final PhraseRotator didntGet = new PhraseRotator(
            new String[]{"Sorry, I didn't get that. ", "I didn't quite catch that. ", "Sorry, I missed that. "},
            new String[]{"மன்னிக்கவும், புரியவில்லை. ", "சரியாகக் கேட்கவில்லை. "});
    /** Only "um" or the wake word was heard. */
    private final PhraseRotator listening = new PhraseRotator(
            new String[]{"Yes? I'm listening.", "I'm here. What can I do for you?", "Go ahead, I'm listening.", "Yes, tell me."},
            new String[]{"சொல்லுங்கள், கேட்கிறேன்.", "இருக்கிறேன், சொல்லுங்கள்.", "சொல்லுங்கள்."});
    /** The user is done ("no", "that's all", "stop"). */
    private final PhraseRotator goodbyes = new PhraseRotator(
            new String[]{"Alright. I'm here if you need me.", "Okay. Just call me when you need something.",
                    "Sure. Talk to you later.", "Okay."},
            new String[]{"சரி. தேவைப்பட்டால் கூப்பிடுங்கள்.", "சரி, நான் இங்கேயே இருக்கிறேன்.", "சரி."});
    /** "Hold on": the question stays open while the user thinks. */
    private final PhraseRotator waiting = new PhraseRotator(
            new String[]{"Sure, take your time.", "No rush. I'm listening.", "Okay, I'll wait."},
            new String[]{"சரி, நிதானமாகச் சொல்லுங்கள்.", "அவசரமில்லை, கேட்கிறேன்.", "சரி, காத்திருக்கிறேன்."});
    /** A request called off. */
    private final PhraseRotator cancelled = new PhraseRotator(
            new String[]{"Okay, cancelled.", "No problem, I've dropped that.", "Alright, I won't.", "Okay, I'll leave it."},
            new String[]{"சரி, ரத்து செய்தேன்.", "சரி, வேண்டாம்.", "சரி, விட்டுவிடுகிறேன்."});

    /** A varied "anything else?"; none when the reply already asks something. */
    private String followUp(String reply) {
        String r = reply.trim();
        if (r.endsWith("?") || r.endsWith("？")) return "";
        // "In Tamil: பஸ் ஸ்டாண்ட் எங்கே உள்ளது" has no full stop: end the sentence before "Anything else?".
        boolean ended = r.isEmpty() || ".!।…\"')".indexOf(r.charAt(r.length() - 1)) >= 0;
        // Batch 17: the talk level decides (quiet: none; normal: this rotation, unchanged; chatty: always one, a little warmer).
        if (!com.example.voiceassistant.features.talklevel.TalkLevels.get(context).followUps()) return ended ? "" : ".";
        return (ended ? "" : ".") + com.example.voiceassistant.features.talklevel.TalkLevels.followUp(context, followUps.next(tamil()), tamil());
    }

    // ------------------------------------------------------------------ command routing

    /**
     * Everything the user says is understood in English: Tamil-script speech is translated on the
     * device first, then routed. If translation isn't available, the Tamil keywords still work.
     */
    public void processCommand(String command) {
        processCommand(command, null);
    }

    /**
     * @param alternatives the recogniser's other hypotheses, best first. When the best one would
     *                     only become a web search but an alternative is a clear command ("call
     *                     ravi" heard as "cool ravi"), the alternative is used.
     */
    public void processCommand(String command, List<String> alternatives) {
        processCommand(command, alternatives, ConfidenceGate.UNKNOWN);
    }

    /**
     * @param confidence the recogniser's confidence in {@code command}, or {@link ConfidenceGate#UNKNOWN}.
     *                   An unsure risky command ("call ...", "send ...") is first checked: "Did you say ...?"
     */
    public void processCommand(String command, List<String> alternatives, float confidence) {
        if (command == null || command.trim().isEmpty()) return;
        generation++;
        com.example.voiceassistant.features.hud.HudStage.hint(com.example.voiceassistant.features.hud.HudStage.Hint.ROUTING);
        // Batch 12 (decision 9): one flight record per heard utterance (hashed; words only under the 24 h debug switch, never a secret).
        Flight.begin(command.trim(), com.example.voiceassistant.features.lockscreen.LockGate.isLocked(context));
        // Decision 6: a yes is good for the one action it answered; anything said after it revokes a permit not yet used.
        convState.disarm();
        // BUG-33: a card or login secret is never routed, searched, translated, remembered or logged; answered here, first of all.
        if (refuseSecret(command, command)) return;
        // Batch 12: the protected safety set (crisis, scams, emergency numbers, SOS) on the words as spoken, Tamil and Tanglish included, before translation.
        lastOriginal = command.trim();
        if (safetyFirst(command.trim(), command.trim(), true)) return;
        String chosen = pickHypothesis(command.trim(), alternatives);
        // An answer to our own question continues the same flow, so it keeps the flag.
        if (pending == null) fromAlternative = !chosen.equals(command.trim());
        if (!chosen.equals(command.trim())) {
            Log.i(TAG, "Using alternative \"" + Redactor.text(chosen) + "\" instead of \"" + Redactor.text(command) + "\"");
            VoiceAssistantService.broadcastUi(context, chosen, null);
            command = chosen;
        }
        String spoken = command.trim();
        lastOriginal = spoken;
        replyTamil = ConfigManager.isTamilReplies(context);
        // Not an answer to a question (or a new unsure command instead of a yes/no to "Did you say ...?").
        boolean answeringCheck = pending != null && pending == heardCheck;
        if ((pending == null || answeringCheck) && ConfidenceGate.shouldConfirm(confidence, spoken)
                && !(answeringCheck && (isYes(spoken) || isNo(spoken) || isCancel(spoken)))) {
            confirmHeard(spoken, confidence);
            return;
        }
        understand(spoken);
    }

    /**
     * BUG-33: when the text carries a CVV, PIN, OTP, password, card or Aadhaar number, says so locally and returns true.
     * Runs before translation and before any web, log or learning path sees the words.
     */
    private boolean refuseSecret(String text, String spoken) {
        if (!Secrets.isSecret(text)) return false;
        Flight.claim("secret", FlightRecord.GUARD);
        // The owner said "no, it's an order number" to the question below: the same digits go through, for two minutes.
        if (OutboundGuard.clearedNumber(text)) return false;
        pending = null;
        safetyPending = null;
        convState.clear(ConversationState.Reason.SECRET);
        heardCheck = null;
        lastQuestion = null;
        Log.i(TAG, "A private detail was said; not searched, translated or kept");
        // Batch 12 (decision 11): "the bank man is asking my OTP 4 8 2 9 1 3, should I give it?" is a scam in progress: the
        // scam advice and the 1930 offer, not only the refusal. ScamGuard is pure and keeps nothing; the words still go nowhere.
        replyTamil = ConfigManager.isTamilReplies(context);
        try {
            if (com.example.voiceassistant.features.guard.SafetyRouter.secretScam(this, text, spoken)) return true;
        } catch (RuntimeException e) {
            Log.w(TAG, "Scam check failed: " + Redactor.error(e));
        }
        // Decision 2 mitigation: a bare long number that only might be a card or Aadhaar number is asked about first.
        // Until the answer the words stay here in memory only; on "no" the whole sentence is run again, once.
        final String held = text;
        final String heldSpoken = spoken;
        if (com.example.voiceassistant.features.guard.SecretConfirm.ask(this, text, () -> {
            OutboundGuard.clearNumber(held);
            // Decision 6: the sentence runs again as a replay, never as a fresh yes to anything.
            convState.withSource(ConversationState.Source.REPLAYED, () -> processCommand(heldSpoken == null ? held : heldSpoken));
        })) {
            Log.i(TAG, "A long number that may be a card or Aadhaar number; asking first");
            return true;
        }
        reply(Secrets.refusal(ConfigManager.isTamilReplies(context)), false);
        return true;
    }

    /**
     * The protected safety set, run before any pending question; true when it answered (a pending question is then replaced
     * or dropped). When the open question is the safety flow's own (the check-in, a dialer offer), the words answer it first,
     * so heavy words after the check-in escalate instead of repeating the same question. {@code beforeTranslation}: Tamil
     * script is left for the translated pass, where the question's handler gets English.
     */
    private boolean safetyFirst(String english, String spoken, boolean beforeTranslation) {
        Conversation.Reply keep = pending;
        Conversation.Reply safetyQuestion = keep != null && keep == safetyPending ? keep : null;
        if (safetyQuestion != null && beforeTranslation && spoken != null && spoken.matches(".*[\\u0B80-\\u0BFF].*")) return false;
        pending = null;
        safetyPending = null;
        boolean handled;
        try {
            String answer = safetyQuestion == null ? null
                    : QueryRewriter.cleanReply(TextMatcher.normalize(english.replaceAll("(?<=\\d),(?=\\d)", "")).replace(" dot ", "."));
            handled = com.example.voiceassistant.features.guard.SafetyRouter.answerFirst(this, english, spoken, safetyQuestion, answer);
            if (handled) Flight.claim("safety", FlightRecord.GUARD);
        } catch (RuntimeException e) {
            Log.w(TAG, "Safety router failed: " + Redactor.error(e));
            handled = false;
        }
        // A safety question that did not take the words is over (they moved on); any other question stays open.
        if (!handled) {
            if (safetyQuestion == null) {
                pending = keep;
            } else if (pending == null) {
                lastQuestion = null;
            }
        } else if (pending == null) {
            heardCheck = null;
            lastQuestion = null;
        }
        // The safety band answered: whatever was claimed before is over (and a pending send is disarmed).
        if (handled && convState.claimFor(pending) == null) convState.clear(ConversationState.Reason.SAFETY);
        return handled;
    }

    /** Asks "Did you say '...'?" and runs the command only on yes. */
    private void confirmHeard(String spoken, float confidence) {
        Flight.claim("heard_check", FlightRecord.GUARD);
        Log.i(TAG, "Unsure (confidence " + confidence + ") of a risky command \"" + Redactor.text(spoken) + "\"; asking first");
        heardCheck = reply -> {
            heardCheck = null;
            if (isNo(reply) || isCancel(reply)) {
                reply(t("சரி, மீண்டும் சொல்லுங்கள்.", "Okay, please say it again."), false);
                return true;
            }
            if (isYes(reply)) {
                understand(spoken);
                return true;
            }
            // Anything else is a new request (often the command said again).
            return false;
        };
        askFor(t("நீங்கள் \"" + spoken + "\" என்று சொன்னீர்களா?", "Did you say \"" + spoken + "\"?"), heardCheck);
    }

    /** Runs what was said: Tamil is translated first, Tanglish turned into English. */
    private void understand(String spoken) {
        lastOriginal = spoken;
        // Batch 12 (C2 tamil, decisions 14/19): the local Tamil/Tanglish table for the top commands, English out, before any translation.
        // It returns null for every safety phrase (safetyFirst already ran on the words as spoken), message bodies and unknown sentences.
        if (pending == null) {
            String local = com.example.voiceassistant.features.understand.TamilTable.preTranslate(spoken);
            if (local != null) {
                Log.i(TAG, "Tamil table \"" + Redactor.text(spoken) + "\" as \"" + Redactor.text(local) + "\"");
                route(local);
                return;
            }
        }
        if (!spoken.matches(".*[\\u0B80-\\u0BFF].*")) {
            // Tamil heard in English letters ("amma ku call pannu"): into the English command.
            if (pending == null && Tanglish.looksTanglish(spoken)) {
                String english = Tanglish.toEnglish(com.example.voiceassistant.features.understand.NumberWords.normalise(spoken));
                Log.i(TAG, "Tanglish \"" + Redactor.text(spoken) + "\" as \"" + Redactor.text(english) + "\"");
                route(english);
                return;
            }
            route(spoken);
            return;
        }
        final int gen = generation;
        // Number words become digits before the translator ("இருபத்தைந்து ஆயிரம்" -> "25000"): ML Kit often mangles them.
        final String toTranslate = com.example.voiceassistant.features.understand.NumberWords.normalise(spoken);
        LanguageTools.translate(toTranslate, false, (english, ok) -> {
            if (gen != generation) return;
            Log.i(TAG, "Understood \"" + Redactor.text(spoken) + "\" as \"" + Redactor.text(english) + "\"");
            // BUG-33: the translation may have turned words into digits ("சிவிவி 123"): check what will be routed too.
            if (refuseSecret(english, spoken)) return;
            route(ok ? english : spoken);
        });
    }

    /**
     * The recogniser's best guess, or an alternative when the best would only search the web and
     * the alternative is the same words with one or two misheard ("cool ravi" / "call ravi") and a
     * command that asks before it acts. Alternatives the recogniser was much less sure of are
     * already left out by the service.
     */
    private String pickHypothesis(String best, List<String> alternatives) {
        if (alternatives == null || alternatives.isEmpty() || pending != null) return best;
        if (best.matches(".*[\\u0B80-\\u0BFF].*")) return best;
        String c = commandText(best);
        if (isQuestion(c) || !routesToWeb(c)) return best;
        int allowed = Math.max(1, TextMatcher.wordCount(c) / 3);
        for (String alt : alternatives) {
            if (alt == null || alt.trim().isEmpty() || alt.matches(".*[\\u0B80-\\u0BFF].*")) continue;
            String a = commandText(alt);
            if (Hypotheses.wordDistance(c, a) <= allowed && asksBeforeActing(a)) return alt.trim();
        }
        return best;
    }

    /**
     * Commands safe to take from a lower-ranked hypothesis: they only read something out, or ask
     * before they call, send or delete. Volume, torch, opening apps, settings and feature commands
     * act at once, so a misheard word must never trigger them.
     */
    private boolean asksBeforeActing(String c) {
        if (isQuestion(c) || FeatureRegistry.matchesAny(c)) return false;
        boolean chatSend = TextMatcher.contains(c, SEND) && TextMatcher.contains(c, CHAT_APPS);
        return (TextMatcher.contains(c, NOTIFICATIONS) && !TextMatcher.contains(c, SEND))
                || TextMatcher.contains(c, NOTE_READ) || TextMatcher.contains(c, NOTE_CLEAR)
                || ((TextMatcher.contains(c, MESSAGE) || chatSend) && !TextMatcher.contains(c, EMAIL))
                || (isCallRequest(c))
                || (CalendarFlow.matches(c) && !TextMatcher.contains(c, REMINDER))
                || (TextMatcher.contains(c, EMAIL) && !TextMatcher.contains(c, OPEN));
    }

    /**
     * "send a message to mom saying wake me up at 6": a message to someone with its words dictated
     * after "saying"/"that". The words inside must not run as an alarm, note or reminder.
     */
    static boolean isDictatedMessage(String c) {
        if (c == null || isQuestion(c)) return false;
        String padded = " " + c + " ";
        Matcher sep = MESSAGE_BODY.matcher(padded);
        if (!sep.find()) return false;
        String head = padded.substring(0, sep.start());
        boolean message = TextMatcher.contains(head, MESSAGE)
                || (TextMatcher.contains(head, SEND) && TextMatcher.contains(head, CHAT_APPS));
        return message && !TextMatcher.contains(head, EMAIL) && !TextMatcher.contains(head, REMINDER)
                && !TextMatcher.contains(head, ALARM) && !TextMatcher.contains(head, TIMER)
                && !TextMatcher.contains(head, NOTE_ADD) && !TextMatcher.contains(head, NOTIFICATIONS);
    }

    /** Normalised and stripped of fillers/politeness: what route() matches commands against. */
    private static String commandText(String spoken) {
        return QueryRewriter.clean(TextMatcher.normalize(spoken).replace(" dot ", "."));
    }

    private static boolean isQuestion(String c) {
        return QUESTION_START.matcher(c).find() || TextMatcher.contains(c, TAMIL_QUESTION);
    }

    /** A device/app command that route() would act on (not small talk, not a question). */
    private boolean isSpecificCommand(String c) {
        boolean question = isQuestion(c);
        boolean chatSend = TextMatcher.contains(c, SEND) && TextMatcher.contains(c, CHAT_APPS);
        return TextMatcher.contains(c, LANG_TAMIL) || TextMatcher.contains(c, LANG_ENGLISH)
                || TextMatcher.contains(c, SLOWER) || TextMatcher.contains(c, FASTER) || TextMatcher.contains(c, HIGHER)
                || TextMatcher.contains(c, LOWER) || TextMatcher.contains(c, RESET_VOICE) || TextMatcher.contains(c, CHANGE_VOICE)
                || TextMatcher.contains(c, RESET_SPEED)
                || FeatureRegistry.matchesAny(c)
                || (TextMatcher.contains(c, NOTIFICATIONS) && !TextMatcher.contains(c, SEND))
                || TextMatcher.contains(c, NOTE_CLEAR) || TextMatcher.contains(c, NOTE_READ) || TextMatcher.contains(c, NOTE_ADD)
                || TextMatcher.contains(c, REMINDER) || TextMatcher.contains(c, TIMER) || TextMatcher.contains(c, ALARM)
                || (!question && (TextMatcher.contains(c, MESSAGE) || chatSend) && !TextMatcher.contains(c, EMAIL))
                || (!question && isCallRequest(c))
                || CalendarFlow.matches(c)
                || (TextMatcher.contains(c, TORCH) && (TextMatcher.contains(c, ON) || TextMatcher.contains(c, OFF)))
                || TextMatcher.contains(c, VOLUME_UP) || TextMatcher.contains(c, VOLUME_DOWN) || TextMatcher.contains(c, MUTE)
                || TextMatcher.contains(c, EMAIL)
                || (!question && TextMatcher.contains(c, OPEN) && TextMatcher.wordCount(extractTarget(c, OPEN, APP_FILLERS)) <= 4);
    }

    /**
     * BUG-28: "call of duty release date" has the word "call" and a short tail, but names nobody. A call request has a
     * call word, is not one of the known non-calls, and has a name of at most four words.
     */
    static boolean isCallRequest(String c) {
        return TextMatcher.contains(c, CALL) && !CallTarget.notACall(c)
                && TextMatcher.wordCount(extractTarget(c, CALL, CALL_FILLERS)) <= 4;
    }

    /** Whether route() would end up searching the web for this (normalised, cleaned) text. */
    private boolean routesToWeb(String c) {
        int words = TextMatcher.wordCount(c);
        if (isSpecificCommand(c)) return false;
        if (SmallTalk.isSmallTalk(c) || (words <= 6 && TextMatcher.contains(c, JOKE))) {
            return false;
        }
        return !(TextMatcher.contains(c, REPEAT_THAT) || (words <= 4 && TextMatcher.contains(c, GOOD_NIGHT))
                || (words <= 3 && TextMatcher.contains(c, STOP)) || (words <= 4 && TextMatcher.contains(c, THANKS))
                || DONE.matcher(c).matches() || ACKNOWLEDGE.matcher(c).matches() || QueryRewriter.isOnlyFiller(c)
                || TextMatcher.contains(c, WIFI) || TextMatcher.contains(c, BLUETOOTH) || TextMatcher.contains(c, MOBILE_DATA)
                || TextMatcher.contains(c, BATTERY) || TextMatcher.contains(c, TIME) || TextMatcher.contains(c, DATE)
                || (TextMatcher.contains(c, HELP) && words <= 6) || (TextMatcher.contains(c, GREETING) && words <= 3)
                || (words <= 3 && TextMatcher.contains(c, HEAR_ME)));
    }

    private void route(String original) {
        // Batch 12: safety first, so a pending question can never swallow it.
        if (safetyFirst(original, lastOriginal, false)) return;
        // What was asked, so a long or "in detail" answer can also be shown as a pop-up card.
        com.example.voiceassistant.features.cards.ReplyCards.setCommand(original);
        // "2,000 dollars": a thousands separator, not a pause.
        String normalized = TextMatcher.normalize(original.replaceAll("(?<=\\d),(?=\\d)", "")).replace(" dot ", ".");
        // "stop" / "never mind": no "and Infosys?" frame survives it either (decision 5, follow-up frames).
        if (ConversationState.isStop(normalized)) com.example.voiceassistant.features.understand.Understand.forgetFollowUp();
        // Locked since the question was asked: the claim is over (decision 5) and any send is disarmed.
        com.example.voiceassistant.features.lockscreen.LockGate.clearClaimsOnLock(context);
        if (pending != null && pendingClaim != null && pendingClaim.handler == pending && convState.claimFor(pending) == null) {
            // The claim was cleared from outside (lock, call, app switch): the question is gone too.
            Log.i(TAG, "Question of " + pendingClaim.owner() + " was cleared (" + convState.lastClear() + ")");
            dropPending();
        }

        if (pending != null) {
            ConversationState.Claim claim = convState.claimFor(pending);
            if (claim != null && !claim.legacy) {
                ConversationState.Gate gate = convState.decide(QueryRewriter.cleanReply(normalized), lastOriginal, this::isOtherCommand);
                if (gate != ConversationState.Gate.OWNER) {
                    dropPending();
                    if (gate == ConversationState.Gate.STOP) {
                        ConversationState.Line line = convState.stopLine(claim);
                        if (line != null) endConversationWith(line.in(tamil()));
                        else if (claim.spec.outsideEffect()) endConversationWith(t("சரி, எதையும் செய்யவில்லை.", "Okay, I won't do it."));
                        else endConversationWith(goodbyes.next(tamil()));
                        return;
                    }
                    if (gate == ConversationState.Gate.EXPIRED && TextMatcher.wordCount(normalized) <= 3
                            && (isYes(normalized, null) || isNo(normalized) || isCancel(normalized))) {
                        reply(ConversationState.expiredLine(claim.spec.outsideEffect()).in(tamil()), false);
                        return;
                    }
                    Log.i(TAG, "Claim of " + claim.owner() + " ended (" + gate + "); routing normally");
                }
            }
        }

        if (pending != null) {
            Conversation.Reply p = pending;
            pending = null;
            ConversationState.Claim claim = convState.claimFor(p);
            final String answer = QueryRewriter.cleanReply(normalized);
            // Answers to our own question: only fillers go, so dictated text stays as spoken.
            Flight.claim(FlightRecord.ANSWER, FlightRecord.ANSWER);
            if (convState.deliver(claim, answer, () -> p.handle(answer))) {
                // Answered: the old question no longer colours "yes"/"send it" unless a new one was asked.
                if (pending == null) lastQuestion = null;
                return;
            }
            // "Say that again?" / "hold on": the question stays open.
            if (lastQuestion != null && asksToRepeat(normalized)) {
                String question = lastQuestion;
                if (claim != null && !claim.legacy) convState.prepare(claim.spec);
                askFor(question, p);
                return;
            }
            if (lastQuestion != null && asksToWait(normalized)) {
                pending = p;
                pendingClaim = convState.reopen(claim, p, lastQuestion);
                speak(waiting.next(tamil()), true, null);
                return;
            }
            // "never mind" to a question that doesn't handle it itself: drop the request, kindly.
            if (isCancel(normalized)) {
                endConversationWith(cancelled.next(tamil()));
                return;
            }
            // A short answer the question didn't understand ("hmm", "what"): ask again once rather
            // than run it as a web search. Only the question is repeated, not the answer before it.
            String cleaned = QueryRewriter.clean(normalized);
            // BUG-20: not for an unanswered offer ("what is PE" / "and Mumbai" are new requests, not a muddled answer to "hear more?").
            if (lastQuestion != null && !offerOpen && TextMatcher.wordCount(normalized) <= 3 && routesToWeb(cleaned)) {
                if (!reAsked) {
                    String question = questionToRepeat(lastQuestion);
                    if (claim != null && !claim.legacy) convState.prepare(claim.spec);
                    askFor(didntGet.next(tamil()) + question, p);
                    reAsked = true;
                } else {
                    // Still unclear: let it go rather than search the web for "hmm".
                    lastQuestion = null;
                    reply(t("சரி, அதை இப்போதைக்கு விட்டுவிடலாம். வேறு ஏதாவது வேண்டுமா?",
                            "Let's leave that for now. Anything else I can do?"), false);
                }
                return;
            }
            // A new request instead of an answer: the question is dropped.
            lastQuestion = null;
            offerOpen = false;
        }

        if (QueryRewriter.isOnlyFiller(normalized)) {
            reply(listening.next(tamil()), false);
            return;
        }
        // "um, could you please call Ravi for me" -> "call ravi", so polite requests route like commands.
        String c = QueryRewriter.clean(normalized);
        // Batch 12 C4 (decision 18): "can you read Tamil?" is a question about Jarvis; cleaning would leave "read tamil" (a command).
        if (com.example.voiceassistant.features.datareview.Capabilities.asked(normalized) != null) c = normalized;
        if (!c.equals(normalized)) Log.i(TAG, "Cleaned \"" + Redactor.text(normalized) + "\" to \"" + Redactor.text(c) + "\"");
        // "no, I meant call Ravi" right after a request that was misread: remember the phrase, route what was meant.
        String meant = com.example.voiceassistant.features.understand.Understand.correction(this, c);
        if (meant != null) { Flight.corrected(); convState.withSource(ConversationState.Source.TAUGHT, () -> route(meant)); return; }
        // "say it shorter" / "explain in detail" about my last reply.
        if (com.example.voiceassistant.features.understand.Understand.replyFollowUp(this, c, lastReply)) return;
        // "and the next day?" after "what's the weather tomorrow": the same request for that day.
        String followed = memory.resolve(c, java.time.LocalDate.now(), System.currentTimeMillis());
        // "and Infosys?" after a stock question, "and Mumbai?" after the weather.
        if (followed == null) followed = com.example.voiceassistant.features.understand.Understand.followUp(c);
        boolean followedUp = followed != null;
        if (followed != null) {
            Log.i(TAG, "Follow-up \"" + Redactor.text(c) + "\" as \"" + Redactor.text(followed) + "\"");
            c = followed;
            normalized = followed;
        }
        // An unusual phrasing in the words the parsers expect ("ring up Ravi" -> "call ravi"); only when nothing understood it as spoken.
        if (!com.example.voiceassistant.features.shortcuts.Shortcuts.isTrigger(c)) {
            String prepared = com.example.voiceassistant.features.understand.Understand.prepare(context, c, x -> !routesToWeb(x));
            if (!prepared.equals(c)) { c = prepared; normalized = prepared; }
        }
        // BUG-27: "ring up Ravi" / "give Ravi a ring" / "phone Ravi" are "call ravi" (before anything looks for a contact named "up ravi").
        String callForm = CallTarget.rewrite(c);
        if (!callForm.equals(c)) { c = callForm; normalized = callForm; }
        // On the lock screen only safe asks run; others ask to unlock and continue afterwards.
        // Decision 6: what runs after the unlock is a replay; it can ask again, it can never be the yes to a send or call.
        if (!com.example.voiceassistant.features.lockscreen.LockGate.allow(this, c,
                () -> convState.withSource(ConversationState.Source.UNLOCK_RESUMED, () -> route(original)))) { Flight.outcome(FlightRecord.UNLOCK); return; }
        memory.remember(c, java.time.LocalDate.now(), System.currentTimeMillis());
        com.example.voiceassistant.features.understand.Understand.remember(c);

        // The user's own shortcuts ("good night") run before small talk would answer them.
        if (com.example.voiceassistant.features.shortcuts.Shortcuts.isTrigger(c)) {
            final String shortcut = c;
            final boolean[] ran = {false};
            convState.withSource(ConversationState.Source.TAUGHT, () -> ran[0] = FeatureRegistry.dispatch(this, shortcut, true));
            if (ran[0]) return;
        }
        // "how do you say good night in French" is a translation, not small talk: features first.
        if (isTranslationRequest(c) && FeatureRegistry.dispatch(this, c, true)) return;
        // Batch 12 C5 (decision 22): "say that again slowly" / "say it again more slowly" / "மெதுவாக சொல்லு" repeat the last reply once at a
        // slower rate (speak() picks the rate); before small talk and the speed commands, which would change the speed for good.
        if (ReplyPost.isSlowRepeat(c) || ReplyPost.isSlowRepeat(original)) {
            slowNext = true;
            if (lastReply != null) speak(lastReply, true, null);
            else reply(t("நான் இன்னும் எதுவும் சொல்லவில்லை. என்ன செய்யட்டும்?", "I haven't said anything yet. What can I do for you?"), false);
            return;
        }
        // Batch 12 (C2 tamil): "install Tamil voice" opens the system voice-data screen.
        if (com.example.voiceassistant.features.understand.TamilVoiceCheck.isInstallCommand(c)) {
            try {
                context.startActivity(com.example.voiceassistant.features.understand.TamilVoiceCheck.installIntent());
                reply(t("குரல் அமைப்புத் திரையைத் திறக்கிறேன்.", "Opening the voice screen."), false);
            } catch (RuntimeException e) {
                reply(t("திறக்க முடியவில்லை. அமைப்புகள், பொது மேலாண்மை, மொழி, உரையிலிருந்து பேச்சு என்பதில் தமிழ் குரலை நிறுவுங்கள்.",
                        "I could not open it. Please go to Settings, General management, Language, Text to speech."), false);
            }
            return;
        }
        if (handleSmallTalk(c)) return;
        if (handleLanguageAndVoice(c)) return;
        if (TextMatcher.contains(c, REPEAT_THAT) && TextMatcher.wordCount(c) <= 5) {
            if (lastReply != null) speak(lastReply, true, null);
            else reply(t("நான் இன்னும் எதுவும் சொல்லவில்லை. என்ன செய்யட்டும்?", "I haven't said anything yet. What can I do for you?"), false);
            return;
        }
        if (FeatureRegistry.dispatch(this, c, true)) return;
        // "send a message to mom saying wake me up at 6": the words after "saying" are the message,
        // not an alarm, a note or a reminder.
        if (isDictatedMessage(c)) {
            handleMessage(c);
            return;
        }

        if ((TextMatcher.contains(c, NOTIFICATIONS) || checksTexts(c)) && !TextMatcher.contains(c, SEND)) {
            NotificationFlow.start(this, appNamedIn(c));
            return;
        }

        if (TextMatcher.contains(c, BACKUP)) { backUp(); return; }
        if (TextMatcher.contains(c, NOTE_CLEAR)) { clearNotes(); return; }
        if (TextMatcher.contains(c, NOTE_READ)) { readNotes(); return; }
        if (TextMatcher.contains(c, NOTE_ADD)) { addNote(c); return; }
        if (TextMatcher.contains(c, REMINDER)) { handleReminder(c); return; }
        if (TextMatcher.contains(c, TIMER)) { handleTimer(c); return; }
        if (asksTimeLeft(c) && context.getSharedPreferences(TIMER_PREFS, Context.MODE_PRIVATE).getLong("end", 0)
                > System.currentTimeMillis()) {
            handleTimer(c + " on my timer");
            return;
        }
        if (TextMatcher.contains(c, ALARM)) { handleAlarm(c); return; }
        boolean question = isQuestion(c);
        boolean chatSend = TextMatcher.contains(c, SEND) && TextMatcher.contains(c, CHAT_APPS);
        if (!question && (TextMatcher.contains(c, MESSAGE) || chatSend) && !TextMatcher.contains(c, EMAIL)) {
            handleMessage(c);
            return;
        }
        if (!question && isCallRequest(c)) {
            handleCall(c);
            return;
        }

        if (CalendarFlow.matches(c) && !TextMatcher.contains(c, REMINDER)) {
            CalendarFlow.handle(this, c);
            return;
        }

        if (TextMatcher.contains(c, TORCH)) {
            if (TextMatcher.contains(c, OFF)) { torch(false); return; }
            if (TextMatcher.contains(c, ON)) { torch(true); return; }
        }
        if (TextMatcher.wordCount(c) <= 3 && TextMatcher.contains(c, STOP)) {
            endConversationWith(goodbyes.next(tamil()));
            return;
        }
        // Checked as spoken too: "ok sir" is an acknowledgement however it was cleaned.
        if (DONE.matcher(c).matches() || DONE.matcher(normalized).matches()) {
            endConversationWith(goodbyes.next(tamil()));
            return;
        }
        if (ACKNOWLEDGE.matcher(c).matches() || ACKNOWLEDGE.matcher(normalized).matches()) {
            reply(acks.next(tamil()), false);
            return;
        }
        if (TextMatcher.wordCount(c) <= 4 && TextMatcher.contains(c, THANKS)) {
            endConversationWith(thanks.next(tamil()));
            return;
        }
        if (TextMatcher.contains(c, WIFI)) {
            launchAndEnd(DeviceControlHelper.openWifiSettings(context),
                    t("வைஃபை அமைப்பைத் திறக்கிறேன்.", "Here are your Wi-Fi settings."));
            return;
        }
        if (TextMatcher.contains(c, BLUETOOTH)) {
            launchAndEnd(DeviceControlHelper.openBluetoothSettings(context),
                    t("ப்ளூடூத் அமைப்பைத் திறக்கிறேன்.", "Here are your Bluetooth settings."));
            return;
        }
        if (TextMatcher.contains(c, MOBILE_DATA)) {
            launchAndEnd(DeviceControlHelper.openMobileDataSettings(context),
                    t("மொபைல் டேட்டா அமைப்பைத் திறக்கிறேன்.", "Here are your mobile data settings."));
            return;
        }
        if (TextMatcher.contains(c, VOLUME_UP)) {
            DeviceControlHelper.setVolume(context, AudioManager.ADJUST_RAISE);
            reply(t("சத்தத்தைக் கூட்டினேன்.", "Turned it up."));
            return;
        }
        if (TextMatcher.contains(c, VOLUME_DOWN)) {
            DeviceControlHelper.setVolume(context, AudioManager.ADJUST_LOWER);
            reply(t("சத்தத்தைக் குறைத்தேன்.", "Turned it down."));
            return;
        }
        if (TextMatcher.contains(c, MUTE)) {
            DeviceControlHelper.setVolume(context, AudioManager.ADJUST_MUTE);
            reply(t("சத்தத்தை நிறுத்தினேன். மீண்டும் வேண்டுமானால் \"சத்தம் கூட்டு\" என்று சொல்லுங்கள்.",
                    "Muted. Say volume up when you want it back."), false);
            return;
        }
        if (TextMatcher.contains(c, BATTERY)) { battery(); return; }
        if (TextMatcher.contains(c, TIME) || c.matches("^(?:the )?time(?: now)?$")) { tellTime(); return; }
        if (TextMatcher.contains(c, DATE) || c.matches("^(?:the |today's |todays )?date$")) { tellDate(); return; }
        if (TextMatcher.contains(c, EMAIL)) {
            if (TextMatcher.contains(c, OPEN) && TextMatcher.wordCount(c) <= 3) {
                openEmail(c);
            } else {
                EmailFlow.start(this, c);
            }
            return;
        }

        Matcher domain = DOMAIN.matcher(c);
        if (!question && domain.find() && (TextMatcher.contains(c, WEBSITE) || TextMatcher.contains(c, OPEN)
                || TextMatcher.wordCount(c) <= 2)) {
            String url = domain.group();
            launchAndEnd(DeviceControlHelper.browseUrl(context, url),
                    t("திறக்கிறேன்: ", "Opening ") + url);
            return;
        }
        if (FeatureRegistry.dispatch(this, c, false)) return;
        if (!question && TextMatcher.contains(c, OPEN)
                && TextMatcher.wordCount(extractTarget(c, OPEN, APP_FILLERS)) <= 4) {
            openApp(c);
            return;
        }

        if (TextMatcher.contains(c, HELP) && TextMatcher.wordCount(c) <= 6) { help(); return; }
        if (TextMatcher.contains(c, GREETING) && TextMatcher.wordCount(c) <= 3) {
            SmallTalk.greet(this, this::processCommand);
            return;
        }

        if (TextMatcher.contains(c, SEARCH)) {
            String query = TextMatcher.after(c, SEARCH);
            if (query.isEmpty()) query = TextMatcher.before(c, SEARCH);
            if (query.isEmpty()) {
                askFor(t("எதைத் தேட வேண்டும்?", "Sure. What should I look up?"), reply -> {
                    if (isCancel(reply)) { reply(cancelled.next(tamil()), false); return true; }
                    String q = QueryRewriter.clean(reply);
                    if (q.isEmpty()) return false;
                    askWeb(q, q);
                    return true;
                });
                return;
            }
            askWeb(query, query);
            return;
        }

        // Batch 12 (decision 16.1): every sentence that falls this far is kept in the misses list (scrubbed, never a secret,
        // backup-excluded) with its 3 nearest intents, for "what did you not understand" and "teach this".
        recordMiss(followedUp ? c : original, c);

        // Nothing recognised it: match it against the known commands (a close read-only match runs, anything else asks "Did you mean ...?").
        String webQuery = com.example.voiceassistant.features.understand.SmartWordAnalyzer.scrapForWeb(QueryRewriter.clean(original));
        if (!followedUp && com.example.voiceassistant.features.understand.Understand.fallback(this, c,
                x -> convState.withSource(ConversationState.Source.DID_YOU_MEAN, () -> route(x)),
                () -> askWeb(original, webQuery))) return;

        // Batch 12 (decision 16.2): a command-shaped sentence (not a question) gets "I didn't get that ..." / "I can't do that, but I can ...
        // say: ..." instead of a nonsense web answer. Questions still go to the web as before.
        if (!followedUp && !com.example.voiceassistant.features.understand.Understand.QUESTION_SHAPED.matcher(c).find()) {
            Flight.outcome(FlightRecord.WEB_NONE);
            java.util.List<String> near = com.example.voiceassistant.features.understand.UnderstandData.nearest(c, 3);
            reply(com.example.voiceassistant.features.datareview.MissText.afterMiss(near, tamil()), false);
            return;
        }

        // A resolved follow-up ("and the next day" -> "what is the weather on 6 november") is asked as resolved.
        if (followedUp) askWeb(c, c);
        else askWeb(original, webQuery);
    }

    /** Batch 12 (decision 16.1): the misses list, written off the main thread; never throws. */
    private void recordMiss(String spoken, String routed) {
        try {
            final Context ctx = context;
            final java.util.List<String> near = com.example.voiceassistant.features.understand.UnderstandData.nearest(routed, 3);
            final long now = JarvisClock.millis();
            new Thread(() -> com.example.voiceassistant.features.datareview.MissLog.record(ctx, spoken, near, now), "miss-log").start();
        } catch (RuntimeException e) {
            Log.w(TAG, "miss log failed: " + Redactor.error(e));
        }
    }

    private static boolean isTranslationRequest(String c) {
        try {
            return com.example.voiceassistant.features.language.LanguageCommands.parse(c) != null;
        } catch (RuntimeException e) {
            Log.e(TAG, "LanguageCommands.parse failed", e);
            return false;
        }
    }

    // ------------------------------------------------------------------ calls & messages

    private void handleCall(String c) {
        // BUG-28: "call the police" is an emergency number, asked before dialling, not a contact called "police".
        String emergency = CallTarget.emergencyNumber(c);
        if (emergency != null) {
            confirmThen(t(emergency + " எண்ணை அழைக்கட்டுமா?", "Call " + CallTarget.emergencyName(emergency) + " on " + spellNumber(emergency) + "?"),
                    permit -> placeCall(emergency, emergency, permit));
            return;
        }
        String target = extractTarget(c, CALL, CALL_FILLERS);
        Matcher digits = DIGITS.matcher(c);
        if (digits.find()) {
            String number = digits.group().replaceAll("[\\s-]", "");
            confirmThen(t(number + " எண்ணை அழைக்கட்டுமா?", "Call " + spellNumber(number) + "?"),
                    permit -> placeCall(number, number, permit));
            return;
        }
        if (target.isEmpty()) {
            askFor(t("யாரை அழைக்க வேண்டும்?", "Who should I call?"), reply -> {
                if (isCancel(reply)) { reply(cancelled.next(tamil()), false); return true; }
                if (isNewRequest(reply)) return false;
                handleCallTo(reply);
                return true;
            });
            return;
        }
        handleCallTo(target);
    }

    /** An answer to "Who should I call?"-style questions that is really a new request ("what's the time"). */
    private boolean isNewRequest(String reply) {
        String c = commandText(reply);
        return isQuestion(c) || isSpecificCommand(c);
    }

    private void handleCallTo(String name) {
        if (!ContactHelper.hasPermission(context)) {
            reply(t("உங்கள் தொடர்புகளைப் பார்க்க எனக்கு அனுமதி இல்லை. Jarvis அமைப்புகளில் Extra permissions அழுத்தி Contacts அனுமதியைக் கொடுங்கள்.",
                    "I can't see your contacts yet. In Jarvis Settings, tap Extra permissions and allow Contacts, then ask me again."), false);
            return;
        }
        resolveContact(name, contact -> confirmThen(
                t(contact.getName() + " அவர்களை அழைக்கட்டுமா?", "Call " + contact.getName() + "?"),
                permit -> placeCall(contact.getPhoneNumber(), contact.getName(), permit)));
    }

    private void placeCall(String number, String displayName, ConversationState.Permit permit) {
        boolean canCall = ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE)
                == PackageManager.PERMISSION_GRANTED;
        Intent intent = new Intent(canCall ? Intent.ACTION_CALL : Intent.ACTION_DIAL,
                Uri.parse("tel:" + Uri.encode(number)));
        // Speak first: once the call starts the audio route belongs to the dialer.
        replyAndEnd(t("அழைக்கிறேன்: " + displayName, "Calling " + displayName), () -> {
            // Decision 6: the yes is spent here; "stop", a lock or a new request since then cancelled it.
            if (permit == null || !permit.use()) {
                Log.i(TAG, "Call not placed: the yes was revoked");
                return;
            }
            convState.clear(ConversationState.Reason.CALL);
            if (!startActivity(intent)) {
                reply(t("மன்னிக்கவும், அழைப்பைத் தொடங்க முடியவில்லை. டயலரில் நீங்களே அழைக்கலாம்.",
                        "Sorry, I couldn't start the call. You can dial it from the phone app."), false);
            }
        });
    }

    private void handleMessage(String c) {
        // "send a whatsapp to priya saying hi": the app name stands where "message" would.
        Pattern keyword = TextMatcher.contains(c, MESSAGE) ? MESSAGE : CHAT_APPS;
        String afterKeyword = TextMatcher.after(c, keyword);
        String name;
        String body = null;
        Matcher sep = MESSAGE_BODY.matcher(" " + afterKeyword + " ");
        if (sep.find()) {
            String padded = " " + afterKeyword + " ";
            name = TextMatcher.stripWords(padded.substring(0, sep.start()), MESSAGE_FILLERS);
            body = padded.substring(sep.end()).trim();
        } else {
            name = extractTarget(c, keyword, MESSAGE_FILLERS);
        }
        if (name.isEmpty()) {
            askFor(t("யாருக்கு செய்தி அனுப்ப வேண்டும்?", "Who's the message for?"), reply -> {
                if (isCancel(reply)) { reply(cancelled.next(tamil()), false); return true; }
                if (isNewRequest(reply)) return false;
                composeMessageTo(reply, null);
                return true;
            });
            return;
        }
        if (body == null) {
            // "message ravi I'm running late": try the longest leading words that match a contact.
            String[] words = name.split(" ");
            for (int k = Math.min(3, words.length - 1); k >= 1; k--) {
                String candidate = String.join(" ", java.util.Arrays.copyOfRange(words, 0, k));
                if (ContactHelper.findContactByName(context, candidate) != null) {
                    body = String.join(" ", java.util.Arrays.copyOfRange(words, k, words.length));
                    name = candidate;
                    break;
                }
            }
        }
        composeMessageTo(name, body);
    }

    private void composeMessageTo(String name, String body) {
        if (!ContactHelper.hasPermission(context)) {
            reply(t("உங்கள் தொடர்புகளைப் பார்க்க எனக்கு அனுமதி இல்லை. Jarvis அமைப்புகளில் Extra permissions அழுத்தி Contacts அனுமதியைக் கொடுங்கள்.",
                    "I can't see your contacts yet. In Jarvis Settings, tap Extra permissions and allow Contacts, then ask me again."), false);
            return;
        }
        String command = TextMatcher.normalize(lastOriginal);
        resolveContact(name, contact -> MessageFlow.start(this, contact, body, MessageFlow.appNamedIn(this, command)));
    }

    /** The app named in "read my WhatsApp notifications" etc., or null for all apps. */
    /** "text messages", "SMS", "in the Messages app": the SMS app itself, not messages in general. */
    private static final Pattern SMS_APP = Pattern.compile(
            "\\b(?:text messages?|texts|sms|messages app|(?:in|on|from) (?:the |my )?messages(?: app)?$)");

    private static final Pattern TEXTS_CHECK = Pattern.compile(
            "(?i)\\b(?:any|new|unread|check|read|do i have|have i got|got)\\b.*\\b(?:text messages?|texts|sms)\\b");

    /** "any new text messages", "check my texts", "any new sms": asks what has arrived, not to send one. */
    static boolean checksTexts(String c) {
        return c != null && TEXTS_CHECK.matcher(c).find();
    }

    private static final Pattern BARE_TIME_LEFT = Pattern.compile(
            "(?i)^(?:how much|how long)(?: more)?(?: time)?(?: is| are)? (?:left|remaining|to go)$");

    /** "how much time is left" with no "timer" in it: only meant for the timer while one is running. */
    static boolean asksTimeLeft(String c) {
        return c != null && BARE_TIME_LEFT.matcher(c.trim().replaceAll("[?.!]+$", "")).matches();
    }

    /** The app a notification request names; null for all of them ("any unread messages" is every chat app). */
    static String appNamedIn(String c) {
        String[] apps = {"whatsapp", "instagram", "telegram", "teams", "gmail", "outlook", "facebook", "signal",
                "youtube", "linkedin", "twitter"};
        for (String a : apps) if (c.contains(a)) return a;
        return SMS_APP.matcher(c).find() ? "messages" : null;
    }

    /** "speak in Tamil", "speak slower", "change your voice", ... */
    private boolean handleLanguageAndVoice(String c) {
        if (TextMatcher.contains(c, LANG_TAMIL)) {
            ConfigManager.chooseTamilReplies(context, true); // batch 17: a spoken switch is always the owner's choice
            replyTamil = true;
            reply("சரி, இனி தமிழில் பேசுகிறேன்.", false);
            return true;
        }
        if (TextMatcher.contains(c, LANG_ENGLISH)) {
            ConfigManager.chooseTamilReplies(context, false);
            replyTamil = false;
            reply("Sure, I'll speak in English from now on.", false);
            return true;
        }
        if (isResetSpeed(c)) {
            ConfigManager.setTtsRate(context, 1f);
            ConfigManager.setTtsPitch(context, 1f);
            // Batch 17: "talk normally" also ends quiet or chatty (unchanged reply when the talk level was already normal).
            boolean talkReset = com.example.voiceassistant.features.talklevel.TalkLevels.get(context)
                    != com.example.voiceassistant.features.talklevel.TalkLevel.NORMAL;
            if (talkReset) com.example.voiceassistant.features.talklevel.TalkLevels.set(context,
                    com.example.voiceassistant.features.talklevel.TalkLevel.NORMAL);
            reply(talkReset ? t("சரி, என் வழக்கமான வேகத்திலும் வழக்கம் போலவும் பேசுகிறேன்.", "Okay, back to my normal speed and my usual way of talking.")
                    : t("சரி, என் வழக்கமான வேகத்தில் பேசுகிறேன்.", "Okay, back to my normal speed."), false);
            return true;
        }
        if (TextMatcher.contains(c, SLOWER) || TextMatcher.contains(c, FASTER)) {
            changeSpeed(TextMatcher.contains(c, SLOWER) ? -1 : 1);
            return true;
        }
        if (TextMatcher.contains(c, HIGHER) || TextMatcher.contains(c, LOWER)) {
            changePitch(TextMatcher.contains(c, LOWER) ? -1 : 1);
            return true;
        }
        if (TextMatcher.contains(c, RESET_VOICE)) {
            ConfigManager.setTtsPitch(context, 1f);
            ConfigManager.setTtsRate(context, 1f);
            ConfigManager.setTtsVoice(context, "");
            com.example.voiceassistant.features.voicetone.VoiceTones.reset(context); // batch 14d: also the tone preset
            reply(t("என் வழக்கமான குரலுக்கு மாறிவிட்டேன்.", "Back to my normal voice."), false);
            return true;
        }
        if (TextMatcher.contains(c, CHANGE_VOICE)) {
            String next = nextVoice();
            reply(next != null ? t("இது புதிய குரல். பிடித்திருக்கிறதா?", "Here's a different voice. Do you like it?")
                    : t("இந்த மொழிக்கு வேறு குரல்கள் இல்லை. போனின் Text-to-speech அமைப்பில் புதிய குரல்களைச் சேர்க்கலாம்.",
                    "There's no other voice installed for this language. You can add more in your phone's text-to-speech settings."), false);
            return true;
        }
        return false;
    }

    /** "speak normally", "normal speed", "reset your speed". */
    static boolean isResetSpeed(String c) {
        return c != null && TextMatcher.contains(c, RESET_SPEED);
    }

    private static final Pattern SLOWER_ANSWER = Pattern.compile("\\b(?:slower|slow|slowly)\\b|மெதுவாக|மெதுவா");
    private static final Pattern FASTER_ANSWER = Pattern.compile("\\b(?:faster|fast|quicker|quick|quickly)\\b|வேகமாக|வேகமா");
    private static final Pattern LOWER_ANSWER = Pattern.compile("\\b(?:lower|deeper)\\b");
    private static final Pattern HIGHER_ANSWER = Pattern.compile("\\b(?:higher)\\b");

    /** A short answer to "Is this speed better?" asking for another step: -1 slower, 1 faster, 0 neither. */
    static int speedAnswer(String reply) {
        if (reply == null) return 0;
        // "too fast" asks for slower, "too slow" for faster.
        String r = reply.toLowerCase(Locale.ROOT).replaceAll("\\btoo (?:fast|quick)\\b", "slower").replaceAll("\\btoo slow\\b", "faster");
        return stepAnswer(r, SLOWER_ANSWER, FASTER_ANSWER);
    }

    /** The same for "Is this pitch better?": -1 lower, 1 higher, 0 neither. */
    static int pitchAnswer(String reply) {
        if (reply == null) return 0;
        String r = reply.toLowerCase(Locale.ROOT).replaceAll("\\btoo high\\b", "lower").replaceAll("\\btoo (?:low|deep)\\b", "higher");
        return stepAnswer(r, LOWER_ANSWER, HIGHER_ANSWER);
    }

    private static int stepAnswer(String r, Pattern down, Pattern up) {
        if (TextMatcher.wordCount(r) > 5) return 0;
        return down.matcher(r).find() ? -1 : up.matcher(r).find() ? 1 : 0;
    }

    /** One step slower (-1) or faster (1), then "Is this speed better?" in the new speed. */
    private void changeSpeed(int direction) {
        float before = ConfigManager.getTtsRate(context);
        ConfigManager.setTtsRate(context, before + direction * 0.15f);
        keepOrUndo(t("இந்த வேகம் சரியா?", "Is this speed better?"), () -> ConfigManager.setTtsRate(context, before),
                reply -> {
                    int again = speedAnswer(reply);
                    if (again != 0) changeSpeed(again);
                    return again != 0;
                });
    }

    private void changePitch(int direction) {
        float before = ConfigManager.getTtsPitch(context);
        ConfigManager.setTtsPitch(context, before + direction * 0.15f);
        keepOrUndo(t("இந்தக் குரல் சரியா?", "Is this pitch better?"), () -> ConfigManager.setTtsPitch(context, before),
                reply -> {
                    int again = pitchAnswer(reply);
                    if (again != 0) changePitch(again);
                    return again != 0;
                });
    }

    /**
     * A voice setting was just changed and is heard in this very question: yes keeps it, no puts
     * the old one back, and "slower" / "too fast" ({@code another}) changes it once more and asks again.
     */
    private void keepOrUndo(String question, Runnable undo, java.util.function.Predicate<String> another) {
        askFor(question, reply -> {
            if (another.test(reply)) return true;
            if (isNo(reply) || isCancel(reply)) {
                undo.run();
                reply(t("சரி, பழையபடி மாற்றிவிட்டேன். மெதுவாக அல்லது வேகமாக என்று சொன்னால் மாற்றுகிறேன்.",
                        "Okay, I've changed it back. Say slower or faster any time."), false);
                return true;
            }
            if (isYes(reply)) {
                reply(t("சரி, இப்படியே வைத்துக்கொள்கிறேன்.", "Great, I'll keep it like this."), false);
                return true;
            }
            return false;
        });
    }

    /** Switches to the next installed voice for the reply language; null when there's no other. */
    private String nextVoice() {
        if (!ttsReady) return null;
        Locale want = tamil() ? TAMIL : new Locale("en", "IN");
        List<Voice> voices = new ArrayList<>();
        try {
            for (Voice v : tts.getVoices()) {
                if (v.getLocale().getLanguage().equals(want.getLanguage()) && !v.isNetworkConnectionRequired()) voices.add(v);
            }
        } catch (RuntimeException e) {
            return null;
        }
        if (voices.size() < 2) return null;
        voices.sort((a, b) -> a.getName().compareTo(b.getName()));
        String current = ConfigManager.getTtsVoice(context);
        int idx = 0;
        for (int i = 0; i < voices.size(); i++) if (voices.get(i).getName().equals(current)) idx = i + 1;
        String name = voices.get(idx % voices.size()).getName();
        ConfigManager.setTtsVoice(context, name);
        return name;
    }

    /** Greets (once per morning/afternoon/evening) and offers notifications, news or the calendar. */
    public void startConversation() {
        replyTamil = ConfigManager.isTamilReplies(context);
        GreetingFlow.start(this, this::processCommand);
    }

    /** Runs a voice flow started by something other than the user (an incoming call). */
    public void converse(java.util.function.Consumer<Conversation> flow) {
        replyTamil = ConfigManager.isTamilReplies(context);
        flow.accept(this);
    }

    /** A new message arrived while the assistant was idle: offer to read it. */
    public void offerNotification(NotificationReaderService.Item item) {
        replyTamil = ConfigManager.isTamilReplies(context);
        String from = item.title.isEmpty() ? "" : t(" " + item.title + " அனுப்பியது", " from " + item.title);
        askFor(t("புதிய " + item.appName + " செய்தி" + from + ". படிக்கட்டுமா?",
                "New " + item.appName + " message" + from + ". Shall I read it?"), reply -> {
            if (isYes(reply)) {
                NotificationFlow.readSingle(this, item);
            } else if (isNo(reply)) {
                speak(t("சரி, பிறகு பார்க்கலாம்.", "Okay, it can wait."), false, null);
            } else {
                return false;
            }
            return true;
        }, ConversationState.Spec.offer("offer.notification"));
    }

    private interface ContactAction {
        void run(Contact contact);
    }

    /** Finds the contact, asking the user to choose when several names match about equally well. */
    private void resolveContact(String spokenName, ContactAction action) {
        resolveContact(spokenName, action, true);
    }

    /** @param retry when the name isn't found, ask for it once more (it was probably misheard) */
    private void resolveContact(String spokenName, ContactAction action, boolean retry) {
        // A nickname ("Amma", "my wife") set by voice stands for a saved contact.
        String aliased = ContactAliases.resolve(context, spokenName);
        if (aliased != null) spokenName = aliased;
        List<Contact> matches = ContactHelper.findMatches(context, spokenName, ConfigManager.getMinSimilarity(context));
        if (matches.isEmpty()) {
            if (!retry) {
                reply(t(spokenName + " உங்கள் தொடர்புகளில் இல்லை. தொடர்புகளில் சேமித்த பெயரையே சொல்லிப் பாருங்கள்.",
                        "I still can't find " + spokenName + " in your contacts. Try the name exactly as it's saved."), false);
                return;
            }
            askFor(t(spokenName + " என்ற பெயர் தொடர்புகளில் இல்லை. யாரைச் சொன்னீர்கள்?",
                    "I couldn't find " + spokenName + " in your contacts. Who did you mean?"), reply -> {
                if (isCancel(reply)) { reply(cancelled.next(tamil()), false); return true; }
                if (isNewRequest(reply)) return false;
                resolveContact(reply, action, false);
                return true;
            });
            return;
        }
        // A11: a duplicated name, or several names starting with the spoken first name, asks once with a hint.
        com.example.voiceassistant.features.comms.ContactPicker.Decision decision =
                com.example.voiceassistant.features.comms.ContactPicker.decide(spokenName, matches,
                        com.example.voiceassistant.features.comms.PickerMemory.recallNumber(context, spokenName));
        if (decision.one != null) {
            action.run(decision.one);
            return;
        }
        List<Contact> options = decision.options;
        final String pickName = spokenName;
        askFor(com.example.voiceassistant.features.comms.ContactPicker.question(pickName, options, tamil()), reply -> {
            if (com.example.voiceassistant.features.comms.ContactPicker.either(reply)) {
                reply(t("இரண்டு பேரில் ஒருவரை மட்டும் சொல்லுங்கள்; யாரையும் தேர்ந்தெடுக்கவில்லை.",
                        "Say which one of them; I haven't picked anyone."), false);
                return true;
            }
            Contact chosen = pickOption(reply, options);
            if (chosen == null) {
                if (isCancel(reply) || TextMatcher.contains(reply, NO)) {
                    reply(cancelled.next(tamil()), false);
                    return true;
                }
                return false;
            }
            com.example.voiceassistant.features.comms.PickerMemory.remember(context, pickName, chosen);
            action.run(chosen);
            return true;
        });
    }

    /**
     * Which of the offered contacts the answer names: "the second one", "number two", "the last one", a name, or the
     * last four digits; a misheard name still matches fuzzily, as it always did.
     */
    static Contact pickOption(String reply, List<Contact> options) {
        Contact picked = com.example.voiceassistant.features.comms.ContactPicker.pick(reply, options);
        if (picked != null) return picked;
        String key = TamilTransliterator.phoneticKey(ContactHelper.cleanContactName(reply));
        Contact best = null;
        float bestScore = 0.6f;
        for (Contact option : options) {
            float score = ContactHelper.score(reply, key, option.getName());
            if (score > bestScore) {
                bestScore = score;
                best = option;
            }
        }
        return best;
    }

    // ------------------------------------------------------------------ reminders, alarms, notes

    /** Day words to drop from a reminder's title ("tomorrow", "on Friday", "on 18 December"). */
    private static final Pattern REMINDER_DAY = Pattern.compile("(?i)\\b(?:on |this |next |coming )?(?:day after tomorrow|"
            + "tomorrow|today|tonight|(?:mon|tues|wednes|thurs|fri|satur|sun)day|"
            + "\\d{1,2}(?:st|nd|rd|th)? (?:of )?(?:jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*|"
            + "(?:jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]* \\d{1,2}(?:st|nd|rd|th)?)\\b|நாளை மறுநாள்|நாளை|இன்று");

    /**
     * "Back up my data": review S2 (2026-12-02) made every backup password-encrypted. A password must never be spoken
     * aloud, so Jarvis opens Settings with the password dialog up; the file goes to Downloads from there.
     */
    private void backUp() {
        Intent i = new Intent(context, com.example.voiceassistant.activities.SettingsActivity.class)
                .putExtra(com.example.voiceassistant.activities.SettingsActivity.EXTRA_ASK_BACKUP, true);
        if (!startActivity(i)) {
            reply(t("மன்னிக்கவும், அமைப்புகளைத் திறக்க முடியவில்லை.", "Sorry, I couldn't open Settings for the backup."));
            return;
        }
        reply(t("பேக்கப் கடவுச்சொல்லுடன் பாதுகாக்கப்படும். திரையில் ஒரு கடவுச்சொல்லை டைப் செய்யுங்கள், சொல்ல வேண்டாம்.",
                "Backups are locked with a password now. Type one on the screen; don't say it aloud."));
    }

    private void handleReminder(String c) {
        String task = TextMatcher.after(c, REMINDER);
        if (task.isEmpty()) task = TextMatcher.before(c, REMINDER);
        task = REMINDER_DAY.matcher(TimeParser.stripTimePhrases(task)).replaceAll(" ").replaceAll("\\s+", " ").trim()
                .replaceAll("^(?:me\\s+)?(?:to|that|about|of)\\s+", "")
                .replaceAll("\\s+(?:to|that|on|at)$", "").trim();
        // "remind me something tomorrow": no real task yet.
        if (task.matches("(?i)(?:me|something|anything|it|this|that|some thing|a thing)?")) task = "";
        long now = System.currentTimeMillis();
        long day = DateParser.parseDay(c, now);
        // A named day ("tomorrow at 7", "on friday at 5") counts: the time alone would mean today.
        // A bare hour is the next one coming ("at 7" said at 2 PM is 7 PM); a past time moves on a day.
        long at = day >= 0 ? TimeParser.resolveOnDay(day, c, now) : TimeParser.resolveTriggerMillis(c, now);
        if (day >= 0 && at < 0) at = -2;
        final long when = at;
        if (task.isEmpty()) {
            askFor(t("எதைப் பற்றி நினைவூட்ட வேண்டும்?", "Sure. What should I remind you about?"), reply -> {
                if (isCancel(reply)) { reply(cancelled.next(tamil()), false); return true; }
                String what = spokenText(reply).replaceAll("(?i)^(?:to|that|about)\\s+", "").trim();
                if (what.isEmpty()) return false;
                reminderTime(what, when, day);
                return true;
            });
            return;
        }
        reminderTime(task, when, day);
    }

    /** Dictated text as spoken (Tamil stays Tamil). */
    private String spokenText(String translated) {
        return lastOriginal == null || lastOriginal.isEmpty() ? translated : lastOriginal;
    }

    /** @param at the time, -2 when only the day is known, -1 when neither is */
    private void reminderTime(String title, long at, long day) {
        if (at >= 0) {
            scheduleReminder(title, at);
            return;
        }
        String question = at == -2
                ? t(describeDay(day) + " எத்தனை மணிக்கு நினைவூட்ட வேண்டும்?", "What time " + describeDay(day) + "?")
                : t("எப்போது நினைவூட்ட வேண்டும்?", "When should I remind you?");
        askFor(question, new Conversation.Reply() {
            private boolean askedAgain;

            @Override
            public boolean handle(String reply) {
                if (isCancel(reply) || isNo(reply)) {
                    reply(cancelled.next(tamil()), false);
                    return true;
                }
                long now = System.currentTimeMillis();
                long replyDay = DateParser.parseDay(reply, now);
                // "7" alone answers "What time?": read it as "at 7".
                String spoken = reply.trim().matches("\\d{1,2}(?:[:.]\\d{2})?") ? "at " + reply.trim() : reply;
                long useDay = replyDay >= 0 ? replyDay : day;
                long when = useDay >= 0 ? TimeParser.resolveOnDay(useDay, spoken, now) : TimeParser.resolveTriggerMillis(spoken, now);
                if (when > now) {
                    scheduleReminder(title, when);
                    return true;
                }
                if (isNewRequest(reply) && !reply.matches(".*\\d.*")) return false;
                if (!askedAgain) {
                    askedAgain = true;
                    askFor(t("நேரம் புரியவில்லை. உதாரணமாக, மாலை 6 மணிக்கு அல்லது 20 நிமிடத்தில் என்று சொல்லுங்கள்.",
                            "Sorry, I didn't catch the time. You can say something like 6 pm, or in 20 minutes."), this);
                } else {
                    reply(t("மன்னிக்கவும், நேரம் புரியவில்லை. மீண்டும் நினைவூட்டல் கேளுங்கள்.",
                            "Sorry, I still didn't get the time. Just ask me for the reminder again."), false);
                }
                return true;
            }
        });
    }

    private void scheduleReminder(String title, long at) {
        ReminderScheduler.schedule(context, title, at);
        String when = describeTime(at);
        // "remind me to call amma" -> "to call amma"; "remind me about the meeting" -> "about the meeting".
        String what = title.matches("(?i)^(?:about|of|that)\\b.*") ? title : "to " + title;
        reply(t(when + " " + title + " என்று நினைவூட்டுகிறேன்.", "Done. I'll remind you " + what + " " + when + "."));
    }

    /** Calendar days from one moment to another (local time): 1 from Dec 31 to Jan 1, in leap years too. */
    static int daysBetween(long fromMillis, long toMillis) {
        java.time.ZoneId zone = java.time.ZoneId.systemDefault();
        java.time.LocalDate from = java.time.Instant.ofEpochMilli(fromMillis).atZone(zone).toLocalDate();
        java.time.LocalDate to = java.time.Instant.ofEpochMilli(toMillis).atZone(zone).toLocalDate();
        return (int) java.time.temporal.ChronoUnit.DAYS.between(from, to);
    }

    /** "today", "tomorrow", "on Friday" (within the week) or "on Friday 18 December". */
    private String describeDay(long millis) {
        int diff = daysBetween(System.currentTimeMillis(), millis);
        if (diff == 0) return t("இன்று", "today");
        if (diff == 1) return t("நாளை", "tomorrow");
        String pattern = diff > 1 && diff < 7 ? "EEEE" : "EEEE d MMMM";
        return (tamil() ? "" : "on ") + new SimpleDateFormat(pattern,
                tamil() ? new Locale("ta", "IN") : Locale.ENGLISH).format(new Date(millis));
    }

    private String describeTime(long millis) {
        String time = new SimpleDateFormat("h:mm a", Locale.ENGLISH).format(new Date(millis));
        String day = describeDay(millis);
        if (tamil()) return (day.equals("இன்று") ? "" : day + " ") + time + " மணிக்கு";
        return (day.equals("today") ? "" : day + " ") + "at " + time;
    }

    private void handleTimer(String c) {
        long seconds = TimeParser.parseDurationSeconds(c);
        if (seconds <= 0 && managesTimer(c)) {
            // A timer Jarvis started itself: it knows how long is left, and can stop it once it rings.
            android.content.SharedPreferences timer = context.getSharedPreferences(TIMER_PREFS, Context.MODE_PRIVATE);
            long end = timer.getLong("end", 0);
            long left = (end - System.currentTimeMillis()) / 1000;
            boolean cancel = cancelsTimer(c);
            if (left > 0 && !cancel) {
                reply(t("உங்கள் டைமரில் இன்னும் " + describeDuration(left) + " உள்ளது.",
                        "About " + describeDuration(left) + " left on the timer I set."));
                return;
            }
            if (left > 0) {
                launchAndEnd(DeviceControlHelper.showTimers(context),
                        t("டைமரில் இன்னும் " + describeDuration(left) + " உள்ளது. ஓடும் டைமரை என்னால் நிறுத்த முடியாது; டைமர்களைத் திறந்துள்ளேன், அங்கே Cancel அழுத்துங்கள்.",
                                "Your timer has " + describeDuration(left) + " left. Android doesn't let me stop a running timer, "
                                        + "so I've opened your timers. Tap cancel there."));
                return;
            }
            if (cancel && end > 0 && left > -30 * 60 && DeviceControlHelper.dismissTimer(context)) {
                timer.edit().clear().apply();
                replyAndEnd(t("சரி, டைமரை நிறுத்திவிட்டேன்.", "Okay, I've stopped the timer."), null);
                return;
            }
            // Android lets apps start timers but not stop or read them: show the clock app's timers.
            launchAndEnd(DeviceControlHelper.showTimers(context),
                    t("உங்கள் டைமர்களைத் திறக்கிறேன். அங்கே நிறுத்தலாம்.", "Here are your timers. You can stop or check them there."));
            return;
        }
        if (seconds <= 0) {
            askFor(t("எத்தனை நிமிடத்துக்கு டைமர் வைக்கட்டும்?", "Sure. For how long?"), reply -> {
                if (isCancel(reply)) { reply(cancelled.next(tamil()), false); return true; }
                // "10" alone answers "For how long?": minutes.
                String spoken = reply.trim().matches("\\d{1,3}") ? reply.trim() + " minutes" : reply;
                long s = TimeParser.parseDurationSeconds(spoken);
                if (s > 0) { startTimer(s); return true; }
                if (isNewRequest(reply)) return false;
                reply(t("நேரம் புரியவில்லை. உதாரணமாக, 10 நிமிடம் டைமர் என்று சொல்லுங்கள்.",
                        "Sorry, I didn't catch how long. Try saying: set a timer for 10 minutes."), false);
                return true;
            });
            return;
        }
        startTimer(seconds);
    }

    /** "cancel the timer", "how much time is left on my timer": the running timer, not a new one. */
    static boolean managesTimer(String c) {
        return TextMatcher.contains(c, TIMER) && TIMER_MANAGE.matcher(c).find();
    }

    /** "cancel the timer", "stop my timer" (not "how much time is left"). */
    static boolean cancelsTimer(String c) {
        return managesTimer(c) && TIMER_CANCEL.matcher(c).find();
    }

    /** "cancel my 6 am alarm", "turn off the alarm", "delete the alarm": takes one away, never sets one. */
    static boolean cancelsAlarm(String c) {
        return c != null && ALARM_CANCEL.matcher(c).find();
    }

    private void startTimer(long seconds) {
        boolean ok = DeviceControlHelper.setTimer(context, seconds, t("டைமர்", "Timer"));
        if (ok) {
            context.getSharedPreferences(TIMER_PREFS, Context.MODE_PRIVATE).edit()
                    .putLong("end", System.currentTimeMillis() + seconds * 1000).apply();
        }
        String duration = describeDuration(seconds);
        reply(ok ? t(duration + " டைமர் தொடங்கிவிட்டது.", "Timer set for " + duration + ". I'll let the clock ring when it's done.")
                : t("இந்த போனில் டைமர் வைக்கக்கூடிய கடிகார ஆப் இல்லை.", "Sorry, there's no clock app on this phone that can set timers."));
    }

    private String describeDuration(long seconds) {
        long h = seconds / 3600, m = (seconds % 3600) / 60, s = seconds % 60;
        List<String> parts = new ArrayList<>();
        if (h > 0) parts.add(h + t(" மணி நேரம்", h == 1 ? " hour" : " hours"));
        if (m > 0) parts.add(m + t(" நிமிடம்", m == 1 ? " minute" : " minutes"));
        if (s > 0) parts.add(s + t(" வினாடி", s == 1 ? " second" : " seconds"));
        return String.join(" ", parts);
    }

    private void handleAlarm(String c) {
        int[] time = TimeParser.parseClockTime(c);
        long now = System.currentTimeMillis();
        if (cancelsAlarm(c)) {
            if (time != null && DeviceControlHelper.dismissAlarm(context, time)) {
                Calendar at = Calendar.getInstance();
                at.set(Calendar.HOUR_OF_DAY, time[0]);
                at.set(Calendar.MINUTE, time[1]);
                String formatted = new SimpleDateFormat("h:mm a", Locale.ENGLISH).format(at.getTime());
                launchAndEnd(true, t(formatted + " அலாரத்தை நிறுத்தச் சொல்லிவிட்டேன். கடிகார ஆப்பில் சரிபார்க்கலாம்.",
                        "Okay, I've asked the clock to turn off your " + formatted + " alarm. It's open so you can check."));
            } else {
                launchAndEnd(DeviceControlHelper.dismissAlarm(context, null) || DeviceControlHelper.openAlarmApp(context),
                        t("உங்கள் அலாரங்களைத் திறக்கிறேன். எதை நிறுத்த வேண்டுமோ அங்கே தேர்ந்தெடுங்கள்.",
                                "I haven't set anything. Here are your alarms, so you can pick the one to turn off."));
            }
            return;
        }
        if (time == null) {
            // "wake me up in 30 minutes", "alarm in 2 hours": that clock time.
            long seconds = TimeParser.parseDurationSeconds(c);
            if (seconds > 0 && seconds < 24 * 3600) {
                Calendar in = Calendar.getInstance();
                in.setTimeInMillis(now + seconds * 1000);
                time = new int[]{in.get(Calendar.HOUR_OF_DAY), in.get(Calendar.MINUTE)};
            }
        }
        if (time == null) {
            launchAndEnd(DeviceControlHelper.openAlarmApp(context), t("உங்கள் அலாரங்களைத் திறக்கிறேன்.", "Here are your alarms."));
            return;
        }
        boolean ok = DeviceControlHelper.setAlarm(context, time, t("Jarvis அலாரம்", "Jarvis alarm"));
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(now);
        cal.set(Calendar.HOUR_OF_DAY, time[0]);
        cal.set(Calendar.MINUTE, time[1]);
        cal.set(Calendar.SECOND, 0);
        boolean tomorrow = cal.getTimeInMillis() <= now;
        String formatted = new SimpleDateFormat("h:mm a", Locale.ENGLISH).format(cal.getTime());
        reply(ok ? t((tomorrow ? "நாளை " : "") + formatted + " மணிக்கு அலாரம் வைத்துவிட்டேன்.",
                "Done. Your alarm is set for " + formatted + (tomorrow ? " tomorrow." : "."))
                : t("மன்னிக்கவும், அலாரம் வைக்க முடியவில்லை.", "Sorry, I couldn't set the alarm. Is a clock app installed?"));
    }

    private void addNote(String c) {
        String note = TextMatcher.after(c, NOTE_ADD);
        if (note.isEmpty()) note = TextMatcher.before(c, NOTE_ADD);
        note = note.replaceAll("^(?:that|to)\\s+", "").trim();
        if (note.isEmpty()) {
            askFor(t("என்ன குறித்துக்கொள்ள வேண்டும்?", "Sure. What should I note down?"), reply -> {
                if (isCancel(reply)) { reply(cancelled.next(tamil()), false); return true; }
                saveNote(spokenText(reply));
                return true;
            });
            return;
        }
        saveNote(note);
    }

    private void saveNote(String note) {
        NotesStore.add(context, note);
        reply(t("குறித்துக்கொண்டேன்: " + note, "Got it. I've noted: " + note));
    }

    private void readNotes() {
        List<String> notes = NotesStore.recent(context, 5);
        if (notes.isEmpty()) {
            reply(t("இன்னும் குறிப்புகள் எதுவும் இல்லை. \"குறித்துக்கொள்\" என்று சொல்லி சேர்க்கலாம்.",
                    "You don't have any notes yet. Just say \"note down\" and what to remember."), false);
            return;
        }
        StringBuilder sb = new StringBuilder(t("உங்கள் சமீபத்திய குறிப்புகள். ", "Your latest notes. "));
        for (int i = 0; i < notes.size(); i++) {
            sb.append(i + 1).append(". ").append(notes.get(i)).append(". ");
        }
        reply(sb.toString().trim());
    }

    private void clearNotes() {
        int count = NotesStore.count(context);
        if (count == 0) {
            reply(t("அழிக்க குறிப்புகள் எதுவும் இல்லை.", "There are no notes to delete."));
            return;
        }
        // Destructive, so always confirm regardless of the setting. Only a clear yes deletes.
        askFor(t(count + " குறிப்புகளையும் அழிக்கட்டுமா? திரும்பப் பெற முடியாது.",
                "Delete all " + count + " notes? This can't be undone."), reply -> {
            if (isNo(reply) || isCancel(reply)) {
                reply(t("சரி, அழிக்கவில்லை.", "Okay, I've kept them."));
                return true;
            }
            if (isYes(reply)) {
                NotesStore.clear(context);
                reply(t("எல்லா குறிப்புகளும் அழிக்கப்பட்டன.", "Done. All your notes are deleted."));
                return true;
            }
            return false; // not an answer: nothing is deleted
        });
    }

    // ------------------------------------------------------------------ device & info

    private void torch(boolean on) {
        boolean ok = FlashlightHelper.setFlashlight(context, on);
        if (on) reply(ok ? t("லைட் போட்டுவிட்டேன்.", "Flashlight's on.")
                : t("மன்னிக்கவும், லைட் போட முடியவில்லை. கேமரா வேறு ஆப்பில் திறந்திருக்கலாம்.",
                "Sorry, I couldn't turn on the flashlight. The camera may be in use by another app."));
        else reply(ok ? t("லைட் அணைத்துவிட்டேன்.", "Flashlight's off.") : t("மன்னிக்கவும், லைட் அணைக்க முடியவில்லை.", "Sorry, I couldn't turn off the flashlight."));
    }

    private void battery() {
        BatteryManager bm = (BatteryManager) context.getSystemService(Context.BATTERY_SERVICE);
        if (bm == null) {
            reply(t("பேட்டரி விவரம் கிடைக்கவில்லை.", "Battery information isn't available."));
            return;
        }
        int pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
        boolean charging = bm.isCharging();
        reply(batteryLine(pct, charging, tamil()));
    }

    /** "Battery is at 15 percent. You might want to plug in soon." */
    static String batteryLine(int pct, boolean charging, boolean tamil) {
        if (tamil) {
            return "பேட்டரி " + pct + " சதவீதம்" + (charging ? ", சார்ஜ் ஆகிறது." : ".")
                    + (!charging && pct <= 20 ? " விரைவில் சார்ஜ் போடுங்கள்." : "")
                    + (charging && pct >= 100 ? " முழுதாக சார்ஜ் ஆகிவிட்டது." : "");
        }
        if (charging && pct >= 100) return "Battery is full. You can unplug the charger.";
        return "Battery is at " + pct + " percent" + (charging ? " and charging." : ".")
                + (!charging && pct <= 20 ? " You might want to plug in soon." : "");
    }

    private void tellTime() {
        String time = new SimpleDateFormat("h:mm a", Locale.ENGLISH).format(new Date());
        reply(t("இப்போது நேரம் " + time, "It's " + time + "."));
    }

    private void tellDate() {
        Date now = new Date();
        reply(tamil() ? "இன்று " + new SimpleDateFormat("EEEE, d MMMM yyyy", TAMIL).format(now)
                : "Today is " + new SimpleDateFormat("EEEE, d MMMM yyyy", Locale.ENGLISH).format(now) + ".");
    }

    private void openEmail(String c) {
        String pkg = null;
        if (c.contains("outlook") || c.contains("அவுட்லுக்")) pkg = "com.microsoft.office.outlook";
        else if (c.contains("gmail") || c.contains("ஜிமெயில்")) pkg = "com.google.android.gm";
        launchAndEnd(DeviceControlHelper.openEmail(context, pkg),
                t("மின்னஞ்சல் திறக்கப்படுகிறது.", "Opening your email."));
    }

    private void openApp(String c) {
        String name = extractTarget(c, OPEN, APP_FILLERS);
        if (name.isEmpty()) {
            askFor(t("எந்த ஆப்பை திறக்க வேண்டும்?", "Which app should I open?"), reply -> {
                if (isCancel(reply)) { reply(cancelled.next(tamil()), false); return true; }
                openNamedApp(TextMatcher.stripWords(reply, APP_FILLERS));
                return true;
            });
            return;
        }
        openNamedApp(name);
    }

    private void openNamedApp(String name) {
        String label = AppHelper.openAppByName(context, name);
        if (label != null) {
            replyAndEnd(t(label + " திறக்கப்படுகிறது.", "Opening " + label + "."), null);
        } else {
            reply(t(name + " என்ற ஆப் இந்த போனில் இல்லை.", "I couldn't find an app called " + name + " on your phone."));
        }
    }

    private void help() {
        reply(t("நான் அழைப்பு செய்ய, செய்தி அனுப்ப, ஆப் திறக்க, அலாரம், டைமர், நினைவூட்டல் வைக்க, குறிப்பு எடுக்க, "
                        + "லைட் போட, நேரம், பேட்டரி சொல்ல, மற்றும் உங்கள் கேள்விகளுக்குப் பதில் சொல்ல முடியும். "
                        + "உதாரணமாக, \"மாலை 6 மணிக்கு அம்மாவை அழைக்க நினைவூட்டு\" என்று சொல்லிப் பாருங்கள்.",
                "I can make calls, send messages and emails, open apps, set alarms, timers and reminders, take notes, "
                        + "control the flashlight and volume, tell you the time and battery, and answer your questions. "
                        + "Try something like: remind me to call Amma at 6."), false);
    }

    // ------------------------------------------------------------------ personality

    private boolean handleSmallTalk(String c) {
        int words = TextMatcher.wordCount(c);
        // Who Jarvis is, who the user is, "how are you", "I'm feeling sad".
        if (SmallTalk.handle(this, c, this::processCommand)) return true;
        if (words <= 6 && TextMatcher.contains(c, JOKE)) {
            JokeFlow.start(this);
            return true;
        }
        // R2: "are you listening" is a question about the service, so the survival feature answers it honestly; the
        // cheerful "loud and clear" stays for "are you there" / "you there".
        if (words <= 3 && TextMatcher.contains(c, HEAR_ME)
                && com.example.voiceassistant.features.survival.SurvivalCommand.parse(c) == null) {
            reply(t("ஆம், நன்றாகக் கேட்கிறது. சொல்லுங்கள்.", "Yes, loud and clear. Go ahead."), false);
            return true;
        }
        if (words <= 4 && TextMatcher.contains(c, GOOD_NIGHT)) {
            String name = SmallTalk.name(this);
            endConversationWith(t("இனிய இரவு" + (name.isEmpty() ? "" : ", " + name) + ". நன்றாகத் தூங்குங்கள்.",
                    "Good night" + (name.isEmpty() ? "" : ", " + name) + ". Sleep well."));
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ web answers

    /**
     * Answers a question from free web sources (no API key): maths, weather, news, facts, Wikipedia.
     *
     * @param spoken the words as recognised (maths needs its symbols)
     * @param query  the same request without fillers or politeness; searched in English
     */
    private void askWeb(String spoken, String query) {
        Flight.claim(FlightRecord.WEB, FlightRecord.WEB);
        String calc = Calculator.evaluate(spoken);
        if (calc == null) calc = Calculator.evaluate(query);
        if (calc != null) {
            reply(t("விடை " + calc + ".", "That's " + calc + "."));
            return;
        }
        String offline = AnswerEngine.answerOffline(spoken);
        if (offline == null) offline = AnswerEngine.answerOffline(query);
        if (offline != null) {
            replyInUserLanguage(offline);
            return;
        }
        // Batch 12 (decision 2): the owner's own number or email, a vault label or an SMS's wording stays on the phone: said
        // here, before any source is asked, so no web answer and no "search Google" offer carries it out through the browser.
        if (OutboundGuard.verdictForText(query) != null || OutboundGuard.verdictForText(spoken) != null) {
            Log.i(TAG, "A question held something private; kept on the phone");
            reply(OutboundGuard.keptLine(tamil()));
            return;
        }
        if (!answers.isOnline()) {
            replyOffline();
            return;
        }
        final int gen = generation;
        speakInterim(interims.next(tamil()));
        // If the answer never comes back (it always should, within 14 s), listen again anyway.
        mainHandler.removeCallbacks(progressTimeout);
        mainHandler.postDelayed(progressTimeout, PROGRESS_TIMEOUT_MS);
        // Searches always run in English. Weather, facts and currency come back already phrased in
        // the reply language; free text (Wikipedia, headlines) is translated for Tamil replies.
        answers.answer(query, tamil(), new AnswerEngine.Callback() {
            @Override
            public void onAnswer(String answer, boolean inReplyLanguage) {
                if (gen != generation) return;
                if (answer == null) {
                    Flight.outcome(FlightRecord.WEB_NONE);
                    offerGoogleSearch(query);
                    return;
                }
                onAnswered(answer, inReplyLanguage);
            }

            // Batch 12 (C3 honesty, decision 16.4): the Wikipedia gate held an article back; say so honestly.
            @Override
            public void onUnsure() {
                if (gen != generation) return;
                Flight.outcome(FlightRecord.WEB_NONE);
                offerGoogleSearch(query, true);
            }

            private void onAnswered(String answer, boolean inReplyLanguage) {
                // Free text from the web (not a phrased fact): does it actually talk about what was asked?
                String checked = !inReplyLanguage && com.example.voiceassistant.answers.AnswerCheck.check(query, answer)
                        == com.example.voiceassistant.answers.AnswerCheck.Verdict.UNSURE
                        ? com.example.voiceassistant.answers.AnswerCheck.hedge(answer, false) : answer;
                if (checked != answer) Log.i(TAG, "Answer may not match \"" + Redactor.text(query) + "\"; hedged");
                // "Which city should I check?" (no location): the next words are the city.
                if (inReplyLanguage && checked.contains("?")
                        && com.example.voiceassistant.answers.QueryParsers.isWeatherQuestion(query)) {
                    askFor(checked, r -> {
                        if (isCancel(r)) { reply(cancelled.next(tamil()), false); return true; }
                        if (TextMatcher.wordCount(r) > 4 || isNewRequest(r)) return false;
                        String city = r.replaceAll("(?i)^(?:in|at|for)\\s+", "").trim();
                        askWeb("weather in " + city, "weather in " + city);
                        return true;
                    });
                    return;
                }
                // Batch 17: "talk less" shortens a web answer too (English only); "tell me more" and the card still have all of it.
                ReplyPost.Split quiet = tamil() ? ReplyPost.whole(checked)
                        : ReplyPost.answer(checked, com.example.voiceassistant.features.talklevel.TalkLevels.get(context));
                if (quiet.cut()) {
                    ReplyPost.rememberCut(quiet);
                    cardOverride = quiet.full;
                    reply(quiet.brief);
                    return;
                }
                if (offerMore(checked)) return;
                if (inReplyLanguage) reply(checked);
                else replyInUserLanguage(checked);
            }

            @Override
            public void onOffline() {
                if (gen == generation) replyOffline();
            }
        });
    }

    /**
     * Now and then, after an answer about someone or something, asks if the user wants more, as a
     * person would ("Want to hear more about Ravi Teja?"). True when it took over the reply.
     */
    private boolean offerMore(String answer) {
        String topic = AnswerEngine.lastTopic();
        // Batch 17: the talk level sets how often (quiet: never; normal: every second answer, as before; chatty: every answer).
        com.example.voiceassistant.features.talklevel.TalkLevel talk = com.example.voiceassistant.features.talklevel.TalkLevels.get(context);
        if (topic == null || topic.isEmpty() || tamil() || answer.length() < 60 || !talk.offerMoreNow(++answersSinceOffer)) return false;
        answersSinceOffer = 0;
        String ans = answer.trim().matches("(?s).*[.!?]$") ? answer.trim() : answer.trim() + ".";
        askFor(ans + " Would you like to hear more about " + topic + "?", r -> {
            if (isYes(r)) {
                processCommand("tell me more");
                return true;
            }
            if (isNo(r)) {
                reply(acks.next(tamil()), false);
                return true;
            }
            return false; // a new question instead
        }, ConversationState.Spec.offer("offer.more"));
        offerOpen = true;
        return true;
    }

    /**
     * Talks like a person, not a script: "sir" goes, and about one time in three Jarvis uses the name from Settings instead.
     * Batch 12 (decision 22): delegates to {@link ReplyPost}, which owns the order of every reply rule.
     */
    private String humanize(String text) {
        return ReplyPost.interim(text, ConfigManager.getOwnerName(context), nick);
    }

    private void replyOffline() {
        Flight.outcome(FlightRecord.OFFLINE);
        reply(t("இப்போது இணைய இணைப்பு இல்லை, அதனால் தேட முடியவில்லை. அழைப்பு, அலாரம், நினைவூட்டல், குறிப்புகள் இணையம் இல்லாமலும் வேலை செய்யும்.",
                "I'm offline right now, so I can't look that up. Calls, alarms, reminders and notes still work without internet."));
    }

    /** Speaks an English answer, translated to Tamil first when the user asked for Tamil. */
    private void replyInUserLanguage(String english) {
        if (!tamil()) {
            reply(english);
            return;
        }
        final int gen = generation;
        LanguageTools.translate(english, true, (text, ok) -> {
            if (gen == generation) reply(text);
        });
    }

    private void offerGoogleSearch(String query) {
        offerGoogleSearch(query, false);
    }

    /** @param unsure the Wikipedia gate held a doubtful article back (C3 honesty): "I'm not sure, shall I search Google?" */
    private void offerGoogleSearch(String query, boolean unsure) {
        // BUG-24: a how-to with no good source is said honestly instead of as "no clear answer".
        boolean howTo = QueryRewriter.isHowTo(query);
        askFor(unsure ? t("எனக்குத் தெரியவில்லை, கூகிளில் தேடட்டுமா?", "I'm not sure, shall I search Google?")
                : howTo ? t("இதற்கு எனக்கு நல்ல படிகள் தெரியவில்லை. கூகிளில் தேடட்டுமா?", "I don't have good steps for that. Shall I search Google?")
                : t("இதற்கு தெளிவான பதில் கிடைக்கவில்லை. கூகிளில் தேடட்டுமா?",
                "I couldn't find a clear answer to that. Shall I search Google for it?"), reply -> {
            if (isNo(reply) || isCancel(reply)) {
                reply(t("சரி. வேறு ஏதாவது கேளுங்கள்.", "Okay. Ask me something else whenever you like."), false);
                return true;
            }
            if (isYes(reply)) {
                // The browser does not pass through OutboundGuard: the same check before the words go into a Google address.
                if (OutboundGuard.verdictForText(query) != null) {
                    reply(OutboundGuard.keptLine(tamil()), false);
                    return true;
                }
                launchAndEnd(DeviceControlHelper.webSearch(context, query), t("கூகிளில் தேடுகிறேன்.", "Opening Google for that."));
                return true;
            }
            return false;
        }, ConversationState.Spec.offer("offer.google"));
    }

    // ------------------------------------------------------------------ helpers


    /**
     * The command's object: the words after the keyword ("call ravi"), or before it for Tamil
     * word order ("ரவிக்கு கால் பண்ணு"), minus filler words.
     */
    private static String extractTarget(String c, Pattern keyword, String[] fillers) {
        String target = TextMatcher.stripWords(TextMatcher.after(c, keyword), fillers);
        if (target.isEmpty()) target = TextMatcher.stripWords(TextMatcher.before(c, keyword), fillers);
        return target;
    }

    private static String spellNumber(String number) {
        return number.replaceAll("(.)", "$1 ").trim();
    }

    private boolean startActivity(Intent intent) {
        try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            Log.e(TAG, "Cannot start activity: " + e.getMessage());
            return false;
        }
    }

    /** Decision 6: a call goes out only on a fresh spoken yes to this question (see {@link Confirm}). */
    private void confirmThen(String question, Confirm.Effect action) {
        boolean ask = ConfigManager.isConfirmActions(context) || fromAlternative;
        Confirm.ask(this, "call", question, ask, action,
                new ConversationState.Line("சரி, அழைக்கவில்லை.", "Okay, I won't call."));
    }

    /** True while the open question is a "Would you like to hear more about X?" offer (BUG-20): it is not worth re-asking. */
    private boolean offerOpen;

    /** askFor as a declared claim (decision 5). */
    private void askFor(String question, Conversation.Reply handler, ConversationState.Spec claim) {
        convState.prepare(claim);
        askFor(question, handler);
    }

    private void askFor(String question, Conversation.Reply handler) {
        offerOpen = false;
        if (handler != heardCheck) heardCheck = null;
        pending = handler;
        pendingClaim = convState.open(handler, question);
        // Asked by a safety flow (crisis, check-in, scam, emergency numbers): its answer goes back to that flow first.
        safetyPending = com.example.voiceassistant.features.guard.SafetyMark.active() ? handler : null;
        lastQuestion = question;
        reAsked = false;
        speak(question, true, null);
    }

    /** Opened another app/screen: say so and close the conversation so we don't transcribe that app's audio. */
    @Override
    public void launchAndEnd(boolean launched, String message) {
        if (launched) {
            // Another app is in front now: nothing Jarvis asked before is still open (decision 5).
            convState.clear(ConversationState.Reason.APP_SWITCH);
            replyAndEnd(message, null);
        } else reply(t("மன்னிக்கவும், அதைத் திறக்க முடியவில்லை.", "Sorry, I couldn't open that on this phone."));
    }

    @Override
    public void reply(String text) {
        reply(text, true);
    }

    private void reply(String text, boolean withFollowUp) {
        // A feature may have just changed the reply language ("turn off simple mode", EasyStore): the follow-up after this reply
        // must use the new one, not the language this turn started in (P21).
        replyTamil = ConfigManager.isTamilReplies(context);
        speak(withFollowUp ? text + followUp(text) : text, true, null);
    }

    /** Recognition heard speech but no words: ask once to repeat; the conversation stays open. */
    public void promptRepeat() {
        replyTamil = ConfigManager.isTamilReplies(context);
        String keepForRepeat = lastReply;
        // Waiting on a question: ask it again, so the user knows what's expected.
        String text = pending != null && lastQuestion != null
                ? didntGet.next(tamil()) + questionToRepeat(lastQuestion) : notCaught.next(tamil());
        speak(text, true, null);
        lastReply = keepForRepeat;
    }

    private void replyAndEnd(String text, Runnable after) {
        speak(text, false, after);
    }

    private void endConversationWith(String text) {
        endConversation();
        speak(text, false, null);
    }

    /** Forget any pending question/AI answer; the next utterance needs the wake word again. */
    public void endConversation() {
        parkUnanswered();
        if (pending != null && convState.claimFor(pending) != null) convState.clear(ConversationState.Reason.ENDED);
        pendingClaim = null;
        lastQuestion = null;
        heardCheck = null;
        mainHandler.removeCallbacks(progressTimeout);
        interimAfter.clear();
        pending = null;
        generation++;
        answers.resetContext();
    }

    public void speak(String text) {
        speak(text, true, null);
    }

    /** True once per utterance that asked "say that again slowly" (the next reply after it is spoken slower; later ones are not). */
    private boolean slowRepeatNow() {
        if (slowNext) {
            slowNext = false;
            slowServed = lastOriginal;
            return true;
        }
        // A question asked again ("say that again slowly" while Jarvis waits for an answer) comes through askFor, not route.
        String heard = lastOriginal;
        if (heard == null || heard == slowServed || !ReplyPost.isSlowRepeat(heard)) return false;
        slowServed = heard;
        return true;
    }

    /**
     * Speaks without ending the turn (used while waiting for an answer): the microphone stays off.
     * Returns the utterance id, or null when there is no voice output.
     */
    private String speakInterim(String text) {
        text = humanize(text);
        broadcastResponse(ReplyPost.shown(text));
        listener.onSpeakingStarted();
        String id = INTERIM_PREFIX + System.nanoTime();
        String key = voiceKey(text);
        if (com.example.voiceassistant.features.tts.NeuralTtsEngine.canSpeak(context, key)) {
            float rate = com.example.voiceassistant.features.voicetone.VoiceTones.rate(context);
            float vol = com.example.voiceassistant.features.talklevel.TalkLevels.get(context).volume;
            com.example.voiceassistant.features.tts.NeuralTtsEngine.speak(context, text, key, rate, vol, speechAttributes,
                    new com.example.voiceassistant.features.tts.NeuralTtsEngine.Callback() {
                        @Override public void onStart() {
                            com.example.voiceassistant.features.listenviz.ListenState.set(
                                    com.example.voiceassistant.features.listenviz.ListenState.S.SPEAKING);
                        }
                        @Override public void onDone() { mainHandler.post(() -> onUtteranceFinished(id)); }
                        @Override public void onError() { mainHandler.post(() -> onUtteranceFinished(id)); }
                    });
            listener.onSpeechOutput(text);
            return id;
        }
        if (!ttsReady) return null;
        configureVoice(text);
        if (tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, id) == TextToSpeech.ERROR) return null;
        listener.onSpeechOutput(text);
        return id;
    }

    /**
     * The reply as it will be spoken. An ordinary reply gets the user's tone ("be more casual" / "be formal": a no-op
     * for Tamil text and until the user asks for a tone) and, in "speak simply" mode, short sentences, everyday words,
     * money and times said in words. Batch 12 (decision 11, NEEDS-guard 6): a safety-set reply (crisis, scam, emergency
     * numbers, SOS) is spoken exactly as written: "speak simply" cuts replies over 420 characters, which dropped the
     * crisis reply's closing dialer question. Pure.
     */
    public static String shapeReply(String text, boolean safety, boolean simple, boolean tamil, java.util.function.UnaryOperator<String> tone) {
        if (safety || text == null) return text;
        String t = tone == null ? text : tone.apply(text);
        return simple ? com.example.voiceassistant.features.easy.Simplifier.forSpeech(t, tamil) : t;
    }

    /**
     * Speaks a reply. When it finishes, {@code after} runs and the listener is told whether to keep
     * the conversation open.
     */
    public void speak(String text, boolean keepConversation, Runnable after) {
        // Batch 12 (decision 9): latency to the first spoken reply.
        Flight.replied();
        com.example.voiceassistant.features.hud.HudLatency.GLOBAL.firstReply();
        com.example.voiceassistant.features.hud.HudStage.hint(com.example.voiceassistant.features.hud.HudStage.Hint.NONE);
        boolean safety = com.example.voiceassistant.features.guard.SafetyMark.active();
        // Batch 12 (decision 22): a tagged reply (inbox sweep, stock analysis, news only) keeps about two sentences plus every
        // safety or caveat sentence; the rest is offered ("Want the rest?") and the pop-up card carries all of it.
        // Batch 17: the talk level sets the budget's size (normal: exactly as before; quiet: one sentence; chatty: three).
        com.example.voiceassistant.features.talklevel.TalkLevel talk = com.example.voiceassistant.features.talklevel.TalkLevels.get(context);
        ReplyPost.Split split = ReplyPost.budget(text, talk);
        // Quiet: the short part only, no "Want the rest?"; "tell me more" and the pop-up card still have all of it.
        if (split.cut() && !talk.offersRest() && keepConversation && after == null && !safety && pending == null) {
            ReplyPost.rememberCut(split);
            cardOverride = split.full;
            split = ReplyPost.whole(ReplyPost.withOffer(split, tamil(), talk));
        }
        // Never while asking: a question (askFor sets pending before speaking it) is spoken whole.
        if (split.cut() && keepConversation && after == null && !safety && pending == null) {
            final String rest = split.rest;
            ReplyPost.rememberCut(split);
            cardOverride = split.full;
            askFor(ReplyPost.withOffer(split, tamil()), r -> {
                if (isYes(r)) {
                    reply(rest, false);
                    return true;
                }
                if (isNo(r)) {
                    reply(acks.next(tamil()), false);
                    return true;
                }
                return false; // a new request instead
            }, ConversationState.Spec.offer("voice.rest"));
            offerOpen = true;
            return;
        }
        // One pass, one order: nickname -> SirGuard -> speakable numbers -> tone -> simple mode (a safety reply: as written).
        text = ReplyPost.spoken(split.full, ConfigManager.getOwnerName(context), nick, safety,
                com.example.voiceassistant.features.easy.EasyStore.isSimple(), tamil(),
                s -> com.example.voiceassistant.features.friend.FriendApi.applyTone(context, s),
                com.example.voiceassistant.features.easy.Simplifier::forSpeech);
        // "say that again slowly": this one reply at a slower rate.
        final boolean slow = slowRepeatNow();
        // A real reply: work announced with progress() is over.
        mainHandler.removeCallbacks(progressTimeout);
        interimAfter.clear();
        if (!replayingQueued) {
            ConversationLog.add(context, false, text);
            broadcastResponse(ReplyPost.shown(text));
        }
        if (!text.equals(lastReply)) lastReply = text;
        String card = cardOverride != null ? cardOverride : text;
        cardOverride = null;
        com.example.voiceassistant.features.cards.ReplyCards.offer(context, card, tamil());
        listener.onSpeakingStarted();
        // "In Hindi: नमस्ते" is spoken in two voices: the lead-in in the reply language, the rest in
        // the language of its script. Each speak() call carries the voice that was set before it.
        int maxLen = Math.max(200, TextToSpeech.getMaxSpeechInputLength() - 100);
        List<String> chunks = new ArrayList<>();
        List<String> chunkVoice = new ArrayList<>();
        boolean anyNeural = false;
        boolean allNeural = true;
        for (String segment : voiceSegments(text)) {
            boolean neural = com.example.voiceassistant.features.tts.NeuralTtsEngine.canSpeak(context, voiceKey(segment));
            if (neural) anyNeural = true;
            else allNeural = false;
            for (String chunk : splitForTts(segment, maxLen)) {
                chunks.add(chunk);
                chunkVoice.add(segment);
            }
        }
        if (chunks.isEmpty()) allNeural = false;

        if (!allNeural) {
            if (ttsFailed) {
                // No voice output: the text is still shown on screen and in the bubble.
                finalUtteranceId = null;
                mainHandler.post(() -> finishTurn(keepConversation, after));
                return;
            }
            if (!ttsReady) {
                queuedText = text;
                queuedKeep = keepConversation;
                queuedAfter = after;
                return;
            }
        }
        String finalId = "reply_" + System.nanoTime();
        finalUtteranceId = finalId;
        finalKeep = keepConversation;
        finalAfter = after;
        // The stream comes from the audio attributes (setSpeechAttributes), so focus and routing agree.
        Bundle params = new Bundle();
        // Batch 17: quiet speaks a little softer (normal and chatty leave the bundle empty, as before).
        com.example.voiceassistant.features.talklevel.TalkLevels.addVolume(context, params);
        if (anyNeural) {
            float baseRate = com.example.voiceassistant.features.voicetone.VoiceTones.rate(context);
            float useRate = slow ? ReplyPost.slowRate(baseRate) : baseRate;
            float useVol = com.example.voiceassistant.features.talklevel.TalkLevels.get(context).volume;
            speakMixedChunk(chunks, chunkVoice, 0, finalId, params, slow, useRate, useVol, keepConversation, after);
            listener.onSpeechOutput(text);
            return;
        }
        String configuredFor = null;
        for (int i = 0; i < chunks.size(); i++) {
            boolean last = i == chunks.size() - 1;
            if (!chunkVoice.get(i).equals(configuredFor)) {
                configuredFor = chunkVoice.get(i);
                configureVoice(configuredFor);
                if (slow) tts.setSpeechRate(ReplyPost.slowRate(com.example.voiceassistant.features.voicetone.VoiceTones.rate(context)));
            }
            int result = tts.speak(chunks.get(i), i == 0 ? TextToSpeech.QUEUE_FLUSH : TextToSpeech.QUEUE_ADD,
                    params, last ? finalId : finalId + "_" + i);
            if (result == TextToSpeech.ERROR) {
                Log.e(TAG, "tts.speak failed");
                finalUtteranceId = null;
                mainHandler.post(() -> finishTurn(keepConversation, after));
                return;
            }
        }
        listener.onSpeechOutput(text);
    }

    private void speakMixedChunk(List<String> chunks, List<String> chunkVoice, int index, String finalId,
                                 Bundle params, boolean slow, float rate, float volume,
                                 boolean keepConversation, Runnable after) {
        if (!finalId.equals(finalUtteranceId)) return;
        if (index >= chunks.size()) {
            onUtteranceFinished(finalId);
            return;
        }
        String chunk = chunks.get(index);
        String seg = chunkVoice.get(index);
        String key = voiceKey(seg);
        boolean last = index == chunks.size() - 1;
        if (com.example.voiceassistant.features.tts.NeuralTtsEngine.canSpeak(context, key)) {
            com.example.voiceassistant.features.tts.NeuralTtsEngine.speak(context, chunk, key, rate, volume, speechAttributes,
                    new com.example.voiceassistant.features.tts.NeuralTtsEngine.Callback() {
                        @Override public void onStart() {
                            com.example.voiceassistant.features.listenviz.ListenState.set(
                                    com.example.voiceassistant.features.listenviz.ListenState.S.SPEAKING);
                        }
                        @Override public void onDone() {
                            speakMixedChunk(chunks, chunkVoice, index + 1, finalId, params, slow, rate, volume, keepConversation, after);
                        }
                        @Override public void onError() {
                            // Fall back to system TTS for this chunk if available, else advance.
                            if (ttsReady && !ttsFailed) {
                                speakSystemChunkFallback(chunks, chunkVoice, index, finalId, params, slow, rate, volume, keepConversation, after);
                            } else {
                                speakMixedChunk(chunks, chunkVoice, index + 1, finalId, params, slow, rate, volume, keepConversation, after);
                            }
                        }
                    });
            return;
        }
        speakSystemChunkFallback(chunks, chunkVoice, index, finalId, params, slow, rate, volume, keepConversation, after);
    }

    private void speakSystemChunkFallback(List<String> chunks, List<String> chunkVoice, int index, String finalId,
                                          Bundle params, boolean slow, float rate, float volume,
                                          boolean keepConversation, Runnable after) {
        if (!finalId.equals(finalUtteranceId)) return;
        if (!ttsReady || ttsFailed) {
            speakMixedChunk(chunks, chunkVoice, index + 1, finalId, params, slow, rate, volume, keepConversation, after);
            return;
        }
        boolean last = index == chunks.size() - 1;
        configureVoice(chunkVoice.get(index));
        if (slow) tts.setSpeechRate(ReplyPost.slowRate(com.example.voiceassistant.features.voicetone.VoiceTones.rate(context)));
        String id = last ? finalId : INTERIM_PREFIX + System.nanoTime();
        if (!last) {
            interimAfter.put(id, () -> speakMixedChunk(chunks, chunkVoice, index + 1, finalId, params, slow, rate, volume, keepConversation, after));
        }
        if (tts.speak(chunks.get(index), TextToSpeech.QUEUE_FLUSH, params, id) == TextToSpeech.ERROR) {
            interimAfter.remove(id);
            finalUtteranceId = null;
            mainHandler.post(() -> finishTurn(keepConversation, after));
        }
    }

    /** Chooses the TTS language from the text's script, keeping the user's voice, pitch and speed. */
    private void configureVoice(String text) {
        boolean tamilText = TextMatcher.isMostlyTamil(text);
        String lang = ConfigManager.getSttLanguage(context);
        Locale english = lang.startsWith("en") ? Locale.forLanguageTag(lang) : new Locale("en", "IN");
        Locale locale = english;
        if (tamilText) {
            if (tamilVoiceAvailable) locale = TAMIL;
        } else {
            String tag = scriptLanguageTag(text);
            if (tag != null) {
                Locale other = Locale.forLanguageTag(tag);
                try {
                    if (tts.isLanguageAvailable(other) >= TextToSpeech.LANG_AVAILABLE) locale = other;
                    else Log.w(TAG, "No TTS voice for " + tag + "; using English");
                } catch (RuntimeException e) {
                    Log.w(TAG, "isLanguageAvailable failed: " + e.getMessage());
                }
            }
        }
        if (tts.setLanguage(locale) < TextToSpeech.LANG_AVAILABLE) tts.setLanguage(Locale.ENGLISH);
        // Batch 14 voicetone: the voice (offline only, male/female per language), pitch and speed, composed with the user's own settings.
        com.example.voiceassistant.features.voicetone.VoiceTones.apply(context, tts, locale);
    }

    private void onUtteranceFinished(String utteranceId) {
        if (utteranceId != null && utteranceId.startsWith(INTERIM_PREFIX)) {
            Runnable after = interimAfter.remove(utteranceId);
            if (after != null) after.run();
            return;
        }
        if (utteranceId == null || !utteranceId.equals(finalUtteranceId)) return;
        finalUtteranceId = null;
        Runnable after = finalAfter;
        finalAfter = null;
        finishTurn(finalKeep, after);
    }

    private void finishTurn(boolean keepConversation, Runnable after) {
        // The question has been heard in full: its claim's expiry counts from now.
        if (keepConversation && pending != null) convState.questionSpoken();
        if (!keepConversation) {
            if (pending != null && convState.claimFor(pending) != null) convState.clear(ConversationState.Reason.ENDED);
            pending = null;
            pendingClaim = null;
            lastQuestion = null;
            answers.resetContext();
        }
        if (after != null) after.run();
        // `after` may have started a new reply (e.g. an error message); let that one finish the turn.
        if (finalUtteranceId == null && queuedText == null) listener.onTurnFinished(keepConversation);
    }

    /**
     * BCP-47 tag for the dominant non-Latin script of the text (Devanagari -> hi-IN, Telugu -> te-IN,
     * Cyrillic -> ru, ...), or null for Latin, Tamil (handled separately) or no letters at all.
     * The non-Latin script must make up at least 40% of the letters.
     */
    static String scriptLanguageTag(String text) {
        if (text == null) return null;
        java.util.Map<String, Integer> counts = new java.util.HashMap<>();
        int letters = 0;
        boolean kana = false;
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            i += Character.charCount(cp);
            if (!Character.isLetter(cp) && Character.getType(cp) != Character.NON_SPACING_MARK
                    && Character.getType(cp) != Character.COMBINING_SPACING_MARK) {
                continue;
            }
            Character.UnicodeScript script;
            try {
                script = Character.UnicodeScript.of(cp);
            } catch (IllegalArgumentException e) {
                continue;
            }
            if (script == Character.UnicodeScript.INHERITED || script == Character.UnicodeScript.COMMON) continue;
            letters++;
            if (script == Character.UnicodeScript.HIRAGANA || script == Character.UnicodeScript.KATAKANA) kana = true;
            String tag = scriptTag(script);
            if (tag != null) counts.merge(tag, 1, Integer::sum);
        }
        String best = null;
        int bestCount = 0;
        for (java.util.Map.Entry<String, Integer> e : counts.entrySet()) {
            if (e.getValue() > bestCount) {
                best = e.getKey();
                bestCount = e.getValue();
            }
        }
        if (best == null || bestCount * 10 < letters * 4) return null;
        // Japanese mixes kanji (Han) with kana; Han alone is read as Chinese.
        if (kana && (best.equals("zh-CN") || best.equals("ja"))) return "ja-JP";
        return best;
    }

    private static String scriptTag(Character.UnicodeScript script) {
        switch (script) {
            case DEVANAGARI: return "hi-IN";
            case BENGALI: return "bn-IN";
            case GUJARATI: return "gu-IN";
            case GURMUKHI: return "pa-IN";
            case ORIYA: return "or-IN";
            case TELUGU: return "te-IN";
            case KANNADA: return "kn-IN";
            case MALAYALAM: return "ml-IN";
            case SINHALA: return "si-LK";
            case ARABIC: return "ar";
            case HEBREW: return "he-IL";
            case THAI: return "th-TH";
            case LAO: return "lo-LA";
            case KHMER: return "km-KH";
            case MYANMAR: return "my-MM";
            case CYRILLIC: return "ru-RU";
            case GREEK: return "el-GR";
            case GEORGIAN: return "ka-GE";
            case ARMENIAN: return "hy-AM";
            case ETHIOPIC: return "am-ET";
            case HIRAGANA:
            case KATAKANA: return "ja";
            case HANGUL: return "ko-KR";
            case HAN: return "zh-CN";
            default: return null; // Latin, Tamil (own voice handling) and others
        }
    }

    /**
     * Splits "In Hindi: नमस्ते" style replies at the first ": " when the two sides are in different
     * scripts, so each side can be spoken with its own voice. Otherwise the whole text.
     */
    static List<String> voiceSegments(String text) {
        List<String> out = new ArrayList<>();
        String rest = text;
        int colon = text.indexOf(": ");
        if (colon > 0 && colon + 2 < text.length()) {
            String head = text.substring(0, colon + 1);
            String tail = text.substring(colon + 2).trim();
            if (!tail.isEmpty() && !voiceKey(head).equals(voiceKey(SENTENCE_END.split(tail)[0]))) {
                out.add(head);
                rest = tail;
            }
        }
        // Each run of sentences in one script gets its voice: "शुभ रात्रि. Anything else, sir?" goes
        // back to the reply voice, and a Tamil kural inside an English reply is read in Tamil.
        String last = out.isEmpty() ? null : voiceKey(out.get(0));
        for (String sentence : SENTENCE_END.split(rest)) {
            String key = voiceKey(sentence);
            if (key.equals(last) && !out.isEmpty()) {
                out.set(out.size() - 1, out.get(out.size() - 1) + " " + sentence);
            } else {
                out.add(sentence);
                last = key;
            }
        }
        return out;
    }

    private static final Pattern SENTENCE_END = Pattern.compile("(?<=[.!?।])\\s+");

    private static String voiceKey(String text) {
        if (TextMatcher.isMostlyTamil(text)) return "ta";
        String tag = scriptLanguageTag(text);
        return tag == null ? "en" : tag;
    }

    static List<String> splitForTts(String text, int maxLen) {
        List<String> chunks = new ArrayList<>();
        String remaining = text.trim();
        while (remaining.length() > maxLen) {
            int cut = Math.max(remaining.lastIndexOf(". ", maxLen), remaining.lastIndexOf("? ", maxLen));
            if (cut < maxLen / 2) cut = remaining.lastIndexOf(' ', maxLen);
            if (cut <= 0) cut = maxLen;
            chunks.add(remaining.substring(0, cut + 1).trim());
            remaining = remaining.substring(cut + 1).trim();
        }
        if (!remaining.isEmpty()) chunks.add(remaining);
        return chunks;
    }

    private void broadcastResponse(String text) {
        Log.i(TAG, "Reply: " + Redactor.text(text));
        VoiceAssistantService.broadcastUi(context, null, text);
    }

    public boolean hasPendingQuestion() {
        return pending != null;
    }

    /** How Jarvis's voice plays (see AudioFocusHelper): media speech, or a voice call on a Bluetooth headset. */
    public void setSpeechAttributes(android.media.AudioAttributes attributes) {
        this.speechAttributes = attributes;
        if (tts != null) tts.setAudioAttributes(attributes);
    }

    /**
     * The user cut in ("Hey Jarvis" or the headset button while Jarvis talks): stop speaking and drop
     * replies still on their way. A question already asked stays open, so "yes" still answers it.
     */
    public void interrupt() {
        stopSpeaking();
        mainHandler.removeCallbacks(progressTimeout);
        interimAfter.clear();
        generation++;
    }

    public void stopSpeaking() {
        finalUtteranceId = null;
        finalAfter = null;
        queuedText = null;
        com.example.voiceassistant.features.tts.NeuralTtsEngine.stop();
        if (tts != null) tts.stop();
    }

    public void shutdown() {
        endConversation();
        stopSpeaking();
        com.example.voiceassistant.features.tts.NeuralTtsEngine.release();
        answers.shutdown();
        if (tts != null) tts.shutdown();
    }
}
