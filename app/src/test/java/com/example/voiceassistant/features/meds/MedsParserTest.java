package com.example.voiceassistant.features.meds;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class MedsParserTest {
    private static final List<String> NONE = Collections.emptyList();
    private static final List<String> KNOWN = Arrays.asList("bp tablet", "vitamin d", "thyronorm");

    private static MedsParser.Cmd p(String s) {
        return MedsParser.parse(s, KNOWN);
    }

    private static void kind(MedsParser.Kind k, String name, String s) {
        MedsParser.Cmd c = p(s);
        assertNotNull(s, c);
        assertEquals(s, k, c.kind);
        assertEquals(s, name, c.name);
    }

    @Test
    public void add() {
        MedsParser.Cmd c = MedsParser.parse("add my bp tablet at 8 am every day", NONE);
        assertEquals(MedsParser.Kind.ADD, c.kind);
        assertEquals("bp tablet", c.name);
        assertEquals(1, c.times.size());
        assertEquals(8, c.times.get(0)[0]);

        c = MedsParser.parse("i take vitamin d at 9 pm daily", NONE);
        assertEquals(MedsParser.Kind.ADD, c.kind);
        assertEquals("vitamin d", c.name);
        assertEquals(21, c.times.get(0)[0]);

        c = MedsParser.parse("add metformin tablet at 8 am and 8 pm", NONE);
        assertEquals("metformin tablet", c.name);
        assertEquals(2, c.times.size());

        c = MedsParser.parse("add a medicine called thyronorm at 7 am", NONE);
        assertEquals("thyronorm", c.name);

        c = MedsParser.parse("add vitamin d3 medicine to my medicines every morning", NONE);
        assertEquals("vitamin d3", c.name);
        assertEquals(8, c.times.get(0)[0]);

        c = MedsParser.parse("add omega 3 capsule after dinner", NONE);
        assertEquals("omega 3 capsule", c.name);
        assertEquals(21, c.times.get(0)[0]);

        c = MedsParser.parse("add a medicine", NONE);
        assertEquals(MedsParser.Kind.ADD, c.kind);
        assertNull(c.name);
        assertTrue(c.times.isEmpty());

        c = MedsParser.parse("i am taking calcium tablets twice a day", NONE);
        assertEquals(MedsParser.Kind.ADD, c.kind);
        assertEquals("calcium tablets", c.name);
    }

    @Test
    public void list() {
        kind(MedsParser.Kind.LIST, null, "list my medicines");
        kind(MedsParser.Kind.LIST, null, "what are my medicines");
        kind(MedsParser.Kind.LIST, null, "what medicines do i take");
        kind(MedsParser.Kind.LIST, null, "my medicines");
        // "medicine list" is a named list of ListsFeature ("add paracetamol to my medicine list")
        assertNull(p("read my medicine list"));
    }

    @Test
    public void remove() {
        kind(MedsParser.Kind.REMOVE, "vitamin d", "remove the vitamin d medicine");
        kind(MedsParser.Kind.REMOVE, "vitamin d", "delete vitamin d from my medicines");
        kind(MedsParser.Kind.REMOVE, "vitamin d", "i stopped taking vitamin d");
        assertEquals("cough syrup", MedsParser.parse("remove the cough syrup medicine", NONE).name);
        MedsParser.Cmd all = p("remove all my medicines");
        assertEquals(MedsParser.Kind.REMOVE, all.kind);
        assertTrue(all.all);
    }

    @Test
    public void status() {
        kind(MedsParser.Kind.STATUS, null, "did i take my medicines today");
        kind(MedsParser.Kind.STATUS, "bp tablet", "did i take my bp tablet");
        kind(MedsParser.Kind.STATUS, "thyronorm", "did i take my thyronorm");
        kind(MedsParser.Kind.STATUS, null, "have i taken my tablets");
        kind(MedsParser.Kind.STATUS, "vitamin d", "did i miss my vitamin d today");
        assertEquals("iron tablet", MedsParser.parse("did i take my iron tablet", NONE).name);
    }

    @Test
    public void taken() {
        kind(MedsParser.Kind.TAKEN, "bp tablet", "i took my bp tablet");
        kind(MedsParser.Kind.TAKEN, null, "i've taken my medicines");
        kind(MedsParser.Kind.TAKEN, null, "i have taken all my tablets");
        kind(MedsParser.Kind.TAKEN, "vitamin d", "mark my vitamin d as taken");
        kind(MedsParser.Kind.TAKEN, "thyronorm", "i just took thyronorm");
    }

    @Test
    public void adherence() {
        kind(MedsParser.Kind.ADHERENCE, null, "how regular have i been with my medicines this week");
        kind(MedsParser.Kind.ADHERENCE, null, "how regularly did i take my tablets");
        kind(MedsParser.Kind.ADHERENCE, "bp tablet", "how many times did i miss my bp tablet");
        kind(MedsParser.Kind.ADHERENCE, null, "did i miss any medicines this week");
        kind(MedsParser.Kind.ADHERENCE, null, "my medicine report");
    }

    @Test
    public void leavesOtherPhrasesAlone() {
        // routines' recurring reminders and reminder list
        assertNull(p("remind me to take my bp tablet every day at 8 am"));
        assertNull(p("cancel the bp tablet reminder"));
        assertNull(p("remind me to take my medicine"));
        // lists
        assertNull(p("add paracetamol tablets to my shopping list"));
        assertNull(p("remove tablets from my shopping list"));
        // general questions go to the web
        assertNull(p("how often should i take vitamin d"));
        assertNull(p("what is the dosage of paracetamol tablet"));
        assertNull(p("is it safe to take vitamin d daily"));
        assertNull(p("medical shop near me"));
        assertNull(p("i had a long day"));
        assertNull(p("did i take my umbrella"));
        assertNull(p("add milk to my list"));
        assertNull(p("how good is vitamin c for health"));
        assertNull(p("i take the bus at 8 am every day"));
        assertNull(p("what's the time"));
        assertNull(p(""));
    }

    @Test
    public void keys() {
        assertEquals("bp", MedsParser.key("my BP tablet"));
        assertEquals("vitamin d", MedsParser.key("the vitamin D medicine"));
        assertTrue(MedsBook.sameMedicine("bp tablet", "bp"));
        assertTrue(MedsBook.sameMedicine("vitamin d", "vitamin d tablet"));
        assertTrue(!MedsBook.sameMedicine("vitamin d", "vitamin d3"));
        assertTrue(MedsBook.sameMedicine("tablet", "tablet"));
        assertEquals("BP tablet", Dose.display("bp tablet"));
        assertEquals("vitamin D3", Dose.display("vitamin d3"));
    }
}
