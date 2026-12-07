package com.example.voiceassistant.features.mailsweep;

import java.util.ArrayList;
import java.util.List;

/** What one sweep found, per app and per account. */
public final class SweepResult {
    public enum Status { OK, NOT_INSTALLED, NOT_SHOWN, UNREADABLE }

    /** One account's inbox. {@code read} is false when it could not be shown or read. */
    public static final class Account {
        public final String name;
        public boolean read;
        /** Every row that is waiting for the owner (not written last by them, not known read). */
        public final List<MailRow> waiting = new ArrayList<>();
        public final List<MailRow> added = new ArrayList<>();
        public int removed;

        Account(String name) {
            this.name = name == null ? "" : name;
        }
    }

    public static final class AppResult {
        public final MailApp app;
        public Status status = Status.OK;
        public final List<Account> accounts = new ArrayList<>();
        /** The account list could not be read, so the account names are unknown. */
        public boolean accountsUnknown;
        /** More than one account is signed in. */
        public int signedIn;

        AppResult(MailApp app) {
            this.app = app;
        }

        public int unreadAccounts() {
            int n = 0;
            for (Account a : accounts) if (!a.read) n++;
            return n;
        }
    }

    public final List<AppResult> apps = new ArrayList<>();

    public int totalWaiting() {
        int n = 0;
        for (AppResult a : apps) for (Account c : a.accounts) n += c.waiting.size();
        return n;
    }

    public int totalAdded() {
        int n = 0;
        for (AppResult a : apps) for (Account c : a.accounts) n += c.added.size();
        return n;
    }

    public int totalRemoved() {
        int n = 0;
        for (AppResult a : apps) for (Account c : a.accounts) n += c.removed;
        return n;
    }
}
