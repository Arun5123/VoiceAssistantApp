package com.example.voiceassistant.features.world;

import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.features.particles.ParticleSpinnerView;

import java.util.List;

/**
 * "Know your world": Breaking, World, India, Tamil Nadu and Markets on one screen, each with the time it was read. Opens at once
 * from the on-phone record, then refreshes in the background (particle spinner while it reads); pull down at the top or press
 * Refresh to read again. Plain views, no new libraries.
 */
public class WorldActivity extends AppCompatActivity {
    public static Intent intent(Context ctx) {
        return new Intent(ctx, WorldActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
    }

    private static final long STALE_MS = 10 * 60_000L;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private boolean ta, night;
    private int bg, fg, sub, accent, cardBg, hot;
    private LinearLayout content;
    private TextView status;
    private ParticleSpinnerView loader;
    private ScrollView scroll;
    private boolean loading;
    private float downY = -1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ta = Jarvis.tamil(this);
        night = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        bg = night ? Color.parseColor("#121212") : Color.parseColor("#F6F6F4");
        fg = night ? Color.parseColor("#F2F2F2") : Color.parseColor("#1B1B1B");
        sub = night ? Color.parseColor("#B8B8B8") : Color.parseColor("#5A5A5A");
        accent = night ? Color.parseColor("#8AB4F8") : Color.parseColor("#1A56B0");
        cardBg = night ? Color.parseColor("#1E1E1E") : Color.parseColor("#FFFFFF");
        hot = night ? Color.parseColor("#FF8A80") : Color.parseColor("#C62828");

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(bg);
        root.setPadding(dp(16), dp(36), dp(16), dp(8));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView title = text(ta ? "உங்கள் உலகம்" : "Know your world", 26, fg, true);
        top.addView(title, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        Button refresh = new Button(this);
        refresh.setText(ta ? "புதுப்பி" : "Refresh");
        refresh.setAllCaps(false);
        refresh.setMinHeight(dp(48));
        refresh.setOnClickListener(v -> refresh(true));
        top.addView(refresh);
        root.addView(top);

        status = text("", 13, sub, false);
        root.addView(status);
        loader = new ParticleSpinnerView(this);
        loader.setVisibility(View.GONE);
        root.addView(loader, new LinearLayout.LayoutParams(dp(56), dp(56)));

        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(content);
        scroll.setOnTouchListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_DOWN) downY = scroll.getScrollY() == 0 ? e.getY() : -1;
            if (e.getAction() == MotionEvent.ACTION_UP && downY >= 0 && e.getY() - downY > dp(120) && scroll.getScrollY() == 0) refresh(true);
            if (e.getAction() == MotionEvent.ACTION_UP || e.getAction() == MotionEvent.ACTION_CANCEL) downY = -1;
            return false;
        });
        root.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);
        render();
        refresh(false);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        render();
        refresh(false);
    }

    private void refresh(boolean force) {
        if (loading) return;
        if (!force && System.currentTimeMillis() - WorldStore.lastRefresh(this) < STALE_MS && !WorldStore.load(this).isEmpty()) return;
        loading = true;
        loader.setVisibility(View.VISIBLE);
        status.setText(ta ? "செய்திகளைப் படிக்கிறேன்..." : "Reading the news...");
        final Context app = getApplicationContext();
        Thread t = new Thread(() -> {
            WorldRefresh.run(app, true, false);
            ui.post(() -> {
                loading = false;
                if (isFinishing() || isDestroyed()) return;
                loader.setVisibility(View.GONE);
                render();
            });
        }, "jarvis-world-screen");
        t.setDaemon(true);
        t.start();
    }

    // ------------------------------------------------------------------ drawing

    private void render() {
        long now = System.currentTimeMillis();
        List<WorldItem> all = WorldStore.load(this);
        WorldMarkets.Data md = WorldStore.loadMarkets(this);
        content.removeAllViews();
        long last = WorldLog.newestFetch(all, null);
        status.setText(last > 0 ? (ta ? "கடைசியாகப் படித்தது: " : "Last read: ") + WorldFmt.asOf(last, ta).replace("as of ", "").replace(" நிலவரப்படி", "")
                : (ta ? "இன்னும் செய்திகள் இல்லை." : "No news read yet."));

        List<WorldItem> breaking = WorldLog.breaking(all, now, 5);
        header(ta ? "முக்கிய செய்தி" : "Breaking", last, hot);
        if (breaking.isEmpty()) content.addView(note(ta ? "கடந்த 2 மணி நேரத்தில் பெரிய முக்கிய செய்தி இல்லை." : "Nothing breaking in the last 2 hours."));
        for (WorldItem it : breaking) content.addView(card(it, now));

        section(ta ? "உலகம்" : "World", WorldItem.WORLD, all, now);
        section(ta ? "இந்தியா" : "India", WorldItem.INDIA, all, now);
        section(ta ? "தமிழ்நாடு" : "Tamil Nadu", WorldItem.TN, all, now);
        markets(md, all, now);
    }

    private void section(String name, String sec, List<WorldItem> all, long now) {
        long asOf = 0;
        for (WorldItem it : all) if (sec.equals(it.feed)) asOf = Math.max(asOf, it.fetchedMillis);
        header(name, asOf, accent);
        List<WorldItem> top = WorldLog.topStories(all, sec, now, 24 * 3_600_000L, 8);
        if (top.isEmpty()) content.addView(note(ta ? "இப்போது செய்திகள் இல்லை." : "No stories yet."));
        for (WorldItem it : top) content.addView(card(it, now));
    }

    private void markets(WorldMarkets.Data m, List<WorldItem> all, long now) {
        header(ta ? "சந்தைகள்" : "Markets", Math.max(m.indicesAsOf, Math.max(m.fxAsOf, m.goldAsOf)), accent);
        if (m.isEmpty()) {
            content.addView(note(ta ? "சந்தை விவரங்கள் இன்னும் கிடைக்கவில்லை." : "Market numbers are not available yet."));
        }
        for (WorldMarkets.Idx i : m.indices) {
            content.addView(line(i.name, WorldFmt.indian(i.last) + "  " + WorldFmt.arrow(i.pct) + " " + WorldFmt.pct(i.pct) + "%"));
        }
        if (!Double.isNaN(m.usdInr)) {
            content.addView(line("USD/INR", WorldFmt.two(m.usdInr) + "  " + WorldFmt.arrow(m.usdInrPct)
                    + (Double.isNaN(m.usdInrPct) ? "" : " " + WorldFmt.pct(m.usdInrPct) + "%")));
        }
        if (!Double.isNaN(m.goldInrPer10g)) {
            content.addView(line(ta ? "தங்கம் இந்தியா 24K / 22K" : "Gold India 24K / 22K", "₹" + WorldFmt.indian(m.goldInrPer10g) + " / ₹"
                    + WorldFmt.indian(com.example.voiceassistant.features.markets.MetalMath.carat22(m.goldInrPer10g)) + " / 10 g"));
        }
        if (!Double.isNaN(m.goldUsdPerOz)) content.addView(line(ta ? "தங்கம் அமெரிக்கா" : "Gold USA", "$" + WorldFmt.indian(m.goldUsdPerOz) + " / oz"));
        comex(m);
        selling(m);
        if (!Double.isNaN(m.goldAedPerGram)) content.addView(line(ta ? "தங்கம் 24K துபாய்" : "Gold 24K Dubai", "AED " + WorldFmt.two(m.goldAedPerGram) + " / g"));
        if (!Double.isNaN(m.silverInrPerKg)) content.addView(line(ta ? "வெள்ளி" : "Silver", "₹" + WorldFmt.indian(m.silverInrPerKg) + " / kg"));
        if (m.breakoutsIndia >= 0) content.addView(line(ta ? "பிரேக்அவுட் இந்தியா" : "Breakouts India", m.breakoutsIndia + names(m.topBreakoutsIndia)));
        if (m.breakoutsUs >= 0) content.addView(line(ta ? "பிரேக்அவுட் அமெரிக்கா" : "Breakouts US", m.breakoutsUs + names(m.topBreakoutsUs)));
        if (!Double.isNaN(m.goldInrPer10g)) {
            content.addView(note(ta ? "இந்தியா, துபாய் தங்க விலை சர்வதேச விலையிலிருந்து மதிப்பிடப்பட்டது, உள்ளூர் வரி, கூடுதல் கட்டணம் இல்லாமல்."
                    : "India and Dubai gold are estimated from the international price, without local taxes or premium."));
        }
        if (m.breakoutsIndia >= 0 || m.breakoutsUs >= 0) {
            content.addView(note(ta ? "தகவலுக்காக மட்டும், முதலீட்டு ஆலோசனை அல்ல." : "For information, not trading advice."));
        }
        if (m.stale) content.addView(note(ta ? "சில எண்கள் பழையவை." : "Some numbers are from an earlier read."));
    }

    /** COMEX gold in dollars and rupees, the landed estimate, and the next-opening direction (GoldOutlook). */
    private void comex(WorldMarkets.Data m) {
        com.example.voiceassistant.features.markets.GoldOutlook g =
                com.example.voiceassistant.features.markets.GoldOutlook.of(m.goldUsdPerOz, m.goldUsdPrevPerOz, m.usdInr, m.usdInrPct);
        if (g == null) return;
        content.addView(line(ta ? "COMEX தங்கம் (USD)" : "COMEX gold (USD)", "$" + WorldFmt.indian(g.comexUsdPerOz) + " / oz" + move(g.comexPct)));
        if (!Double.isNaN(g.comexInrPer10g)) {
            content.addView(line(ta ? "COMEX தங்கம் (INR) 24K" : "COMEX gold (INR) 24K", "₹" + WorldFmt.indian(g.comexInrPer10g) + " / 10 g" + move(g.inrPct)));
            content.addView(line(ta ? "வரி சேர்த்து 24K / 22K" : "With duty + GST 24K / 22K",
                    "₹" + WorldFmt.indian(g.landed24) + " / ₹" + WorldFmt.indian(g.landed22)));
        }
        content.addView(note(com.example.voiceassistant.features.markets.GoldOutlook.says(g.direction, ta)));
        content.addView(note(ta ? "இந்திய நகைக்கடைகள் MCX-ஐப் பின்பற்றும்; MCX பெரும்பாலும் COMEX-ஐப் பின்பற்றும். கடைகள் காலை 9:30-10:30க்கு விலை மாற்றும். "
                + "வரி: இறக்குமதி 6% + GST 3%; டீலர் கூடுதல் கட்டணம், செய்கூலி சேர்க்கப்படவில்லை. தகவலுக்காக மட்டும்."
                : "Indian jewellers follow MCX, which mostly follows COMEX; shops reset prices around 9:30-10:30 AM. "
                + "Duty: 6% import + 3% GST; dealer premium and making charges not included. Information only."));
    }

    /** Gold selling price in India (the city jewellers' rate from the net) and what makes it differ from COMEX. */
    private void selling(WorldMarkets.Data m) {
        if (Double.isNaN(m.sell24Per10g)) return;
        String city = m.sellCity.isEmpty() ? "" : " (" + m.sellCity + ")";
        double pct = Double.isNaN(m.sellChange24) || m.sell24Per10g - m.sellChange24 <= 0 ? Double.NaN
                : m.sellChange24 / (m.sell24Per10g - m.sellChange24) * 100;
        content.addView(line((ta ? "தங்க விற்பனை விலை இந்தியா" : "Gold selling price India") + city,
                WorldFmt.asOf(m.sellAsOf, ta)));
        content.addView(line(ta ? "  24K / 10 g" : "  24K / 10 g", "₹" + WorldFmt.indian(m.sell24Per10g) + move(pct)));
        if (!Double.isNaN(m.sell22Per10g)) content.addView(line(ta ? "  22K / 10 g" : "  22K / 10 g", "₹" + WorldFmt.indian(m.sell22Per10g)));
        double gap = Double.NaN;
        if (!Double.isNaN(m.goldInrPer10g)) {
            gap = (m.sell24Per10g / (m.goldInrPer10g * (1 + com.example.voiceassistant.features.markets.GoldOutlook.IMPORT_DUTY)) - 1) * 100;
            content.addView(line(ta ? "  COMEX + வரியை விட" : "  Above COMEX + duty", (gap >= 0 ? "+" : "-") + WorldFmt.pct(gap) + "%"));
        }
        content.addView(note(ta
                ? "இது கடை விலை (Groww), GST 3%, செய்கூலி தவிர. COMEX விலையிலிருந்து வேறுபடக் காரணங்கள்: (1) COMEX நியூயார்க் விலை டாலரில்; "
                + "(2) டாலர்-ரூபாய் மாற்று விகிதம்; (3) இறக்குமதி வரி (இப்போது 6% என எடுத்துக்கொள்ளப்பட்டது); (4) MCX விலை, இந்திய சந்தை எதிர்வினை; "
                + "(5) டீலர் கூடுதல் கட்டணம், உள்ளூர் தேவை (திருமண, பண்டிகை காலம்); (6) நகரக் கடைகள் சங்க விலையை காலை 9:30-10:30க்கு நிர்ணயிக்கும். "
                + "வாங்கும்போது இதற்கு மேல் GST 3%, செய்கூலி (பொதுவாக 8-18%) சேரும்."
                : "This is the shop rate (Groww), before 3% GST and making charges. Why it differs from COMEX: (1) COMEX is the New York "
                + "price in dollars; (2) the dollar-rupee rate; (3) India's import duty (taken as 6%); (4) MCX, how the Indian market "
                + "reacts; (5) dealer premium and local demand (weddings, festivals); (6) city jewellers' associations set the day's "
                + "rate around 9:30-10:30 AM. When you buy, 3% GST and making charges (often 8-18%) are added on top."));
    }

    private static String move(double pct) {
        return Double.isNaN(pct) ? "" : "  " + WorldFmt.arrow(pct) + " " + WorldFmt.pct(pct) + "%";
    }

    private static String names(List<String> l) {
        if (l.isEmpty()) return "";
        return "  (" + String.join(", ", l.subList(0, Math.min(3, l.size()))) + ")";
    }

    private void header(String name, long asOf, int color) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(18), 0, dp(4));
        row.addView(text(name, 18, color, true), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        if (asOf > 0) row.addView(text(WorldFmt.asOf(asOf, ta), 12, sub, false));
        content.addView(row);
    }

    private View card(WorldItem it, long now) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(12), dp(10), dp(12), dp(10));
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(cardBg);
        shape.setCornerRadius(dp(12));
        card.setBackground(shape);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(6);
        card.setLayoutParams(lp);
        card.addView(text(it.title, 15, fg, false));
        StringBuilder meta = new StringBuilder(it.source);
        if (it.when() > 0) meta.append(meta.length() > 0 ? " · " : "").append(ago(now - it.when()));
        if (it.sources >= 2) meta.append(" · ").append(it.sources).append(ta ? " ஆதாரங்கள்" : " sources");
        card.addView(text(meta.toString(), 12, sub, false));
        card.setMinimumHeight(dp(48));
        final String link = it.link;
        card.setOnClickListener(v -> open(link));
        return card;
    }

    private String ago(long ms) {
        long min = Math.max(0, ms / 60_000L);
        if (min < 60) return ta ? min + " நிமிடம் முன்" : min + " min ago";
        long h = min / 60;
        if (h < 24) return ta ? h + " மணி முன்" : h + " h ago";
        return ta ? (h / 24) + " நாள் முன்" : (h / 24) + " d ago";
    }

    private void open(String link) {
        if (link == null || link.isEmpty()) return;
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(link)));
        } catch (RuntimeException ignored) {
            // no browser to open it
        }
    }

    private View line(String label, String value) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(4), dp(6), dp(4), dp(6));
        row.addView(text(label, 15, fg, false), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        row.addView(text(value, 15, fg, true));
        return row;
    }

    private TextView note(String s) {
        TextView t = text(s, 13, sub, false);
        t.setPadding(dp(4), dp(4), dp(4), dp(4));
        return t;
    }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
