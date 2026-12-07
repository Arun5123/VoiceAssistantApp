package com.example.voiceassistant.features.billcards;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

import com.example.voiceassistant.ApplicationClass;
import com.example.voiceassistant.R;
import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.features.lockscreen.LockGate;
import com.example.voiceassistant.features.payguard.PayGuard;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * The bill pop-up: a dialog-themed Activity (like the "Jarvis asked" pop-up), not an overlay window, so it never sits on top of a
 * payment app. Three screens: the list of bill cards, one bill with "Pay with" buttons, and the full list of payment apps.
 * Ids and amounts are masked or hidden while the phone is locked, and the pay buttons are off. Nothing here presses anything
 * inside a payment app.
 */
public class BillCardsActivity extends Activity {
    private static final int NOTIFICATION_ID = 4431;

    private LinearLayout box;
    private boolean tamil;
    private int screen; // 0 list, 1 detail, 2 more apps
    private int index;
    private String status = "";
    private List<PendingBill> bills = new ArrayList<>();

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        tamil = Jarvis.tamil(this);
        setFinishOnTouchOutside(false);
        ScrollView scroll = new ScrollView(this);
        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(18);
        box.setPadding(pad, pad, pad, pad);
        scroll.addView(box);
        setContentView(scroll);
        bills = new ArrayList<>(BillCardsState.shown());
        if (bills.isEmpty()) {
            // Reading the bills can take a few seconds; never show an empty box meanwhile.
            text(t("பில்களைப் பார்க்கிறேன்...", "Looking at your bills..."), 16, false);
            loadAsync();
        } else render();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        bills = new ArrayList<>(BillCardsState.shown());
        screen = 0;
        status = "";
        render();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (box != null && !bills.isEmpty()) render(); // the lock state may have changed
    }

    private void loadAsync() {
        final Context app = getApplicationContext();
        new Thread(() -> {
            List<PendingBill> loaded = BillCardsData.load(app);
            runOnUiThread(() -> {
                BillCardsState.setShown(loaded);
                bills = new ArrayList<>(loaded);
                render();
            });
        }, "billcards-load").start();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private String t(String ta, String en) {
        return tamil ? ta : en;
    }

    private void render() {
        box.removeAllViews();
        boolean locked = LockGate.isLocked(this);
        if (screen == 1 && index < bills.size()) detail(bills.get(index), locked);
        else if (screen == 2 && index < bills.size()) more(bills.get(index), locked);
        else list(locked);
    }

    // ---------------------------------------------------------------------------------------------------- list

    private void list(boolean locked) {
        LocalDate today = LocalDate.now();
        text(t("நிலுவையில் உள்ள பில்கள்", "Pending bills"), 20, true);
        if (bills.isEmpty()) text(t("நிலுவையில் உள்ள பில் எதுவும் இல்லை.", "No pending bills found."), 16, false);
        for (int i = 0; i < bills.size(); i++) {
            final int at = i;
            PendingBill b = bills.get(i);
            LinearLayout card = card();
            row(card, BillTypes.icon(b.type) + "  " + BillCardText.title(b, tamil), 17, true);
            String id = BillCardText.idText(b.billId, locked);
            String money = locked ? t("தொகை மறைக்கப்பட்டது", "amount hidden") : BillCardText.amountText(b.amount, tamil);
            row(card, (id.isEmpty() ? "" : id + "  ·  ") + money, 15, false);
            String left = BillCardText.daysLeft(b.due, today, tamil);
            row(card, BillCardText.dueLabel(b, tamil) + " " + BillCardText.dueText(b.due, tamil) + (left.isEmpty() ? "" : "  ·  " + left)
                    + "  ·  " + b.source.label(tamil), 13, false);
            card.setOnClickListener(v -> {
                index = at;
                screen = 1;
                status = "";
                render();
            });
            box.addView(card, cardParams());
        }
        if (!status.isEmpty()) text(status, 14, false);
        button(t("மூடு", "Close"), v -> finish());
    }

    // -------------------------------------------------------------------------------------------------- detail

    private void detail(PendingBill b, boolean locked) {
        LocalDate today = LocalDate.now();
        text(BillTypes.icon(b.type) + "  " + BillCardText.title(b, tamil), 20, true);
        detailRow(t("வகை", "Type"), BillTypes.label(b.type, b.recharge, tamil));
        detailRow(t("நிறுவனம்", "Biller"), b.biller);
        detailRow(b.recharge ? t("எண்", "Number") : t("பில் / கணக்கு எண்", "Bill / consumer ID"), BillCardText.idText(b.billId, locked));
        detailRow(t("தொகை", "Amount"), locked ? t("மறைக்கப்பட்டது", "hidden while locked") : BillCardText.amountText(b.amount, tamil));
        detailRow(BillCardText.dueLabel(b, tamil), BillCardText.dueText(b.due, tamil));
        detailRow(t("மீதம்", "Days left"), BillCardText.daysLeft(b.due, today, tamil));
        detailRow(t("மூலம்", "Source"), b.source.label(tamil));
        if (locked) text(t("போன் அன்லாக் ஆனதும் செலுத்தும் பட்டன்கள் வரும்.", "Unlock the phone to see the Pay buttons."), 14, false);
        else if (b.auto) text(t("இது தானாகவே பிடிக்கப்படும்; கணக்கில் பணம் இருந்தால் போதும்.", "This is charged automatically; keep enough balance."), 14, false);
        else payButtons(b);
        if (!locked && !b.billId.isEmpty()) button(t("எண்ணை காப்பி செய்", "Copy ID"), v -> copy(b.billId, t("எண் காப்பி ஆனது.", "ID copied.")));
        if (!locked && b.amount > 0) button(t("தொகையை காப்பி செய்", "Copy amount"),
                v -> copy(BillCardText.clipAmount(b.amount), t("தொகை காப்பி ஆனது.", "Amount copied.")));
        if (!locked) button(t("செலுத்திவிட்டேன்", "Mark it paid"), v -> markPaid(b));
        if (!status.isEmpty()) text(status, 14, false);
        button(t("பின்னே", "Back"), v -> {
            screen = 0;
            status = "";
            render();
        });
    }

    private void payButtons(PendingBill b) {
        List<PayChoice.App> apps = PayAppList.forBill(this, b);
        if (apps.isEmpty()) {
            text(t("செலுத்தும் ஆப் எதுவும் கிடைக்கவில்லை.", "No payment app found on this phone."), 14, false);
            return;
        }
        text(t("இதன் மூலம் செலுத்து:", "Pay with"), 14, false);
        for (PayChoice.App app : PayChoice.top(apps)) button(PayChoice.buttonLabel(app.label, tamil), v -> pay(b, app));
        if (PayChoice.hasMore(apps)) button(t("மேலும் பார்", "View more"), v -> {
            screen = 2;
            render();
        });
    }

    // ----------------------------------------------------------------------------------------------- more apps

    private void more(PendingBill b, boolean locked) {
        text(t("செலுத்தும் ஆப்கள்", "All payment apps"), 20, true);
        if (locked) {
            text(t("போன் அன்லாக் ஆனதும் வரும்.", "Unlock the phone to pay."), 14, false);
        } else {
            for (PayChoice.App app : PayAppList.forBill(this, b)) button(PayChoice.buttonLabel(app.label, tamil), v -> pay(b, app));
        }
        if (!status.isEmpty()) text(status, 14, false);
        button(t("பின்னே", "Back"), v -> {
            screen = 1;
            render();
        });
    }

    // --------------------------------------------------------------------------------------------------- actions

    private void pay(PendingBill b, PayChoice.App app) {
        if (LockGate.isLocked(this)) {
            status = t("போன் லாக் ஆக உள்ளது.", "The phone is locked.");
            render();
            return;
        }
        BillPayLauncher.Result r = BillPayLauncher.open(this, b, app);
        status = r.message;
        if (r.opened) Jarvis.announce(r.message);
        screen = 1;
        render();
    }

    private void copy(String value, String done) {
        status = BillPayLauncher.copyOne(this, value) ? done : t("காப்பி செய்ய முடியவில்லை.", "Couldn't copy.");
        render();
    }

    private void markPaid(PendingBill b) {
        BillCardsData.markPaid(this, b);
        BillCardsState.clearLast();
        bills.remove(b);
        BillCardsState.setShown(bills);
        status = t("சரி, செலுத்தியதாக குறித்துவிட்டேன்.", "Okay, marked as paid.");
        screen = 0;
        render();
    }

    // ----------------------------------------------------------------------------------------------- view bits

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        int p = dp(12);
        c.setPadding(p, p, p, p);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(12));
        bg.setColor(0x22808080);
        c.setBackground(bg);
        c.setClickable(true);
        return c;
    }

    private LinearLayout.LayoutParams cardParams() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        return lp;
    }

    private void row(LinearLayout parent, String text, int sp, boolean bold) {
        TextView v = new TextView(this);
        v.setText(text);
        v.setTextSize(sp);
        if (bold) v.setTypeface(v.getTypeface(), Typeface.BOLD);
        parent.addView(v);
    }

    private void detailRow(String label, String value) {
        if (value == null || value.isEmpty()) return;
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        TextView l = new TextView(this);
        l.setText(label);
        l.setTextSize(14);
        l.setAlpha(0.7f);
        TextView v = new TextView(this);
        v.setText(value);
        v.setTextSize(16);
        v.setGravity(Gravity.END);
        r.addView(l, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(v, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.4f));
        r.setPadding(0, dp(4), 0, dp(4));
        box.addView(r);
    }

    private TextView text(String text, int sp, boolean bold) {
        TextView v = new TextView(this);
        v.setText(text);
        v.setTextSize(sp);
        if (bold) v.setTypeface(v.getTypeface(), Typeface.BOLD);
        v.setPadding(0, dp(4), 0, dp(8));
        box.addView(v);
        return v;
    }

    private void button(String label, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setOnClickListener(l);
        box.addView(b, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
    }

    // ------------------------------------------------------------------------------------------------ opening

    /**
     * Shows the pop-up for {@code bills}. Starts the Activity directly when Jarvis may draw over other apps, else posts a
     * notification that opens it. Does nothing while stepping aside for a payment app. Never throws.
     */
    @android.annotation.SuppressLint("MissingPermission")
    public static void open(Context context, List<PendingBill> bills) {
        try {
            Context app = context.getApplicationContext();
            BillCardsState.setShown(bills);
            if (PayGuard.isStepping()) return;
            Intent intent = new Intent(app, BillCardsActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            if (Settings.canDrawOverlays(app)) {
                app.startActivity(intent);
                return;
            }
            PendingIntent pi = PendingIntent.getActivity(app, 0, intent, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            boolean ta = Jarvis.tamil(app);
            NotificationManagerCompat.from(app).notify(NOTIFICATION_ID, new NotificationCompat.Builder(app, ApplicationClass.CHANNEL_ALERTS)
                    .setSmallIcon(R.drawable.ic_mic)
                    .setContentTitle(ta ? "நிலுவையில் உள்ள பில்கள்" : "Pending bills")
                    .setContentText(ta ? "பட்டியலைப் பார்க்க தொடுங்கள்." : "Tap to see the list.")
                    .setContentIntent(pi)
                    .setAutoCancel(true)
                    .build());
        } catch (RuntimeException e) {
            // the spoken answer already said what matters
        }
    }
}
