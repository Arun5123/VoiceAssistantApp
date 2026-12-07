package com.example.voiceassistant.features.sheets;

import android.content.Context;
import android.util.Log;

import com.example.voiceassistant.features.api.JsonStore;
import com.example.voiceassistant.features.companion.dues.DuesReport;
import com.example.voiceassistant.features.ledger.LedgerStore;
import com.example.voiceassistant.features.ledger.LedgerSync;
import com.example.voiceassistant.features.ledger.Parsed;
import com.example.voiceassistant.features.money.MoneyStore;
import com.example.voiceassistant.features.sms.SmsInsights;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Gathers the sheets' data from what the app already keeps (the money book, hand-entered entries, the dues report, usage history)
 * and writes the files. Blocking: call off the main thread. Never throws.
 */
public final class SheetsData {
    private SheetsData() {}

    private static final String TAG = "SheetsData";
    public static final ExecutorService WORK = Executors.newSingleThreadExecutor();

    /** Money rows: the ledger's classified SMS plus hand-entered entries. Brings the ledger up to date first when SMS may be read. */
    public static List<MoneyRows.Tx> money(Context ctx) {
        List<MoneyRows.Tx> sms = new ArrayList<>();
        try {
            if (SmsInsights.canReadInbox(ctx)) {
                try {
                    LedgerSync.catchUp(ctx, false);
                } catch (RuntimeException e) {
                    Log.w(TAG, "Ledger catch-up failed: " + e.getMessage());
                }
            }
            sms = LedgerStore.read(ctx, b -> MoneyRows.fromLedger(b.money(0, Long.MAX_VALUE, Parsed.Dir.NONE, null), b::nameOf));
        } catch (RuntimeException e) {
            Log.w(TAG, "Couldn't read the money book: " + e.getMessage());
        }
        List<MoneyRows.Tx> manual = new ArrayList<>();
        try {
            manual = MoneyRows.fromManual(MoneyStore.all(ctx));
        } catch (RuntimeException e) {
            Log.w(TAG, "Couldn't read manual entries: " + e.getMessage());
        }
        return MoneyRows.merge(sms, manual);
    }

    public static List<DuesReport.Line> dues(Context ctx) {
        try {
            List<DuesReport.Line> l = DuesReport.lines(ctx);
            return l == null ? new ArrayList<>() : l;
        } catch (RuntimeException e) {
            Log.w(TAG, "Couldn't read the dues: " + e.getMessage());
            return new ArrayList<>();
        }
    }

    /** Writes the Money workbook to Downloads/Jarvis. */
    public static SheetsFiles.Saved saveMoney(Context ctx) {
        List<MoneyRows.Tx> rows = money(ctx);
        byte[] bytes = Xlsx.toBytes(SheetWorkbooks.money(rows, dues(ctx), ZoneId.systemDefault()));
        SheetsFiles.Saved s = SheetsFiles.save(ctx, SheetWorkbooks.MONEY_FILE, bytes);
        if (s.ok) setAuto(ctx, true);
        return s;
    }

    /** Refreshes the usage history and writes the App usage workbook. */
    public static SheetsFiles.Saved saveUsage(Context ctx) {
        UsageData data = UsageReader.refresh(ctx);
        byte[] bytes = Xlsx.toBytes(SheetWorkbooks.usage(data));
        SheetsFiles.Saved s = SheetsFiles.save(ctx, SheetWorkbooks.USAGE_FILE, bytes);
        if (s.ok) setAuto(ctx, true);
        return s;
    }

    /** The daily refresh rewrites the files only after the owner has saved one once (default off until then). */
    public static boolean auto(Context ctx) {
        try {
            return JsonStore.of(ctx, "sheets").flag("auto", false);
        } catch (RuntimeException e) {
            return false;
        }
    }

    public static void setAuto(Context ctx, boolean on) {
        try {
            JsonStore.of(ctx, "sheets").put("auto", on);
        } catch (RuntimeException e) {
            Log.w(TAG, "Couldn't save the switch: " + e.getMessage());
        }
    }
}
