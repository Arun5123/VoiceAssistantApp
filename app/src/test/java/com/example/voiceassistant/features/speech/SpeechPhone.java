package com.example.voiceassistant.features.speech;

import static org.robolectric.Shadows.shadowOf;

import android.Manifest;
import android.app.Application;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Intent;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Looper;
import android.provider.ContactsContract;
import android.provider.Settings;

import com.example.voiceassistant.assist.ConversationLog;
import com.example.voiceassistant.services.NotificationReaderService;
import com.example.voiceassistant.utils.SpeechProcessor;

import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLStreamHandler;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Decision 7(3): the real {@link SpeechProcessor} on a simulated phone (Robolectric) with fake contacts, a fake SMS inbox,
 * fake notifications and a fake network. Every line goes through {@code processCommand}: the secret check, the safety band,
 * the pending question, the private routing (speed, texts, timer, offers) and the feature registry, as on the phone.
 * <p>
 * What it fakes: TextToSpeech is "unavailable" (the reply is still logged and the turn still finishes, as when the phone has
 * no voice), so replies are read from the conversation log; the network answers from the {@code net} rules of the dialogue
 * (anything else fails like no signal, so nothing leaves the test); contacts and the SMS inbox are content providers; an
 * SMS, WhatsApp message or call is a started activity (smsto:, tel:, ACTION_CALL, ...) that the dialogue checks with
 * {@code sent}. Not faked: the recogniser, audio, the on-device translator (Tamil script is routed by keywords, as when
 * the model is missing).
 */
public final class SpeechPhone {
    public final Application app;
    public final SpeechProcessor sp;
    /** Replies of the last turn (oldest first). */
    public final List<String> replies = new ArrayList<>();
    /** Every reply of the dialogue so far. */
    public final List<String> allReplies = new ArrayList<>();
    /** Every outbound action started since the dialogue began: "smsto:98765 43210 | body" / "tel:..." / "VIEW https://..." */
    public final List<String> outbound = new ArrayList<>();
    public boolean turnFinished;
    public Boolean keepOpen;

    public SpeechPhone() {
        app = RuntimeEnvironment.getApplication();
        try {
            com.google.mlkit.common.sdkinternal.MlKitContext.initializeIfNeeded(app);
        } catch (RuntimeException ignored) {
            // already initialised by another test in this sandbox
        }
        shadowOf(app).grantPermissions(Manifest.permission.READ_CONTACTS, Manifest.permission.READ_SMS,
                Manifest.permission.SEND_SMS, Manifest.permission.CALL_PHONE);
        CONTACTS.clear();
        SMS.clear();
        Net.RULES.clear();
        Net.install();
        Robolectric.setupContentProvider(FakeContacts.class, ContactsContract.AUTHORITY);
        Robolectric.setupContentProvider(FakeSms.class, "sms");
        clearNotifications();
        sp = new SpeechProcessor(app, new SpeechProcessor.Listener() {
            @Override public void onSpeakingStarted() {}
            @Override public void onTurnFinished(boolean keepConversation) {
                turnFinished = true;
                keepOpen = keepConversation;
            }
        });
        noVoice(sp);
        ConversationLog.clear(app);
    }

    /** As on a phone without a TTS voice: replies are logged and the turn finishes (posting its "after" step). */
    private static void noVoice(SpeechProcessor sp) {
        try {
            java.lang.reflect.Field f = SpeechProcessor.class.getDeclaredField("ttsFailed");
            f.setAccessible(true);
            f.setBoolean(sp, true);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("SpeechProcessor.ttsFailed is gone: update SpeechPhone.noVoice", e);
        }
    }

    // ------------------------------------------------------------------ the user's turn

    /** The user says it (as the recogniser hands it over: the service passes the words as heard). */
    public void say(String text) {
        ConversationLog.clear(app);
        replies.clear();
        turnFinished = false;
        keepOpen = null;
        sp.processCommand(text);
        settle();
        for (ConversationLog.Line l : ConversationLog.lines(app)) if (!l.fromUser) replies.add(l.text);
        allReplies.addAll(replies);
        collectOutbound();
    }

    /** Runs the main looper and waits for background work (web answers, the friend chat) until nothing new arrives. */
    public void settle() {
        long quietSince = System.currentTimeMillis(), end = quietSince + 6000;
        int lastSize = -1;
        while (System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle();
            int size = ConversationLog.lines(app).size();
            if (size != lastSize) {
                lastSize = size;
                quietSince = System.currentTimeMillis();
            } else if (System.currentTimeMillis() - quietSince > 350 && size > 0) {
                return;
            } else if (System.currentTimeMillis() - quietSince > 1500) {
                return; // nothing said at all
            }
            try {
                Thread.sleep(20);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    private void collectOutbound() {
        Intent i;
        while ((i = shadowOf(app).getNextStartedActivity()) != null) {
            String data = i.getDataString() == null ? "" : i.getDataString();
            String body = i.getStringExtra("sms_body");
            if (body == null) body = i.getStringExtra(Intent.EXTRA_TEXT);
            String action = i.getAction() == null ? "" : i.getAction();
            String kind = data.startsWith("smsto:") || data.startsWith("sms:") || data.startsWith("tel:") ? data
                    : action.replace("android.intent.action.", "") + " " + data;
            outbound.add((kind + (body == null ? "" : " | " + body)).trim());
        }
    }

    // ------------------------------------------------------------------ fakes the dialogue sets up

    static final List<String[]> CONTACTS = new ArrayList<>();
    static final List<String[]> SMS = new ArrayList<>();

    /** A contact with one number (fake contacts provider). */
    public void contact(String name, String number) {
        CONTACTS.add(new String[]{String.valueOf(CONTACTS.size() + 1), name, number});
    }

    /** A received SMS in the inbox (fake SMS provider), received now. */
    public void smsIn(String from, String body) {
        SMS.add(new String[]{from, body, String.valueOf(System.currentTimeMillis())});
    }

    /** A posted notification the listener has seen (and notification access turned on). */
    public void notification(String appName, String title, String text) {
        Settings.Secure.putString(app.getContentResolver(), "enabled_notification_listeners",
                new android.content.ComponentName(app, NotificationReaderService.class).flattenToString());
        String pkg = appName.equalsIgnoreCase("whatsapp") ? "com.whatsapp"
                : appName.equalsIgnoreCase("messages") ? "com.google.android.apps.messaging" : "com.example." + appName.toLowerCase();
        NotificationReaderService.Item item = NotificationReaderService.testItem("k" + System.nanoTime(), pkg, appName, title, text,
                System.currentTimeMillis(), null, title, false);
        items().add(item);
    }

    /** Notification access is on but nothing is waiting. */
    public void notificationAccess() {
        Settings.Secure.putString(app.getContentResolver(), "enabled_notification_listeners",
                new android.content.ComponentName(app, NotificationReaderService.class).flattenToString());
    }

    @SuppressWarnings("unchecked")
    private static List<NotificationReaderService.Item> items() {
        try {
            java.lang.reflect.Field f = NotificationReaderService.class.getDeclaredField("ITEMS");
            f.setAccessible(true);
            return (List<NotificationReaderService.Item>) f.get(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void clearNotifications() {
        synchronized (NotificationReaderService.class) {
            items().clear();
        }
    }

    /** The timer Jarvis started itself, ending in {@code seconds} (the service writes the same preference). */
    public void timer(long seconds) {
        app.getSharedPreferences("jarvis_timer", 0).edit().putLong("end", System.currentTimeMillis() + seconds * 1000).commit();
    }

    /** A network rule: a URL matching {@code regex} answers {@code body} (HTTP 200). */
    public void net(String regex, String body) {
        Net.RULES.put(Pattern.compile(regex), body);
        online();
    }

    /** The phone reports an internet connection (requests still only reach the fake network). */
    public void online() {
        android.net.ConnectivityManager cm = (android.net.ConnectivityManager) app.getSystemService(android.content.Context.CONNECTIVITY_SERVICE);
        android.net.NetworkCapabilities caps = org.robolectric.shadows.ShadowNetworkCapabilities.newInstance();
        shadowOf(caps).addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET);
        shadowOf(cm).setNetworkCapabilities(cm.getActiveNetwork(), caps);
    }

    /** The URLs the dialogue asked for (answered or not). */
    public List<String> requested() {
        return Net.REQUESTED;
    }

    // ------------------------------------------------------------------ providers

    /** ContactsContract: every query gets the contacts with the columns it asked for. */
    public static class FakeContacts extends ContentProvider {
        @Override public boolean onCreate() { return true; }

        @Override
        public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
            String[] cols = projection != null ? projection : new String[]{ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER};
            MatrixCursor c = new MatrixCursor(cols);
            String filter = selectionArgs != null && selectionArgs.length > 0 && selection != null && selection.contains("LIKE")
                    ? selectionArgs[0].replace("%", "").toLowerCase() : null;
            for (String[] k : CONTACTS) {
                if (filter != null && !k[1].toLowerCase().contains(filter)) continue;
                Object[] row = new Object[cols.length];
                for (int i = 0; i < cols.length; i++) row[i] = column(cols[i], k);
                c.addRow(row);
            }
            return c;
        }

        private static Object column(String col, String[] k) {
            switch (col) {
                case ContactsContract.CommonDataKinds.Phone.CONTACT_ID:
                case "_id":
                case ContactsContract.Contacts.LOOKUP_KEY:
                    return k[0];
                case ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME:
                    return k[1];
                case ContactsContract.CommonDataKinds.Phone.NUMBER:
                case ContactsContract.CommonDataKinds.Phone.NORMALIZED_NUMBER:
                    return k[2];
                case ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY:
                case ContactsContract.CommonDataKinds.Phone.IS_PRIMARY:
                case ContactsContract.CommonDataKinds.Phone.TYPE:
                    return 1;
                case ContactsContract.Contacts.HAS_PHONE_NUMBER:
                    return 1;
                default:
                    return null;
            }
        }

        @Override public String getType(Uri uri) { return null; }
        @Override public Uri insert(Uri uri, ContentValues values) { return null; }
        @Override public int delete(Uri uri, String selection, String[] selectionArgs) { return 0; }
        @Override public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) { return 0; }
    }

    /** content://sms: the inbox (address, body, date), newest first; the sent box is empty. */
    public static class FakeSms extends ContentProvider {
        @Override public boolean onCreate() { return true; }

        @Override
        public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
            String[] cols = projection != null ? projection : new String[]{"address", "body", "date"};
            MatrixCursor c = new MatrixCursor(cols);
            if (uri.getPath() != null && uri.getPath().contains("sent")) return c;
            for (int n = SMS.size() - 1; n >= 0; n--) {
                String[] m = SMS.get(n);
                Object[] row = new Object[cols.length];
                for (int i = 0; i < cols.length; i++) {
                    switch (cols[i]) {
                        case "address": row[i] = m[0]; break;
                        case "body": row[i] = m[1]; break;
                        case "date": row[i] = Long.parseLong(m[2]); break;
                        case "read": row[i] = 0; break;
                        case "_id": row[i] = n + 1; break;
                        default: row[i] = null;
                    }
                }
                c.addRow(row);
            }
            return c;
        }

        @Override public String getType(Uri uri) { return null; }
        @Override public Uri insert(Uri uri, ContentValues values) { return null; }
        @Override public int delete(Uri uri, String selection, String[] selectionArgs) { return 0; }
        @Override public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) { return 0; }
    }

    // ------------------------------------------------------------------ network

    /**
     * The fake network: installed once per JVM for http and https. A URL that matches a dialogue rule answers its body;
     * every other request fails like a phone with no signal (IOException), so a unit test never reaches the real internet.
     */
    static final class Net {
        static final Map<Pattern, String> RULES = new LinkedHashMap<>();
        static final List<String> REQUESTED = new ArrayList<>();
        private static boolean installed;

        static synchronized void install() {
            REQUESTED.clear();
            if (installed) return;
            try {
                URL.setURLStreamHandlerFactory(protocol -> protocol.equals("http") || protocol.equals("https") ? new Handler() : null);
            } catch (Error alreadySet) {
                // another test set a factory first: the dialogues then cannot fake the network (their net steps fail)
            }
            installed = true;
        }

        static final class Handler extends URLStreamHandler {
            @Override
            protected URLConnection openConnection(URL u) {
                return new Conn(u);
            }
        }

        static final class Conn extends HttpURLConnection {
            private String body;

            Conn(URL u) {
                super(u);
            }

            @Override public void connect() throws IOException {
                if (connected) return;
                String url = getURL().toString();
                synchronized (Net.class) {
                    REQUESTED.add(url);
                    for (Map.Entry<Pattern, String> r : RULES.entrySet()) {
                        if (r.getKey().matcher(url).find()) {
                            body = r.getValue();
                            break;
                        }
                    }
                }
                if (body == null) throw new IOException("no network in the dialogue harness: " + url);
                connected = true;
            }

            @Override public int getResponseCode() throws IOException {
                connect();
                return HTTP_OK;
            }

            @Override public InputStream getInputStream() throws IOException {
                connect();
                return new ByteArrayInputStream(body.getBytes(StandardCharsets.UTF_8));
            }

            @Override public void disconnect() {}
            @Override public boolean usingProxy() { return false; }
        }
    }
}
