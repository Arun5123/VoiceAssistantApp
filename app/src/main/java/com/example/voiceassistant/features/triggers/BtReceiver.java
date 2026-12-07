package com.example.voiceassistant.features.triggers;

import android.bluetooth.BluetoothClass;
import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/**
 * A Bluetooth device connected or disconnected (ACTION_ACL_CONNECTED / ACTION_ACL_DISCONNECTED, which
 * Android still delivers to manifest receivers). Needs BLUETOOTH_CONNECT on Android 12+.
 */
public class BtReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) return;
        if (intent.hasExtra(BtEvents.EXTRA_CAR_GONE)) { // our own alarm, a minute after the car disconnected
            BtEvents.onCarGoneCheck(context.getApplicationContext(), intent.getStringExtra(BtEvents.EXTRA_CAR_GONE));
            return;
        }
        String action = intent.getAction();
        boolean connected = BluetoothDevice.ACTION_ACL_CONNECTED.equals(action);
        if (!connected && !BluetoothDevice.ACTION_ACL_DISCONNECTED.equals(action)) return;
        BluetoothDevice d = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                ? intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice.class)
                : legacyDevice(intent);
        String name = BtDevices.name(d);
        if (name == null || name.isEmpty()) return;
        int cls = -1;
        try {
            BluetoothClass bc = d.getBluetoothClass();
            if (bc != null) cls = bc.getDeviceClass();
        } catch (SecurityException ignored) {
            // name worked, class didn't: classify by name
        }
        BtEvents.onLink(context.getApplicationContext(), name, cls, connected, System.currentTimeMillis());
    }

    @SuppressWarnings("deprecation")
    private static BluetoothDevice legacyDevice(Intent intent) {
        return intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
    }
}
