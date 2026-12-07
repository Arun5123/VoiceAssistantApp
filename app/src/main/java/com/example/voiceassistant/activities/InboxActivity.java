package com.example.voiceassistant.activities;

import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.text.format.DateUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.cardview.widget.CardView;
import androidx.core.content.ContextCompat;

import com.example.voiceassistant.R;
import com.example.voiceassistant.assist.InboxStore;
import com.example.voiceassistant.assist.LanguageTools;
import com.example.voiceassistant.utils.TextMatcher;

import java.util.List;

/** Calls the assistant handled (with the callers' messages) and Jarvis's check-ins. */
public class InboxActivity extends AppCompatActivity {
    private LinearLayout list;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle(R.string.inbox_title);
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(ContextCompat.getColor(this, R.color.surface_dark));
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        list.setPadding(pad, pad, pad, pad);
        scroll.addView(list);
        setContentView(scroll);
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
        InboxStore.markAllRead(this);
    }

    private void render() {
        list.removeAllViews();
        List<InboxStore.Entry> entries = InboxStore.all(this);
        if (entries.isEmpty()) {
            TextView empty = text(getString(R.string.inbox_empty), 15, R.color.text_secondary_dark);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, dp(48), 0, 0);
            list.addView(empty);
            return;
        }
        for (InboxStore.Entry e : entries) list.addView(card(e));
    }

    private View card(InboxStore.Entry e) {
        CardView card = new CardView(this);
        card.setCardBackgroundColor(ContextCompat.getColor(this, R.color.card_background_dark));
        card.setRadius(dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        card.setLayoutParams(lp);

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(16), dp(14), dp(16), dp(14));
        card.addView(body);

        boolean call = InboxStore.TYPE_CALL.equals(e.type);
        String when = DateUtils.getRelativeTimeSpanString(e.time).toString();
        TextView title = text((call ? "📞 " : "🤖 ") + e.displayName() + (e.read ? "" : "  •"), 17, R.color.text_primary_dark);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        body.addView(title);
        String subtitle = call
                ? getString("declined".equals(e.status) ? R.string.inbox_call_declined : R.string.inbox_call_missed, when)
                + (e.name.isEmpty() ? "" : " · " + e.number)
                : when;
        body.addView(text(subtitle, 13, R.color.text_secondary_dark));

        LinearLayout replies = new LinearLayout(this);
        replies.setOrientation(LinearLayout.VERTICAL);
        replies.setPadding(0, dp(8), 0, 0);
        body.addView(replies);
        if (e.replies.isEmpty()) {
            replies.addView(text(getString(R.string.inbox_waiting_reply), 14, R.color.text_secondary_dark));
        }
        for (InboxStore.Reply r : e.replies) {
            TextView t = text("💬 " + r.text, 15, R.color.status_active);
            t.setTag(r.text);
            t.setTextIsSelectable(true);
            t.setPadding(0, dp(4), 0, dp(4));
            replies.addView(t);
        }

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        body.addView(actions);
        if (!e.replies.isEmpty()) {
            actions.addView(button(getString(R.string.inbox_english), v -> showTranslated(replies, false)));
            actions.addView(button(getString(R.string.inbox_tamil), v -> showTranslated(replies, true)));
            actions.addView(button(getString(R.string.inbox_original), v -> showOriginal(replies)));
        }
        if (call) {
            actions.addView(button(getString(R.string.inbox_call_back), v -> {
                startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(e.number))));
            }));
        }
        actions.addView(button(getString(R.string.inbox_delete), v -> {
            InboxStore.delete(this, e.id);
            render();
        }));
        return card;
    }

    /** Translates every reply line (Tamil<->English on the device); lines already in that language stay. */
    private void showTranslated(LinearLayout replies, boolean intoTamil) {
        for (int i = 0; i < replies.getChildCount(); i++) {
            View child = replies.getChildAt(i);
            if (!(child.getTag() instanceof String)) continue;
            TextView t = (TextView) child;
            String original = (String) t.getTag();
            if (TextMatcher.isMostlyTamil(original) == intoTamil) {
                t.setText("💬 " + original);
                continue;
            }
            t.setText(getString(R.string.inbox_translating));
            LanguageTools.translate(original, intoTamil, (text, ok) -> t.setText("💬 " + text));
        }
    }

    private void showOriginal(LinearLayout replies) {
        for (int i = 0; i < replies.getChildCount(); i++) {
            View child = replies.getChildAt(i);
            if (child.getTag() instanceof String) ((TextView) child).setText("💬 " + child.getTag());
        }
    }

    private TextView text(String s, int sp, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(ContextCompat.getColor(this, color));
        return t;
    }

    private Button button(String label, View.OnClickListener click) {
        Button b = new Button(this, null, androidx.appcompat.R.attr.borderlessButtonStyle);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextColor(ContextCompat.getColor(this, R.color.colorAccent));
        b.setOnClickListener(click);
        b.setMinWidth(0);
        b.setPadding(dp(8), 0, dp(8), 0);
        return b;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }
}
