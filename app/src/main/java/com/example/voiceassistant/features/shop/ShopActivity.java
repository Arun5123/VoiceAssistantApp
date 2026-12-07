package com.example.voiceassistant.features.shop;

import android.app.Activity;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;
import java.util.Locale;

/**
 * The compare screen: ranked rows from the last scan with price, rating, delivery and offer per app; tap a row to open it in
 * its app. Sort buttons re-rank. Built from code (no XML). Opening or adding to the cart never pays: see {@link ShopEngine}.
 */
public class ShopActivity extends Activity {
    private LinearLayout list;
    private TextView summary;
    private boolean dark;
    private int fg, bg, sub, card, accent;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        fg = dark ? Color.rgb(238, 238, 238) : Color.rgb(24, 24, 24);
        bg = dark ? Color.rgb(18, 18, 20) : Color.rgb(250, 250, 250);
        sub = dark ? Color.rgb(170, 170, 176) : Color.rgb(90, 90, 96);
        card = dark ? Color.rgb(34, 34, 38) : Color.WHITE;
        accent = dark ? Color.rgb(120, 170, 255) : Color.rgb(20, 80, 200);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(bg);
        int pad = dp(16);
        root.setPadding(pad, dp(40), pad, pad);
        TextView title = text(Ranker.words(ShopSession.query()).isEmpty() ? "Compare" : "Compare: " + ShopSession.query(), 22, fg, true);
        root.addView(title);
        summary = text("", 15, sub, false);
        summary.setPadding(0, dp(6), 0, dp(10));
        root.addView(summary);
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.addView(sortButton("Best", Ranker.Sort.BEST));
        bar.addView(sortButton("Price", Ranker.Sort.PRICE));
        bar.addView(sortButton("Rating", Ranker.Sort.RATING));
        bar.addView(sortButton("Fastest", Ranker.Sort.FAST));
        root.addView(bar);
        ScrollView scroll = new ScrollView(this);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        Button close = new Button(this);
        close.setText("Close");
        close.setMinHeight(dp(56));
        close.setOnClickListener(v -> finish());
        root.addView(close);
        setContentView(root);
        render(ShopSession.result());
    }

    private Button sortButton(String label, Ranker.Sort s) {
        Button x = new Button(this);
        x.setText(label);
        x.setAllCaps(false);
        x.setMinHeight(dp(48));
        x.setOnClickListener(v -> render(ShopSession.fresh() ? ShopSession.resort(s) : ShopSession.result()));
        x.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        return x;
    }

    private void render(Ranker.Result r) {
        list.removeAllViews();
        if (r == null || r.rows.isEmpty()) {
            summary.setText("Nothing to show yet. Say: compare prices for Poco M8.");
            return;
        }
        summary.setText(Ranker.explain(r, false));
        List<Compare.Row> numbered = ShopSession.numbered();
        if (!r.food && !numbered.isEmpty()) {
            TextView hint = text(CartGate.on(this) ? "Say \"add number 2 to the cart\" or tap Add to cart. Jarvis only ever presses Add to cart."
                    : "Adding to the cart is off until it passes a phone test. Say \"turn on add to cart\" to switch it on.", 13, sub, false);
            hint.setPadding(0, 0, 0, dp(4));
            list.addView(hint);
            for (Compare.Row cr : numbered) list.addView(row(cr.offer, cr.number == 1, cr));
        } else {
            int n = 0;
            for (Offer o : r.rows) {
                if (n++ >= 25) break;
                list.addView(row(o, n == 1, null));
            }
        }
        List<Platform> cannot = ShopSession.unreadable();
        if (!cannot.isEmpty()) {
            StringBuilder s = new StringBuilder("Could not read: ");
            for (int k = 0; k < cannot.size(); k++) s.append(k == 0 ? "" : ", ").append(cannot.get(k).label);
            TextView t = text(s.toString(), 14, sub, false);
            t.setPadding(0, dp(10), 0, 0);
            list.addView(t);
        }
    }

    private View row(Offer o, boolean top, Compare.Row cr) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundColor(card);
        box.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(8);
        box.setLayoutParams(lp);
        String tag = cr == null ? "" : cr.label.isEmpty() ? (cr.sameAsAbove ? "  - same item" : "") : "  - " + cr.label;
        TextView head = text((cr == null ? "" : "#" + cr.number + "  ") + o.platform.label + (o.sponsored ? "  (ad)" : "") + (top ? "  - top pick" : "") + tag, 14, accent, true);
        box.addView(head);
        box.addView(text(Ranker.shortTitle(o.title), 17, fg, false));
        StringBuilder facts = new StringBuilder();
        if (o.hasPrice()) facts.append(o.isFood() ? "" : "Rs ").append(Money.num(o.price));
        if (!Double.isNaN(o.mrp)) facts.append("  (MRP ").append(Money.num(o.mrp)).append(")");
        if (!Double.isNaN(o.rating)) facts.append(facts.length() > 0 ? "   " : "").append(String.format(Locale.US, "%.1f", o.rating)).append(" stars").append(o.ratingCount > 0 ? " (" + Money.num(o.ratingCount) + ")" : "");
        if (!o.delivery.isEmpty()) facts.append(facts.length() > 0 ? "   " : "").append(Delivery.say(o.delivery, false));
        box.addView(text(facts.toString(), 15, fg, false));
        if (!o.offerText.isEmpty()) box.addView(text(o.offerText, 14, sub, false));
        if (!Double.isNaN(o.priceWithOffer)) box.addView(text("Rs " + Money.num(o.priceWithOffer) + " with the bank offer", 14, sub, false));
        if (!o.extra.isEmpty()) box.addView(text(o.extra, 13, sub, false));
        if (cr != null) {
            Button add = new Button(this);
            add.setText("Add to cart");
            add.setAllCaps(false);
            add.setMinHeight(dp(48));
            add.setOnClickListener(v -> {
                Toast.makeText(this, "Adding number " + cr.number + " to the " + o.platform.label + " cart...", Toast.LENGTH_SHORT).show();
                finish();
                ShopCart.addFromTap(getApplicationContext(), cr.number);
            });
            box.addView(add);
        }
        box.setOnClickListener(v -> {
            Toast.makeText(this, "Opening in " + o.platform.label + "...", Toast.LENGTH_SHORT).show();
            finish();
            ShopEngine.openItem(getApplicationContext(), o, ok -> {
                if (!ok) ShopEngine.open(getApplicationContext(), o.platform, Ranker.shortTitle(o.title));
            });
        });
        return box;
    }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setGravity(Gravity.START);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private int dp(int v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }
}
