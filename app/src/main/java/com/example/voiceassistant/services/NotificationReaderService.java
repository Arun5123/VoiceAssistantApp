package com.example.voiceassistant.services;

import android.app.Notification;
import android.app.PendingIntent;
import android.app.Person;
import android.app.RemoteInput;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Parcelable;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.text.TextUtils;
import android.util.Log;

import com.example.voiceassistant.assist.CallAssistant;
import com.example.voiceassistant.assist.InboxStore;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Keeps the user's recent, still-unread notifications so the assistant can read them aloud and
 * reply through a notification's own reply action (WhatsApp, Telegram, Messages, Teams...). Chat
 * notifications also keep their whole conversation: each message with its sender and time, and the
 * group's name ({@link Item#messages}, {@link Item#conversationTitle}). WhatsApp's own roll-up
 * ("5 messages from 3 chats") is left out, since every chat has its own notification.
 * Enabled by the user under Settings > Notification access. Nothing is stored on disk.
 */
public class NotificationReaderService extends NotificationListenerService {
    private static final String TAG = "NotificationReader";
    private static final int MAX_ITEMS = 60;
    /** WhatsApp's summary of several chats: "5 messages from 3 chats", "12 new messages from 4 chats". */
    private static final Pattern CHAT_SUMMARY = Pattern.compile("(?i)\\d+ (?:new )?messages? from \\d+ chats?");
    /** How many unread messages a chat app says a conversation has (an extra the platform keeps). */
    private static final String EXTRA_UNREAD_COUNT = "android.conversationUnreadMessageCount";

    /** One message of a chat notification (MessagingStyle). */
    public static final class Message {
        /** Who wrote it, as the app shows them ("Ravi", "+91 98765 43210"); "" for the phone's owner. */
        public final String sender;
        public final String text;
        public final long time;
        /** Written by the phone's owner (a reply already sent), so nothing new to read. */
        public final boolean fromMe;

        public Message(String sender, String text, long time, boolean fromMe) {
            this.sender = sender == null ? "" : sender;
            this.text = text == null ? "" : text;
            this.time = time;
            this.fromMe = fromMe;
        }
    }

    public static final class Item {
        public final String key;
        public final String packageName;
        public final String appName;
        public final String title;
        public final String text;
        public final long time;
        /** The chat's messages, oldest first, for chat notifications; empty for other notifications. */
        public final List<Message> messages;
        /** A group chat's name ("Family"); "" for one-to-one chats and other notifications. */
        public final String conversationTitle;
        /** True when the notification is a group chat. */
        public final boolean groupChat;
        /** Unread messages the app reports for this chat; 0 when it doesn't say. */
        public final int unreadCount;
        final Notification.Action replyAction;
        final PendingIntent contentIntent;

        Item(String key, String packageName, String appName, String title, String text, long time,
             Notification.Action replyAction, PendingIntent contentIntent) {
            this(key, packageName, appName, title, text, time, replyAction, contentIntent,
                    Collections.emptyList(), "", false, 0);
        }

        Item(String key, String packageName, String appName, String title, String text, long time,
             Notification.Action replyAction, PendingIntent contentIntent, List<Message> messages,
             String conversationTitle, boolean groupChat, int unreadCount) {
            this.key = key;
            this.packageName = packageName;
            this.appName = appName;
            this.title = title;
            this.text = text;
            this.time = time;
            this.replyAction = replyAction;
            this.contentIntent = contentIntent;
            this.messages = messages == null ? Collections.emptyList() : Collections.unmodifiableList(new ArrayList<>(messages));
            this.conversationTitle = conversationTitle == null ? "" : conversationTitle;
            this.groupChat = groupChat;
            this.unreadCount = Math.max(0, unreadCount);
        }

        public boolean canReply() {
            return replyAction != null;
        }
    }

    /**
     * An item as the reader keeps it, but without reply or open actions: for tests of code that
     * reads notifications. It is not added to {@link #unread()}.
     */
    public static Item testItem(String key, String packageName, String appName, String title, String text, long time,
                                List<Message> messages, String conversationTitle, boolean groupChat) {
        return new Item(key, packageName, appName, title, text, time, null, null, messages, conversationTitle, groupChat, 0);
    }

    /** Told about each new notification (main thread). */
    public interface Listener {
        void onNewNotification(Item item);
    }

    private static final List<Item> ITEMS = new ArrayList<>();
    private static NotificationReaderService instance;
    private static Listener listener;
    /** Extra listeners registered by features (driving mode, OTP reader, ...). */
    private static final List<Listener> EXTRA_LISTENERS = new java.util.concurrent.CopyOnWriteArrayList<>();
    private final Handler main = new Handler(Looper.getMainLooper());

    public static boolean isEnabled(Context context) {
        String enabled = Settings.Secure.getString(context.getContentResolver(), "enabled_notification_listeners");
        ComponentName me = new ComponentName(context, NotificationReaderService.class);
        return enabled != null && enabled.contains(me.flattenToString());
    }

    public static Intent settingsIntent() {
        return new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);
    }

    public static void addListener(Listener l) {
        if (!EXTRA_LISTENERS.contains(l)) EXTRA_LISTENERS.add(l);
    }

    public static void removeListener(Listener l) {
        EXTRA_LISTENERS.remove(l);
    }

    public static void setListener(Listener l) {
        listener = l;
    }

    /** Unread notifications, oldest first. */
    public static synchronized List<Item> unread() {
        return new ArrayList<>(ITEMS);
    }

    public static synchronized void markRead(Item item) {
        ITEMS.remove(item);
    }

    /** Replies via the notification's inline reply action. Returns false if it has none. */
    public static boolean reply(Context context, Item item, String text) {
        if (item.replyAction == null) return false;
        RemoteInput[] inputs = item.replyAction.getRemoteInputs();
        Intent intent = new Intent();
        Bundle results = new Bundle();
        for (RemoteInput input : inputs) results.putCharSequence(input.getResultKey(), text);
        RemoteInput.addResultsToIntent(inputs, intent, results);
        try {
            item.replyAction.actionIntent.send(context, 0, intent);
            markRead(item);
            return true;
        } catch (PendingIntent.CanceledException e) {
            Log.w(TAG, "Reply action no longer valid");
            return false;
        }
    }

    /** Opens the app at the notification's conversation. */
    public static boolean open(Item item) {
        if (item.contentIntent == null) return false;
        try {
            item.contentIntent.send();
            return true;
        } catch (PendingIntent.CanceledException e) {
            return false;
        }
    }

    @Override
    public void onListenerConnected() {
        instance = this;
        try {
            StatusBarNotification[] active = getActiveNotifications();
            if (active != null) for (StatusBarNotification sbn : active) add(sbn, false);
        } catch (SecurityException e) {
            Log.w(TAG, "Cannot read active notifications", e);
        }
    }

    @Override
    public void onListenerDisconnected() {
        instance = null;
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        add(sbn, true);
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        // Dismissed or opened elsewhere: no longer "unread".
        synchronized (NotificationReaderService.class) {
            Iterator<Item> it = ITEMS.iterator();
            while (it.hasNext()) if (it.next().key.equals(sbn.getKey())) it.remove();
        }
    }

    private void add(StatusBarNotification sbn, boolean announce) {
        Notification n = sbn.getNotification();
        String pkg = sbn.getPackageName();
        if (pkg.equals(getPackageName()) || pkg.equals("android") || pkg.equals("com.android.systemui")) return;
        if (sbn.isOngoing() || (n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return;
        String category = n.category;
        if (Notification.CATEGORY_PROGRESS.equals(category) || Notification.CATEGORY_SERVICE.equals(category)
                || Notification.CATEGORY_TRANSPORT.equals(category) || Notification.CATEGORY_SYSTEM.equals(category)
                || Notification.CATEGORY_CALL.equals(category)) {
            return;
        }
        Bundle extras = n.extras;
        String title = str(extras.getCharSequence(Notification.EXTRA_TITLE));
        CharSequence big = extras.getCharSequence(Notification.EXTRA_BIG_TEXT);
        String text = str(big != null ? big : extras.getCharSequence(Notification.EXTRA_TEXT));
        if (isChatSummary(pkg, text)) return;
        List<Message> messages = messages(extras);
        if (TextUtils.isEmpty(title) && TextUtils.isEmpty(text) && messages.isEmpty()) return;
        String conversationTitle = str(extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE));
        boolean group = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
                ? extras.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION, false)
                : !conversationTitle.isEmpty();

        Item item = new Item(sbn.getKey(), pkg, appLabel(pkg), title, text, sbn.getPostTime(),
                findReplyAction(n), n.contentIntent, messages, conversationTitle, group,
                extras.getInt(EXTRA_UNREAD_COUNT, 0));
        com.example.voiceassistant.features.companion.Companion.noteSubText(sbn.getKey(), str(extras.getCharSequence(Notification.EXTRA_SUB_TEXT)));
        synchronized (NotificationReaderService.class) {
            Iterator<Item> it = ITEMS.iterator();
            while (it.hasNext()) if (it.next().key.equals(item.key)) it.remove();
            ITEMS.add(item);
            while (ITEMS.size() > MAX_ITEMS) ITEMS.remove(0);
        }
        if (announce && !pkg.equals("com.google.android.apps.messaging") && !pkg.equals("com.samsung.android.messaging")) {
            // A chat reply from someone the call assistant texted (SMS replies come via SmsReplyReceiver).
            InboxStore.Entry entry = InboxStore.addReply(this, null, title, text, item.appName);
            if (entry != null) CallAssistant.notifyReply(this, entry.displayName(), text);
        }
        if (announce) {
            // Features (auto-reply, follow-ups, meeting prep) hear each new message: the newest one not
            // written by the owner; group chats as "Group: Person".
            Message last = null;
            for (Message m : messages) if (!m.fromMe) last = m;
            if (messages.isEmpty() || last != null) {
                String body = last != null ? last.text : text;
                String person = last != null && !last.sender.isEmpty() ? last.sender : title;
                String sender = group && !conversationTitle.isEmpty() && !person.equals(conversationTitle)
                        ? conversationTitle + ": " + person : person;
                long when = last != null && last.time > 0 ? last.time : sbn.getPostTime();
                if (!TextUtils.isEmpty(body)) {
                    main.post(() -> com.example.voiceassistant.features.api.PhoneEvents.messageArrived(
                            getApplicationContext(), pkg, sender, body, group, when));
                }
            }
        }
        if (announce && !EXTRA_LISTENERS.isEmpty()) main.post(() -> {
            for (Listener l : EXTRA_LISTENERS) l.onNewNotification(item);
        });
        if (announce && listener != null) main.post(() -> {
            if (listener != null) listener.onNewNotification(item);
        });
    }

    /** WhatsApp's roll-up notification ("5 messages from 3 chats"): each chat has its own one. */
    static boolean isChatSummary(String pkg, String text) {
        return ("com.whatsapp".equals(pkg) || "com.whatsapp.w4b".equals(pkg))
                && text != null && CHAT_SUMMARY.matcher(text.trim()).matches();
    }

    /**
     * The messages of a chat (MessagingStyle) notification, oldest first; empty for other
     * notifications. A malformed message from another app is skipped, never fatal.
     */
    @SuppressWarnings("deprecation")
    static List<Message> messages(Bundle extras) {
        Parcelable[] raw;
        try {
            raw = extras.getParcelableArray(Notification.EXTRA_MESSAGES);
        } catch (RuntimeException e) {
            Log.w(TAG, "Unreadable chat messages", e);
            return Collections.emptyList();
        }
        if (raw == null || raw.length == 0) return Collections.emptyList();
        String selfName = str(extras.getCharSequence(Notification.EXTRA_SELF_DISPLAY_NAME));
        String[] user = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
                ? Api28.person(extras, Notification.EXTRA_MESSAGING_PERSON) : null;
        List<Message> out = new ArrayList<>();
        for (Parcelable p : raw) {
            if (!(p instanceof Bundle)) continue;
            Bundle b = (Bundle) p;
            try {
                CharSequence text = b.getCharSequence("text");
                if (text == null) continue;
                CharSequence sender = b.getCharSequence("sender");
                String[] person = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P ? Api28.person(b, "sender_person") : null;
                String name = sender != null ? str(sender) : person != null ? person[0] : "";
                boolean mine = isOwn(sender != null || person != null, name, person == null ? null : person[1],
                        b.getBoolean("remote_input_history", false), selfName,
                        user == null ? "" : user[0], user == null ? null : user[1]);
                out.add(new Message(mine ? "" : name, str(text), b.getLong("time"), mine));
            } catch (RuntimeException e) {
                Log.w(TAG, "Skipping an unreadable chat message", e);
            }
        }
        return out;
    }

    /**
     * Whether a chat message was written by the phone's owner: it has no sender at all (how apps
     * add the user's own messages), it is a reply typed into the notification, or its sender is the
     * owner (same person key, or the owner's display name when there are no keys).
     */
    static boolean isOwn(boolean hasSender, String name, String senderKey, boolean replyHistory,
                         String selfName, String userName, String userKey) {
        if (replyHistory || !hasSender) return true;
        if (senderKey != null && userKey != null) return senderKey.equals(userKey);
        return !name.isEmpty() && (name.equals(selfName) || name.equals(userName));
    }

    /** android.app.Person exists from Android 9; kept apart so older phones never load it. */
    @androidx.annotation.RequiresApi(Build.VERSION_CODES.P)
    private static final class Api28 {
        /** {name, key} of the Person stored under {@code key}, or null. */
        @SuppressWarnings("deprecation")
        static String[] person(Bundle b, String key) {
            Parcelable p = Build.VERSION.SDK_INT >= 34 ? b.getParcelable(key, Person.class) : b.getParcelable(key);
            if (!(p instanceof Person)) return null;
            Person person = (Person) p;
            return new String[]{str(person.getName()), person.getKey()};
        }
    }

    private static Notification.Action findReplyAction(Notification n) {
        if (n.actions == null) return null;
        for (Notification.Action a : n.actions) {
            RemoteInput[] inputs = a.getRemoteInputs();
            if (inputs != null && inputs.length > 0) return a;
        }
        return null;
    }

    private String appLabel(String pkg) {
        try {
            PackageManager pm = getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (PackageManager.NameNotFoundException e) {
            return pkg;
        }
    }

    private static String str(CharSequence cs) {
        return cs == null ? "" : cs.toString().trim();
    }

    /** Messaging apps whose new notifications are worth announcing. */
    public static boolean isMessagingApp(String pkg) {
        return pkg.equals("com.whatsapp") || pkg.equals("com.whatsapp.w4b") || pkg.equals("org.telegram.messenger")
                || pkg.equals("com.instagram.android") || pkg.equals("com.microsoft.teams")
                || pkg.equals("com.google.android.apps.messaging") || pkg.equals("com.samsung.android.messaging")
                || pkg.equals("org.thoughtcrime.securesms") || pkg.equals("com.facebook.orca")
                || pkg.equals("com.google.android.gm") || pkg.equals("com.microsoft.office.outlook");
    }
}
