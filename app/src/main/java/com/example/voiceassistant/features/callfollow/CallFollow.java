package com.example.voiceassistant.features.callfollow;

import android.Manifest;
import android.app.NotificationManager;
import android.content.ContentProviderOperation;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.CallLog;
import android.provider.ContactsContract;
import android.util.Log;
import android.widget.Toast;

import androidx.core.content.ContextCompat;

import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.features.api.JsonStore;
import com.example.voiceassistant.features.api.PhoneEvents;
import com.example.voiceassistant.features.askpop.AskPop;
import com.example.voiceassistant.features.callguard.CallGuard;
import com.example.voiceassistant.utils.Confirm;
import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.ConversationState;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * After a call from a number that is not in the contacts: answered, Jarvis asks "That was ... Save it, block it, or skip?" by voice
 * (unanswered, it becomes an {@link AskPop} notification); missed, it posts a notification whose tap opens the pop-up with the three
 * buttons. Save asks the name, then opens the system add-contact form filled in (or, with WRITE_CONTACTS already granted and a spoken
 * yes, saves directly). Block adds the number to {@link BlockList} and says honestly what that does. Skip: not asked again for 7 days.
 */
public final class CallFollow {
    private CallFollow() {}

    private static final String TAG = "CallFollow";
    static final String OWNER = "callfollow";
    private static final String STORE = "callfollow";
    private static final String KEY_ENABLED = "enabled";
    private static final String KEY_SKIP = "skipped";
    private static final long FIRST_DELAY_MS = 5_000;
    private static final long RETRY_DELAY_MS = 30_000;
    private static final int RETRIES = 2;
    private static final long CHOICE_MS = 30_000;
    private static final long NAME_MS = 45_000;

    static final ExecutorService WORK = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "callfollow");
        t.setDaemon(true);
        return t;
    });

    /** Call notes, wired by the integrator: whether it would ask about this call, and its question for the merged sequence. */
    public interface NoteBridge {
        boolean wouldAsk(Context context, String number, String name, long seconds);

        void ask(Conversation c, String name, String number, long seconds);
    }

    /** Call guard's verdict on a number, wired by the integrator. */
    public interface SpamCheck {
        boolean looksLikeSpam(Context context, String number);
    }

    private static volatile NoteBridge notes;
    private static volatile SpamCheck spam;
    private static final PhoneEvents.CallListener LISTENER = CallFollow::onCallEnded;

    public static void setNoteBridge(NoteBridge b) {
        notes = b;
    }

    public static void setSpamCheck(SpamCheck s) {
        spam = s;
    }

    /** App-start hook: hears calls end and takes the pop-up answers. */
    public static void init(Context context) {
        PhoneEvents.onCallEnded(LISTENER);
        AskPop.register(OWNER, CallFollow::onPopupAnswer);
    }

    // ------------------------------------------------------------------ settings

    private static JsonStore store(Context context) {
        return JsonStore.of(context, STORE);
    }

    static boolean isOn(Context context) {
        return store(context).flag(KEY_ENABLED, true);
    }

    static void setOn(Context context, boolean on) {
        store(context).put(KEY_ENABLED, on);
    }

    private static boolean skipActive(Context context, String number) {
        synchronized (CallFollow.class) {
            return NumberList.active(NumberList.decode(store(context).string(KEY_SKIP, "")), CallFollowRules.key(number), System.currentTimeMillis());
        }
    }

    private static void skip(Context context, String number) {
        synchronized (CallFollow.class) {
            long now = System.currentTimeMillis();
            Map<String, Long> m = NumberList.decode(store(context).string(KEY_SKIP, ""));
            store(context).put(KEY_SKIP, NumberList.encode(NumberList.put(m, CallFollowRules.key(number), now + CallFollowRules.SKIP_MS, now)));
        }
    }

    // ------------------------------------------------------------------ the call ended

    /** For call notes: true when this call gets the voice question here, so call notes leaves it (the notes question follows ours). */
    public static boolean willAskVoice(Context context, String number, String name, long seconds) {
        try {
            Context app = context.getApplicationContext();
            CallFollowRules.Input in = input(app, number, name, true, seconds);
            return CallFollowRules.decide(in).action == CallFollowRules.Action.ASK_VOICE;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static CallFollowRules.Input input(Context app, String number, String name, boolean incoming, long seconds) {
        CallFollowRules.Input in = new CallFollowRules.Input();
        in.incoming = incoming;
        in.seconds = seconds;
        in.number = number == null ? "" : number;
        in.enabled = isOn(app);
        in.contactsChecked = hasPermission(app, Manifest.permission.READ_CONTACTS);
        in.name = name != null && !name.trim().isEmpty() ? name.trim() : (in.contactsChecked ? contactName(app, in.number) : "");
        in.quiet = quietNow(app);
        in.declinedByJarvis = CallGuard.declinedRecently(in.number);
        in.blocked = BlockList.isBlocked(app, in.number);
        in.skipActive = skipActive(app, in.number);
        return in;
    }

    private static void onCallEnded(Context context, String number, String name, boolean incoming, long seconds) {
        Context app = context.getApplicationContext();
        WORK.execute(() -> {
            try {
                handle(app, number, name, incoming, seconds);
            } catch (RuntimeException e) {
                Log.e(TAG, "Unknown-caller follow-up failed", e);
            }
        });
    }

    private static void handle(Context app, String number, String name, boolean incoming, long seconds) {
        CallFollowRules.Input in = input(app, number, name, incoming, seconds);
        NoteBridge bridge = notes;
        in.notesWouldAsk = bridge != null && bridge.wouldAsk(app, number, in.name, seconds);
        CallFollowRules.Decision d = CallFollowRules.decide(in);
        Log.i(TAG, "decision " + d.action + " (" + d.why + ")");
        boolean looksSpam = looksSpam(app, in.number);
        if (d.action == CallFollowRules.Action.NOTIFY) {
            MainThread.get().post(() -> postPopup(app, in.number, looksSpam, seconds > 0));
        } else if (d.action == CallFollowRules.Action.ASK_VOICE) {
            Call call = new Call(in.number, in.name, seconds, d.mergeNotes, looksSpam);
            MainThread.get().postDelayed(() -> voice(app, call, 0), FIRST_DELAY_MS);
        }
    }

    private static boolean looksSpam(Context app, String number) {
        try {
            SpamCheck s = spam;
            return CallFollowRules.localSpamLook(number) || (s != null && s.looksLikeSpam(app, number));
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** One call to follow up. */
    static final class Call {
        final String number, name;
        final long seconds;
        final boolean merge, spam;
        final AtomicBoolean done = new AtomicBoolean(false);

        Call(String number, String name, long seconds, boolean merge, boolean spam) {
            this.number = number;
            this.name = name == null ? "" : name;
            this.seconds = seconds;
            this.merge = merge;
            this.spam = spam;
        }
    }

    // ------------------------------------------------------------------ the voice question

    private static void voice(Context app, Call call, int attempt) {
        if (Jarvis.converse(c -> ask(c, call))) return;
        if (attempt < RETRIES) {
            MainThread.get().postDelayed(() -> voice(app, call, attempt + 1), RETRY_DELAY_MS);
            return;
        }
        postPopup(app, call.number, call.spam, true);
    }

    static void ask(Conversation c, Call call) {
        Context app = c.context().getApplicationContext();
        c.ask(CallFollowRules.question(call.number, call.spam, c.tamil()), reply -> onChoice(c, call, reply),
                ConversationState.Spec.choice(OWNER, CHOICE_MS).onInterrupt(r -> unanswered(app, call, r)));
    }

    /** The question was cut off with no answer (timeout, lock): the pop-up takes over. */
    private static void unanswered(Context app, Call call, ConversationState.Reason why) {
        boolean popup = why == ConversationState.Reason.ENDED || why == ConversationState.Reason.EXPIRED || why == ConversationState.Reason.LOCK;
        if (popup && !call.done.get()) postPopup(app, call.number, call.spam, true);
    }

    private static boolean onChoice(Conversation c, Call call, String reply) {
        Context app = c.context().getApplicationContext();
        switch (CallFollowRules.parseChoice(reply)) {
            case SAVE:
                askName(c, call);
                return true;
            case BLOCK:
                call.done.set(true);
                WORK.execute(() -> BlockList.add(app, call.number));
                boolean enforced = BlockList.canEnforce(app);
                c.ask(CallFollowRules.blocked(enforced, c.tamil()), r -> {
                    if (c.isYes(r)) {
                        openCallLog(app, false);
                        finish(c, call, CallFollowRules.openLogNote(c.tamil()));
                    } else {
                        finish(c, call, CallFollowRules.left(c.tamil()));
                    }
                    return true;
                }, ConversationState.Spec.yesNo(OWNER));
                return true;
            case SKIP:
                call.done.set(true);
                WORK.execute(() -> skip(app, call.number));
                finish(c, call, CallFollowRules.skipped(c.tamil()));
                return true;
            default:
                if (c.isNo(reply)) {
                    call.done.set(true);
                    WORK.execute(() -> skip(app, call.number));
                    finish(c, call, CallFollowRules.skipped(c.tamil()));
                    return true;
                }
                return false;
        }
    }

    private static void askName(Conversation c, Call call) {
        Context app = c.context().getApplicationContext();
        c.ask(CallFollowRules.askName(c.tamil()), reply -> {
            String name = CallFollowRules.cleanName(reply);
            if (name.isEmpty()) return false;
            call.done.set(true);
            saveByVoice(c, call, name);
            return true;
        }, ConversationState.Spec.freeText(OWNER, NAME_MS).onInterrupt(r -> {
            boolean popup = r == ConversationState.Reason.ENDED || r == ConversationState.Reason.EXPIRED || r == ConversationState.Reason.LOCK;
            if (popup && !call.done.get()) postNamePopup(app, call.number);
        }));
    }

    private static void saveByVoice(Conversation c, Call call, String name) {
        Context app = c.context().getApplicationContext();
        boolean tamil = c.tamil();
        if (hasPermission(app, Manifest.permission.WRITE_CONTACTS)) {
            Confirm.ask(c, OWNER, CallFollowRules.confirmSave(name, call.number, tamil), true, permit -> {
                if (!permit.use()) {
                    c.reply(ConversationState.noPermitLine().in(tamil));
                    return;
                }
                WORK.execute(() -> {
                    boolean ok = insertContact(app, name, call.number);
                    MainThread.get().post(() -> {
                        if (ok) {
                            finish(c, call, CallFollowRules.saved(name, tamil));
                        } else {
                            openInsertForm(app, name, call.number, false);
                            finish(c, call, CallFollowRules.openForm(name, tamil));
                        }
                    });
                });
            }, new ConversationState.Line("சரி, சேமிக்கவில்லை.", "Okay, I won't save it."));
            return;
        }
        openInsertForm(app, name, call.number, false);
        finish(c, call, CallFollowRules.openForm(name, tamil));
    }

    /** Says the closing line, then (merged sequence) the call-notes question. */
    private static void finish(Conversation c, Call call, String line) {
        NoteBridge bridge = notes;
        if (call.merge && bridge != null) {
            c.say(line, true, () -> bridge.ask(c, call.name.isEmpty() ? CallFollowRules.spoken(call.number) : call.name, call.number, call.seconds));
        } else {
            c.reply(line);
        }
    }

    // ------------------------------------------------------------------ the notification and pop-up

    static String idOf(String number, String stage) {
        return OWNER + ":" + CallFollowRules.key(number) + ":" + stage + ":" + System.currentTimeMillis();
    }

    private static void postPopup(Context app, String number, boolean looksSpam, boolean answered) {
        boolean tamil = Jarvis.tamil(app);
        AskPop.Question q = new AskPop.Question(idOf(number, "choice"), OWNER,
                CallFollowRules.missedText(number, looksSpam, answered, tamil), Arrays.asList("Save", "Block", "Skip"), false, false, "", 0)
                .withTitle(CallFollowRules.missedTitle(answered, tamil)).withSlot(OWNER + ":" + CallFollowRules.key(number)).withExtra(number);
        AskPop.post(app, q);
    }

    private static void postNamePopup(Context app, String number) {
        boolean tamil = Jarvis.tamil(app);
        AskPop.Question q = new AskPop.Question(idOf(number, "name"), OWNER, CallFollowRules.askName(tamil), new ArrayList<String>(), true,
                false, "", 0).withTitle(CallFollowRules.spoken(number)).withSlot(OWNER + ":" + CallFollowRules.key(number)).withExtra(number);
        AskPop.post(app, q);
    }

    /** A tap in the pop-up. Main thread. */
    private static boolean onPopupAnswer(Context app, AskPop.Question q, AskPop.Answer a) {
        String[] id = q.id.split(":");
        String stage = id.length > 2 ? id[2] : "";
        String number = q.extra;
        boolean tamil = Jarvis.tamil(app);
        if (number.isEmpty()) return false;
        switch (stage) {
            case "choice":
                switch (CallFollowRules.parseChoice(a.text)) {
                    case SAVE:
                        postNamePopup(app, number);
                        return true;
                    case BLOCK:
                        WORK.execute(() -> BlockList.add(app, number));
                        AskPop.post(app, new AskPop.Question(idOf(number, "openlog"), OWNER, CallFollowRules.blocked(BlockList.canEnforce(app), tamil),
                                Arrays.asList("Open call log", "No thanks"), false, false, "", 0).withSlot(q.slot).withExtra(number));
                        return true;
                    case SKIP:
                        WORK.execute(() -> skip(app, number));
                        toast(app, CallFollowRules.skipped(tamil));
                        return true;
                    default:
                        return false;
                }
            case "name": {
                String name = CallFollowRules.cleanName(a.text);
                if (name.isEmpty()) return false;
                openInsertForm(app, name, number, true);
                return true;
            }
            case "openlog":
                if (a.text.startsWith("open")) openCallLog(app, true);
                return true;
            default:
                return false;
        }
    }

    private static void toast(Context app, String text) {
        try {
            Toast.makeText(app, text, Toast.LENGTH_LONG).show();
        } catch (RuntimeException ignored) {
            // no window to show it on
        }
    }

    // ------------------------------------------------------------------ the phone

    /**
     * The system add-contact form, filled in. From a visible screen (the pop-up) it opens at once; from the background Android does not
     * let an app open screens, so a notification carries it.
     */
    static void openInsertForm(Context app, String name, String number, boolean foreground) {
        Intent i = new Intent(ContactsContract.Intents.Insert.ACTION);
        i.setType(ContactsContract.RawContacts.CONTENT_TYPE);
        i.putExtra(ContactsContract.Intents.Insert.NAME, name);
        i.putExtra(ContactsContract.Intents.Insert.PHONE, number);
        launch(app, i, 0xCF01, "Save " + name, CallFollowRules.spoken(number), foreground);
    }

    static void openCallLog(Context app, boolean foreground) {
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setType(CallLog.Calls.CONTENT_TYPE);
        launch(app, i, 0xCF02, "Open call log", "Tap the number, then Block.", foreground);
    }

    private static void launch(Context app, Intent i, int notifId, String title, String text, boolean foreground) {
        try {
            if (foreground) {
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                app.startActivity(i);
            } else {
                AskPop.notifyTap(app, notifId, title, text, i);
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "Could not open " + title, e);
            AskPop.notifyTap(app, notifId, title, text, i);
        }
    }

    /** Saves the contact directly (WRITE_CONTACTS already granted). Background thread. */
    private static boolean insertContact(Context app, String name, String number) {
        try {
            ArrayList<ContentProviderOperation> ops = new ArrayList<>();
            ops.add(ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, null).withValue(ContactsContract.RawContacts.ACCOUNT_NAME, null).build());
            ops.add(ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                    .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE)
                    .withValue(ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME, name).build());
            ops.add(ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                    .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE)
                    .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, number)
                    .withValue(ContactsContract.CommonDataKinds.Phone.TYPE, ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE).build());
            app.getContentResolver().applyBatch(ContactsContract.AUTHORITY, ops);
            return true;
        } catch (Exception e) {
            Log.w(TAG, "Direct save failed", e);
            return false;
        }
    }

    private static boolean hasPermission(Context app, String permission) {
        return ContextCompat.checkSelfPermission(app, permission) == PackageManager.PERMISSION_GRANTED;
    }

    /** The saved name for a number, or "" (background thread). */
    static String contactName(Context app, String number) {
        if (CallFollowRules.key(number).length() < 6) return "";
        try (Cursor c = app.getContentResolver().query(Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number)),
                new String[]{ContactsContract.PhoneLookup.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst() && c.getString(0) != null) return c.getString(0);
        } catch (RuntimeException e) {
            Log.w(TAG, "Contact lookup failed", e);
        }
        return "";
    }

    /** Driving or busy mode, or Do Not Disturb. */
    static boolean quietNow(Context app) {
        try {
            String comms = app.getSharedPreferences("feature_comms", Context.MODE_PRIVATE).getString("mode_state", "");
            if (CallFollowRules.commsModeOn(comms, System.currentTimeMillis())) return true;
            NotificationManager nm = app.getSystemService(NotificationManager.class);
            return nm != null && nm.getCurrentInterruptionFilter() > NotificationManager.INTERRUPTION_FILTER_ALL;
        } catch (RuntimeException e) {
            return false;
        }
    }
}
