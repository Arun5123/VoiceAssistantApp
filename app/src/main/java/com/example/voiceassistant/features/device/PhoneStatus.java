package com.example.voiceassistant.features.device;

import android.Manifest;
import android.app.ActivityManager;
import android.app.usage.StorageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.location.LocationManager;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Environment;
import android.os.StatFs;
import android.os.storage.StorageManager;
import android.provider.Settings;
import android.telephony.SignalStrength;
import android.telephony.TelephonyManager;

import androidx.core.content.ContextCompat;

import com.example.voiceassistant.utils.Conversation;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.util.Locale;

/** Reads phone status (storage, RAM, battery, network) and words it for speech. */
final class PhoneStatus {
    private PhoneStatus() {}

    private static boolean granted(Context context, String permission) {
        return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED;
    }

    // ------------------------------------------------------------------ storage & memory

    /** {total, free} bytes of internal storage. */
    static long[] storage(Context context) {
        try {
            // Same totals as Settings > Storage (includes the system partition).
            StorageStatsManager ssm = context.getSystemService(StorageStatsManager.class);
            if (ssm != null) {
                return new long[]{ssm.getTotalBytes(StorageManager.UUID_DEFAULT), ssm.getFreeBytes(StorageManager.UUID_DEFAULT)};
            }
        } catch (Exception ignored) {
            // Fall back to the data partition below.
        }
        StatFs fs = new StatFs(Environment.getDataDirectory().getPath());
        return new long[]{fs.getTotalBytes(), fs.getAvailableBytes()};
    }

    static String storageText(Conversation c) {
        boolean ta = c.tamil();
        long[] s = storage(c.context());
        int used = DeviceText.percentUsed(s[0], s[1]);
        String free = DeviceText.size(s[1], ta), total = DeviceText.size(s[0], ta);
        String text = c.t(total + " சேமிப்பகத்தில் " + free + " காலியாக உள்ளது. " + used + " சதவீதம் பயன்பாட்டில் உள்ளது.",
                "You have " + free + " free out of " + total + " of storage. " + used + " percent is used.");
        if (s[1] < 2_000_000_000L) {
            text += " " + c.t("இடம் குறைவாக உள்ளது; பயன்படுத்தாத செயலிகள், பெரிய வீடியோக்களை நீக்கலாம்.",
                    "Space is running low; deleting unused apps or large videos would help.");
        }
        return text;
    }

    static ActivityManager.MemoryInfo memory(Context context) {
        ActivityManager am = context.getSystemService(ActivityManager.class);
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        if (am != null) am.getMemoryInfo(mi);
        return mi;
    }

    static String ramText(Conversation c) {
        boolean ta = c.tamil();
        ActivityManager.MemoryInfo mi = memory(c.context());
        if (mi.totalMem <= 0) return c.t("RAM விவரம் கிடைக்கவில்லை.", "I couldn't read the RAM details.");
        String free = DeviceText.size(mi.availMem, ta), total = DeviceText.size(mi.totalMem, ta);
        String text = c.t("உங்கள் " + total + " RAM-இல் இப்போது " + free + " காலியாக உள்ளது.",
                "About " + free + " of your " + total + " RAM is free right now.");
        if (mi.lowMemory) {
            text += " " + c.t("நினைவகம் குறைவாக உள்ளது; சில செயலிகளை மூடலாம்.", "Memory is low, so closing a few apps would help.");
        }
        return text;
    }

    // ------------------------------------------------------------------ phone info

    static String androidText(Conversation c) {
        String release = DeviceText.release(Build.VERSION.RELEASE);
        String patch = DeviceText.patchDate(Build.VERSION.SECURITY_PATCH, c.tamil());
        String text = c.t("உங்கள் போன் ஆண்ட்ராய்டு " + release + " (API " + Build.VERSION.SDK_INT + ") இல் இயங்குகிறது.",
                "Your phone runs Android " + release + ", API level " + Build.VERSION.SDK_INT + ".");
        if (patch != null) text += " " + c.t("பாதுகாப்பு அப்டேட்: " + patch + ".", "Security patch: " + patch + ".");
        return text;
    }

    static String phoneInfoText(Conversation c) {
        Context ctx = c.context();
        boolean ta = c.tamil();
        String maker = Build.MANUFACTURER == null ? "" : Build.MANUFACTURER;
        if (!maker.isEmpty()) maker = maker.substring(0, 1).toUpperCase(Locale.ROOT) + maker.substring(1);
        String model = Build.MODEL == null ? "" : Build.MODEL;
        String name = null;
        try {
            name = Settings.Global.getString(ctx.getContentResolver(), Settings.Global.DEVICE_NAME);
        } catch (RuntimeException ignored) {
            // Optional.
        }
        String phone = (model.toLowerCase(Locale.ROOT).startsWith(maker.toLowerCase(Locale.ROOT)) ? model : maker + " " + model).trim();
        long[] s = storage(ctx);
        ActivityManager.MemoryInfo mi = memory(ctx);
        StringBuilder sb = new StringBuilder();
        sb.append(c.t("இது ஒரு " + phone, "This is a " + phone));
        if (name != null && !name.trim().isEmpty() && !name.equalsIgnoreCase(model)) {
            sb.append(c.t(", பெயர் \"" + name.trim() + "\"", ", named \"" + name.trim() + "\""));
        }
        sb.append(c.t(", ஆண்ட்ராய்டு " + DeviceText.release(Build.VERSION.RELEASE),
                ", running Android " + DeviceText.release(Build.VERSION.RELEASE)));
        if (mi.totalMem > 0) sb.append(c.t(", " + DeviceText.size(mi.totalMem, ta) + " RAM", ", with " + DeviceText.size(mi.totalMem, ta) + " RAM"));
        sb.append(c.t(", " + DeviceText.size(s[0], ta) + " சேமிப்பகம் (" + DeviceText.size(s[1], ta) + " காலி).",
                " and " + DeviceText.size(s[0], ta) + " storage, " + DeviceText.size(s[1], ta) + " free."));
        String patch = DeviceText.patchDate(Build.VERSION.SECURITY_PATCH, ta);
        if (patch != null) sb.append(' ').append(c.t("பாதுகாப்பு அப்டேட்: " + patch + ".", "Security patch: " + patch + "."));
        return sb.toString();
    }

    // ------------------------------------------------------------------ battery

    static Intent batteryIntent(Context context) {
        // Sticky broadcast: a null receiver just returns the latest state.
        try {
            return ContextCompat.registerReceiver(context, null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                    ContextCompat.RECEIVER_NOT_EXPORTED);
        } catch (RuntimeException e) {
            return null;
        }
    }

    static String batteryHealthText(Conversation c) {
        Intent b = batteryIntent(c.context());
        if (b == null) return c.t("பேட்டரி விவரம் கிடைக்கவில்லை.", "I couldn't read the battery details.");
        boolean ta = c.tamil();
        int pct = BatteryAlertLogic.percent(b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1), b.getIntExtra(BatteryManager.EXTRA_SCALE, -1));
        String health = DeviceText.health(b.getIntExtra(BatteryManager.EXTRA_HEALTH, 1), ta);
        int temp = b.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Integer.MIN_VALUE);
        int mv = b.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1);
        int cycles = b.getIntExtra("android.os.extra.CYCLE_COUNT", -1); // BatteryManager.EXTRA_CYCLE_COUNT, API 34
        boolean charging = b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;

        StringBuilder sb = new StringBuilder();
        sb.append(health != null ? c.t("பேட்டரி நிலை " + health + ".", "Your battery health is " + health + ".")
                : c.t("இந்த போன் பேட்டரி நிலையைத் தெரிவிக்கவில்லை.", "This phone doesn't report battery health."));
        if (pct >= 0) {
            sb.append(' ').append(c.t("சார்ஜ் " + pct + " சதவீதம்" + (charging ? ", சார்ஜ் ஆகிறது" : ""),
                    "It's at " + pct + " percent" + (charging ? " and charging" : "")));
            if (temp != Integer.MIN_VALUE) {
                sb.append(c.t(", வெப்பநிலை " + DeviceText.celsius(temp) + " டிகிரி", ", " + DeviceText.celsius(temp) + " degrees Celsius"));
            }
            if (mv > 0) sb.append(c.t(", " + DeviceText.volts(mv) + " வோல்ட்", ", " + DeviceText.volts(mv) + " volts"));
            sb.append('.');
        }
        if (cycles > 0) {
            sb.append(' ').append(c.t("இதுவரை " + cycles + " சார்ஜ் சுழற்சிகள்.", "It has been through " + cycles + " charge cycles."));
        }
        if (temp != Integer.MIN_VALUE && DeviceText.heat(temp) == DeviceText.Heat.HOT) {
            sb.append(' ').append(c.t("பேட்டரி சூடாக உள்ளது; சற்று ஓய்வு கொடுங்கள்.", "It's running hot, so give it a rest."));
        }
        return sb.toString();
    }

    static String batteryTempText(Conversation c) {
        Intent b = batteryIntent(c.context());
        int temp = b == null ? Integer.MIN_VALUE : b.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Integer.MIN_VALUE);
        if (temp == Integer.MIN_VALUE) return c.t("பேட்டரி வெப்பநிலை கிடைக்கவில்லை.", "I couldn't read the battery temperature.");
        String deg = DeviceText.celsius(temp);
        switch (DeviceText.heat(temp)) {
            case HOT:
                return c.t("பேட்டரி " + deg + " டிகிரி, மிகவும் சூடாக உள்ளது. சார்ஜரை எடுத்து, கனமான செயலிகளை மூடி, நிழலில் வையுங்கள்.",
                        "The battery is at " + deg + " degrees Celsius. That's hot: unplug the charger, close heavy apps and keep it out of the sun.");
            case WARM:
                return c.t("பேட்டரி " + deg + " டிகிரி, சற்று சூடாக உள்ளது.",
                        "The battery is at " + deg + " degrees Celsius. That's a bit warm but okay.");
            case COLD:
                return c.t("பேட்டரி " + deg + " டிகிரி, குளிராக உள்ளது.", "The battery is at " + deg + " degrees Celsius. That's quite cold.");
            default:
                return c.t("பேட்டரி " + deg + " டிகிரி, இயல்பான அளவு.", "The battery is at " + deg + " degrees Celsius. That's normal.");
        }
    }

    // ------------------------------------------------------------------ network

    static final class Net {
        boolean connected, validated, wifi, cellular, ethernet, vpn, airplane;
        String ssid;          // null when unknown or not on Wi-Fi
        boolean ssidHidden;   // on Wi-Fi but Android redacted the name
        int wifiBars = -1;
        String operator, generation;
        int cellBars = -1;
        Network network;
    }

    static Net network(Context context) {
        Net n = new Net();
        try {
            n.airplane = Settings.Global.getInt(context.getContentResolver(), Settings.Global.AIRPLANE_MODE_ON, 0) != 0;
        } catch (RuntimeException ignored) {
            // Optional.
        }
        ConnectivityManager cm = context.getSystemService(ConnectivityManager.class);
        if (cm != null) {
            try {
                n.network = cm.getActiveNetwork();
                NetworkCapabilities caps = n.network == null ? null : cm.getNetworkCapabilities(n.network);
                if (caps != null) {
                    n.connected = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
                    n.validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
                    n.wifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
                    n.cellular = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR);
                    n.ethernet = caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET);
                    n.vpn = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN);
                    if (n.wifi && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                            && caps.getTransportInfo() instanceof WifiInfo) {
                        n.wifiBars = DeviceText.wifiBars(((WifiInfo) caps.getTransportInfo()).getRssi());
                    }
                }
            } catch (SecurityException ignored) {
                // ACCESS_NETWORK_STATE is declared; be safe anyway.
            }
        }
        if (n.wifi) readWifi(context, n);
        readCell(context, n);
        return n;
    }

    @SuppressWarnings("deprecation")
    private static void readWifi(Context context, Net n) {
        n.ssidHidden = true;
        if (!granted(context, Manifest.permission.ACCESS_WIFI_STATE)) return;
        WifiManager wm = context.getApplicationContext().getSystemService(WifiManager.class);
        if (wm == null) return;
        try {
            WifiInfo info = wm.getConnectionInfo();
            if (info == null) return;
            if (n.wifiBars < 0) n.wifiBars = DeviceText.wifiBars(info.getRssi());
            // The name is only given to apps with precise location while location is on.
            if (granted(context, Manifest.permission.ACCESS_FINE_LOCATION) && locationOn(context)) {
                n.ssid = DeviceText.ssid(info.getSSID());
            }
            n.ssidHidden = n.ssid == null;
        } catch (SecurityException ignored) {
            // Leave it hidden.
        }
    }

    private static boolean locationOn(Context context) {
        LocationManager lm = context.getSystemService(LocationManager.class);
        if (lm == null) return false;
        // isLocationEnabled() is API 28+; minSdk 26 falls back to the providers.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) return lm.isLocationEnabled();
        return lm.isProviderEnabled(LocationManager.GPS_PROVIDER) || lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER);
    }

    private static void readCell(Context context, Net n) {
        TelephonyManager tm = context.getSystemService(TelephonyManager.class);
        if (tm == null) return;
        try {
            String op = tm.getNetworkOperatorName();
            n.operator = op == null || op.trim().isEmpty() ? null : op.trim();
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                // getSignalStrength() needs no permission; it can be null with no SIM.
                SignalStrength ss = tm.getSignalStrength();
                if (ss != null) n.cellBars = ss.getLevel();
            }
            if (granted(context, Manifest.permission.READ_PHONE_STATE)) {
                try {
                    n.generation = DeviceText.generation(tm.getDataNetworkType());
                } catch (SecurityException revoked) {
                    // Permission revoked between the check and the call: no "4G/5G" label, nothing else lost.
                }
            }
        } catch (RuntimeException ignored) {
            // Operator/signal are optional extras.
        }
    }

    private static String via(Conversation c, Net n) {
        if (n.wifi) {
            return n.ssid != null ? c.t("\"" + n.ssid + "\" வைஃபை மூலம்", "Wi-Fi \"" + n.ssid + "\"") : c.t("வைஃபை மூலம்", "Wi-Fi");
        }
        if (n.cellular) {
            String what = (n.operator != null ? n.operator + " " : "") + (n.generation != null ? n.generation + " " : "");
            return c.t(what + "மொபைல் டேட்டா மூலம்", what + "mobile data");
        }
        if (n.ethernet) return c.t("ஈதர்நெட் மூலம்", "Ethernet");
        return c.t("ஒரு நெட்வொர்க் மூலம்", "a network");
    }

    static String internetText(Conversation c) {
        Net n = network(c.context());
        if (!n.connected) {
            return n.airplane ? c.t("இல்லை, விமானப் பயன்முறை (Airplane mode) இயக்கத்தில் உள்ளது; இணைய இணைப்பு இல்லை.",
                    "No. Airplane mode is on, so you're offline.")
                    : c.t("இல்லை, இப்போது இணைய இணைப்பு இல்லை. வைஃபை அல்லது மொபைல் டேட்டாவை இயக்கிப் பாருங்கள்.",
                    "No, you're offline right now. Try turning on Wi-Fi or mobile data.");
        }
        if (!n.validated) {
            return c.t("" + via(c, n) + " இணைந்துள்ளீர்கள், ஆனால் இணையம் வேலை செய்வதாகத் தெரியவில்லை.",
                    "You're connected to " + via(c, n) + ", but the internet doesn't seem to be working. It may need a sign-in or a recharge.");
        }
        return c.t("ஆம், " + via(c, n) + " இணையத்தில் இணைந்துள்ளீர்கள்.",
                "Yes, you're online through " + via(c, n) + ".");
    }

    static String wifiNameText(Conversation c) {
        Net n = network(c.context());
        if (!n.wifi) {
            String now = n.connected ? c.t(" இப்போது " + via(c, n) + " இணையத்தில் உள்ளீர்கள்.", " You're online through " + via(c, n) + ".")
                    : c.t(" இணைய இணைப்பும் இல்லை.", " You're offline at the moment.");
            return c.t("நீங்கள் வைஃபையில் இல்லை.", "You're not on Wi-Fi.") + now;
        }
        String bars = n.wifiBars >= 0 ? c.t(" சிக்னல் " + DeviceText.signal(n.wifiBars, true) + " உள்ளது.",
                " The signal is " + DeviceText.signal(n.wifiBars, false) + ".") : "";
        if (n.ssid != null) {
            return c.t("நீங்கள் \"" + n.ssid + "\" வைஃபையில் இணைந்துள்ளீர்கள்.", "You're on the Wi-Fi network \"" + n.ssid + "\".") + bars;
        }
        return c.t("நீங்கள் வைஃபையில் இணைந்துள்ளீர்கள், ஆனால் அதன் பெயரை அறிய Jarvis-க்கு துல்லியமான இருப்பிட (location) அனுமதியும் Location இயக்கமும் தேவை. Jarvis அமைப்புகளில் அதை அனுமதிக்கலாம்.",
                "You're on Wi-Fi, but Android only tells me the network's name if Jarvis has precise location permission and location is switched on. You can allow it from the Settings button in Jarvis.") + bars;
    }

    static String networkStatusText(Conversation c) {
        Net n = network(c.context());
        StringBuilder sb = new StringBuilder(internetText(c));
        if (n.wifi && n.wifiBars >= 0) {
            sb.append(' ').append(c.t("வைஃபை சிக்னல் " + DeviceText.signal(n.wifiBars, true) + " உள்ளது.",
                    "Wi-Fi signal is " + DeviceText.signal(n.wifiBars, false) + "."));
        }
        if (n.cellBars >= 0 && !n.airplane) {
            String op = n.operator != null ? n.operator + " " : "";
            sb.append(' ').append(c.t(op + "மொபைல் சிக்னல் " + DeviceText.signal(n.cellBars, true) + " உள்ளது.",
                    "Your " + op + "mobile signal is " + DeviceText.signal(n.cellBars, false)
                            + (n.generation != null && !n.wifi ? " on " + n.generation : "") + "."));
        }
        if (n.vpn) sb.append(' ').append(c.t("VPN இயக்கத்தில் உள்ளது.", "A VPN is active."));
        return sb.toString();
    }

    /** First non-loopback IPv4 address of the active network, or null. */
    static String localIp(Context context, Net n) {
        ConnectivityManager cm = context.getSystemService(ConnectivityManager.class);
        if (cm == null || n.network == null) return null;
        try {
            LinkProperties lp = cm.getLinkProperties(n.network);
            if (lp == null) return null;
            for (LinkAddress la : lp.getLinkAddresses()) {
                InetAddress a = la.getAddress();
                if (a instanceof Inet4Address && !a.isLoopbackAddress()) return a.getHostAddress();
            }
        } catch (SecurityException ignored) {
            // Fall through.
        }
        return null;
    }

    /** Words the IP answer once the public IP lookup has finished (either may be null). */
    static String ipText(Conversation c, String local, String pub) {
        boolean ta = c.tamil();
        if (local == null && pub == null) {
            return c.t("IP முகவரியைக் கண்டுபிடிக்க முடியவில்லை; இணைய இணைப்பைச் சரிபாருங்கள்.",
                    "I couldn't find your IP address. Please check the internet connection.");
        }
        StringBuilder sb = new StringBuilder();
        if (pub != null) {
            sb.append(c.t("உங்கள் பொது IP முகவரி " + DeviceText.speakIp(pub, ta) + ".",
                    "Your public IP address is " + DeviceText.speakIp(pub, ta) + "."));
        }
        if (local != null && !local.equals(pub)) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(c.t("போனின் உள்ளூர் IP " + DeviceText.speakIp(local, ta) + ".",
                    "The phone's local address on this network is " + DeviceText.speakIp(local, ta) + "."));
        }
        if (pub == null) {
            sb.append(' ').append(c.t("பொது IP-ஐ இப்போது அறிய முடியவில்லை.", "I couldn't look up the public IP right now."));
        }
        return sb.toString().trim();
    }
}
