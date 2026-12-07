package com.example.voiceassistant.features.profile;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.Test;

/** What Jarvis says about the owner. Pure JVM. */
public class ProfileTextTest {
    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final long NOW = LocalDateTime.of(2026, 11, 6, 11, 0).atZone(IST).toInstant().toEpochMilli();

    private static ProfileText.Whereabouts area(String area, long ageMs) {
        return new ProfileText.Whereabouts(ProfileText.Whereabouts.State.AREA, area, NOW - ageMs);
    }

    private static ProfileText.Whereabouts none(ProfileText.Whereabouts.State s) {
        return new ProfileText.Whereabouts(s, null, 0);
    }

    @Test
    public void whoAmIWithEverything() {
        assertEquals("You're Arun! Your mobile number is 98765 43210, and right now you're near Anna Nagar, Chennai.",
                ProfileText.whoAmI("Arun", "98765 43210", area("Anna Nagar, Chennai", 60_000), NOW, IST, false));
    }

    @Test
    public void whoAmIWithAnOldFix() {
        String s = ProfileText.whoAmI("Arun", "98765 43210", area("Anna Nagar, Chennai", 20 * 60_000), NOW, IST, false);
        assertEquals("You're Arun! Your mobile number is 98765 43210, and you were last seen near Anna Nagar, Chennai at 10:40 AM.", s);
        s = ProfileText.whoAmI("Arun", "98765 43210", area("T. Nagar, Chennai", 14 * 3_600_000L), NOW, IST, false);
        assertTrue(s, s.endsWith("last seen near T. Nagar, Chennai yesterday at 9:00 PM."));
        s = ProfileText.whoAmI("Arun", "98765 43210", area("Madurai", 3 * 86_400_000L), NOW, IST, false);
        assertTrue(s, s.endsWith("last seen near Madurai on 3 Nov at 11:00 AM."));
    }

    @Test
    public void whoAmISaysWhatIsMissingAndHowToAddIt() {
        String s = ProfileText.whoAmI("Arun", "", none(ProfileText.Whereabouts.State.LOCATION_OFF), NOW, IST, false);
        assertEquals("You're Arun! Location is switched off, and I haven't seen where you are before. "
                + "I don't have your mobile number yet; just say: my mobile number is, followed by the number.", s);
        s = ProfileText.whoAmI("Arun", "", none(ProfileText.Whereabouts.State.NO_PERMISSION), NOW, IST, false, false);
        assertFalse(s, s.contains("mobile number"));
        s = ProfileText.whoAmI("Arun", "", area("Anna Nagar, Chennai", 0), NOW, IST, false);
        assertTrue(s, s.startsWith("You're Arun! Right now you're near Anna Nagar, Chennai. I don't have your mobile number yet"));
        s = ProfileText.whoAmI("Arun", "98765 43210", none(ProfileText.Whereabouts.State.NO_AREA_NAME), NOW, IST, false);
        assertEquals("You're Arun! Your mobile number is 98765 43210. I have your position, but I couldn't look up the "
                + "area name without the internet.", s);
    }

    @Test
    public void whoAmIInTamil() {
        String s = ProfileText.whoAmI("அருண்", "98765 43210", area("அண்ணா நகர்", 0), NOW, IST, true);
        assertTrue(s, s.startsWith("நீங்கள் அருண்! உங்கள் மொபைல் எண் 98765 43210."));
        assertTrue(s, s.contains("அண்ணா நகர்"));
    }

    @Test
    public void answersReadValuesNaturally() {
        LocalDate today = LocalDate.of(2026, 11, 6);
        assertEquals("Your mobile number is 98765 43210.", ProfileText.answer(OwnerProfile.MOBILE, "98765 43210", today, false));
        assertEquals("Your email address is arun at gmail dot com.", ProfileText.answer(OwnerProfile.EMAIL, "arun@gmail.com", today, false));
        assertEquals("Your blood group is O positive.", ProfileText.answer(OwnerProfile.BLOOD_GROUP, "O+", today, false));
        assertEquals("Your birthday is on 5 March, that's 119 days away.", ProfileText.answer(OwnerProfile.BIRTHDAY, "5 March", today, false));
        assertEquals("Your birthday is on 7 November, that's tomorrow, and you'll turn 36.",
                ProfileText.answer(OwnerProfile.BIRTHDAY, "7 November 1990", today, false));
        assertEquals("It's today! Happy birthday!", ProfileText.answer(OwnerProfile.BIRTHDAY, "6 November", today, false));
        assertEquals("I don't have your blood group yet. To add it, just say something like: my blood group is O positive.",
                ProfileText.answer(OwnerProfile.BLOOD_GROUP, "", today, false));
    }

    @Test
    public void confirmationsMentionTheOldValue() {
        assertEquals("Shall I save 98765 43210 as your mobile number?",
                ProfileText.confirmSave(OwnerProfile.MOBILE, "98765 43210", "", false));
        assertEquals("I have your mobile number as 98765 43210. Shall I change it to 91234 56789?",
                ProfileText.confirmSave(OwnerProfile.MOBILE, "91234 56789", "98765 43210", false));
        assertEquals("Shall I save O negative as your blood group?",
                ProfileText.confirmSave(OwnerProfile.BLOOD_GROUP, "O-", null, false));
        assertEquals("Saved. Your email address is arun at gmail dot com.", ProfileText.saved(OwnerProfile.EMAIL, "arun@gmail.com", false));
        assertEquals("Done. I'll sign your emails with: Best regards, Arun.",
                ProfileText.saved(OwnerProfile.SIGNATURE, "Best regards,\nArun", false));
    }

    @Test
    public void aboutMeListsProfileFactsAndGaps() {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put(OwnerProfile.MOBILE, "98765 43210");
        fields.put(OwnerProfile.BLOOD_GROUP, "O+");
        String s = ProfileText.aboutMe("Arun", fields, Arrays.asList("Your car is parked on level 2", "Your locker number is 42"), 5, false);
        assertEquals("Here's what I know about you, Arun. Your mobile number is 98765 43210 and your blood group is O positive. "
                + "You've also asked me to remember: Your car is parked on level 2; your locker number is 42. "
                + "I don't have your email address, home address and birthday yet; just tell me and I'll save them.", s);
        s = ProfileText.aboutMe("", new LinkedHashMap<>(), Collections.emptyList(), 5, false);
        assertTrue(s, s.startsWith("I don't know much about you yet."));
        s = ProfileText.aboutMe("Arun", new LinkedHashMap<>(), Arrays.asList("A", "B", "C"), 2, false);
        assertTrue(s, s.contains("A; B. And 1 more thing."));
    }
}
