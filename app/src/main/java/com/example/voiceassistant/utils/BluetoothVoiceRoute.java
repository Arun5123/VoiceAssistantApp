package com.example.voiceassistant.utils;

import android.content.Context;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.Build;
import android.util.Log;

/**
 * Puts a conversation on a connected Bluetooth headset or car kit: its microphone hears the user
 * and Jarvis's voice plays in it. Only held during a conversation; never while resting, so the
 * headset's music quality isn't affected. Does nothing when no headset with a microphone is connected.
 */
public final class BluetoothVoiceRoute {
    private static final String TAG = "BluetoothVoice";

    private final Context context;
    private final AudioManager audioManager;
    private boolean active;

    public BluetoothVoiceRoute(Context context) {
        this.context = context.getApplicationContext();
        audioManager = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
    }

    public boolean isActive() {
        return active;
    }

    /** Routes the conversation to the headset. False when off in settings, none is connected, or Android refused. */
    @SuppressWarnings("deprecation") // startBluetoothSco/setBluetoothScoOn: only used below Android 12
    public boolean start() {
        if (active) return true;
        if (audioManager == null || !ConfigManager.isBluetoothVoice(context)) return false;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                for (AudioDeviceInfo device : audioManager.getAvailableCommunicationDevices()) {
                    int type = device.getType();
                    if (type != AudioDeviceInfo.TYPE_BLUETOOTH_SCO && type != AudioDeviceInfo.TYPE_BLE_HEADSET) continue;
                    if (audioManager.setCommunicationDevice(device)) {
                        active = true;
                        Log.i(TAG, "Conversation on " + device.getProductName() + " (type " + type + ")");
                        return true;
                    }
                }
                return false;
            }
            if (!hasBluetoothMic() || !audioManager.isBluetoothScoAvailableOffCall()) return false;
            audioManager.startBluetoothSco();
            audioManager.setBluetoothScoOn(true);
            active = true;
            Log.i(TAG, "Conversation on the Bluetooth headset (SCO)");
            return true;
        } catch (RuntimeException e) {
            Log.w(TAG, "Couldn't route to the headset: " + e.getMessage());
            return false;
        }
    }

    /** Back to the phone's own microphone and the usual output. */
    @SuppressWarnings("deprecation")
    public void stop() {
        if (!active) return;
        active = false;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                audioManager.clearCommunicationDevice();
            } else {
                audioManager.setBluetoothScoOn(false);
                audioManager.stopBluetoothSco();
            }
            Log.i(TAG, "Conversation back on the phone");
        } catch (RuntimeException e) {
            Log.w(TAG, "Couldn't clear the headset route: " + e.getMessage());
        }
    }

    private boolean hasBluetoothMic() {
        for (AudioDeviceInfo device : audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS)) {
            if (device.getType() == AudioDeviceInfo.TYPE_BLUETOOTH_SCO) return true;
        }
        return false;
    }
}
