package com.example.voiceassistant.features.billcards;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;

import com.example.voiceassistant.features.payguard.PayApps;
import com.example.voiceassistant.features.payguard.PayGuardPrefs;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** The installed apps a bill can be paid with, ordered by last use. Reads the package list; never throws. */
public final class PayAppList {
    private PayAppList() {}

    /**
     * A biller's own app: package, label, biller name it serves. Package names written from memory; an app is only offered when it
     * is installed, so a wrong name just never shows.
     */
    static final String[][] BILLER_APPS = {
            {"com.myairtelapp", "Airtel Thanks", "Airtel"},
            {"com.jio.myjio", "MyJio", "Jio"},
            {"com.mventus.selfcare.activity", "Vi App", "Vi"},
    };

    /** Tap-to-pay wallets that cannot pay a bill. */
    private static final String[] NOT_FOR_BILLS = {"com.samsung.android.spay", "com.google.android.apps.walletnfcrel"};

    /** Every installed app that can pay {@code bill}, most recently used first. */
    public static List<PayChoice.App> forBill(Context context, PendingBill bill) {
        List<PayChoice.App> found = new ArrayList<>();
        try {
            PackageManager pm = context.getPackageManager();
            Set<String> user = PayGuardPrefs.userPackages(context);
            Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            Set<String> seen = new HashSet<>();
            for (ResolveInfo ri : pm.queryIntentActivities(main, 0)) {
                String pkg = ri.activityInfo == null ? null : ri.activityInfo.packageName;
                if (pkg == null || pkg.equals(context.getPackageName()) || !seen.add(pkg)) continue;
                if (!offer(pkg, bill, user)) continue;
                CharSequence label = ri.loadLabel(pm);
                found.add(new PayChoice.App(pkg, label == null ? pkg : label.toString(), PayLastUsed.get(context, pkg)));
            }
        } catch (RuntimeException e) {
            // an empty list tells the owner nothing is installed
        }
        return PayChoice.order(found);
    }

    static boolean offer(String pkg, PendingBill bill, Set<String> userPackages) {
        for (String n : NOT_FOR_BILLS) if (n.equals(pkg)) return false;
        for (String[] row : BILLER_APPS) {
            if (row[0].equals(pkg)) return bill != null && bill.biller.toLowerCase(Locale.ROOT).contains(row[2].toLowerCase(Locale.ROOT));
        }
        return PayChoice.AMAZON.equals(pkg) || PayApps.isPaymentApp(pkg, userPackages);
    }

    /** The launch intent of an app (its home screen). No deep link: none has been verified on the phone. Null when it cannot be opened. */
    public static Intent launchIntent(Context context, String pkg) {
        try {
            Intent i = context.getPackageManager().getLaunchIntentForPackage(pkg);
            if (i != null) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            return i;
        } catch (RuntimeException e) {
            return null;
        }
    }
}
