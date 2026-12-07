package com.example.voiceassistant.features.phonehealth;

/** How clearing one app's cache through Settings went. */
enum CacheOutcome {
    /** "Clear cache" was pressed. */
    CLEARED,
    /** The button was there but greyed out: nothing to clear. */
    ALREADY_EMPTY,
    /** The Storage page or the button never showed up (or the screen wasn't Settings). */
    FAILED
}
