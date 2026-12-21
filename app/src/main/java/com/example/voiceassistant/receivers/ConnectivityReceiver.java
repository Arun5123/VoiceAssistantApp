package com.example.voiceassistant.receivers;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.util.Log;


/**
 * Handles network connectivity changes gracefully.
 * Listens for network state changes and updates the system state accordingly.
 * Ensures the assistant responds appropriately when network becomes available or is lost.
 */
public class ConnectivityReceiver extends BroadcastReceiver {

    private static final String TAG = "ConnectivityReceiver";
    
    // Action constants for network change events
    public static final String NETWORK_CHANGED = "com.example.voiceassistant.NETWORK_CHANGED";
    public static final String WIFI_CONNECTED = "com.example.voiceassistant.WIFI_CONNECTED";
    public static final String WIFI_DISCONNECTED = "com.example.voiceassistant.WIFI_DISCONNECTED";
    public static final String MOBILE_CONNECTED = "com.example.voiceassistant.MOBILE_CONNECTED";
    public static final String MOBILE_DISCONNECTED = "com.example.voiceassistant.MOBILE_DISCONNECTED";
    public static final String AIRPLANE_MODE_CHANGED = "com.example.voiceassistant.AIRPLANE_MODE_CHANGED";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) {
            Log.e(TAG, "onReceive called with null intent");
            return;
        }

        String action = intent.getAction();
        if (action == null) {
            Log.e(TAG, "onReceive called with intent has no action");
            return;
        }

        try {
            switch (action) {
                case android.net.ConnectivityManager.CONNECTIVITY_ACTION:
                    handleConnectivityChange(context, intent);
                    break;
                case "android.provider.Settings.ACTION_AIRPLANE_MODE_CHANGED":
                    ConnectivityReceiver.handleAirplaneModeChange(context, intent);
                    break;
                default:
                    // Ignore unknown actions
                    break;
            }
        } catch (Exception e) {
            Log.e(TAG, "Error handling network change: " + action, e);
            // Never crash on network events - this is a graceful handling requirement
        }
    }

    /**
     * Handle CONNECTIVITY_ACTION - network availability changes
     */
    private void handleConnectivityChange(Context context, Intent intent) {
        ConnectivityManager cm = context.getSystemService(ConnectivityManager.class);
        if (cm == null) {
            return;
        }

        android.net.Network activeNetwork = cm.getActiveNetwork();
        NetworkCapabilities caps = cm.getNetworkCapabilities(activeNetwork);

        if (caps == null) {
            // No active network or capabilities not available yet
            return;
        }

        boolean hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
        boolean isWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
        boolean isMobile = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR);
        boolean isVpn = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN);

        // Determine the type of network change
        if (hasInternet) {
            if (isWifi) {
                broadcastNetworkChange(context, WIFI_CONNECTED);
            } else if (isMobile) {
                broadcastNetworkChange(context, MOBILE_CONNECTED);
            } else if (isVpn) {
                broadcastNetworkChange(context, AIRPLANE_MODE_CHANGED); // VPN can indicate airplane mode off
            }
        } else {
            // No internet connectivity
            if (isWifi) {
                broadcastNetworkChange(context, WIFI_DISCONNECTED);
            } else if (isMobile) {
                broadcastNetworkChange(context, MOBILE_DISCONNECTED);
            }
        }
    }

    /**
     * Handle airplane mode changes
     */
    public static void handleAirplaneModeChange(Context context, Intent intent) {
        boolean isAirplaneModeOn = intent.getBooleanExtra(android.provider.Settings.Global.AIRPLANE_MODE_ON, false);
        
        if (isAirplaneModeOn) {
            // Airplane mode enabled - disable all network connectivity
            broadcastNetworkChange(context, WIFI_DISCONNECTED);
            broadcastNetworkChange(context, MOBILE_DISCONNECTED);
        } else {
            // Airplane mode disabled - try to restore previous connectivity
            // This is handled by the system reconnecting, but we can trigger a check
            broadcastNetworkChange(context, AIRPLANE_MODE_CHANGED);
        }
    }

    /**
     * Broadcast a network change event
     */
    public static void broadcastNetworkChange(Context context, String action) {
        Intent networkIntent = new Intent(action);
        // Add extra with network info for receivers that need it
        context.sendBroadcast(networkIntent);
    }

    /**
     * Check if we have internet connectivity
     *
     * @return true if we have internet, false otherwise
     */
    public static boolean hasInternet(Context context) {
        ConnectivityManager cm = context.getSystemService(ConnectivityManager.class);
        if (cm == null) {
            return false;
        }
        android.net.Network activeNetwork = cm.getActiveNetwork();
        if (activeNetwork == null) {
            return false;
        }
        NetworkCapabilities caps = cm.getNetworkCapabilities(activeNetwork);
        return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }

    /**
     * Check if we are on Wi-Fi
     *
     * @return true if on Wi-Fi, false otherwise
     */
    public static boolean isOnWifi(Context context) {
        ConnectivityManager cm = context.getSystemService(ConnectivityManager.class);
        if (cm == null) {
            return false;
        }
        android.net.Network activeNetwork = cm.getActiveNetwork();
        if (activeNetwork == null) {
            return false;
        }
        NetworkCapabilities caps = cm.getNetworkCapabilities(activeNetwork);
        return caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
    }

    /**
     * Check if we are on mobile data
     *
     * @return true if on mobile data, false otherwise
     */
    public static boolean isOnMobile(Context context) {
        ConnectivityManager cm = context.getSystemService(ConnectivityManager.class);
        if (cm == null) {
            return false;
        }
        android.net.Network activeNetwork = cm.getActiveNetwork();
        if (activeNetwork == null) {
            return false;
        }
        NetworkCapabilities caps = cm.getNetworkCapabilities(activeNetwork);
        return caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR);
    }
}
