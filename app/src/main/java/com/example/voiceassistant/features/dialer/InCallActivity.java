package com.example.voiceassistant.features.dialer;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.telecom.PhoneAccount;
import android.telecom.PhoneAccountHandle;
import android.telecom.TelecomManager;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.example.voiceassistant.R;
import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.features.autoreply.MessageSender;
import com.example.voiceassistant.features.callanswer.CallAnswer;
import com.example.voiceassistant.features.hudkit.HudBackdrop;
import com.example.voiceassistant.features.hudkit.HudGlyph;
import com.example.voiceassistant.features.hudkit.HudKit;
import com.example.voiceassistant.features.hudkit.ReactorRing;
import com.example.voiceassistant.features.hudkit.SignalWave;

import java.util.ArrayList;
import java.util.List;

/**
 * The call screen: incoming (over the lock screen), dialing and in-call, with call waiting. Everything it shows comes from {@link CallHub};
 * every button goes back to the hub. It only draws, so if it ever fails the notification buttons still answer, decline and end calls.
 */
public class InCallActivity extends Activity {
    private static final String TAG = "Dialer";
    private static final String EXTRA_DIALPAD = "dialpad";

    static Intent intent(Context c, boolean dialpad) {
        return new Intent(c, InCallActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                .putExtra(EXTRA_DIALPAD, dialpad);
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable changed = () -> handler.post(this::render);
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            renderStatus();
            handler.postDelayed(this, 1000);
        }
    };

    private boolean ta;
    private boolean keypadOpen;
    private final StringBuilder dtmf = new StringBuilder();
    private String simDialogFor = "";
    private boolean finishing;

    private ReactorRing avatarRing;
    private SignalWave wave;
    private FrameLayout avatarBox;
    private TextView avatarInitial;
    private ImageView avatarPhoto;
    private String photoFor = "";
    private TextView banner;
    private TextView nameView;
    private TextView numberView;
    private TextView statusView;
    private TextView heldView;
    private LinearLayout waitingCard;
    private TextView waitingText;
    private LinearLayout incomingPanel;
    private LinearLayout incomingExtras;
    private LinearLayout controls;
    private TextView muteBtn;
    private TextView keypadBtn;
    private TextView speakerBtn;
    private TextView holdBtn;
    private TextView swapBtn;
    private LinearLayout keypadPanel;
    private TextView dtmfView;
    private TextView endBtn;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        try {
            ta = Jarvis.tamil(this);
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            setContentView(build());
            keypadOpen = getIntent().getBooleanExtra(EXTRA_DIALPAD, false);
        } catch (RuntimeException e) {
            Log.e(TAG, "call screen failed to build", e);
            finish();
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent.getBooleanExtra(EXTRA_DIALPAD, false)) keypadOpen = true;
        render();
    }

    @Override
    protected void onStart() {
        super.onStart();
        CallHub.get().addListener(changed);
        render();
        handler.postDelayed(tick, 1000);
    }

    @Override
    protected void onStop() {
        CallHub.get().removeListener(changed);
        handler.removeCallbacks(tick);
        super.onStop();
    }

    // ------------------------------------------------------------------ building

    private LinearLayout row(Context c) {
        LinearLayout r = new LinearLayout(c);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER);
        return r;
    }

    private View build() {
        Context c = this;
        FrameLayout root = new FrameLayout(c);
        root.setBackground(new HudBackdrop(getResources().getDisplayMetrics().density));
        DialerUi.insets(root);

        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setPadding(DialerUi.dp(c, 16), DialerUi.dp(c, 24), DialerUi.dp(c, 16), DialerUi.dp(c, 24));
        root.addView(col, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        banner = DialerUi.text(c, "", 14, R.color.dialer_text, true);
        banner.setPadding(DialerUi.dp(c, 12), DialerUi.dp(c, 6), DialerUi.dp(c, 12), DialerUi.dp(c, 6));
        DialerUi.recolor(c, banner, DialerUi.color(c, R.color.dialer_key_on), false);
        banner.setVisibility(View.GONE);
        col.addView(banner, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        avatarBox = new FrameLayout(c);
        avatarInitial = DialerUi.text(c, "#", 48, R.color.dialer_text, true);
        avatarPhoto = new ImageView(c);
        avatarPhoto.setScaleType(ImageView.ScaleType.CENTER_CROP);
        avatarBox.addView(avatarInitial, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        avatarBox.addView(avatarPhoto, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        DialerUi.circle(avatarBox);
        avatarRing = new ReactorRing(c);
        avatarRing.addView(avatarBox, new FrameLayout.LayoutParams(DialerUi.dp(c, 104), DialerUi.dp(c, 104), Gravity.CENTER));
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(DialerUi.dp(c, 184), DialerUi.dp(c, 184));
        ap.topMargin = DialerUi.dp(c, 4);
        col.addView(avatarRing, ap);

        nameView = DialerUi.text(c, "", 28, R.color.dialer_text, true);
        nameView.setPadding(0, DialerUi.dp(c, 6), 0, 0);
        col.addView(nameView);
        numberView = DialerUi.text(c, "", 16, R.color.dialer_text_dim, false);
        col.addView(numberView);
        statusView = DialerUi.text(c, "", 18, R.color.dialer_key_on, false);
        statusView.setLetterSpacing(0.1f);
        statusView.setPadding(0, DialerUi.dp(c, 6), 0, DialerUi.dp(c, 6));
        col.addView(statusView);
        wave = new SignalWave(c);
        LinearLayout.LayoutParams wp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, DialerUi.dp(c, 56));
        wp.setMargins(DialerUi.dp(c, 12), DialerUi.dp(c, 4), DialerUi.dp(c, 12), DialerUi.dp(c, 4));
        col.addView(wave, wp);
        heldView = DialerUi.text(c, "", 14, R.color.dialer_text_dim, false);
        col.addView(heldView);

        waitingCard = new LinearLayout(c);
        waitingCard.setOrientation(LinearLayout.VERTICAL);
        waitingCard.setPadding(DialerUi.dp(c, 12), DialerUi.dp(c, 10), DialerUi.dp(c, 12), DialerUi.dp(c, 10));
        waitingCard.setBackground(DialerUi.panel(c, HudKit.AMBER));
        waitingText = DialerUi.text(c, "", 17, R.color.dialer_text, true);
        waitingCard.addView(waitingText);
        LinearLayout wr = row(c);
        TextView wAnswer = DialerUi.button(c, DialerText.label("waitingAnswer", ta), DialerUi.color(c, R.color.dialer_green), 48, false);
        wAnswer.setOnClickListener(v -> CallHub.get().answerWaiting());
        TextView wDecline = DialerUi.button(c, DialerText.label("decline", ta), DialerUi.color(c, R.color.dialer_red), 48, false);
        wDecline.setOnClickListener(v -> CallHub.get().declineRinging());
        wr.addView(wAnswer, DialerUi.weight(c, 4));
        wr.addView(wDecline, DialerUi.weight(c, 4));
        waitingCard.addView(wr);
        col.addView(waitingCard, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        View spacer = new View(c);
        col.addView(spacer, new LinearLayout.LayoutParams(0, 0, 1f));

        incomingPanel = row(c);
        TextView decline = DialerUi.button(c, DialerText.label("decline", ta), DialerUi.color(c, R.color.dialer_red), 84, true);
        decline.setOnClickListener(v -> {
            CallInfo r = CallHub.get().book().ringing();
            if (r != null) CallHub.get().decline(r.key);
        });
        TextView answer = DialerUi.button(c, DialerText.label("answer", ta), DialerUi.color(c, R.color.dialer_green), 84, true);
        answer.setOnClickListener(v -> CallHub.get().answerRinging());
        incomingPanel.addView(decline, DialerUi.weight(c, 12));
        incomingPanel.addView(answer, DialerUi.weight(c, 12));
        col.addView(incomingPanel, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        incomingExtras = row(c);
        TextView msg = DialerUi.button(c, DialerText.label("message", ta), DialerUi.color(c, R.color.dialer_key), 52, false);
        msg.setOnClickListener(v -> declineWithMessage());
        TextView jarvis = DialerUi.button(c, DialerText.label("jarvis", ta), DialerUi.color(c, R.color.dialer_key_on), 52, false);
        jarvis.setOnClickListener(v -> letJarvisAnswer());
        incomingExtras.addView(msg, DialerUi.weight(c, 6));
        incomingExtras.addView(jarvis, DialerUi.weight(c, 6));
        col.addView(incomingExtras, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        keypadPanel = new LinearLayout(c);
        keypadPanel.setOrientation(LinearLayout.VERTICAL);
        dtmfView = DialerUi.text(c, "", 24, R.color.dialer_text, false);
        keypadPanel.addView(dtmfView);
        String[][] keys = {{"1", "2", "3"}, {"4", "5", "6"}, {"7", "8", "9"}, {"*", "0", "#"}};
        for (String[] kr : keys) {
            LinearLayout r = row(c);
            for (String k : kr) {
                TextView key = DialerUi.button(c, k, DialerUi.color(c, R.color.dialer_key), 56, true);
                key.setText(DialerUi.keyLabel(k));
                key.setTextSize(24);
                key.setLineSpacing(0, 0.85f);
                key.setOnClickListener(v -> sendDtmf(k.charAt(0)));
                r.addView(key, DialerUi.weight(c, 4));
            }
            keypadPanel.addView(r);
        }
        col.addView(keypadPanel, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        controls = new LinearLayout(c);
        controls.setOrientation(LinearLayout.VERTICAL);
        LinearLayout r1 = row(c);
        muteBtn = DialerUi.glyphButton(c, HudGlyph.Kind.MIC, DialerText.label("mute", ta));
        muteBtn.setOnClickListener(v -> CallHub.get().setMuted(!CallHub.get().isMuted()));
        keypadBtn = DialerUi.glyphButton(c, HudGlyph.Kind.DIALPAD, DialerText.label("keypad", ta));
        keypadBtn.setOnClickListener(v -> {
            keypadOpen = !keypadOpen;
            render();
        });
        speakerBtn = DialerUi.glyphButton(c, HudGlyph.Kind.SPEAKER, DialerText.label("speaker", ta));
        speakerBtn.setOnClickListener(v -> {
            CallHub h = CallHub.get();
            int target = AudioRoutes.hasHeadsetRoute(h.supportedRoutes()) ? AudioRoutes.next(h.route(), h.supportedRoutes())
                    : AudioRoutes.speakerToggle(h.route(), h.supportedRoutes());
            h.setRoute(target);
        });
        r1.addView(muteBtn, DialerUi.weight(c, 4));
        r1.addView(keypadBtn, DialerUi.weight(c, 4));
        r1.addView(speakerBtn, DialerUi.weight(c, 4));
        LinearLayout r2 = row(c);
        holdBtn = DialerUi.glyphButton(c, HudGlyph.Kind.PAUSE, DialerText.label("hold", ta));
        holdBtn.setOnClickListener(v -> {
            CallInfo p = CallHub.get().book().primary();
            if (p == null) return;
            if (p.kind == CallKind.HOLDING) CallHub.get().unhold(p.key);
            else CallHub.get().hold(p.key);
        });
        swapBtn = DialerUi.glyphButton(c, HudGlyph.Kind.SWAP, DialerText.label("swap", ta));
        swapBtn.setOnClickListener(v -> CallHub.get().swap());
        r2.addView(holdBtn, DialerUi.weight(c, 4));
        r2.addView(swapBtn, DialerUi.weight(c, 4));
        controls.addView(r1);
        controls.addView(r2);
        col.addView(controls, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        endBtn = DialerUi.button(c, DialerText.label("end", ta), DialerUi.color(c, R.color.dialer_red), 60, false);
        endBtn.setTextSize(20);
        endBtn.setTypeface(endBtn.getTypeface(), android.graphics.Typeface.BOLD);
        endBtn.setOnClickListener(v -> {
            CallInfo p = CallHub.get().book().primary();
            if (p == null || !CallHub.get().disconnect(p.key)) CallHub.get().disconnectPrimary();
        });
        LinearLayout.LayoutParams ep = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ep.topMargin = DialerUi.dp(c, 12);
        col.addView(endBtn, ep);
        return root;
    }

    // ------------------------------------------------------------------ drawing

    private void render() {
        try {
            CallHub hub = CallHub.get();
            CallBook book = hub.book();
            CallInfo p = book.primary();
            if (p == null) {
                if (!finishing) {
                    finishing = true;
                    statusView.setText(DialerText.status(CallKind.DISCONNECTED, false, ta));
                    handler.postDelayed(this::finish, 700);
                }
                return;
            }
            finishing = false;
            CallInfo incoming = book.incoming();
            CallInfo shown = incoming != null ? incoming : p;
            CallButtons btn = CallButtons.forCall(shown.kind, shown.canHold, book.held() != null && shown.kind == CallKind.ACTIVE);

            String title = shown.title();
            nameView.setText(title.isEmpty() ? DialerText.unknownCaller(ta) : title);
            numberView.setText(shown.name.isEmpty() ? "" : DialString.pretty(shown.number));
            setPhoto(shown);

            boolean emergency = DialString.isEmergency(shown.number);
            if (emergency) {
                banner.setText(DialerText.label("emergency", ta));
                banner.setVisibility(View.VISIBLE);
            } else if (hub.isJarvisAnswering()) {
                banner.setText(DialerText.label("jarvisAnswering", ta));
                banner.setVisibility(View.VISIBLE);
            } else {
                banner.setVisibility(View.GONE);
            }
            renderStatus();

            CallInfo waiting = book.waiting();
            waitingCard.setVisibility(waiting != null ? View.VISIBLE : View.GONE);
            if (waiting != null) waitingText.setText(DialerText.label("waiting", ta) + ": " + (waiting.title().isEmpty() ? DialerText.unknownCaller(ta) : waiting.title()));
            CallInfo held = book.held();
            heldView.setText(held != null && shown.kind != CallKind.HOLDING ? DialerText.label("onHold", ta) + (held.title().isEmpty() ? DialerText.unknownCaller(ta) : held.title()) : "");

            boolean ringing = incoming != null && !hub.isJarvisAnswering();
            incomingPanel.setVisibility(ringing ? View.VISIBLE : View.GONE);
            incomingExtras.setVisibility(ringing ? View.VISIBLE : View.GONE);
            boolean inCall = !ringing && incoming == null;
            controls.setVisibility(inCall && !keypadOpen ? View.VISIBLE : View.GONE);
            keypadPanel.setVisibility(inCall && keypadOpen && btn.keypad ? View.VISIBLE : View.GONE);
            endBtn.setVisibility(ringing ? View.GONE : View.VISIBLE);
            endBtn.setEnabled(btn.end || incoming != null);
            if (incoming != null && hub.isJarvisAnswering()) endBtn.setEnabled(true);

            muteBtn.setEnabled(btn.mute);
            muteBtn.setAlpha(btn.mute ? 1f : 0.4f);
            muteBtn.setText(DialerText.label(hub.isMuted() ? "unmute" : "mute", ta));
            glyph(muteBtn, hub.isMuted() ? HudGlyph.Kind.MIC_OFF : HudGlyph.Kind.MIC, hub.isMuted());
            keypadBtn.setEnabled(btn.keypad);
            keypadBtn.setAlpha(btn.keypad ? 1f : 0.4f);
            int route = hub.route();
            boolean headsetRoute = AudioRoutes.hasHeadsetRoute(hub.supportedRoutes());
            speakerBtn.setText(headsetRoute ? AudioRoutes.label(route, ta) : DialerText.label("speaker", ta));
            glyph(speakerBtn, HudGlyph.Kind.SPEAKER, route == AudioRoutes.SPEAKER || headsetRoute);
            speakerBtn.setEnabled(btn.speaker);
            speakerBtn.setAlpha(btn.speaker ? 1f : 0.4f);
            holdBtn.setVisibility(btn.hold ? View.VISIBLE : View.GONE);
            holdBtn.setText(DialerText.label(btn.holdIsResume ? "resume" : "hold", ta));
            glyph(holdBtn, HudGlyph.Kind.PAUSE, btn.holdIsResume);
            glyph(keypadBtn, HudGlyph.Kind.DIALPAD, keypadOpen);
            boolean talking = shown.kind == CallKind.ACTIVE && !hub.isMuted() && incoming == null;
            wave.setLive(talking);
            wave.setAccent(emergency ? HudKit.RED : HudKit.CYAN);
            avatarRing.setBusy(shown.kind == CallKind.ACTIVE || ringing);
            avatarRing.setAccent(emergency ? HudKit.RED : ringing ? HudKit.GREEN : HudKit.CYAN);
            swapBtn.setVisibility(btn.swap ? View.VISIBLE : View.GONE);

            if (shown.kind == CallKind.PICK_SIM) askSim(shown);
        } catch (RuntimeException e) {
            Log.w(TAG, "render: " + e.getClass().getSimpleName());
        }
    }

    private static void glyph(TextView b, HudGlyph.Kind kind, boolean on) {
        HudGlyph g = DialerUi.glyphOf(b);
        if (g == null) return;
        g.setKind(kind);
        g.setActive(on);
    }

    private void renderStatus() {
        try {
            CallInfo shown = CallHub.get().book().incoming();
            if (shown == null) shown = CallHub.get().book().primary();
            if (shown == null) return;
            if (shown.kind == CallKind.ACTIVE) {
                statusView.setText(DialerText.duration((System.currentTimeMillis() - shown.connectedAt) / 1000));
            } else {
                statusView.setText(DialerText.status(shown.kind, shown.incoming, ta));
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "status: " + e.getClass().getSimpleName());
        }
    }

    private void setPhoto(CallInfo shown) {
        String t = shown.title();
        avatarInitial.setText(DialerUi.initial(shown.name.isEmpty() ? "" : shown.name));
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        g.setColor(HudKit.withAlpha(DialerUi.initialColor(t), 150));
        g.setStroke(DialerUi.dp(this, 2), HudKit.CYAN);
        avatarInitial.setBackground(g);
        if (!photoFor.equals(shown.number)) {
            photoFor = shown.number;
            avatarPhoto.setImageDrawable(null);
            final String number = shown.number;
            new Thread(() -> {
                Uri u = ContactNames.photoFor(getApplicationContext(), number);
                if (u != null) handler.post(() -> {
                    if (number.equals(photoFor)) {
                        try {
                            avatarPhoto.setImageURI(u);
                        } catch (RuntimeException e) {
                            Log.w(TAG, "photo: " + e.getClass().getSimpleName());
                        }
                    }
                });
            }, "dialer-photo").start();
        }
    }

    // ------------------------------------------------------------------ actions

    private void sendDtmf(char d) {
        CallInfo p = CallHub.get().book().primary();
        if (p == null) return;
        CallHub.get().playDtmf(p.key, d);
        handler.postDelayed(() -> CallHub.get().stopDtmf(p.key), 120);
        dtmf.append(d);
        dtmfView.setText(dtmf.toString());
    }

    private void letJarvisAnswer() {
        CallInfo r = CallHub.get().book().ringing();
        if (r == null) return;
        CallHub.get().setJarvisAnswering(true);
        CallAnswer.answerNow(getApplicationContext(), r.number, r.name);
    }

    private void declineWithMessage() {
        final CallInfo r = CallHub.get().book().ringing();
        if (r == null) return;
        final String[] texts = DialerText.quickReplies(ta);
        AlertDialog.Builder b = new AlertDialog.Builder(this);
        b.setTitle(DialerText.label("message", ta));
        b.setItems(texts, (d, which) -> {
            final String text = texts[which];
            final String number = r.number;
            final String name = r.name;
            CallHub.get().decline(r.key);
            if (DialString.clean(number).isEmpty()) {
                Toast.makeText(this, DialerText.noNumberToText(ta), Toast.LENGTH_LONG).show();
                return;
            }
            MessageSender.send(getApplicationContext(), "sms", name.isEmpty() ? number : name, number, text, false, (outcome, how) ->
                    Toast.makeText(getApplicationContext(), outcome == MessageSender.Outcome.SENT ? DialerText.messageSent(ta) : DialerText.messageNotSent(ta), Toast.LENGTH_LONG).show());
        });
        b.setNegativeButton(DialerText.label("cancel", ta), null);
        b.show();
    }

    /** Dual SIM, no default SIM set: Telecom waits until the dialer picks one. */
    @android.annotation.SuppressLint("MissingPermission") // permission checked before the call (or SecurityException caught); lint cannot see the helper
    private void askSim(CallInfo call) {
        if (simDialogFor.equals(call.key)) return;
        simDialogFor = call.key;
        try {
            TelecomManager tm = getSystemService(TelecomManager.class);
            final List<PhoneAccountHandle> handles = tm == null ? new ArrayList<>() : new ArrayList<>(tm.getCallCapablePhoneAccounts());
            if (handles.isEmpty()) {
                CallHub.get().disconnect(call.key);
                return;
            }
            String[] labels = new String[handles.size()];
            for (int i = 0; i < labels.length; i++) {
                PhoneAccount acc = tm.getPhoneAccount(handles.get(i));
                labels[i] = acc == null || acc.getLabel() == null ? "SIM " + (i + 1) : acc.getLabel().toString();
            }
            new AlertDialog.Builder(this).setTitle(DialerText.label("pickSim", ta)).setCancelable(false)
                    .setItems(labels, (d, which) -> CallHub.get().chooseSim(call.key, handles.get(which)))
                    .setNegativeButton(DialerText.label("cancel", ta), (d, w) -> CallHub.get().disconnect(call.key)).show();
        } catch (RuntimeException e) {
            Log.w(TAG, "sim choice: " + e.getClass().getSimpleName());
            CallHub.get().disconnect(call.key);
        }
    }
}
