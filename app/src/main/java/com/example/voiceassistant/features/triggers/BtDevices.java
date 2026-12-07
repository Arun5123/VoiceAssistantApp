package com.example.voiceassistant.features.triggers;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothClass;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import androidx.core.content.ContextCompat;

import com.example.voiceassistant.features.MainThread;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/** The phone's Bluetooth: paired devices, what is connected now, and the "Nearby devices" permission (Android 12+). */
final class BtDevices {
    private BtDevices() {}

    /** One paired device. */
    static final class Paired {
        final String name;
        final int deviceClass;

        Paired(String name, int deviceClass) {
            this.name = name;
            this.deviceClass = deviceClass;
        }

        DeviceKind kind() {
            return DeviceKind.classify(name, deviceClass);
        }
    }

    /** Reading device names needs BLUETOOTH_CONNECT from Android 12; before that the normal BLUETOOTH permission. */
    static boolean hasPermission(Context c) {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S
                || ContextCompat.checkSelfPermission(c, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED;
    }

    static BluetoothAdapter adapter(Context c) {
        BluetoothManager bm = c.getApplicationContext().getSystemService(BluetoothManager.class);
        return bm == null ? null : bm.getAdapter();
    }

    static boolean isOn(Context c) {
        BluetoothAdapter a = adapter(c);
        try {
            return a != null && a.isEnabled();
        } catch (SecurityException e) {
            return false;
        }
    }

    /** Paired devices (empty without permission, with Bluetooth off, or on a phone without Bluetooth). */
    static List<Paired> paired(Context c) {
        List<Paired> out = new ArrayList<>();
        BluetoothAdapter a = adapter(c);
        if (a == null || !hasPermission(c)) return out;
        try {
            Set<BluetoothDevice> bonded = a.getBondedDevices();
            if (bonded == null) return out;
            for (BluetoothDevice d : bonded) {
                String name = name(d);
                if (name == null || name.isEmpty()) continue;
                BluetoothClass cls = d.getBluetoothClass();
                out.add(new Paired(name, cls == null ? -1 : cls.getDeviceClass()));
            }
        } catch (SecurityException ignored) {
            // permission withdrawn meanwhile
        }
        List<String> names = new ArrayList<>();
        for (Paired p : out) names.add(p.name);
        if (!names.isEmpty()) BtStore.rememberPaired(c, names);
        return out;
    }

    static String name(BluetoothDevice d) {
        if (d == null) return null;
        try {
            String alias = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R ? d.getAlias() : null;
            return alias != null && !alias.isEmpty() ? alias : d.getName();
        } catch (SecurityException e) {
            return null;
        }
    }

    /**
     * Names of the devices connected now: what the receiver saw, plus the audio links Android reports
     * (A2DP and hands-free), so a car connected before Jarvis started still counts. Main thread, within ~2 s.
     */
    static void connectedNow(Context c, Consumer<List<String>> callback) {
        Context app = c.getApplicationContext();
        Set<String> names = new LinkedHashSet<>(BtStore.connected(app));
        BluetoothAdapter a = adapter(app);
        if (a == null || !hasPermission(app) || !isOn(app)) {
            if (!isOn(app)) names.clear(); // Bluetooth is off: nothing can be connected
            callback.accept(new ArrayList<>(names));
            return;
        }
        int[] profiles = {BluetoothProfile.A2DP, BluetoothProfile.HEADSET};
        AtomicInteger pending = new AtomicInteger(profiles.length);
        AtomicBoolean done = new AtomicBoolean(false);
        Runnable finish = () -> {
            if (done.compareAndSet(false, true)) callback.accept(new ArrayList<>(names));
        };
        for (int profile : profiles) {
            boolean asked;
            try {
                asked = a.getProfileProxy(app, new BluetoothProfile.ServiceListener() {
                    @Override
                    public void onServiceConnected(int p, BluetoothProfile proxy) {
                        try {
                            for (BluetoothDevice d : proxy.getConnectedDevices()) {
                                String n = name(d);
                                if (n != null && !n.isEmpty()) synchronized (names) { names.add(n); }
                            }
                        } catch (SecurityException ignored) {
                            // no permission: keep what we have
                        }
                        try {
                            a.closeProfileProxy(p, proxy);
                        } catch (RuntimeException ignored) {
                            // already closed
                        }
                        if (pending.decrementAndGet() == 0) MainThread.get().post(finish);
                    }

                    @Override
                    public void onServiceDisconnected(int p) {
                        // nothing to do
                    }
                }, profile);
            } catch (SecurityException e) {
                asked = false;
            }
            if (!asked && pending.decrementAndGet() == 0) MainThread.get().post(finish);
        }
        MainThread.get().postDelayed(finish, 2500);
    }

    /** Opens Jarvis's app page in Android settings (Permissions → Nearby devices). */
    static boolean openAppSettings(Context c) {
        try {
            c.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + c.getPackageName()))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }
}
