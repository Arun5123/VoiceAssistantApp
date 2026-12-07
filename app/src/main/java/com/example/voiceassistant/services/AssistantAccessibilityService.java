package com.example.voiceassistant.services;

import android.accessibilityservice.AccessibilityService;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import com.example.voiceassistant.assist.EmailDates;
import com.example.voiceassistant.features.neverread.NodeGuard;
import com.example.voiceassistant.features.neverread.UpiHandlers;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Accessibility helper, enabled by the user. It only acts on request:
 * <ul>
 *   <li>presses a chat app's Send button after the user said "yes, send it";</li>
 *   <li>presses play on a WhatsApp voice message the user asked to hear;</li>
 *   <li>reads the visible inbox (and an opened email) in Gmail or Outlook, and switches between
 *       the accounts signed in there when the user picks one;</li>
 *   <li>after the user said yes to a drafted email: presses Reply in the opened email, types the
 *       reply, and presses Send in the compose screen.</li>
 * </ul>
 * Never read (review S8): every text read here skips password fields, and a window of a bank, UPI, password-manager or
 * authenticator app ({@code features.neverread.NeverRead}) is never read at all, even when the owner asks what is on the screen.
 */
public class AssistantAccessibilityService extends AccessibilityService {
    private static final String TAG = "AssistantA11y";
    private static final long SEND_TIMEOUT_MS = 12000;
    private static final Pattern SEND_DESC = Pattern.compile("(?i)^(send|send message|send sms|send mms|அனுப்பு)\\b.*");
    /** A dialog button labelled Send ("Send to Ravi?" when sharing a file). */
    private static final Pattern SEND_TEXT = Pattern.compile("(?i)^(send|அனுப்பு)$");
    private static final Pattern PLAY_DESC = Pattern.compile("(?i)^(play|play voice message|play audio|இயக்கு|ப்ளே)\\b.*");
    private static final String[] PLAY_IDS = {"com.whatsapp:id/control_btn", "com.whatsapp.w4b:id/control_btn"};
    private static final String[] SEND_IDS = {"com.whatsapp:id/send", "com.whatsapp.w4b:id/send",
            "com.google.android.apps.messaging:id/send_message_button_icon",
            "com.google.android.apps.messaging:id/send_message_button_container",
            "com.google.android.gm:id/send", "com.microsoft.office.outlook:id/action_send"};

    public interface Result {
        void done(boolean success);
    }

    public static final class EmailRow {
        public final String sender;
        public final String date;
        public final String subject;
        public final String snippet;

        EmailRow(String sender, String date, String subject, String snippet) {
            this.sender = sender;
            this.date = date;
            this.subject = subject;
            this.snippet = snippet;
        }
    }

    public interface EmailCallback {
        void onRows(List<EmailRow> rows);
    }

    private static AssistantAccessibilityService instance;
    private final Handler main = new Handler(Looper.getMainLooper());

    private String sendPackage;
    private Result sendResult;
    /** Email compose screens: press Send only once a text field is shown (never in the inbox list). */
    private boolean sendNeedsEditor;
    /** The email's expected text and subject: Send is pressed only once the screen shows them. */
    private String emailText;
    private String emailSubject;
    private boolean emailTyped;
    private final Runnable sendRetry = this::tryPressSend;
    private final Runnable sendTimeout = () -> finishSend(false);

    public static boolean isEnabled(Context context) {
        String enabled = Settings.Secure.getString(context.getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        ComponentName me = new ComponentName(context, AssistantAccessibilityService.class);
        return enabled != null && enabled.contains(me.flattenToString());
    }

    public static boolean isRunning() {
        return instance != null;
    }

    /**
     * The running service (main thread only), for features that drive the screen themselves, such
     * as the SOS turning Location on from quick settings; null when accessibility is off.
     */
    public static android.accessibilityservice.AccessibilityService service() {
        return instance;
    }

    public static Intent settingsIntent() {
        return new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
    }

    @Override
    protected void onServiceConnected() {
        instance = this;
        UpiHandlers.ensure(this); // the never-read list learns this phone's UPI pay apps
    }

    @Override
    public boolean onUnbind(Intent intent) {
        instance = null;
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        if (instance == this) instance = null;
        super.onDestroy();
    }

    @Override
    public void onInterrupt() {}

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        noteAppSwitch(event);
        if (event != null && event.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                && event.getPackageName() != null) {
            com.example.voiceassistant.features.payguard.PayGuard.onForeground(this, event.getPackageName().toString());
        }
        if (sendPackage != null && event.getPackageName() != null
                && sendPackage.equals(event.getPackageName().toString())) {
            tryPressSend();
        }
    }

    private String lastWindowPackage;

    /**
     * Batch 12 (decision 5, conversation N2): the user moved to another app, so an open question (and an unspent spoken yes)
     * is over. Not for Jarvis's own windows, the system UI, keyboards, or the app Jarvis opened for a send in progress.
     */
    private void noteAppSwitch(AccessibilityEvent event) {
        if (event == null || event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || event.getPackageName() == null) return;
        String pkg = event.getPackageName().toString();
        if (pkg.equals(lastWindowPackage)) return;
        lastWindowPackage = pkg;
        // Jarvis driving another app itself (a shop scan) is not the user moving away.
        if (pkg.equals(getPackageName()) || pkg.equals("com.android.systemui") || sendPackage != null
                || com.example.voiceassistant.features.shop.ShopEngine.isBusy()
                || pkg.contains("inputmethod") || pkg.contains("keyboard") || pkg.contains("honeyboard")) return;
        try {
            com.example.voiceassistant.utils.ConversationState.get().clear(com.example.voiceassistant.utils.ConversationState.Reason.APP_SWITCH);
        } catch (RuntimeException e) {
            Log.w(TAG, "claim clear failed: " + e.getClass().getSimpleName());
        }
    }

    // ------------------------------------------------------------------ pressing Send

    /** Waits for {@code packageName}'s chat screen and presses its Send button once. */
    public static boolean pressSendWhenReady(String packageName, Result result) {
        if (instance == null) return false;
        instance.armSend(packageName, result, false);
        return true;
    }

    /**
     * Waits for the mail app's compose screen and presses Send once it shows {@code text} (typing
     * it into the body, and {@code subject} into an empty Subject field, when the app dropped them),
     * so an empty email is never sent. Only call after the user said yes to this exact email.
     * {@code subject} may be null (replies keep the thread's subject).
     */
    public static boolean pressEmailSendWhenReady(String packageName, String subject, String text, Result result) {
        if (instance == null) return false;
        instance.armSend(packageName, result, true);
        instance.emailText = text;
        instance.emailSubject = subject;
        instance.emailTyped = false;
        return true;
    }

    private void armSend(String packageName, Result result, boolean needsEditor) {
        if (sendResult != null && sendResult != result) {
            // An earlier send is still waiting: it has lost its turn.
            Result old = sendResult;
            sendResult = null;
            old.done(false);
        }
        sendPackage = packageName;
        sendResult = result;
        sendNeedsEditor = needsEditor;
        main.removeCallbacks(sendTimeout);
        main.postDelayed(sendTimeout, SEND_TIMEOUT_MS);
        main.postDelayed(this::tryPressSend, 1500);
    }

    private void tryPressSend() {
        if (sendPackage == null) return;
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null || root.getPackageName() == null || !sendPackage.equals(root.getPackageName().toString())) return;
        if (sendNeedsEditor && !emailReady(root)) {
            // Still on the inbox, or the text isn't in yet: look again shortly.
            main.removeCallbacks(sendRetry);
            main.postDelayed(sendRetry, 700);
            return;
        }
        AccessibilityNodeInfo button = null;
        for (String id : SEND_IDS) {
            List<AccessibilityNodeInfo> found = root.findAccessibilityNodeInfosByViewId(id);
            if (!found.isEmpty()) {
                button = found.get(0);
                break;
            }
        }
        if (button == null) button = findByDescription(root);
        if (button == null) button = findButtonByText(root, SEND_TEXT);
        if (button == null) return; // keep waiting for the chat screen to finish loading
        AccessibilityNodeInfo clickable = button;
        while (clickable != null && !clickable.isClickable()) clickable = clickable.getParent();
        boolean ok = clickable != null && clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK);
        Log.i(TAG, "Send pressed in " + sendPackage + ": " + ok);
        finishSend(ok);
    }

    private AccessibilityNodeInfo findByDescription(AccessibilityNodeInfo node) {
        if (node == null) return null;
        CharSequence desc = node.getContentDescription();
        if (desc != null && SEND_DESC.matcher(desc).matches() && node.isVisibleToUser()) return node;
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo found = findByDescription(node.getChild(i));
            if (found != null) return found;
        }
        return null;
    }

    private static AccessibilityNodeInfo findButtonByText(AccessibilityNodeInfo node, Pattern text) {
        if (node == null) return null;
        CharSequence t = node.getText();
        CharSequence cls = node.getClassName();
        // Buttons only: a chat message that happens to say "Send" is not one.
        if (t != null && cls != null && cls.toString().endsWith("Button") && node.isVisibleToUser()
                && text.matcher(t.toString().trim()).matches()) {
            return node;
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo found = findButtonByText(node.getChild(i), text);
            if (found != null) return found;
        }
        return null;
    }

    /** The compose screen is up and shows the email's text and subject (filled in here if missing). */
    private boolean emailReady(AccessibilityNodeInfo root) {
        if (findEditable(root) == null) return false;
        if (emailSubject != null && !emailSubject.isEmpty()) {
            AccessibilityNodeInfo subject = findSubjectField(root);
            if (subject != null && (subject.getText() == null || subject.getText().toString().trim().isEmpty()
                    || (subject.getHintText() != null && subject.getText().toString().equals(subject.getHintText().toString())))) {
                setText(subject, emailSubject);
                return false;
            }
        }
        if (emailText == null || emailText.isEmpty()) return true;
        if (screenContains(root, probe(emailText))) return true;
        if (!emailTyped) {
            AccessibilityNodeInfo body = findComposeBody(root);
            if (body != null) {
                emailTyped = setText(body, emailText);
                Log.i(TAG, "Email body typed: " + emailTyped);
            }
        }
        return false;
    }

    /** The first words of the email after the greeting, with spaces collapsed: what the screen must show. */
    static String probe(String text) {
        String flat = text.replaceAll("\\s+", " ").trim();
        String[] parts = text.trim().split("\\n\\s*\\n", 3);
        String core = parts.length > 1 ? parts[1].replaceAll("\\s+", " ").trim() : flat;
        return core.length() > 24 ? core.substring(0, 24) : core;
    }

    private static boolean screenContains(AccessibilityNodeInfo root, String probe) {
        List<String> texts = new ArrayList<>();
        collectTexts(root, texts);
        for (String t : texts) if (t.replaceAll("\\s+", " ").contains(probe)) return true;
        return false;
    }

    private static boolean setText(AccessibilityNodeInfo node, String text) {
        node.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
        android.os.Bundle args = new android.os.Bundle();
        args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
        return node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args);
    }

    private static AccessibilityNodeInfo findSubjectField(AccessibilityNodeInfo root) {
        List<AccessibilityNodeInfo> editable = new ArrayList<>();
        collectEditable(root, editable);
        for (AccessibilityNodeInfo n : editable) {
            String id = n.getViewIdResourceName() == null ? "" : n.getViewIdResourceName().toLowerCase(java.util.Locale.ROOT);
            CharSequence hint = n.getHintText();
            if (id.endsWith("/subject") || id.contains("subject") || (hint != null && hint.toString().trim().equalsIgnoreCase("subject"))) {
                return n;
            }
        }
        return null;
    }

    private void finishSend(boolean success) {
        main.removeCallbacks(sendTimeout);
        main.removeCallbacks(sendRetry);
        emailText = null;
        emailSubject = null;
        emailTyped = false;
        Result r = sendResult;
        sendPackage = null;
        sendResult = null;
        sendNeedsEditor = false;
        if (r != null) r.done(success);
    }

    // ------------------------------------------------------------------ voice messages

    /** Waits for the chat to open in {@code packageName} and presses play on its newest voice message. */
    public static void playLatestVoiceNote(String packageName, Result result) {
        if (instance == null) {
            result.done(false);
            return;
        }
        instance.tryPlay(packageName, 0, result);
    }

    private void tryPlay(String pkg, int attempt, Result result) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root != null && root.getPackageName() != null && pkg.equals(root.getPackageName().toString())) {
            List<AccessibilityNodeInfo> candidates = new ArrayList<>();
            for (String id : PLAY_IDS) candidates.addAll(root.findAccessibilityNodeInfosByViewId(id));
            collectByDescription(root, PLAY_DESC, candidates);
            // The newest message is the lowest on screen.
            AccessibilityNodeInfo newest = null;
            int lowest = -1;
            Rect bounds = new Rect();
            for (AccessibilityNodeInfo n : candidates) {
                if (!n.isVisibleToUser()) continue;
                n.getBoundsInScreen(bounds);
                if (bounds.top > lowest) {
                    lowest = bounds.top;
                    newest = n;
                }
            }
            if (newest != null) {
                AccessibilityNodeInfo clickable = newest;
                while (clickable != null && !clickable.isClickable()) clickable = clickable.getParent();
                boolean ok = clickable != null && clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                Log.i(TAG, "Voice message play pressed: " + ok);
                result.done(ok);
                return;
            }
        }
        if (attempt < 12) main.postDelayed(() -> tryPlay(pkg, attempt + 1, result), 700);
        else result.done(false);
    }

    private static void collectByDescription(AccessibilityNodeInfo node, Pattern desc, List<AccessibilityNodeInfo> out) {
        if (node == null) return;
        CharSequence d = node.getContentDescription();
        if (d != null && desc.matcher(d).matches()) out.add(node);
        for (int i = 0; i < node.getChildCount(); i++) collectByDescription(node.getChild(i), desc, out);
    }

    // ------------------------------------------------------------------ reading email

    /**
     * Reads inbox rows from the mail app in front, scrolling down until {@code maxRows} rows are
     * collected or {@code keepScrolling} says the oldest row is outside the requested range.
     */
    public static boolean readInbox(String mailPackage, int maxRows, RowFilter keepScrolling, EmailCallback callback) {
        if (instance == null) return false;
        instance.collectRows(mailPackage, new LinkedHashMap<>(), 0, maxRows, keepScrolling, callback);
        return true;
    }

    public interface RowFilter {
        /** True when rows older than this one may still be wanted. */
        boolean wantOlder(EmailRow oldestSoFar);
    }

    private void collectRows(String pkg, Map<String, EmailRow> rows, int scrolls, int maxRows, RowFilter filter,
                             EmailCallback callback) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null || root.getPackageName() == null || !pkg.equals(root.getPackageName().toString())) {
            if (scrolls < 6) main.postDelayed(() -> collectRows(pkg, rows, scrolls + 1, maxRows, filter, callback), 800);
            else callback.onRows(new ArrayList<>(rows.values()));
            return;
        }
        if (NodeGuard.blocked(root)) { // never a bank, UPI or password app
            callback.onRows(new ArrayList<>(rows.values()));
            return;
        }
        List<EmailRow> visible = pkg.equals("com.google.android.gm") ? gmailRows(root) : genericRows(root);
        for (EmailRow r : visible) rows.put(r.sender + "|" + r.subject, r);
        List<EmailRow> all = new ArrayList<>(rows.values());
        boolean more = all.size() < maxRows && (all.isEmpty() || filter.wantOlder(all.get(all.size() - 1)));
        AccessibilityNodeInfo list = findScrollable(root);
        if (more && list != null && scrolls < 12 && list.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)) {
            main.postDelayed(() -> collectRows(pkg, rows, scrolls + 1, maxRows, filter, callback), 900);
        } else {
            callback.onRows(all);
        }
    }

    private static List<EmailRow> gmailRows(AccessibilityNodeInfo root) {
        List<EmailRow> out = new ArrayList<>();
        for (AccessibilityNodeInfo row : root.findAccessibilityNodeInfosByViewId(
                "com.google.android.gm:id/viewified_conversation_item_view")) {
            String sender = textOf(row, "com.google.android.gm:id/senders");
            String subject = textOf(row, "com.google.android.gm:id/subject");
            if (TextUtils.isEmpty(sender) && TextUtils.isEmpty(subject)) continue;
            out.add(new EmailRow(sender, textOf(row, "com.google.android.gm:id/date"), subject,
                    textOf(row, "com.google.android.gm:id/snippet")));
        }
        return out;
    }

    private static String textOf(AccessibilityNodeInfo row, String id) {
        List<AccessibilityNodeInfo> nodes = row.findAccessibilityNodeInfosByViewId(id);
        CharSequence t = nodes.isEmpty() ? null : NodeGuard.text(nodes.get(0));
        return t == null ? "" : t.toString();
    }

    /** Outlook and others: each clickable item in the scrolling list, its texts in order. */
    private static List<EmailRow> genericRows(AccessibilityNodeInfo root) {
        List<EmailRow> out = new ArrayList<>();
        AccessibilityNodeInfo list = findScrollable(root);
        if (list == null) return out;
        for (int i = 0; i < list.getChildCount(); i++) {
            AccessibilityNodeInfo child = list.getChild(i);
            if (child == null) continue;
            List<String> texts = new ArrayList<>();
            collectTexts(child, texts);
            CharSequence childDesc = NodeGuard.desc(child);
            if (texts.isEmpty() && childDesc != null) {
                for (String part : childDesc.toString().split(",")) texts.add(part.trim());
            }
            if (texts.size() < 2) continue;
            String date = "";
            for (String t : texts) if (EmailDates.looksLikeDate(t)) { date = t; break; }
            List<String> rest = new ArrayList<>(texts);
            rest.remove(date);
            out.add(new EmailRow(rest.get(0), date, rest.size() > 1 ? rest.get(1) : "",
                    rest.size() > 2 ? rest.get(2) : ""));
        }
        return out;
    }

    /** Addresses shown in the email opened last (the sender's among them), lower-case. */
    private static final List<String> openedAddresses = new ArrayList<>();

    /** The addresses seen in the email {@link #readEmail} opened last, e.g. to reply when Reply can't be pressed. */
    public static List<String> lastOpenedAddresses() {
        return new ArrayList<>(openedAddresses);
    }

    /** Opens the row with this subject and reads the opened email's text. */
    public static boolean readEmail(String subject, EmailBodyCallback callback) {
        if (instance == null || subject == null || subject.trim().isEmpty()) return false;
        AccessibilityNodeInfo root = instance.getRootInActiveWindow();
        if (root == null || NodeGuard.blocked(root)) return false;
        List<AccessibilityNodeInfo> matches = root.findAccessibilityNodeInfosByText(subject);
        if (matches.isEmpty()) return false;
        AccessibilityNodeInfo clickable = matches.get(0);
        while (clickable != null && !clickable.isClickable()) clickable = clickable.getParent();
        if (clickable == null || !clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return false;
        instance.main.postDelayed(() -> {
            AccessibilityNodeInfo opened = instance == null ? null : instance.getRootInActiveWindow();
            if (NodeGuard.blocked(opened)) opened = null; // the tap landed in a never-read app: read nothing
            List<String> texts = new ArrayList<>();
            collectTexts(opened, texts);
            Set<String> addresses = new LinkedHashSet<>();
            collectEmails(opened, addresses);
            openedAddresses.clear();
            openedAddresses.addAll(addresses);
            callback.onBody(bodyOf(texts, subject));
        }, 2500);
        return true;
    }

    /**
     * The body of an opened email from its screen texts: the longer text blocks (buttons and labels
     * are short); for a short email, the sentences of four words or more.
     */
    static String bodyOf(List<String> texts, String subject) {
        StringBuilder body = new StringBuilder();
        for (String t : texts) if (t.length() > 40 && !t.equals(subject)) body.append(t).append(' ');
        if (body.length() == 0) {
            for (String t : texts) {
                if (!t.equals(subject) && t.trim().split("\\s+").length >= 4 && !EMAIL.matcher(t).find()) {
                    body.append(t).append(' ');
                }
            }
        }
        return body.toString().trim();
    }

    // ------------------------------------------------------------------ replying to an email

    private static final Pattern REPLY_LABEL = Pattern.compile("(?i)^(reply|பதில்|பதிலளி)$");

    /** The package of the app in front, or null when the service is off. */
    public static String foregroundPackage() {
        AccessibilityNodeInfo root = instance == null ? null : instance.getRootInActiveWindow();
        return root == null || root.getPackageName() == null ? null : root.getPackageName().toString();
    }

    /** True when the mail app in front shows an opened email (it has a Reply button). */
    public static boolean showsOpenEmail(String pkg) {
        AccessibilityNodeInfo root = instance == null ? null : instance.getRootInActiveWindow();
        return root != null && root.getPackageName() != null && pkg.equals(root.getPackageName().toString())
                && findReplyButton(root) != null;
    }

    /**
     * Presses Reply in the email open in {@code pkg} (so the thread, subject and recipient are kept),
     * waits for the compose screen and types {@code text} into its body. Does not send.
     */
    public static void replyInMailApp(String pkg, String text, Result result) {
        AccessibilityNodeInfo root = instance == null ? null : instance.getRootInActiveWindow();
        if (root == null || root.getPackageName() == null || !pkg.equals(root.getPackageName().toString())) {
            result.done(false);
            return;
        }
        AccessibilityNodeInfo reply = findReplyButton(root);
        if (reply == null || !clickNode(reply)) {
            result.done(false);
            return;
        }
        instance.fillComposeBody(pkg, text, 0, result);
    }

    private void fillComposeBody(String pkg, String text, int attempt, Result result) {
        main.postDelayed(() -> {
            AccessibilityNodeInfo root = instance == null ? null : getRootInActiveWindow();
            AccessibilityNodeInfo body = root == null || root.getPackageName() == null
                    || !pkg.equals(root.getPackageName().toString()) ? null : findComposeBody(root);
            if (body == null) {
                if (attempt < 10) fillComposeBody(pkg, text, attempt + 1, result);
                else result.done(false);
                return;
            }
            boolean ok = setText(body, text);
            Log.i(TAG, "Reply body typed in " + pkg + ": " + ok);
            result.done(ok);
        }, attempt == 0 ? 1500 : 700);
    }

    private static AccessibilityNodeInfo findReplyButton(AccessibilityNodeInfo node) {
        if (node == null) return null;
        CharSequence d = node.getContentDescription();
        CharSequence t = node.getText();
        if (node.isVisibleToUser() && ((d != null && REPLY_LABEL.matcher(d.toString().trim()).matches())
                || (t != null && REPLY_LABEL.matcher(t.toString().trim()).matches()))) {
            return node;
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo found = findReplyButton(node.getChild(i));
            if (found != null) return found;
        }
        return null;
    }

    /** The compose body: Gmail's/Outlook's body field by id, else the lowest editable field on screen. */
    private static AccessibilityNodeInfo findComposeBody(AccessibilityNodeInfo root) {
        for (String id : new String[]{"com.google.android.gm:id/body", "com.google.android.gm:id/composearea_tap_trap_bottom",
                "com.microsoft.office.outlook:id/compose_text_body", "com.microsoft.office.outlook:id/body"}) {
            for (AccessibilityNodeInfo n : root.findAccessibilityNodeInfosByViewId(id)) if (n.isEditable()) return n;
        }
        List<AccessibilityNodeInfo> editable = new ArrayList<>();
        collectEditable(root, editable);
        AccessibilityNodeInfo lowest = null;
        int top = -1;
        Rect bounds = new Rect();
        for (AccessibilityNodeInfo n : editable) {
            // Never the To/Cc/Bcc/Subject fields: typing there would change who it goes to.
            if (isHeaderField(n)) continue;
            n.getBoundsInScreen(bounds);
            if (bounds.top > top) {
                top = bounds.top;
                lowest = n;
            }
        }
        return lowest;
    }

    private static final Pattern HEADER_FIELD = Pattern.compile("(?i)^(to|cc|bcc|from|subject|recipients?|add recipients?)\\b.*");

    private static boolean isHeaderField(AccessibilityNodeInfo n) {
        String id = n.getViewIdResourceName() == null ? "" : n.getViewIdResourceName().toLowerCase(java.util.Locale.ROOT);
        String name = id.contains("/") ? id.substring(id.indexOf('/') + 1) : id;
        if (name.matches("(to|cc|bcc|from|subject|.*recipient.*|.*_to|to_.*|.*subject.*)")) return true;
        CharSequence hint = n.getHintText();
        CharSequence desc = n.getContentDescription();
        return (hint != null && HEADER_FIELD.matcher(hint.toString().trim()).matches())
                || (desc != null && HEADER_FIELD.matcher(desc.toString().trim()).matches());
    }

    private static AccessibilityNodeInfo findEditable(AccessibilityNodeInfo node) {
        if (node == null) return null;
        if (node.isEditable() && node.isVisibleToUser()) return node;
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo found = findEditable(node.getChild(i));
            if (found != null) return found;
        }
        return null;
    }

    private static void collectEditable(AccessibilityNodeInfo node, List<AccessibilityNodeInfo> out) {
        if (node == null) return;
        if (node.isEditable() && node.isVisibleToUser()) out.add(node);
        for (int i = 0; i < node.getChildCount(); i++) collectEditable(node.getChild(i), out);
    }

    // ------------------------------------------------------------------ the screen

    /** True when the last {@link #screenText} call found a never-read app (bank, UPI, password manager) in front. */
    private static volatile boolean screenBlocked;

    /**
     * Whether the last {@link #screenText} returned null because the app in front is one Jarvis never reads, so the reply can
     * say why instead of "I can't see any text".
     */
    public static boolean screenWasBlocked() {
        return screenBlocked;
    }

    /**
     * The text on the screen of the app in front (not Jarvis's own), top to bottom, without
     * repeats; null when the service is off, nothing readable is shown, or the app is on the never-read list (then
     * {@link #screenWasBlocked} is true). Password fields are never included.
     */
    public static List<String> screenText(String ownPackage) {
        screenBlocked = false;
        if (instance == null) return null;
        AccessibilityNodeInfo root = null;
        // The newest window that isn't Jarvis (its assist screen may still be closing).
        for (android.view.accessibility.AccessibilityWindowInfo w : instance.getWindows()) {
            AccessibilityNodeInfo r = w.getRoot();
            if (r == null || r.getPackageName() == null) continue;
            String pkg = r.getPackageName().toString();
            if (pkg.equals(ownPackage) || pkg.equals("com.android.systemui")) continue;
            if (w.getType() == android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION) {
                root = r;
                break;
            }
        }
        if (root == null) root = instance.getRootInActiveWindow();
        if (root == null || (root.getPackageName() != null && ownPackage.equals(root.getPackageName().toString()))) return null;
        if (NodeGuard.blocked(root)) { // a bank, UPI or password app: never read, even when asked
            screenBlocked = true;
            return null;
        }
        List<String> texts = new ArrayList<>();
        collectTexts(root, texts);
        List<String> out = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (String t : texts) if (!t.isEmpty() && seen.add(t)) out.add(t);
        return out.isEmpty() ? null : out;
    }

    // ------------------------------------------------------------------ mail accounts

    private static final Pattern EMAIL = Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");
    /** The account button: Gmail's "Signed in as ... Account and settings", Outlook's account/drawer button. */
    private static final Pattern ACCOUNT_BUTTON = Pattern.compile(
            "(?i).*(signed in as|account and settings|switch account|accounts|open navigation drawer|navigation drawer).*");

    public interface AccountsCallback {
        /** All addresses signed in to the mail app, the one showing now first (empty if unknown). */
        void onAccounts(List<String> accounts);
    }

    /**
     * The accounts signed in to the mail app in front: opens its account switcher, reads the
     * addresses shown, and closes it again.
     */
    public static void listMailAccounts(String pkg, AccountsCallback callback) {
        if (instance == null) {
            callback.onAccounts(new ArrayList<>());
            return;
        }
        AccessibilityNodeInfo root = instance.getRootInActiveWindow();
        if (root == null || root.getPackageName() == null || !pkg.equals(root.getPackageName().toString())
                || NodeGuard.blocked(root)) {
            callback.onAccounts(new ArrayList<>());
            return;
        }
        Set<String> found = new LinkedHashSet<>();
        AccessibilityNodeInfo button = findAccountButton(root);
        if (button != null && button.getContentDescription() != null) {
            collectEmails(button.getContentDescription(), found); // the current account first
        }
        if (button == null || !clickNode(button)) {
            callback.onAccounts(new ArrayList<>(found));
            return;
        }
        instance.main.postDelayed(() -> {
            AccessibilityNodeInfo menu = instance == null ? null : instance.getRootInActiveWindow();
            if (pkg.contains("outlook") && outlookAvatars(menu).size() >= 2) {
                outlookAccounts(callback);
                return;
            }
            if (!NodeGuard.blocked(menu)) collectEmails(menu, found);
            goBack(); // close the switcher
            callback.onAccounts(new ArrayList<>(found));
        }, 1500);
    }

    // ------------------------------------------------------------------ Outlook's account rail
    // Outlook's drawer shows a rail of account pictures without labels; only the selected account's
    // address is written out. So each picture is tapped in turn and the address read, then the
    // account the user was on is selected again.

    private static final String OUTLOOK_RAIL = "com.microsoft.office.outlook:id/account_navigation_view";
    private static final long OUTLOOK_STEP_MS = 1200;

    private static List<AccessibilityNodeInfo> outlookAvatars(AccessibilityNodeInfo root) {
        List<AccessibilityNodeInfo> out = new ArrayList<>();
        if (root == null) return out;
        List<AccessibilityNodeInfo> rails = root.findAccessibilityNodeInfosByViewId(OUTLOOK_RAIL);
        if (!rails.isEmpty()) collectAvatars(rails.get(0), out);
        return out;
    }

    /** Clickable account pictures: no label ("All Accounts" and "Add account" have one). */
    private static void collectAvatars(AccessibilityNodeInfo node, List<AccessibilityNodeInfo> out) {
        if (node == null) return;
        boolean labelled = (node.getContentDescription() != null && node.getContentDescription().length() > 0)
                || (node.getText() != null && node.getText().length() > 0);
        if (node.isClickable() && !labelled && node.getViewIdResourceName() == null) {
            out.add(node);
            return;
        }
        for (int i = 0; i < node.getChildCount(); i++) collectAvatars(node.getChild(i), out);
    }

    /** The address written in the drawer for the selected account. */
    private static String outlookSelected(AccessibilityNodeInfo node) {
        if (node == null) return null;
        CharSequence t = node.getText();
        if (t != null && EMAIL.matcher(t.toString().trim()).matches()) return t.toString().trim().toLowerCase(java.util.Locale.ROOT);
        for (int i = 0; i < node.getChildCount(); i++) {
            String found = outlookSelected(node.getChild(i));
            if (found != null) return found;
        }
        return null;
    }

    /** Taps the account button, so Outlook's drawer is open again (tapping an account closes it). */
    private static void openOutlookDrawer() {
        AccessibilityNodeInfo root = instance == null ? null : instance.getRootInActiveWindow();
        if (root != null && !root.findAccessibilityNodeInfosByViewId(OUTLOOK_RAIL).isEmpty()) return; // already open
        AccessibilityNodeInfo button = findAccountButton(root);
        if (button != null) clickNode(button);
    }

    /**
     * With the drawer open: taps each account picture (which switches account and closes the
     * drawer), reopens the drawer and reads the address; finally selects the first account again.
     */
    private static void outlookAccounts(AccountsCallback callback) {
        AccessibilityNodeInfo root = instance.getRootInActiveWindow();
        String current = outlookSelected(root);
        int count = outlookAvatars(root).size();
        Set<String> found = new LinkedHashSet<>();
        if (current != null) found.add(current);
        List<String> byIndex = new ArrayList<>();
        Runnable[] step = new Runnable[1];
        int[] i = {0};
        step[0] = () -> {
            if (instance == null) {
                callback.onAccounts(new ArrayList<>(found));
                return;
            }
            if (i[0] >= count) {
                // Back to the account the user was on (tapping it closes the drawer).
                int back = current == null ? -1 : byIndex.indexOf(current);
                List<AccessibilityNodeInfo> avatars = outlookAvatars(instance.getRootInActiveWindow());
                if (back >= 0 && back < avatars.size()) clickNode(avatars.get(back));
                else goBack();
                instance.main.postDelayed(() -> callback.onAccounts(new ArrayList<>(found)), OUTLOOK_STEP_MS);
                return;
            }
            List<AccessibilityNodeInfo> avatars = outlookAvatars(instance.getRootInActiveWindow());
            int index = i[0]++;
            if (index >= avatars.size() || !clickNode(avatars.get(index))) {
                byIndex.add(null);
                step[0].run();
                return;
            }
            instance.main.postDelayed(() -> {
                openOutlookDrawer();
                instance.main.postDelayed(() -> {
                    String email = instance == null ? null : outlookSelected(instance.getRootInActiveWindow());
                    byIndex.add(email);
                    if (email != null) found.add(email);
                    step[0].run();
                }, OUTLOOK_STEP_MS);
            }, OUTLOOK_STEP_MS);
        };
        step[0].run();
    }

    /** With the drawer open: tries each account picture until {@code email} is selected; its inbox is then showing. */
    private static void outlookSwitch(String email, Result result) {
        String want = email.toLowerCase(java.util.Locale.ROOT);
        int count = outlookAvatars(instance.getRootInActiveWindow()).size();
        int[] i = {0};
        Runnable[] step = new Runnable[1];
        step[0] = () -> {
            if (instance == null) {
                result.done(false);
                return;
            }
            if (want.equals(outlookSelected(instance.getRootInActiveWindow()))) {
                goBack(); // close the drawer: the account's inbox shows
                instance.main.postDelayed(() -> result.done(true), 1200);
                return;
            }
            List<AccessibilityNodeInfo> avatars = outlookAvatars(instance.getRootInActiveWindow());
            int index = i[0]++;
            if (index >= count || index >= avatars.size()) {
                goBack();
                result.done(false);
                return;
            }
            clickNode(avatars.get(index));
            instance.main.postDelayed(() -> {
                openOutlookDrawer();
                instance.main.postDelayed(step[0], OUTLOOK_STEP_MS);
            }, OUTLOOK_STEP_MS);
        };
        step[0].run();
    }

    /** Opens the account switcher and picks {@code email}; {@code result} says whether it was found. */
    public static void switchMailAccount(String pkg, String email, Result result) {
        AccessibilityNodeInfo root = instance == null ? null : instance.getRootInActiveWindow();
        if (root == null || root.getPackageName() == null || !pkg.equals(root.getPackageName().toString())) {
            result.done(false);
            return;
        }
        AccessibilityNodeInfo button = findAccountButton(root);
        CharSequence current = button == null ? null : button.getContentDescription();
        if (current != null && current.toString().toLowerCase(java.util.Locale.ROOT).contains(email.toLowerCase(java.util.Locale.ROOT))) {
            result.done(true); // already showing
            return;
        }
        if (button == null || !clickNode(button)) {
            result.done(false);
            return;
        }
        instance.main.postDelayed(() -> {
            AccessibilityNodeInfo menu = instance == null ? null : instance.getRootInActiveWindow();
            if (pkg.contains("outlook") && !outlookAvatars(menu).isEmpty()) {
                outlookSwitch(email, result);
                return;
            }
            List<AccessibilityNodeInfo> matches = menu == null ? new ArrayList<>() : menu.findAccessibilityNodeInfosByText(email);
            if (matches.isEmpty() || !clickNode(matches.get(0))) {
                goBack();
                result.done(false);
                return;
            }
            // Outlook shows the account's folders next: open its inbox.
            instance.main.postDelayed(() -> {
                AccessibilityNodeInfo after = instance == null ? null : instance.getRootInActiveWindow();
                if (after != null && pkg.contains("outlook")) {
                    List<AccessibilityNodeInfo> inbox = after.findAccessibilityNodeInfosByText("Inbox");
                    if (!inbox.isEmpty()) clickNode(inbox.get(0));
                }
                instance.main.postDelayed(() -> result.done(true), 1500);
            }, 1200);
        }, 1500);
    }

    /** The account picture ("Signed in as a@gmail.com"); the navigation drawer only when there is none. */
    private static final Pattern ACCOUNT_PICTURE = Pattern.compile("(?i).*(signed in as|account and settings|switch account).*");

    private static AccessibilityNodeInfo findAccountButton(AccessibilityNodeInfo root) {
        AccessibilityNodeInfo picture = findByDescription(root, true);
        return picture != null ? picture : findByDescription(root, false);
    }

    private static AccessibilityNodeInfo findByDescription(AccessibilityNodeInfo node, boolean pictureOnly) {
        if (node == null) return null;
        CharSequence d = node.getContentDescription();
        if (d != null && node.isVisibleToUser()) {
            boolean picture = ACCOUNT_PICTURE.matcher(d).matches() || EMAIL.matcher(d).find();
            if (picture || (!pictureOnly && ACCOUNT_BUTTON.matcher(d).matches())) return node;
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo found = findByDescription(node.getChild(i), pictureOnly);
            if (found != null) return found;
        }
        return null;
    }

    private static void collectEmails(CharSequence text, Set<String> out) {
        Matcher m = EMAIL.matcher(text);
        while (m.find()) out.add(m.group().toLowerCase(java.util.Locale.ROOT));
    }

    private static void collectEmails(AccessibilityNodeInfo node, Set<String> out) {
        if (node == null) return;
        if (!NodeGuard.hidden(node)) { // never a password field
            if (node.getText() != null) collectEmails(node.getText(), out);
            if (node.getContentDescription() != null) collectEmails(node.getContentDescription(), out);
        }
        for (int i = 0; i < node.getChildCount(); i++) collectEmails(node.getChild(i), out);
    }

    private static boolean clickNode(AccessibilityNodeInfo node) {
        AccessibilityNodeInfo clickable = node;
        while (clickable != null && !clickable.isClickable()) clickable = clickable.getParent();
        if (clickable != null && clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;
        // Some apps (Outlook's drawer button) refuse the click action: tap its middle like a finger.
        return node != null && tapCentre(node);
    }

    private static boolean tapCentre(AccessibilityNodeInfo node) {
        if (instance == null) return false;
        android.graphics.Rect r = new android.graphics.Rect();
        node.getBoundsInScreen(r);
        if (r.isEmpty()) return false;
        android.graphics.Path path = new android.graphics.Path();
        path.moveTo(r.exactCenterX(), r.exactCenterY());
        android.accessibilityservice.GestureDescription tap = new android.accessibilityservice.GestureDescription.Builder()
                .addStroke(new android.accessibilityservice.GestureDescription.StrokeDescription(path, 0, 60))
                .build();
        return instance.dispatchGesture(tap, null, null);
    }

    public interface EmailBodyCallback {
        void onBody(String body);
    }

    /**
     * Performs a system action (e.g. GLOBAL_ACTION_TAKE_SCREENSHOT, GLOBAL_ACTION_LOCK_SCREEN,
     * GLOBAL_ACTION_HOME). Returns false when the accessibility service isn't enabled.
     */
    public static boolean performGlobal(int action) {
        return instance != null && instance.performGlobalAction(action);
    }

    public static void goBack() {
        if (instance != null) instance.performGlobalAction(GLOBAL_ACTION_BACK);
    }

    private static void collectTexts(AccessibilityNodeInfo node, List<String> out) {
        if (node == null) return;
        CharSequence t = NodeGuard.text(node); // null for a password field
        if (t != null && t.length() > 0) out.add(t.toString().trim());
        for (int i = 0; i < node.getChildCount(); i++) collectTexts(node.getChild(i), out);
    }

    private static AccessibilityNodeInfo findScrollable(AccessibilityNodeInfo node) {
        if (node == null) return null;
        if (node.isScrollable()) return node;
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo found = findScrollable(node.getChild(i));
            if (found != null) return found;
        }
        return null;
    }
}
