package com.example.voiceassistant.features.askpop;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.example.voiceassistant.features.api.Jarvis;

/**
 * The pop-up behind the "Jarvis asked" notification: a dialog-themed translucent Activity (not an overlay window). Shows the
 * question and its options as buttons, or a text box; a confirm with an outside effect also shows its full read-back and is
 * disabled while the phone is locked. Answers go through {@link AskPop#answer}.
 */
public class AskPopActivity extends Activity {
    private AskPop.Question question;
    private LinearLayout box;
    private TextView status;
    private boolean tamil;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        tamil = Jarvis.tamil(this);
        setFinishOnTouchOutside(false);
        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        box.setPadding(pad, pad, pad, pad);
        setContentView(box);
        show(AskPop.fromIntent(getIntent()));
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        show(AskPop.fromIntent(intent));
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (question != null && question.outsideEffect && AskPop.isLocked(this)) {
            say(AskRules.message(AskRules.Verdict.LOCKED, tamil));
        }
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private void show(AskPop.Question q) {
        question = q;
        box.removeAllViews();
        if (q == null) {
            addText(AskRules.message(AskRules.Verdict.STALE, tamil), 18, true);
            addButton(AskLines.dismiss(tamil), v -> finish());
            return;
        }
        addText(q.title.isEmpty() ? AskLines.notificationTitle(q.text, tamil) : q.title, 13, false);
        addText(q.text, 18, true);
        if (q.outsideEffect && !q.readBack.isEmpty()) {
            addText(AskLines.confirmHeader(tamil), 13, false);
            addText(q.readBack, 16, false);
        }
        if (q.freeText && !q.outsideEffect) {
            final EditText input = new EditText(this);
            input.setHint(AskLines.typeHint(tamil));
            input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            box.addView(input);
            addButton(AskLines.send(tamil), v -> deliver(input.getText().toString()));
        }
        for (String option : q.options) addButton(option, v -> deliver(option));
        addButton(AskLines.dismiss(tamil), v -> finish());
        status = addText("", 14, false);
        if (q.outsideEffect && AskPop.isLocked(this)) say(AskRules.message(AskRules.Verdict.LOCKED, tamil));
    }

    private void deliver(String text) {
        AskPop.Result r = AskPop.answer(this, question, text);
        if (!r.done()) {
            say(r.message);
            if (r.verdict == AskRules.Verdict.STALE || r.verdict == AskRules.Verdict.REPLACED || r.verdict == AskRules.Verdict.ANSWERED) {
                box.postDelayed(this::finish, 2500);
            }
            return;
        }
        if (r.follow != null) {
            show(r.follow);
            return;
        }
        finish();
    }

    private void say(String text) {
        if (status != null) status.setText(text);
    }

    private TextView addText(String text, int sp, boolean bold) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(sp);
        if (bold) t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        t.setPadding(0, dp(4), 0, dp(8));
        box.addView(t);
        return t;
    }

    private void addButton(String label, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setGravity(Gravity.CENTER);
        b.setOnClickListener(l);
        box.addView(b, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
    }

    /** Opens the pop-up directly (for a foreground caller). */
    public static void open(Context context, AskPop.Question q) {
        try {
            context.startActivity(AskPop.intentFor(context, q));
        } catch (RuntimeException ignored) {
            // the notification is the way in
        }
    }
}
