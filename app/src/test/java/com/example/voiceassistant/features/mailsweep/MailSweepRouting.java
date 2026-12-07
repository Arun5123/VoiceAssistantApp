package com.example.voiceassistant.features.mailsweep;

import static org.junit.Assert.assertEquals;

import com.example.voiceassistant.features.RouteProbe;

import org.junit.Test;

import java.util.Locale;

/**
 * Routing gate (needs the whole registry, so it runs under Gradle, not the feature kit; the name avoids the kit's *Test pattern).
 * Before MailSweepFeature is registered no other feature claims the sweep phrases; once registered only "mailsweep" may.
 */
public class MailSweepRouting {
    /** Today the sweep phrases go to the built-in email reader or nothing: no other FEATURE claims them (so no registry fight). */
    @Test
    public void noOtherFeatureClaimsTheSweepPhrases() {
        for (String p : MailSweepCommandTest.YES) {
            for (String claimant : RouteProbe.claimants(p.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}' ]", " "))) {
                assertEquals(p + " claimed by " + claimant, "mailsweep", claimant);
            }
        }
    }
}
