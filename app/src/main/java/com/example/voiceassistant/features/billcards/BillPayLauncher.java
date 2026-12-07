package com.example.voiceassistant.features.billcards;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.PersistableBundle;
import android.util.Log;

import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.features.payguard.PayGuard;

/**
 * Hands a bill over to a payment app: the bill id and amount go to the clipboard, PayGuard steps Jarvis aside, and the app is
 * opened on its home screen. Nothing is pressed inside the app; the owner picks the biller, pays and enters the PIN.
 */
public final class BillPayLauncher {
    private BillPayLauncher() {}

    private static final String TAG = "BillPayLauncher";

    /** Copies the id (first) and the amount (second item) of the bill; the id alone is pasted by a normal paste. Never throws. */
    public static boolean copyBill(Context context, PendingBill bill) {
        try {
            ClipData clip = null;
            String amount = BillCardText.clipAmount(bill.amount);
            if (!bill.billId.isEmpty()) {
                clip = ClipData.newPlainText("bill", bill.billId);
                if (!amount.isEmpty()) clip.addItem(new ClipData.Item(amount));
            } else if (!amount.isEmpty()) {
                clip = ClipData.newPlainText("bill", amount);
            }
            if (clip == null) return false;
            hideFromPreview(clip);
            context.getSystemService(ClipboardManager.class).setPrimaryClip(clip);
            return true;
        } catch (RuntimeException e) {
            Log.w(TAG, "copy: " + e.getClass().getSimpleName());
            return false;
        }
    }

    /** Copies just one text (the "Copy amount" / "Copy ID" buttons). */
    public static boolean copyOne(Context context, String text) {
        try {
            if (text == null || text.isEmpty()) return false;
            ClipData clip = ClipData.newPlainText("bill", text);
            hideFromPreview(clip);
            context.getSystemService(ClipboardManager.class).setPrimaryClip(clip);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static void hideFromPreview(ClipData clip) {
        try {
            PersistableBundle extras = new PersistableBundle();
            extras.putBoolean("android.content.extra.IS_SENSITIVE", true);
            clip.getDescription().setExtras(extras);
        } catch (RuntimeException e) {
            // older Android: the preview just shows
        }
    }

    /** Result of {@link #open}: the sentence to show and say. */
    public static final class Result {
        public final boolean opened;
        public final String message;

        Result(boolean opened, String message) {
            this.opened = opened;
            this.message = message;
        }
    }

    /** Copy, step aside, open the app. Call from the main thread. Never throws. */
    public static Result open(Context context, PendingBill bill, PayChoice.App app) {
        boolean ta = Jarvis.tamil(context);
        try {
            android.content.Intent launch = PayAppList.launchIntent(context, app.pkg);
            if (launch == null) {
                return new Result(false, BillCardText.t(ta, app.label + " ஆப்பைத் திறக்க முடியவில்லை.", "I couldn't open " + app.label + "."));
            }
            boolean copied = copyBill(context, bill);
            PayLastUsed.note(context, app.pkg, System.currentTimeMillis());
            BillCardsState.opened(bill, System.currentTimeMillis());
            PayGuard.beforeUpiLaunch(context, app.pkg, app.label);
            context.startActivity(launch);
            return new Result(true, copied ? BillCardText.openedLine(app.label, !bill.billId.isEmpty(), ta)
                    : BillCardText.t(ta, app.label + " திறக்கிறேன்; அங்கே நீங்களே செலுத்துங்கள்.", "Opening " + app.label + "; you pay there yourself."));
        } catch (RuntimeException e) {
            Log.w(TAG, "open: " + e.getClass().getSimpleName());
            return new Result(false, BillCardText.t(ta, app.label + " ஆப்பைத் திறக்க முடியவில்லை.", "I couldn't open " + app.label + "."));
        }
    }
}
