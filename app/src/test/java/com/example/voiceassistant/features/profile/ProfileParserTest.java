package com.example.voiceassistant.features.profile;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Which utterances are profile commands, and which are left to other features. Pure JVM. */
public class ProfileParserTest {

    private static String p(String command) {
        ProfileParser.Parsed parsed = ProfileParser.parse(command);
        return parsed == null ? null : parsed.toString();
    }

    @Test
    public void setsFields() {
        assertEquals("SET:mobile=98765 43210", p("my mobile number is 98765 43210"));
        assertEquals("SET:mobile=9876543210", p("my number is 9876543210"));
        assertEquals("SET:mobile=98765 43210", p("change my number to 98765 43210"));
        assertEquals("SET:mobile=98765 43210", p("98765 43210 is my mobile number"));
        assertEquals("SET:email=arun@gmail.com", p("my email is arun@gmail.com"));
        assertEquals("SET:email=arun at gmail.com", p("my email id is arun at gmail.com"));
        assertEquals("SET:address=12 gandhi street anna nagar", p("my address is 12 gandhi street anna nagar"));
        assertEquals("SET:birthday=5 march", p("my birthday is 5 march"));
        assertEquals("SET:birthday=5/3/1990", p("my date of birth is 5/3/1990"));
        assertEquals("SET:blood_group=o positive", p("my blood group is o positive"));
        assertEquals("SET:blood_group=o positive", p("remember my blood group is o positive"));
        assertEquals("SET:signature=best regards arun", p("set my email signature to best regards arun"));
        assertEquals("SET:signature=best regards arun", p("my email signature is best regards arun"));
        assertEquals("SET:name=arun kumar", p("my name is arun kumar"));
        assertEquals("SET:name=arun", p("change my name to arun"));
    }

    @Test
    public void asksWhenNoValue() {
        assertEquals("SET_ASK:email", p("update my email"));
        assertEquals("SET_ASK:signature", p("set my email signature"));
        assertEquals("SET_ASK:mobile", p("save my mobile number"));
    }

    @Test
    public void readsFieldsBack() {
        assertEquals("GET:mobile", p("what's my number"));
        assertEquals("GET:mobile", p("what is my mobile number"));
        assertEquals("GET:mobile", p("tell me my phone number"));
        assertEquals("GET:email", p("what is my email id"));
        assertEquals("GET:blood_group", p("what's my blood group"));
        assertEquals("GET:address", p("what is my address"));
        assertEquals("GET:address", p("where do i live"));
        assertEquals("GET:birthday", p("when is my birthday"));
        assertEquals("GET:signature", p("what is my email signature"));
    }

    @Test
    public void aboutMeAndForget() {
        assertEquals("ABOUT_ME:null", p("what do you know about me"));
        assertEquals("ABOUT_ME:null", p("what all do you know about me"));
        assertEquals("ABOUT_ME:null", p("tell me about myself"));
        assertEquals("ABOUT_ME:null", p("show my profile"));
        assertEquals("FORGET:address", p("forget my address"));
        assertEquals("FORGET:signature", p("reset my email signature"));
        assertEquals("FORGET:mobile", p("delete my mobile number"));
    }

    @Test
    public void leavesOtherCommandsAlone() {
        assertNull(p("read my email"));
        assertNull(p("check my email"));
        assertNull(p("what's my locker number"));
        assertNull(p("where is my phone"));
        assertNull(p("what is my location"));
        assertNull(p("who am i"));
        assertNull(p("what is my name"));
        assertNull(p("what do you remember"));
        assertNull(p("forget my locker number"));
        assertNull(p("send my number to ravi"));
        assertNull(p("whose birthday is today"));
        assertNull(p("my name is not important and i want to talk about the weather today"));
    }

    @Test
    public void featureOnlyTakesPlausibleValues() {
        ProfileFeature f = new ProfileFeature();
        assertTrue(f.matches("my mobile number is 98765 43210"));
        assertTrue(f.matches("my number is 9876 5432")); // ours: we explain what's wrong
        assertFalse(f.matches("my mobile is ringing"));
        assertFalse(f.matches("my number is wrong"));
        assertTrue(f.matches("my email is arun at gmail dot com"));
        assertFalse(f.matches("my email is not working"));
        assertTrue(f.matches("my blood group is b negative"));
        // R4: only the explicit not-known words are claimed (answered honestly, nothing saved); every other value that
        // is not a blood group stays refused, so the plausibility rule is not widened.
        assertTrue(f.matches("my blood group is unknown"));
        assertTrue(f.matches("my blood group is don't know"));
        assertFalse(f.matches("my blood group is normal"));
        assertFalse(f.matches("my blood group is with the doctor in the city"));
        assertTrue(f.matches("my birthday is 5 march"));
        assertTrue(f.matches("my birthday is tomorrow"));
        assertFalse(f.matches("my birthday is coming soon"));
        assertTrue(f.matches("what do you know about me"));
        assertTrue(f.matches("forget my blood group"));
        assertFalse(f.matches("read my email"));
    }

    @Test
    public void repliesAreStrippedToTheValue() {
        assertEquals("98765 43210", ProfileFeature.stripLead("it's 98765 43210", OwnerProfile.MOBILE));
        assertEquals("arun@gmail.com", ProfileFeature.stripLead("my email is arun@gmail.com", OwnerProfile.EMAIL));
        assertEquals("arun", ProfileFeature.stripLead("call me arun", OwnerProfile.NAME));
    }
}
