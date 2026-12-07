package com.example.voiceassistant.features.ledger;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.features.cards.Card;
import com.example.voiceassistant.features.cards.DetailCard;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * "Messages &amp; money": tabs Transactions / Accounts / Promotions / Spam / OTP / Other over the money book.
 * Programmatic views only. Account numbers show their last 4 digits; OTP codes and personal messages are not kept.
 */
public class LedgerActivity extends AppCompatActivity {
    public static Intent intent(Context ctx) {
        return new Intent(ctx, LedgerActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
    }

    private static final String[] TABS_EN = {"Transactions", "Accounts", "Promotions", "Spam", "OTP", "Other"};
    private static final String[] TABS_TA = {"பரிவர்த்தனைகள்", "கணக்குகள்", "விளம்பரங்கள்", "ஸ்பேம்", "OTP", "மற்றவை"};

    private final Handler ui = new Handler(Looper.getMainLooper());
    private boolean ta, night;
    private int bg, fg, sub, cardBg, accent, chipOff;
    private int tab;
    private LinearLayout content;
    private LinearLayout tabBar;
    private TextView status;
    private LedgerBook snapshot;
    private long snapshotAt;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ta = Jarvis.tamil(this);
        night = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        bg = night ? Color.parseColor("#121212") : Color.parseColor("#F6F6F4");
        fg = night ? Color.parseColor("#F2F2F2") : Color.parseColor("#1B1B1B");
        sub = night ? Color.parseColor("#B8B8B8") : Color.parseColor("#5A5A5A");
        cardBg = night ? Color.parseColor("#1E1E1E") : Color.WHITE;
        accent = night ? Color.parseColor("#8AB4F8") : Color.parseColor("#1A56B0");
        chipOff = night ? Color.parseColor("#2A2A2A") : Color.parseColor("#E4E4E0");

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(bg);
        root.setPadding(dp(16), dp(36), dp(16), dp(8));

        TextView title = text(ta ? "செய்திகள் & பணம்" : "Messages & money", 26, fg, true);
        root.addView(title);
        status = text("", 14, sub, false);
        root.addView(status);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(0, dp(8), 0, dp(8));
        TextView update = chip(ta ? "புதுப்பி" : "Update", true);
        update.setOnClickListener(v -> refresh(true));
        actions.addView(update);
        root.addView(actions);

        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        tabBar = new LinearLayout(this);
        tabBar.setOrientation(LinearLayout.HORIZONTAL);
        hs.addView(tabBar);
        root.addView(hs);

        ScrollView sv = new ScrollView(this);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(0, dp(8), 0, dp(24));
        sv.addView(content);
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);

        buildTabs();
        refresh(false);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        refresh(false);
    }

    private void buildTabs() {
        tabBar.removeAllViews();
        String[] names = ta ? TABS_TA : TABS_EN;
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            TextView c = chip(names[i], i == tab);
            c.setOnClickListener(v -> {
                tab = idx;
                buildTabs();
                render();
            });
            tabBar.addView(c);
        }
    }

    /** Loads the book (and, when asked or when it is stale, reads new messages first) off the main thread. */
    private void refresh(boolean scan) {
        status.setText(ta ? "படிக்கிறேன்..." : "Reading...");
        LedgerSync.WORK.execute(() -> {
            String note = "";
            try {
                if (scan || System.currentTimeMillis() - LedgerStore.prefs(this).number("last_scan", 0) > 5 * 60_000L) {
                    LedgerSync.Result r = LedgerSync.catchUp(this, true);
                    if (r.noPermission) note = ta ? "மெசேஜ் அனுமதி இல்லை" : "Message permission is off";
                    else if (scan) note = ta ? r.added + " புதியவை" : r.added + " new";
                }
            } catch (RuntimeException ignored) {
                // show what we have
            }
            LedgerBook copy = LedgerStore.read(this, b -> new LedgerBook(copyOf(b.all()), new java.util.HashMap<>(b.names())));
            String n = note;
            ui.post(() -> {
                snapshot = copy;
                snapshotAt = System.currentTimeMillis();
                status.setText((ta ? "உங்கள் போனில் மட்டும் · " : "On this phone only · ") + copy.all().size() + (ta ? " செய்திகள்" : " messages") + (n.isEmpty() ? "" : " · " + n));
                render();
            });
        });
    }

    private static List<Parsed> copyOf(List<Parsed> src) {
        List<Parsed> out = new ArrayList<>(src.size());
        for (Parsed p : src) out.add(LedgerCodec.decodeOne(LedgerCodec.encodeOne(p)));
        out.removeIf(java.util.Objects::isNull);
        return out;
    }

    private void render() {
        content.removeAllViews();
        if (snapshot == null) return;
        long now = System.currentTimeMillis();
        TimeZone tz = TimeZone.getDefault();
        switch (tab) {
            case 0: renderTransactions(now, tz); break;
            case 1: renderAccounts(now, tz); break;
            case 2: renderMessages(Parsed.Kind.PROMOTION, now, tz); break;
            case 3: renderMessages(Parsed.Kind.SPAM, now, tz); break;
            case 4: renderMessages(Parsed.Kind.OTP, now, tz); break;
            default: renderOther(now, tz); break;
        }
    }

    private void renderTransactions(long now, TimeZone tz) {
        List<Parsed> tx = snapshot.money(0, Long.MAX_VALUE, Parsed.Dir.NONE, null);
        if (tx.isEmpty()) {
            empty(ta ? "இன்னும் பணப் பரிவர்த்தனை மெசேஜ் இல்லை." : "No transaction messages yet.");
            return;
        }
        int n = 0;
        for (Parsed p : tx) {
            if (n++ == 150) break;
            String amount = p.unknownAmount ? (ta ? "அயல்நாட்டுப் பணம்" : "foreign currency") : (p.dir == Parsed.Dir.CREDIT ? "+" : "-") + LedgerCards.rs(p.amount);
            String who = p.party.isEmpty() ? (p.sub == Parsed.Sub.NONE ? "" : p.sub.name().toLowerCase(Locale.ROOT).replace('_', ' ')) : p.party;
            String acct = p.account == null ? "" : display(p.account);
            String line2 = acct + " · " + LedgerText.dateWord(p.at, now, tz, ta)
                    + (p.hasBalance() ? (ta ? " · இருப்பு " : " · balance ") + LedgerCards.rs(p.balance) : "");
            View row = row(amount + (who.isEmpty() ? "" : "  " + who), line2, p.dir == Parsed.Dir.CREDIT ? (night ? Color.parseColor("#7FD28A") : Color.parseColor("#1B7A2B")) : fg);
            final Parsed fp = p;
            row.setOnClickListener(v -> DetailCard.show(this, detail(fp, now, tz)));
            content.addView(row);
        }
    }

    private String display(Account a) {
        String name = snapshot.nameOf(a);
        return name.isEmpty() ? a.label() : name + " (" + a.label() + ")";
    }

    private Card detail(Parsed p, long now, TimeZone tz) {
        Card.Builder b = Card.builder(p.dir == Parsed.Dir.CREDIT ? (ta ? "வரவு" : "Credited") : (ta ? "செலவு" : "Debited")).sensitive(true).tamil(ta);
        b.row(ta ? "தொகை" : "Amount", p.unknownAmount ? (ta ? "அயல்நாட்டுப் பணம்" : "foreign currency") : LedgerCards.rs(p.amount));
        if (p.account != null) b.row(ta ? "கணக்கு" : "Account", display(p.account));
        if (!p.party.isEmpty()) b.row(p.dir == Parsed.Dir.CREDIT ? (ta ? "யாரிடமிருந்து" : "From") : (ta ? "யாருக்கு" : "To"), p.party);
        if (p.sub != Parsed.Sub.NONE) b.row(ta ? "வகை" : "Type", p.sub.name().toLowerCase(Locale.ROOT).replace('_', ' '));
        if (!p.category.isEmpty()) b.row(ta ? "பிரிவு" : "Category", p.category);
        b.row(ta ? "நேரம்" : "When", new java.text.SimpleDateFormat("d MMM yyyy, h:mm a", Locale.ENGLISH).format(new java.util.Date(p.at)));
        if (p.hasBalance()) b.row(ta ? "மெசேஜில் இருப்பு" : "Balance in the message", LedgerCards.rs(p.balance));
        if (!Double.isNaN(p.limit)) b.row(ta ? "மீதி கார்டு லிமிட்" : "Card limit left", LedgerCards.rs(p.limit));
        if (!p.sender.isEmpty()) b.row(ta ? "அனுப்பியவர்" : "Sender", p.sender);
        return b.build();
    }

    private void renderAccounts(long now, TimeZone tz) {
        List<LedgerBook.AccountView> views = snapshot.accounts(now, tz);
        if (views.isEmpty()) {
            empty(ta ? "இன்னும் கணக்கு மெசேஜ் இல்லை." : "No account messages yet.");
            return;
        }
        for (LedgerBook.AccountView v : views) {
            LinearLayout box = box();
            box.addView(text(v.displayName(), 18, fg, true));
            String bal;
            if (!v.account.holdsMoney()) {
                bal = (ta ? "கார்டு: இருப்பு இல்லை. " : "Card: no balance. ") + (Double.isNaN(v.availableLimit) ? "" : (ta ? "மீதி லிமிட் " : "Limit left ") + LedgerCards.rs(v.availableLimit)
                        + " " + LedgerText.asOf(v.limitAt, now, tz, ta));
            } else if (!v.hasStatedBalance) {
                bal = ta ? "இருப்பு மெசேஜ் இன்னும் இல்லை" : "No balance message yet";
            } else if (!v.estimateReliable) {
                bal = (ta ? "வங்கி சொன்னது " : "Bank said ") + LedgerCards.rs(v.statedBalance) + " " + LedgerText.asOfSms(v, now, tz, ta)
                        + (ta ? " · மதிப்பிட முடியவில்லை" : " · can't estimate now");
            } else if (v.hasEstimate()) {
                bal = (ta ? "சுமார் " : "About ") + LedgerCards.rs(v.estimatedBalance) + (ta ? " (மதிப்பீடு)" : " (estimate)") + "\n"
                        + (ta ? "வங்கி சொன்னது " : "Bank said ") + LedgerCards.rs(v.statedBalance) + " " + LedgerText.asOfSms(v, now, tz, ta);
            } else {
                bal = LedgerCards.rs(v.statedBalance) + " " + LedgerText.asOfSms(v, now, tz, ta);
            }
            box.addView(text(bal, 17, accent, false));
            box.addView(text((ta ? "இந்த மாதம்: வரவு " : "This month: in ") + LedgerCards.rs(v.monthCredits) + (ta ? ", செலவு " : ", out ") + LedgerCards.rs(v.monthDebits), 14, sub, false));
            box.addView(text(ta ? "பெயர் வைக்கத் தொடுங்கள்" : "Tap to name this account", 12, sub, false));
            final LedgerBook.AccountView fv = v;
            box.setOnClickListener(x -> rename(fv));
            content.addView(box);
        }
    }

    private void rename(LedgerBook.AccountView v) {
        if (v.account.last4.isEmpty()) return;
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        input.setText(v.name);
        new AlertDialog.Builder(this)
                .setTitle(ta ? "இந்தக் கணக்குக்கு என்ன பெயர்?" : "What do you call this account?")
                .setView(input)
                .setPositiveButton(ta ? "சேமி" : "Save", (d, w) -> {
                    String name = input.getText().toString().trim();
                    LedgerSync.WORK.execute(() -> {
                        LedgerStore.write(this, b -> {
                            b.setName("*|" + v.account.last4, name);
                            return null;
                        });
                        ui.post(() -> refresh(false));
                    });
                })
                .setNegativeButton(ta ? "வேண்டாம்" : "Cancel", null)
                .show();
    }

    private void renderMessages(Parsed.Kind kind, long now, TimeZone tz) {
        List<Parsed> list = snapshot.ofKind(kind, 0, Long.MAX_VALUE);
        if (list.isEmpty()) {
            empty(ta ? "எதுவும் இல்லை." : "Nothing here.");
            return;
        }
        int n = 0;
        for (Parsed p : list) {
            if (n++ == 150) break;
            String head = (p.sender.isEmpty() ? (ta ? "எண்" : "number") : p.sender) + " · " + LedgerText.dateWord(p.at, now, tz, ta);
            String body = kind == Parsed.Kind.OTP ? (ta ? "OTP மெசேஜ் (குறியீடு சேமிக்கப்படவில்லை)" : "One-time code message (the code is not kept)") : p.snippet;
            content.addView(row(head, body, fg));
        }
    }

    private void renderOther(long now, TimeZone tz) {
        List<Parsed> list = new ArrayList<>();
        for (Parsed.Kind k : new Parsed.Kind[]{Parsed.Kind.BILL, Parsed.Kind.DELIVERY, Parsed.Kind.BALANCE, Parsed.Kind.OTHER, Parsed.Kind.PERSONAL}) {
            list.addAll(snapshot.ofKind(k, 0, Long.MAX_VALUE));
        }
        list.sort((a, b) -> Long.compare(b.at, a.at));
        if (list.isEmpty()) {
            empty(ta ? "எதுவும் இல்லை." : "Nothing here.");
            return;
        }
        int n = 0;
        for (Parsed p : list) {
            if (n++ == 150) break;
            String head = p.kind.name().toLowerCase(Locale.ROOT) + (p.status == Parsed.Status.DONE ? "" : " (" + p.status.name().toLowerCase(Locale.ROOT) + ")")
                    + " · " + (p.sender.isEmpty() ? (ta ? "ஒருவர்" : "a contact") : p.sender) + " · " + LedgerText.dateWord(p.at, now, tz, ta);
            String body = p.kind == Parsed.Kind.PERSONAL ? (ta ? "தனிப்பட்ட மெசேஜ் (உரை சேமிக்கப்படவில்லை)" : "Personal message (the text is not kept)")
                    : p.kind == Parsed.Kind.BALANCE ? (p.account == null ? "" : display(p.account)) + (p.hasBalance() ? "  " + LedgerCards.rs(p.balance) : "") : p.snippet;
            content.addView(row(head, body, fg));
        }
    }

    // ------------------------------------------------------------------ views

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private TextView chip(String s, boolean on) {
        TextView c = text(s, 15, on ? Color.WHITE : fg, on);
        c.setPadding(dp(14), dp(8), dp(14), dp(8));
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(18));
        d.setColor(on ? accent : chipOff);
        c.setBackground(d);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, dp(8), 0);
        c.setLayoutParams(lp);
        c.setGravity(Gravity.CENTER);
        return c;
    }

    private LinearLayout box() {
        LinearLayout b = new LinearLayout(this);
        b.setOrientation(LinearLayout.VERTICAL);
        b.setPadding(dp(14), dp(12), dp(14), dp(12));
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(12));
        d.setColor(cardBg);
        b.setBackground(d);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(8));
        b.setLayoutParams(lp);
        return b;
    }

    private View row(String line1, String line2, int color) {
        LinearLayout b = box();
        b.addView(text(line1, 16, color, true));
        if (line2 != null && !line2.isEmpty()) b.addView(text(line2, 14, sub, false));
        return b;
    }

    private void empty(String s) {
        TextView t = text(s, 16, sub, false);
        t.setPadding(0, dp(24), 0, 0);
        content.addView(t);
    }
}
