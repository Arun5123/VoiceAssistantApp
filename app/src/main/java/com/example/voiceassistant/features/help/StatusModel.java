package com.example.voiceassistant.features.help;

import java.util.List;

/** One row of the "At a glance" card, and the rule for which rows count as "needs you". Pure Java. */
public final class StatusModel {
    private StatusModel() {}

    public enum Key { CALL_ANSWER, PHONE_APP, SCREEN, NOTIFS, PAY, COMPANION, WAKE }

    public static final class Item {
        public final Key key;
        public final boolean on;
        public final String titleEn, titleTa, detailEn, detailTa;

        public Item(Key key, boolean on, String titleEn, String titleTa, String detailEn, String detailTa) {
            this.key = key;
            this.on = on;
            this.titleEn = titleEn;
            this.titleTa = titleTa;
            this.detailEn = detailEn;
            this.detailTa = detailTa;
        }

        public String title(boolean ta) {
            return ta ? titleTa : titleEn;
        }

        public String detail(boolean ta) {
            return ta ? detailTa : detailEn;
        }

        /** OFF items that Jarvis needs to do its job (screen reading, notification access, payment step-aside, listening). Call answering, phone app and message saving are the owner's choice. */
        public boolean needsYou() {
            if (on) return false;
            return key == Key.SCREEN || key == Key.NOTIFS || key == Key.PAY || key == Key.WAKE;
        }
    }

    public static int needsCount(List<Item> items) {
        int n = 0;
        for (Item i : items) if (i.needsYou()) n++;
        return n;
    }

    public static String badge(int n, boolean ta) {
        if (n <= 0) return ta ? "எல்லாம் சரி ✓" : "All good ✓";
        if (ta) return n + " விஷயங்கள் தேவை";
        return n == 1 ? "1 thing needs you" : n + " things need you";
    }
}
