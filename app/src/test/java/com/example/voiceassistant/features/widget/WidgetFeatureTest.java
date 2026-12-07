package com.example.voiceassistant.features.widget;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Which phrases the widget feature takes, and which it leaves to others. */
public class WidgetFeatureTest {
    private final WidgetFeature f = new WidgetFeature();

    @Test
    public void addPhrases() {
        String[] add = {
                "add the jarvis widget to my home screen",
                "add jarvis widget to home screen",
                "add the widget to my homescreen",
                "add a widget",
                "put the widget on my home screen",
                "can you add the jarvis widget to my home screen",
                "please pin the jarvis widget to my home screen please",
                "put jarvis on my home screen",
                "add yourself to my home screen",
                "set up the home screen widget",
                "jarvis widget",
        };
        for (String s : add) assertEquals(s, WidgetFlow.Kind.ADD, WidgetFeature.kind(s));
        assertTrue(f.matches("add the jarvis widget to my home screen"));
        assertTrue(f.overridesBuiltIns());
        assertEquals("widget", f.id());
    }

    @Test
    public void refreshAndRemove() {
        assertEquals(WidgetFlow.Kind.REFRESH, WidgetFeature.kind("refresh my widget"));
        assertEquals(WidgetFlow.Kind.REFRESH, WidgetFeature.kind("update the jarvis widget"));
        assertEquals(WidgetFlow.Kind.REMOVE, WidgetFeature.kind("remove the widget from my home screen"));
        assertEquals(WidgetFlow.Kind.REMOVE, WidgetFeature.kind("how do i remove the jarvis widget"));
    }

    @Test
    public void leavesOtherCommandsAlone() {
        String[] others = {
                "add milk to my shopping list",
                "add the weather widget",
                "add meeting with ravi tomorrow at 3 pm",
                "put the phone on silent",
                "what is a widget",
                "open home screen settings",
                "add a reminder to my home screen widget list",
                "go home",
                "update my apps",
                "",
        };
        for (String s : others) assertFalse(s, f.matches(s));
        assertNull(WidgetFeature.kind(null));
    }
}
