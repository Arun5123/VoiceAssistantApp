package com.example.voiceassistant.features.wishes;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

public class PeopleTest {
    private final List<String> ravis = Arrays.asList("Ravi Kumar", "Ravi Shankar");

    @Test
    public void picksTheRightPerson() {
        assertEquals(1, People.pick("ravi shankar", ravis));
        assertEquals(0, People.pick("Ravi Kumar please", ravis));
        assertEquals(1, People.pick("shankar", ravis));
        assertEquals(-1, People.pick("ravi", ravis)); // still unclear
        assertEquals(1, People.pick("the second one", ravis));
        assertEquals(0, People.pick("first", ravis));
        assertEquals(1, People.pick("priya", Arrays.asList("Lakshmi Kumar", "Priya")));
        assertEquals(-1, People.pick("what's the time", ravis));
        assertEquals(-1, People.pick(null, ravis));
    }
}
