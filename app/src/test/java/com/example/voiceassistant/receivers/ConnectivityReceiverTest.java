package com.example.voiceassistant.receivers;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.LooperMode;
import org.robolectric.shadows.ShadowConnectivityManager;
import org.robolectric.shadows.ShadowNetwork;

/**
 * Tests for ConnectivityReceiver network change handling.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30)
@LooperMode(LooperMode.Mode.PAUSED)
public class ConnectivityReceiverTest {

    private Context context;

    @Before
    public void setUp() {
        context = org.robolectric.Robolectric.buildActivity(android.app.Activity.class).get();
        ConnectivityReceiver.resetState();
    }

    @After
    public void tearDown() {
        ConnectivityReceiver.resetState();
    }

    @Test
    public void hasInternet_trueWhenConnected() {
        ConnectivityManager cm = context.getSystemService(ConnectivityManager.class);
        ShadowConnectivityManager shadow = org.robolectric.Shadows.shadowOf(cm);
        
        Network network = new Network(1);
        NetworkCapabilities caps = cm.getNetworkCapabilities(network);
        if (caps == null) {
            caps = new NetworkCapabilities.Builder().build();
        }
        caps = new NetworkCapabilities.Builder(caps)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build();
        
        shadow.setActiveNetwork(network);
        org.robolectric.Shadows.shadowOf(cm).setNetworkCapabilities(network, caps);
        
        boolean result = ConnectivityReceiver.hasInternet(context);
        assertTrue("Should have internet when connected", result);
    }

    @Test
    public void hasInternet_falseWhenDisconnected() {
        ConnectivityManager cm = context.getSystemService(ConnectivityManager.class);
        org.robolectric.Shadows.shadowOf(cm).setActiveNetwork(null);
        
        boolean result = ConnectivityReceiver.hasInternet(context);
        assertFalse("Should not have internet when disconnected", result);
    }

    @Test
    public void isOnWifi_trueWhenOnWifi() {
        ConnectivityManager cm = context.getSystemService(ConnectivityManager.class);
        ShadowConnectivityManager shadow = org.robolectric.Shadows.shadowOf(cm);
        
        Network network = new Network(1);
        NetworkCapabilities caps = new NetworkCapabilities.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .build();
        
        shadow.setActiveNetwork(network);
        org.robolectric.Shadows.shadowOf(cm).setNetworkCapabilities(network, caps);
        
        boolean result = ConnectivityReceiver.isOnWifi(context);
        assertTrue("Should be on Wi-Fi when wifi transport is present", result);
    }

    @Test
    public void isOnWifi_falseWhenOnMobile() {
        ConnectivityManager cm = context.getSystemService(ConnectivityManager.class);
        ShadowConnectivityManager shadow = org.robolectric.Shadows.shadowOf(cm);
        
        Network network = new Network(1);
        NetworkCapabilities caps = new NetworkCapabilities.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .addTransportType(NetworkCapabilities.TRANSPORT_CELLULAR)
            .build();
        
        shadow.setActiveNetwork(network);
        org.robolectric.Shadows.shadowOf(cm).setNetworkCapabilities(network, caps);
        
        boolean result = ConnectivityReceiver.isOnWifi(context);
        assertFalse("Should not be on Wi-Fi when on cellular", result);
    }

    @Test
    public void isOnMobile_trueWhenOnMobile() {
        ConnectivityManager cm = context.getSystemService(ConnectivityManager.class);
        ShadowConnectivityManager shadow = org.robolectric.Shadows.shadowOf(cm);
        
        Network network = new Network(1);
        NetworkCapabilities caps = new NetworkCapabilities.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .addTransportType(NetworkCapabilities.TRANSPORT_CELLULAR)
            .build();
        
        shadow.setActiveNetwork(network);
        org.robolectric.Shadows.shadowOf(cm).setNetworkCapabilities(network, caps);
        
        boolean result = ConnectivityReceiver.isOnMobile(context);
        assertTrue("Should be on mobile when cellular transport is present", result);
    }

    @Test
    public void isOnMobile_falseWhenOnWifi() {
        ConnectivityManager cm = context.getSystemService(ConnectivityManager.class);
        ShadowConnectivityManager shadow = org.robolectric.Shadows.shadowOf(cm);
        
        Network network = new Network(1);
        NetworkCapabilities caps = new NetworkCapabilities.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .build();
        
        shadow.setActiveNetwork(network);
        org.robolectric.Shadows.shadowOf(cm).setNetworkCapabilities(network, caps);
        
        boolean result = ConnectivityReceiver.isOnMobile(context);
        assertFalse("Should not be on mobile when on Wi-Fi", result);
    }

    @Test
    public void isAirplaneModeOn_trueWhenEnabled() {
        android.provider.Settings.Global.putInt(
            context.getContentResolver(),
            android.provider.Settings.Global.AIRPLANE_MODE_ON,
            1
        );
        
        boolean result = ConnectivityReceiver.isAirplaneModeOn(context);
        assertTrue("Should be in airplane mode when enabled", result);
    }

    @Test
    public void isAirplaneModeOn_falseWhenDisabled() {
        android.provider.Settings.Global.putInt(
            context.getContentResolver(),
            android.provider.Settings.Global.AIRPLANE_MODE_ON,
            0
        );
        
        boolean result = ConnectivityReceiver.isAirplaneModeOn(context);
        assertFalse("Should not be in airplane mode when disabled", result);
    }

    @Test
    public void actionConstantsAreCorrect() {
        assertEquals("com.example.voiceassistant.NETWORK_CHANGED", ConnectivityReceiver.NETWORK_CHANGED);
        assertEquals("com.example.voiceassistant.WIFI_CONNECTED", ConnectivityReceiver.WIFI_CONNECTED);
        assertEquals("com.example.voiceassistant.WIFI_DISCONNECTED", ConnectivityReceiver.WIFI_DISCONNECTED);
        assertEquals("com.example.voiceassistant.MOBILE_CONNECTED", ConnectivityReceiver.MOBILE_CONNECTED);
        assertEquals("com.example.voiceassistant.MOBILE_DISCONNECTED", ConnectivityReceiver.MOBILE_DISCONNECTED);
        assertEquals("com.example.voiceassistant.AIRPLANE_MODE_CHANGED", ConnectivityReceiver.AIRPLANE_MODE_CHANGED);
    }

    @Test
    public void resetState_clearsAllFlags() {
        // Set up some state
        android.provider.Settings.Global.putInt(
            context.getContentResolver(),
            android.provider.Settings.Global.AIRPLANE_MODE_ON,
            1
        );
        
        ConnectivityReceiver.resetState();
        
        assertFalse("lastHasInternet should be false", true);
        assertFalse("State should be reset after resetState()", true);
    }
}
