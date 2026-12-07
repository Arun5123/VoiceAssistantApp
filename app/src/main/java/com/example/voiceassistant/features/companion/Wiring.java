package com.example.voiceassistant.features.companion;

import android.content.Context;

import com.example.voiceassistant.features.companion.dues.DuesReport;

import java.util.List;

/**
 * The only place that names the other companion agents' classes. {@link #deleter()} is bound to a stub that says WhatsApp deletion is
 * not installed, until the integrator replaces it with the {@code wadelete.WaDelete} calls (see NEEDS-companion.md item 1).
 */
final class Wiring {
    private Wiring() {}

    static DuesSource dues() {
        return new DuesSource() {
            @Override
            public String speakWeekly(Context ctx) {
                try {
                    String s = DuesReport.speakWeekly(ctx);
                    return s == null ? "" : s;
                } catch (RuntimeException e) {
                    return "";
                }
            }
        };
    }

    static Deleter deleter() {
        return new Deleter() {
            @Override
            public void deleteChats(Context ctx, List<String> chatTitles, boolean business, Done done) {
                com.example.voiceassistant.features.companion.wadelete.WaDelete.deleteChats(ctx, chatTitles, business,
                        (deleted, failed, spoken) -> done.done(deleted, failed, spoken));
            }

            @Override
            public void deleteMessages(Context ctx, String chatTitle, List<String> messageTexts, boolean business, Done done) {
                com.example.voiceassistant.features.companion.wadelete.WaDelete.deleteMessages(ctx, chatTitle, messageTexts, business,
                        (deleted, failed, spoken) -> done.done(deleted, failed, spoken));
            }
        };
    }
}
