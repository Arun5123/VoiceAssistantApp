package com.example.voiceassistant.features.companion;

import android.content.Context;

/** The money paragraph for the full report; bound to {@code dues.DuesReport.speakWeekly} in {@link Wiring}. Reads SMS: background thread. */
public interface DuesSource {
    /** One short spoken paragraph; empty when nothing is known. */
    String speakWeekly(Context ctx);
}
