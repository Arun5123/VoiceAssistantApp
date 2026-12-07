package com.example.voiceassistant.features.hudkit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class HudSkinRulesTest {

    @Test
    public void greyTextBecomesHudTextLightOrDarkScreens() {
        // Dark-mode and light-mode foregrounds both end up bright on the HUD glass.
        assertEquals(HudKit.TEXT, HudSkinRules.text(0xFFF2F2F2));
        assertEquals(HudKit.TEXT, HudSkinRules.text(0xFF1B1B1B));
        assertEquals(HudKit.TEXT, HudSkinRules.text(0xFFFFFFFF));
        // Secondary greys become the dim HUD text.
        assertEquals(HudKit.TEXT_DIM, HudSkinRules.text(0xFFB8B8B8));
        assertEquals(HudKit.TEXT_DIM, HudSkinRules.text(0xFF5A5A5A));
        assertEquals(HudKit.TEXT_DIM, HudSkinRules.text(0xFFAAAAAA));
    }

    @Test
    public void colouredTextKeepsItsMeaning() {
        assertEquals(HudKit.RED, HudSkinRules.text(0xFFC62828));
        assertEquals(HudKit.RED, HudSkinRules.text(0xFFFF8A80));
        assertEquals(HudKit.GREEN, HudSkinRules.text(0xFF1B7A2B));
        assertEquals(HudKit.GREEN, HudSkinRules.text(0xFF7FD28A));
        assertEquals(HudKit.AMBER, HudSkinRules.text(0xFFFF9800));
        assertEquals(HudKit.CYAN, HudSkinRules.text(0xFF8AB4F8));
        assertEquals(HudKit.CYAN, HudSkinRules.text(0xFF1A56B0));
    }

    @Test
    public void textKeepsAlphaAndTransparentStaysTransparent() {
        assertEquals(0x80E8F6FF, HudSkinRules.text(0x80FFFFFF));
        assertEquals(0, HudSkinRules.text(0));
    }

    @Test
    public void pageBackgroundsClearCardsBecomePanels() {
        assertEquals(HudSkinRules.CLEAR, HudSkinRules.fill(0xFF121212, true));
        assertEquals(HudSkinRules.CLEAR, HudSkinRules.fill(0xFFF6F6F4, true));
        assertEquals(HudSkinRules.PANEL, HudSkinRules.fill(0xFF1E1E1E, false));
        assertEquals(HudSkinRules.PANEL, HudSkinRules.fill(0xFFFFFFFF, false));
        assertEquals(HudSkinRules.PANEL, HudSkinRules.fill(0xFF26324A, false));
        assertEquals(HudKit.CYAN_DIM, HudSkinRules.fillAccent(0xFFFFFFFF));
    }

    @Test
    public void tintedFillsKeepTheirHue() {
        // The old warning banner (dark amber) becomes an amber panel; a bright green fill a solid green one.
        assertEquals(HudSkinRules.PANEL, HudSkinRules.fill(0xFF4E3B00, false));
        assertEquals(HudKit.AMBER, HudSkinRules.fillAccent(0xFF4E3B00));
        assertEquals(HudSkinRules.SOLID, HudSkinRules.fill(0xFF4CAF50, false));
        assertEquals(HudKit.GREEN, HudSkinRules.fillAccent(0xFF4CAF50));
        assertEquals(HudSkinRules.KEEP, HudSkinRules.fill(0x10FFFFFF, false));
    }

    @Test
    public void buttonsAreOutlinesUnlessTheyMeanGoOrStop() {
        assertEquals(HudSkinRules.PANEL, HudSkinRules.buttonFill(0));
        assertEquals(HudSkinRules.PANEL, HudSkinRules.buttonFill(0xFF2A2A2A));
        assertEquals(HudSkinRules.PANEL, HudSkinRules.buttonFill(0xFF1A56B0));
        assertEquals(HudSkinRules.SOLID, HudSkinRules.buttonFill(0xFFD32F2F));
        assertEquals(HudSkinRules.SOLID, HudSkinRules.buttonFill(0xFF2E9E5B));
    }

    @Test
    public void ownAndSeeThroughScreensAreLeftAlone() {
        assertTrue(HudSkin.wants("com.example.voiceassistant.features.shop.ShopActivity"));
        assertTrue(HudSkin.wants("com.example.voiceassistant.activities.SettingsActivity"));
        assertFalse(HudSkin.wants("com.example.voiceassistant.activities.MainActivity"));
        assertFalse(HudSkin.wants("com.example.voiceassistant.features.dialer.InCallActivity"));
        assertFalse(HudSkin.wants("com.example.voiceassistant.features.lockscreen.UnlockActivity"));
        assertFalse(HudSkin.wants("com.google.android.SomethingElse"));
        assertFalse(HudSkin.wants(null));
    }
}
