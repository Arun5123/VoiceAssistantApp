package com.example.voiceassistant.features.companion.wadelete;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The step machine that deletes WhatsApp chats or messages through a screen {@link Env}. It only
 * ever presses "Delete" in the selection toolbar, "Delete chat" in the chat dialog and
 * "Delete for me" in the message dialog. On any screen it did not expect it backs out and stops.
 * Every step waits for its screen with a timeout; the end is verified from the screen, not assumed.
 */
final class Flow {
    interface Env {
        /** The WhatsApp screen in front (all its windows merged), or null when it is not in front. */
        UiNode root();

        boolean launch();

        void back();

        boolean click(UiNode n);

        boolean longPress(UiNode n);

        boolean scroll(UiNode list, boolean forward);

        long now();

        void post(Runnable r, long delayMs);
    }

    interface Done {
        void done(int deleted, List<String> failed, String note);
    }

    static final long STEP_TIMEOUT_MS = 4000;
    static final long LAUNCH_TIMEOUT_MS = 9000;
    static final long SETTLE_MS = 450;
    static final long TOTAL_TIMEOUT_MS = 4 * 60 * 1000L;
    static final int MAX_LIST_SCROLLS = 40;
    static final int MAX_CHAT_SCROLLS = 30;
    static final int MAX_PASSES = 25;
    static final int MAX_TICKS = 3000;

    private enum S { ENSURE_LIST, FIND_ROW, WAIT_SELECT, WAIT_DIALOG, WAIT_CLOSED, SWEEP,
        WAIT_CHAT, SCAN, WAIT_SEL_MSG, VERIFY_MSG, ESCAPE }

    private static final class Match {
        final int item;
        final int top;
        final String wanted;
        int before;

        Match(int item, int top, String wanted) {
            this.item = item;
            this.top = top;
            this.wanted = wanted;
        }
    }

    private final Env env;
    private final boolean msgMode;
    private final String chatTitle;
    private final List<String> items;
    private final Done done;
    /** 0 pending, 1 deleted, 2 failed, 3 clicked but not yet verified (chats). */
    private final int[] result;
    private final String[] reason;

    private S state = S.ENSURE_LIST;
    private long deadline;
    private long startedAt;
    private boolean finished;
    private boolean launched;
    private boolean tabTapped;
    private boolean toTop = true;
    private boolean toBottom;
    private int backs;
    private int escapes;
    private int scrolls;
    private int ticks;
    private int idx;
    private int passes;
    private String abortReason;
    private final Set<String> sweepTitles = new HashSet<>();
    private List<Match> pass = new ArrayList<>();
    private int selectNext;

    private Flow(Env env, boolean msgMode, String chatTitle, List<String> items, Done done) {
        this.env = env;
        this.msgMode = msgMode;
        this.chatTitle = chatTitle;
        this.items = new ArrayList<>(items);
        this.done = done;
        this.result = new int[items.size()];
        this.reason = new String[items.size()];
    }

    static Flow chats(Env env, List<String> titles, Done done) {
        return new Flow(env, false, null, titles, done);
    }

    static Flow messages(Env env, String chatTitle, List<String> texts, Done done) {
        return new Flow(env, true, chatTitle, texts, done);
    }

    void start() {
        startedAt = env.now();
        deadline = startedAt + STEP_TIMEOUT_MS;
        env.post(this::tick, 100);
    }

    boolean isFinished() {
        return finished;
    }

    private void tick() {
        if (finished) return;
        long delay;
        try {
            if (++ticks > MAX_TICKS || env.now() - startedAt > TOTAL_TIMEOUT_MS) {
                delay = end("it took too long");
            } else {
                delay = step();
            }
        } catch (RuntimeException e) {
            delay = end("something unexpected happened");
        }
        if (!finished && delay >= 0) env.post(this::tick, delay);
    }

    private long go(S next, long timeoutMs) {
        state = next;
        deadline = env.now() + timeoutMs;
        return SETTLE_MS;
    }

    private long step() {
        UiNode root = env.root();
        boolean timedOut = env.now() > deadline;
        switch (state) {
            case ENSURE_LIST:
                return ensureList(root, timedOut);
            case FIND_ROW:
                return findRow(root);
            case WAIT_SELECT:
                return waitSelect(root, timedOut);
            case WAIT_DIALOG:
                return waitDialog(root, timedOut);
            case WAIT_CLOSED:
                return waitClosed(root, timedOut);
            case SWEEP:
                return sweep(root, timedOut);
            case WAIT_CHAT:
                return waitChat(root, timedOut);
            case SCAN:
                return scan(root);
            case WAIT_SEL_MSG:
                return waitSelMsg(root, timedOut);
            case VERIFY_MSG:
                return verifyMsg(root, timedOut);
            case ESCAPE:
                return escape(root);
            default:
                return end("unexpected state");
        }
    }

    // ------------------------------------------------------------------ getting onto the chat list

    private long ensureList(UiNode root, boolean timedOut) {
        if (root == null) {
            if (!launched) {
                launched = true;
                if (!env.launch()) return end("WhatsApp is not installed or would not open");
                deadline = env.now() + LAUNCH_TIMEOUT_MS;
                return 800;
            }
            if (timedOut) return end("WhatsApp did not come up");
            return 600;
        }
        if (WaScreens.dialog(root) != WaScreens.Dialog.NONE || WaScreens.selectionMode(root) || WaScreens.isChatScreen(root)) {
            if (++backs > 5) return end("WhatsApp showed a screen I did not expect");
            env.back();
            deadline = env.now() + STEP_TIMEOUT_MS;
            return 700;
        }
        if (!WaScreens.chatRows(root).isEmpty()) {
            toTop = true;
            scrolls = 0;
            return go(S.FIND_ROW, STEP_TIMEOUT_MS);
        }
        UiNode tab = WaScreens.chatsTab(root);
        if (tab != null && !tabTapped) {
            tabTapped = true;
            env.click(WaScreens.pressTarget(tab, false));
            deadline = env.now() + STEP_TIMEOUT_MS;
            return 800;
        }
        if (timedOut) return end("WhatsApp is not on its chat list");
        return 500;
    }

    private String target() {
        return msgMode ? chatTitle : items.get(idx);
    }

    private long findRow(UiNode root) {
        if (root == null || WaScreens.isChatScreen(root) || WaScreens.dialog(root) != WaScreens.Dialog.NONE
                || WaScreens.selectionMode(root)) {
            state = S.ENSURE_LIST;
            deadline = env.now() + STEP_TIMEOUT_MS;
            return 300;
        }
        UiNode list = WaScreens.biggestList(root);
        if (toTop) {
            if (list != null && scrolls < MAX_LIST_SCROLLS && env.scroll(list, false)) {
                scrolls++;
                return SETTLE_MS;
            }
            toTop = false;
            scrolls = 0;
            return 200;
        }
        WaScreens.Row r = WaScreens.findRow(root, target());
        if (r != null) {
            if (msgMode) {
                env.click(WaScreens.pressTarget(r.node, false));
                return go(S.WAIT_CHAT, STEP_TIMEOUT_MS);
            }
            env.longPress(WaScreens.pressTarget(r.node, true));
            return go(S.WAIT_SELECT, STEP_TIMEOUT_MS);
        }
        if (list != null && scrolls < MAX_LIST_SCROLLS && env.scroll(list, true)) {
            scrolls++;
            return SETTLE_MS;
        }
        if (msgMode) {
            for (int i = 0; i < items.size(); i++) fail(i, "that chat is not in the list");
            return end(null);
        }
        fail(idx, "not found in the chat list");
        return nextChat();
    }

    // ------------------------------------------------------------------ chats

    private long waitSelect(UiNode root, boolean timedOut) {
        if (root != null && WaScreens.dialog(root) != WaScreens.Dialog.NONE) return abort("an unexpected dialog opened");
        if (root != null && WaScreens.selectionMode(root)) {
            int c = WaScreens.selectedCount(root);
            if (c > 1) return abort("more than one chat got selected");
            env.click(WaScreens.pressTarget(WaScreens.deleteAction(root), false));
            return go(S.WAIT_DIALOG, STEP_TIMEOUT_MS);
        }
        if (timedOut) return abort("the chat would not select");
        return 300;
    }

    private long waitDialog(UiNode root, boolean timedOut) {
        if (root != null) {
            WaScreens.Dialog d = WaScreens.dialog(root);
            if (d == WaScreens.Dialog.CHAT && !msgMode) {
                UiNode media = WaScreens.mediaCheckbox(root);
                if (media != null && media.checked()) {
                    env.click(media);
                    return 400;
                }
                UiNode b = WaLabels.chooseChatConfirm(WaScreens.dialogButtons(root));
                if (b == null) return abort("no safe Delete chat button in the dialog");
                env.click(b);
                return go(S.WAIT_CLOSED, STEP_TIMEOUT_MS);
            }
            if (d == WaScreens.Dialog.MESSAGE && msgMode) {
                UiNode b = WaLabels.chooseMessageButton(WaScreens.dialogButtons(root));
                if (b == null) return abort("no Delete for me button in the dialog");
                env.click(b);
                return go(S.WAIT_CLOSED, STEP_TIMEOUT_MS);
            }
            if (d != WaScreens.Dialog.NONE) return abort("the wrong dialog opened");
        }
        if (timedOut) return abort("the delete dialog did not open");
        return 300;
    }

    private long waitClosed(UiNode root, boolean timedOut) {
        boolean closed = root != null && WaScreens.dialog(root) == WaScreens.Dialog.NONE && !WaScreens.selectionMode(root);
        if (closed) {
            if (msgMode) {
                state = S.VERIFY_MSG;
                deadline = env.now() + STEP_TIMEOUT_MS;
                return 800;
            }
            result[idx] = 3;
            return nextChat();
        }
        if (timedOut) return abort("the dialog did not close");
        return 300;
    }

    private long nextChat() {
        idx++;
        while (idx < items.size() && result[idx] != 0) idx++;
        toTop = true;
        scrolls = 0;
        if (idx >= items.size()) {
            sweepTitles.clear();
            return go(S.SWEEP, STEP_TIMEOUT_MS);
        }
        return go(S.FIND_ROW, STEP_TIMEOUT_MS);
    }

    /** Reads the whole chat list from the top and checks each clicked chat is really gone. */
    private long sweep(UiNode root, boolean timedOut) {
        boolean anyAttempt = false;
        for (int r : result) if (r == 3) anyAttempt = true;
        if (!anyAttempt) return end(null);
        if (root == null || WaScreens.isChatScreen(root) || WaScreens.dialog(root) != WaScreens.Dialog.NONE) {
            if (timedOut) return end("I could not check the chat list afterwards");
            return 400;
        }
        List<WaScreens.Row> rows = WaScreens.chatRows(root);
        if (rows.isEmpty() && WaScreens.biggestList(root) == null) {
            if (!timedOut) return 500;
            return finishSweep();
        }
        UiNode list = WaScreens.biggestList(root);
        if (toTop) {
            if (list != null && scrolls < MAX_LIST_SCROLLS && env.scroll(list, false)) {
                scrolls++;
                return SETTLE_MS;
            }
            toTop = false;
            scrolls = 0;
            return 200;
        }
        for (WaScreens.Row r : rows) sweepTitles.add(WaLabels.norm(r.title));
        if (list != null && scrolls < MAX_LIST_SCROLLS && env.scroll(list, true)) {
            scrolls++;
            return SETTLE_MS;
        }
        return finishSweep();
    }

    private long finishSweep() {
        // No chat title could be read: that is no evidence the chats are gone. Say "could not confirm", never success.
        boolean readable = !sweepTitles.isEmpty();
        for (int i = 0; i < items.size(); i++) {
            if (result[i] != 3) continue;
            if (!readable) {
                fail(i, "I could not confirm it, the chat list was not readable afterwards");
                continue;
            }
            if (sweepTitles.contains(WaLabels.norm(items.get(i)))) fail(i, "it is still in the chat list");
            else result[i] = 1;
        }
        return end(null);
    }

    // ------------------------------------------------------------------ messages

    private long waitChat(UiNode root, boolean timedOut) {
        if (root != null && WaScreens.isChatScreen(root)) {
            if (!WaScreens.showsTitle(root, chatTitle)) return abort("a different chat opened");
            toBottom = true;
            scrolls = 0;
            return go(S.SCAN, STEP_TIMEOUT_MS);
        }
        if (timedOut) return abort("the chat did not open");
        return 300;
    }

    private boolean allResolved() {
        for (int r : result) if (r == 0) return false;
        return true;
    }

    private int countMatching(UiNode root, String wanted) {
        int n = 0;
        for (WaScreens.Bubble b : WaScreens.bubbles(root)) if (WaLabels.sameMessage(wanted, b.text)) n++;
        return n;
    }

    private long scan(UiNode root) {
        if (root == null || !WaScreens.isChatScreen(root) || WaScreens.dialog(root) != WaScreens.Dialog.NONE
                || WaScreens.selectionMode(root)) {
            return abort("the chat screen changed unexpectedly");
        }
        UiNode list = WaScreens.biggestList(root);
        if (toBottom) {
            if (list != null && scrolls < 5 && env.scroll(list, true)) {
                scrolls++;
                return SETTLE_MS;
            }
            toBottom = false;
            scrolls = 0;
            return 200;
        }
        List<Match> found = new ArrayList<>();
        Set<Integer> used = new HashSet<>();
        List<WaScreens.Bubble> bubbles = WaScreens.bubbles(root);
        for (WaScreens.Bubble b : bubbles) {
            for (int i = 0; i < items.size(); i++) {
                if (result[i] != 0 || used.contains(i)) continue;
                if (WaLabels.sameMessage(items.get(i), b.text)) {
                    used.add(i);
                    found.add(new Match(i, b.top(), items.get(i)));
                    break;
                }
            }
        }
        if (!found.isEmpty()) {
            if (++passes > MAX_PASSES) return end("too many rounds");
            for (Match m : found) m.before = countMatching(root, m.wanted);
            pass = found;
            selectNext = 1;
            WaScreens.Bubble first = bubbleAt(root, found.get(0));
            if (first == null) return abort("lost the message before selecting it");
            env.longPress(WaScreens.pressTarget(first.node, true));
            return go(S.WAIT_SEL_MSG, STEP_TIMEOUT_MS);
        }
        if (allResolved()) return end(null);
        if (list != null && scrolls < MAX_CHAT_SCROLLS && env.scroll(list, false)) {
            scrolls++;
            return SETTLE_MS;
        }
        return end(null);
    }

    private WaScreens.Bubble bubbleAt(UiNode root, Match m) {
        for (WaScreens.Bubble b : WaScreens.bubbles(root)) {
            if (Math.abs(b.top() - m.top) <= 12 && WaLabels.sameMessage(m.wanted, b.text)) return b;
        }
        return null;
    }

    private long waitSelMsg(UiNode root, boolean timedOut) {
        if (root != null && WaScreens.dialog(root) != WaScreens.Dialog.NONE) return abort("an unexpected dialog opened");
        if (root == null || !WaScreens.selectionMode(root)) {
            if (timedOut) return abort("the message would not select");
            return 300;
        }
        if (selectNext < pass.size()) {
            WaScreens.Bubble b = bubbleAt(root, pass.get(selectNext));
            if (b == null) return abort("a message moved while selecting");
            env.click(WaScreens.pressTarget(b.node, false));
            selectNext++;
            deadline = env.now() + STEP_TIMEOUT_MS;
            return 450;
        }
        int c = WaScreens.selectedCount(root);
        if (c >= 0 && c != pass.size()) return abort("the wrong number of messages got selected");
        env.click(WaScreens.pressTarget(WaScreens.deleteAction(root), false));
        return go(S.WAIT_DIALOG, STEP_TIMEOUT_MS);
    }

    private long verifyMsg(UiNode root, boolean timedOut) {
        if (root == null || !WaScreens.isChatScreen(root)) {
            if (timedOut) return abort("the chat screen changed unexpectedly");
            return 400;
        }
        if (WaScreens.bubbles(root).isEmpty()) {
            // Nothing readable in the chat: no evidence either way. Retry, then report "could not confirm".
            if (!timedOut) return 400;
            for (Match o : pass) fail(o.item, "I could not confirm it, the chat was not readable afterwards");
            pass = new ArrayList<>();
            state = S.SCAN;
            deadline = env.now() + STEP_TIMEOUT_MS;
            return SETTLE_MS;
        }
        Set<String> seen = new HashSet<>();
        for (Match m : pass) {
            String key = WaLabels.norm(m.wanted);
            if (!seen.add(key)) continue;
            int k = 0;
            for (Match o : pass) if (WaLabels.norm(o.wanted).equals(key)) k++;
            int removed = Math.max(0, m.before - countMatching(root, m.wanted));
            int ok = Math.min(k, removed);
            for (Match o : pass) {
                if (!WaLabels.norm(o.wanted).equals(key)) continue;
                if (ok > 0) {
                    result[o.item] = 1;
                    ok--;
                } else {
                    fail(o.item, "it is still in the chat");
                }
            }
        }
        pass = new ArrayList<>();
        state = S.SCAN;
        deadline = env.now() + STEP_TIMEOUT_MS;
        return SETTLE_MS;
    }

    // ------------------------------------------------------------------ stopping

    private void fail(int i, String why) {
        result[i] = 2;
        reason[i] = why;
    }

    /** Unexpected screen: back out of any dialog or selection, then stop and report. */
    private long abort(String why) {
        abortReason = why;
        escapes = 0;
        state = S.ESCAPE;
        deadline = env.now() + STEP_TIMEOUT_MS;
        return 300;
    }

    private long escape(UiNode root) {
        boolean dirty = root != null && (WaScreens.dialog(root) != WaScreens.Dialog.NONE || WaScreens.selectionMode(root));
        if (dirty && escapes < 4) {
            escapes++;
            env.back();
            return 600;
        }
        return end(abortReason);
    }

    /** Finishes: everything not confirmed deleted is reported as failed. Returns -1. */
    private long end(String why) {
        if (finished) return -1;
        finished = true;
        int deleted = 0;
        List<String> failed = new ArrayList<>();
        String firstReason = why;
        for (int i = 0; i < items.size(); i++) {
            if (result[i] == 1) {
                deleted++;
            } else {
                failed.add(items.get(i));
                if (firstReason == null) firstReason = reason[i] != null ? reason[i] : why;
            }
        }
        String note = WaSummary.build(msgMode, chatTitle, items.size(), deleted, failed, firstReason);
        try {
            done.done(deleted, failed, note);
        } catch (RuntimeException ignored) {
            // the caller's problem; never throw out of the flow
        }
        return -1;
    }
}
