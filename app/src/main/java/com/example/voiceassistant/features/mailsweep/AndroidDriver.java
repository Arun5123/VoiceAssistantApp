package com.example.voiceassistant.features.mailsweep;

import android.content.Context;
import android.content.Intent;

import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.services.AssistantAccessibilityService;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * The real phone: launches the mail app, and reads its screen through the accessibility service's public mail calls
 * (listMailAccounts, switchMailAccount, readInbox), the same ones "check my email" and "go through my Gmail" use.
 */
final class AndroidDriver implements Driver {
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();

    private final Context context;

    AndroidDriver(Context context) {
        this.context = context.getApplicationContext();
    }

    @Override
    public boolean installed(String pkg) {
        return context.getPackageManager().getLaunchIntentForPackage(pkg) != null;
    }

    @Override
    public boolean launch(String pkg) {
        try {
            Intent i = context.getPackageManager().getLaunchIntentForPackage(pkg);
            if (i == null) return false;
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(i);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    @Override
    public boolean inForeground(String pkg) {
        return pkg.equals(AssistantAccessibilityService.foregroundPackage());
    }

    @Override
    public boolean showsOpenEmail(String pkg) {
        return AssistantAccessibilityService.showsOpenEmail(pkg);
    }

    @Override
    public void back() {
        AssistantAccessibilityService.goBack();
    }

    @Override
    public void listAccounts(String pkg, Consumer<List<String>> done) {
        AssistantAccessibilityService.listMailAccounts(pkg, accounts -> MainThread.get().post(() -> done.accept(accounts)));
    }

    @Override
    public void switchAccount(String pkg, String account, Consumer<Boolean> done) {
        AssistantAccessibilityService.switchMailAccount(pkg, account, ok -> MainThread.get().post(() -> done.accept(ok)));
    }

    @Override
    public void readRows(String pkg, int max, Consumer<List<MailRow>> done) {
        boolean started = AssistantAccessibilityService.readInbox(pkg, max, oldest -> true, emails -> MainThread.get().post(() -> {
            Calendar today = Calendar.getInstance();
            List<MailRow> rows = new ArrayList<>();
            if (emails != null) {
                for (AssistantAccessibilityService.EmailRow e : emails) {
                    // The accessibility rows carry no unread flag yet (NEEDS-mailsweep item 3): unread stays unknown.
                    MailRow row = MailRow.of(e.sender, e.date, e.subject, e.snippet, null, today);
                    if (row != null) rows.add(row);
                }
            }
            done.accept(rows.isEmpty() ? null : rows);
        }));
        if (!started) done.accept(null);
    }

    @Override
    public void later(Runnable r, long ms) {
        MainThread.get().postDelayed(r, ms);
    }

    @Override
    public void io(Runnable r) {
        IO.execute(r);
    }

    @Override
    public void returnToJarvis() {
        try {
            Intent i = context.getPackageManager().getLaunchIntentForPackage(context.getPackageName());
            if (i == null) return;
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            context.startActivity(i);
        } catch (RuntimeException ignored) {
            // the answer is spoken from the background anyway
        }
    }
}
