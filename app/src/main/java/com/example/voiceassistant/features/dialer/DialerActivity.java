package com.example.voiceassistant.features.dialer;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.telecom.TelecomManager;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import com.example.voiceassistant.R;
import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.features.hudkit.HudBackdrop;
import com.example.voiceassistant.features.hudkit.HudFrame;
import com.example.voiceassistant.features.hudkit.HudGlyph;
import com.example.voiceassistant.features.hudkit.HudKit;
import com.example.voiceassistant.features.hudkit.ReactorRing;

import java.util.ArrayList;
import java.util.List;

/**
 * Jarvis's phone screen: keypad, recent calls, contacts and favourites. Opened for the phone app role (dial intents) and from Settings.
 * Tapping a recent, contact or favourite puts the number on the keypad; only the green Call button places a call.
 */
public class DialerActivity extends Activity {
    private static final String TAG = "Dialer";
    private static final int REQ_CALL = 0xD1A3;
    private static final int REQ_DATA = 0xD1A4;
    private static final int TAB_FAV = 0;
    private static final int TAB_RECENT = 1;
    private static final int TAB_CONTACTS = 2;
    private static final int TAB_KEYPAD = 3;

    private boolean ta;
    private final StringBuilder number = new StringBuilder();
    private String pendingCall = "";
    private int tab = TAB_KEYPAD;

    private TextView display;
    private TextView suggestion;
    private LinearLayout keypadPane;
    private LinearLayout listPane;
    private EditText search;
    private TextView empty;
    private ListView list;
    private final List<DialerData.Entry> entries = new ArrayList<>();
    private final TextView[] tabs = new TextView[4];
    private TextView roleBanner;
    private LinearLayout favEmpty;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        try {
            ta = Jarvis.tamil(this);
            setContentView(build());
            applyIntent(getIntent());
            show(tab);
        } catch (RuntimeException e) {
            Log.e(TAG, "dialer screen failed", e);
            finish();
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        applyIntent(intent);
        show(tab);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (roleBanner != null) roleBanner.setVisibility(DialerRole.held(this) ? View.GONE : View.VISIBLE);
        if (c().checkSelfPermission(Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED
                || c().checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            try {
                requestPermissions(new String[]{Manifest.permission.READ_CALL_LOG, Manifest.permission.READ_CONTACTS}, REQ_DATA);
            } catch (RuntimeException e) {
                Log.w(TAG, "permission ask: " + e.getClass().getSimpleName());
            }
        }
    }

    private Context c() {
        return this;
    }

    private void applyIntent(Intent i) {
        if (i == null) return;
        String action = i.getAction();
        Uri data = i.getData();
        if (data != null && "tel".equals(data.getScheme()) && (Intent.ACTION_DIAL.equals(action) || Intent.ACTION_VIEW.equals(action))) {
            String s = data.toString();
            int colon = s.indexOf(':');
            number.setLength(0);
            number.append(DialString.fromUriPart(colon >= 0 ? s.substring(colon + 1) : s));
            tab = TAB_KEYPAD;
        } else if (action != null && action.equals(Intent.ACTION_VIEW) && i.getType() != null && i.getType().contains("calls")) {
            tab = TAB_RECENT;
        }
        refreshNumber();
    }

    // ------------------------------------------------------------------ building

    private LinearLayout row() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER);
        return r;
    }

    private View build() {
        Context c = this;
        float density = getResources().getDisplayMetrics().density;
        FrameLayout root = new FrameLayout(c);
        root.setBackground(new HudBackdrop(density));
        DialerUi.insets(root);
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(DialerUi.dp(c, 14), DialerUi.dp(c, 10), DialerUi.dp(c, 14), DialerUi.dp(c, 10));
        root.addView(col, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        roleBanner = DialerUi.button(c, DialerText.t(ta, "Make Jarvis your phone app", "Jarvis-ஐ உங்கள் போன் ஆப் ஆக்குங்கள்"), DialerUi.color(c, R.color.dialer_key_on), 44, false);
        roleBanner.setOnClickListener(v -> startActivity(DialerRoleActivity.intent(this)));
        LinearLayout.LayoutParams rb = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rb.bottomMargin = DialerUi.dp(c, 8);
        col.addView(roleBanner, rb);

        // Top: Jarvis's ring, the number in a bracketed panel, and backspace.
        LinearLayout top = row();
        ReactorRing mark = new ReactorRing(c);
        mark.setCore(true);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(DialerUi.dp(c, 52), DialerUi.dp(c, 52));
        mp.rightMargin = DialerUi.dp(c, 6);
        top.addView(mark, mp);
        display = DialerUi.text(c, "", 32, R.color.dialer_text, false);
        display.setSingleLine(true);
        display.setLetterSpacing(0.06f);
        display.setBackground(DialerUi.panel(c, HudKit.CYAN));
        display.setPadding(DialerUi.dp(c, 10), 0, DialerUi.dp(c, 10), 0);
        top.addView(display, new LinearLayout.LayoutParams(0, DialerUi.dp(c, 60), 1f));
        TextView back = new TextView(c);
        back.setClickable(true);
        back.setFocusable(true);
        back.setContentDescription(DialerText.t(ta, "Delete", "நீக்கு"));
        back.setBackground(new HudGlyph(HudGlyph.Kind.BACKSPACE, HudKit.CYAN, 52, true, density));
        back.setOnClickListener(v -> {
            String s = DialString.backspace(number.toString());
            number.setLength(0);
            number.append(s);
            refreshNumber();
        });
        back.setOnLongClickListener(v -> {
            number.setLength(0);
            refreshNumber();
            return true;
        });
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(DialerUi.dp(c, 52), DialerUi.dp(c, 52));
        bp.leftMargin = DialerUi.dp(c, 6);
        top.addView(back, bp);
        col.addView(top, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        suggestion = DialerUi.text(c, "", 15, R.color.dialer_key_on, false);
        suggestion.setPadding(0, DialerUi.dp(c, 6), 0, DialerUi.dp(c, 2));
        col.addView(suggestion);

        FrameLayout body = new FrameLayout(c);
        keypadPane = new LinearLayout(c);
        keypadPane.setOrientation(LinearLayout.VERTICAL);
        keypadPane.setGravity(Gravity.CENTER);
        String[][] keys = {{"1", "2", "3"}, {"4", "5", "6"}, {"7", "8", "9"}, {"*", "0", "#"}};
        for (String[] kr : keys) {
            LinearLayout r = row();
            for (String k : kr) {
                TextView key = DialerUi.button(c, k, DialerUi.color(c, R.color.dialer_key), 64, true);
                key.setText(DialerUi.keyLabel(k));
                key.setTextSize(26);
                key.setLineSpacing(0, 0.85f);
                key.setOnClickListener(v -> {
                    number.append(k);
                    refreshNumber();
                });
                if (k.equals("0")) {
                    key.setOnLongClickListener(v -> {
                        number.append('+');
                        refreshNumber();
                        return true;
                    });
                }
                r.addView(key, DialerUi.weight(c, 6));
            }
            keypadPane.addView(r);
        }
        TextView call = DialerUi.button(c, DialerText.label("call", ta), DialerUi.color(c, R.color.dialer_green), 60, false);
        call.setTextSize(21);
        call.setTypeface(call.getTypeface(), android.graphics.Typeface.BOLD);
        call.setOnClickListener(v -> place(number.toString()));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cp.topMargin = DialerUi.dp(c, 12);
        cp.leftMargin = DialerUi.dp(c, 6);
        cp.rightMargin = DialerUi.dp(c, 6);
        keypadPane.addView(call, cp);
        body.addView(keypadPane, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        listPane = new LinearLayout(c);
        listPane.setOrientation(LinearLayout.VERTICAL);
        search = new EditText(c);
        search.setHint(DialerText.label("search", ta));
        search.setTextColor(DialerUi.color(c, R.color.dialer_text));
        search.setHintTextColor(DialerUi.color(c, R.color.dialer_text_dim));
        search.setSingleLine(true);
        search.setBackground(new HudFrame(HudFrame.Shape.PILL, HudKit.CYAN_DIM, HudFrame.Style.OUTLINE, density));
        search.setPadding(DialerUi.dp(c, 20), DialerUi.dp(c, 12), DialerUi.dp(c, 20), DialerUi.dp(c, 12));
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b2, int c2) {}

            @Override
            public void onTextChanged(CharSequence s, int a, int b2, int c2) {}

            @Override
            public void afterTextChanged(Editable s) {
                if (tab == TAB_CONTACTS) load();
            }
        });
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sp.bottomMargin = DialerUi.dp(c, 6);
        listPane.addView(search, sp);
        empty = DialerUi.text(c, "", 16, R.color.dialer_text_dim, false);
        empty.setPadding(0, DialerUi.dp(c, 24), 0, 0);
        listPane.addView(empty);
        favEmpty = emptyFavourites(c, density);
        LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fp.setMargins(DialerUi.dp(c, 18), DialerUi.dp(c, 48), DialerUi.dp(c, 18), 0);
        listPane.addView(favEmpty, fp);
        list = new ListView(c);
        list.setDivider(null);
        list.setSelector(new android.graphics.drawable.ColorDrawable(0));
        list.setAdapter(new BaseAdapter() {
            @Override
            public int getCount() {
                return entries.size();
            }

            @Override
            public Object getItem(int i) {
                return entries.get(i);
            }

            @Override
            public long getItemId(int i) {
                return i;
            }

            @Override
            public View getView(int i, View v, ViewGroup parent) {
                return entryRow(c, entries.get(i), density);
            }
        });
        list.setOnItemClickListener((p, v, pos, id) -> {
            if (pos < 0 || pos >= entries.size()) return;
            number.setLength(0);
            number.append(DialString.clean(entries.get(pos).number));
            refreshNumber();
            show(TAB_KEYPAD);
        });
        listPane.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        body.addView(listPane, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        col.addView(body, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout bar = row();
        bar.setPadding(0, DialerUi.dp(c, 8), 0, 0);
        String[] names = {"favourites", "recents", "contacts", "keypadTab"};
        for (int i = 0; i < 4; i++) {
            final int idx = i;
            TextView t = DialerUi.button(c, DialerText.label(names[i], ta), DialerUi.color(c, R.color.dialer_key), 44, false);
            t.setTextSize(13);
            t.setSingleLine(true);
            t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            t.setPadding(DialerUi.dp(c, 4), DialerUi.dp(c, 6), DialerUi.dp(c, 4), DialerUi.dp(c, 6));
            t.setOnClickListener(v -> show(idx));
            tabs[i] = t;
            bar.addView(t, DialerUi.weight(c, 3));
        }
        col.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return root;
    }

    /** One recent call or contact as a bracketed card: a direction icon (recents) or an initial (contacts), the name and the detail. */
    private View entryRow(Context c, DialerData.Entry e, float density) {
        boolean recent = e.kind != DialerData.Entry.NONE;
        int accent = e.missed ? HudKit.RED : HudKit.CYAN_DIM;
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        l.setBackground(DialerUi.panel(c, accent));
        l.setPadding(DialerUi.dp(c, 14), DialerUi.dp(c, 12), DialerUi.dp(c, 12), DialerUi.dp(c, 12));

        View lead;
        if (recent) {
            HudGlyph.Kind k = e.kind == DialerData.Entry.MISSED ? HudGlyph.Kind.MISSED : e.kind == DialerData.Entry.OUT ? HudGlyph.Kind.CALL_OUT : HudGlyph.Kind.CALL_IN;
            int gc = e.kind == DialerData.Entry.MISSED ? HudKit.RED : e.kind == DialerData.Entry.OUT ? HudKit.CYAN : HudKit.GREEN;
            View g = new View(c);
            g.setBackground(new HudGlyph(k, gc, 26, false, density));
            lead = g;
        } else {
            TextView init = DialerUi.text(c, DialerUi.initial(e.name), 17, R.color.dialer_text, true);
            android.graphics.drawable.GradientDrawable ring = new android.graphics.drawable.GradientDrawable();
            ring.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            int tint = DialerUi.initialColor(e.title());
            ring.setColor(HudKit.withAlpha(tint, 90));
            ring.setStroke(DialerUi.dp(c, 2), HudKit.withAlpha(HudKit.CYAN, 200));
            init.setBackground(ring);
            lead = init;
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(DialerUi.dp(c, recent ? 28 : 42), DialerUi.dp(c, recent ? 28 : 42));
        lp.rightMargin = DialerUi.dp(c, 14);
        l.addView(lead, lp);

        LinearLayout texts = new LinearLayout(c);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t = DialerUi.text(c, e.title(), 17, e.missed ? R.color.dialer_red : R.color.dialer_text, true);
        t.setGravity(Gravity.START);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        String sub = e.detail;
        if (recent) {
            String kind = DialerText.label(e.kind == DialerData.Entry.MISSED ? "missed" : e.kind == DialerData.Entry.OUT ? "outgoing" : "incoming", ta);
            sub = kind + "  ·  " + e.detail;
        }
        TextView d = DialerUi.text(c, sub, 13, R.color.dialer_text_dim, false);
        d.setGravity(Gravity.START);
        d.setSingleLine(true);
        texts.addView(t);
        texts.addView(d);
        l.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        View chevron = new View(c);
        chevron.setBackground(new HudGlyph(HudGlyph.Kind.CHEVRON, HudKit.withAlpha(HudKit.CYAN, 160), 18, false, density));
        l.addView(chevron, new LinearLayout.LayoutParams(DialerUi.dp(c, 18), DialerUi.dp(c, 18)));

        FrameLayout wrap = new FrameLayout(c);
        wrap.setPadding(0, DialerUi.dp(c, 4), 0, DialerUi.dp(c, 4));
        wrap.addView(l, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return wrap;
    }

    /** The empty favourites card: a star in Jarvis's ring, a short hint and a button to the contacts. */
    private LinearLayout emptyFavourites(Context c, float density) {
        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setBackground(DialerUi.panel(c, HudKit.CYAN));
        card.setPadding(DialerUi.dp(c, 20), DialerUi.dp(c, 24), DialerUi.dp(c, 20), DialerUi.dp(c, 22));
        ReactorRing ring = new ReactorRing(c);
        View star = new View(c);
        star.setBackground(new HudGlyph(HudGlyph.Kind.STAR, HudKit.CYAN, 34, false, density));
        ring.addView(star, new FrameLayout.LayoutParams(DialerUi.dp(c, 34), DialerUi.dp(c, 34), Gravity.CENTER));
        card.addView(ring, new LinearLayout.LayoutParams(DialerUi.dp(c, 96), DialerUi.dp(c, 96)));
        TextView title = DialerUi.text(c, DialerText.label("noFavTitle", ta).toUpperCase(java.util.Locale.ROOT), 18, R.color.dialer_text, true);
        title.setLetterSpacing(0.08f);
        title.setPadding(0, DialerUi.dp(c, 14), 0, DialerUi.dp(c, 4));
        card.addView(title);
        card.addView(DialerUi.text(c, DialerText.label("noFavHint", ta), 14, R.color.dialer_text_dim, false));
        TextView browse = DialerUi.button(c, DialerText.label("browseContacts", ta), DialerUi.color(c, R.color.dialer_key), 48, false);
        browse.setTextColor(HudKit.CYAN);
        ((HudFrame) browse.getBackground()).setLit(true);
        browse.setOnClickListener(v -> show(TAB_CONTACTS));
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bp.topMargin = DialerUi.dp(c, 18);
        card.addView(browse, bp);
        return card;
    }

    // ------------------------------------------------------------------ behaviour

    private void refreshNumber() {
        if (display == null) return;
        String s = number.toString();
        display.setText(s);
        display.setTextSize(s.length() > 14 ? 22 : 32);
        suggestion.setText("");
        if (s.length() >= 3 && !DialString.isUssd(s)) {
            final String q = s;
            new Thread(() -> {
                List<DialerData.Entry> m = DialerData.contacts(getApplicationContext(), q);
                if (m.isEmpty()) return;
                final DialerData.Entry e = m.get(0);
                runOnUiThread(() -> {
                    if (q.equals(number.toString())) suggestion.setText(e.title() + "  " + e.detail);
                });
            }, "dialer-suggest").start();
        }
    }

    private void show(int t) {
        tab = t;
        for (int i = 0; i < tabs.length; i++) {
            if (tabs[i] != null) DialerUi.recolor(this, tabs[i], DialerUi.color(this, i == t ? R.color.dialer_key_on : R.color.dialer_key), false);
        }
        keypadPane.setVisibility(t == TAB_KEYPAD ? View.VISIBLE : View.GONE);
        listPane.setVisibility(t == TAB_KEYPAD ? View.GONE : View.VISIBLE);
        search.setVisibility(t == TAB_CONTACTS ? View.VISIBLE : View.GONE);
        favEmpty.setVisibility(View.GONE);
        empty.setVisibility(View.GONE);
        if (t != TAB_KEYPAD) load();
    }

    private void load() {
        final int which = tab;
        final String q = search.getText().toString();
        new Thread(() -> {
            Context app = getApplicationContext();
            final List<DialerData.Entry> got = which == TAB_FAV ? DialerData.favourites(app) : which == TAB_RECENT ? DialerData.recents(app, 80) : DialerData.contacts(app, q);
            runOnUiThread(() -> {
                if (which != tab) return;
                entries.clear();
                entries.addAll(got);
                ((BaseAdapter) list.getAdapter()).notifyDataSetChanged();
                boolean favCard = got.isEmpty() && which == TAB_FAV;
                favEmpty.setVisibility(favCard ? View.VISIBLE : View.GONE);
                empty.setVisibility(got.isEmpty() && !favCard ? View.VISIBLE : View.GONE);
                empty.setText(got.isEmpty() && !favCard ? DialerText.label(which == TAB_RECENT ? "noRecents" : "noContacts", ta) : "");
            });
        }, "dialer-load").start();
    }

    /** Places the call through Telecom. Emergency numbers go exactly the same way and are never blocked or delayed by Jarvis. */
    private void place(String raw) {
        String n = DialString.forPlacing(raw);
        if (!DialString.dialable(n)) return;
        if (checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
            pendingCall = n;
            requestPermissions(new String[]{Manifest.permission.CALL_PHONE}, REQ_CALL);
            return;
        }
        try {
            TelecomManager tm = getSystemService(TelecomManager.class);
            if (tm == null) throw new IllegalStateException("no telecom");
            tm.placeCall(Uri.fromParts("tel", n, null), new Bundle());
        } catch (RuntimeException e) {
            Log.w(TAG, "placeCall: " + e.getClass().getSimpleName());
            Toast.makeText(this, DialerText.t(ta, "I couldn't place that call.", "அந்த அழைப்பை செய்ய முடியவில்லை."), Toast.LENGTH_LONG).show();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_CALL) {
            boolean ok = grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            String n = pendingCall;
            pendingCall = "";
            if (ok && !n.isEmpty()) place(n);
        } else if (requestCode == REQ_DATA && tab != TAB_KEYPAD) {
            load();
        }
    }
}
