package com.example.voiceassistant.utils;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * Unified backup/extraction rule list shared between:
 * - {@code BackupManager.EXCLUDED_DIRS} / {@code BackupManager.EXCLUDED_PREFS}
 * - {@code res/xml/data_extraction_rules.xml}
 *
 * Review S2 (2026-12-02): every place that decides what stays on this phone must read from here.
 */
public final class BackupConstants {
    private BackupConstants() {}

    /** Folders under files/ that never go into the backup zip. */
    static final Set<String> EXCLUDED_DIRS = new HashSet<>(Arrays.asList(
            "logs", "profileInstalled", "ledger", "companion", "sheets",
            "vault", "flight", "shop-captures", "karaoke"));

    /** Preference files that stay on this phone and are excluded from backup. */
    static final Set<String> EXCLUDED_PREFS = new HashSet<>(Arrays.asList(
            "feature_shop.xml", "feature_callanswer.xml", "flight.xml",
            "datareview_private.xml", "feature_findphone.xml"));
}
