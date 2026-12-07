package com.example.voiceassistant.features.perms;

import android.app.AlarmManager;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import androidx.core.content.ContextCompat;

import com.example.voiceassistant.features.callguard.CallGuard;
import com.example.voiceassistant.features.dialer.DialerRole;
import com.example.voiceassistant.features.sheets.UsageReader;
import com.example.voiceassistant.services.AssistantAccessibilityService;
import com.example.voiceassistant.services.NotificationReaderService;
import com.example.voiceassistant.utils.BatteryHelper;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Reads the phone's live permission state for {@link PermCatalog}, and says where each Settings-only item is switched on. Never throws. */
public final class PermStatus implements PermCatalog.Probe {
    private final Context c;

    public PermStatus(Context context) {
        this.c = context.getApplicationContext();
    }

    public static List<PermCatalog.Row> rows(Context c) {
        return PermCatalog.rows(Build.VERSION.SDK_INT, new PermStatus(c));
    }

    @Override
    public boolean granted(PermItem item) {
        try {
            switch (item.kind) {
                case RUNTIME:
                    for (String p : item.perms) {
                        if (ContextCompat.checkSelfPermission(c, p) != PackageManager.PERMISSION_GRANTED) return false;
                    }
                    return true;
                case SECURE:
                    return PermCatalog.ACCESSIBILITY.equals(item.id) ? AssistantAccessibilityService.isEnabled(c)
                            : NotificationReaderService.isEnabled(c);
                default:
                    return special(item.id);
            }
        } catch (RuntimeException e) {
            return false;
        }
    }

    private boolean special(String id) {
        switch (id) {
            case PermCatalog.USAGE:
                return UsageReader.hasAccess(c);
            case PermCatalog.OVERLAY:
                return Settings.canDrawOverlays(c);
            case PermCatalog.BATTERY:
                return BatteryHelper.isUnrestricted(c);
            case PermCatalog.ALARMS: {
                AlarmManager am = c.getSystemService(AlarmManager.class);
                return Build.VERSION.SDK_INT < Build.VERSION_CODES.S || (am != null && am.canScheduleExactAlarms());
            }
            case PermCatalog.FULLSCREEN: {
                NotificationManager nm = c.getSystemService(NotificationManager.class);
                return Build.VERSION.SDK_INT < 34 || (nm != null && nm.canUseFullScreenIntent());
            }
            case PermCatalog.DND: {
                NotificationManager nm = c.getSystemService(NotificationManager.class);
                return nm != null && nm.isNotificationPolicyAccessGranted();
            }
            case PermCatalog.DIALER:
                return DialerRole.held(c);
            case PermCatalog.SCREENING:
                return CallGuard.hasScreeningRole(c);
            default:
                return false;
        }
    }

    /** Manifest permissions of the runtime items that are granted right now. */
    public static Set<String> grantedPerms(Context c, List<PermCatalog.Row> rows) {
        Set<String> out = new HashSet<>();
        for (PermCatalog.Row r : rows) {
            for (String p : r.item.perms) {
                if (ContextCompat.checkSelfPermission(c, p) == PackageManager.PERMISSION_GRANTED) out.add(p);
            }
        }
        return out;
    }

    /** The screen or dialog for a SECURE or SPECIAL item, or null when this phone does not offer it. */
    public static Intent intentFor(Context c, PermItem item) {
        try {
            String pkg = "package:" + c.getPackageName();
            switch (item.id) {
                case PermCatalog.ACCESSIBILITY:
                    return AssistantAccessibilityService.settingsIntent();
                case PermCatalog.LISTENER:
                    return NotificationReaderService.settingsIntent();
                case PermCatalog.USAGE:
                    return new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS);
                case PermCatalog.OVERLAY:
                    return new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse(pkg));
                case PermCatalog.BATTERY:
                    return BatteryHelper.requestIntent(c);
                case PermCatalog.ALARMS:
                    return new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse(pkg));
                case PermCatalog.FULLSCREEN:
                    return new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse(pkg));
                case PermCatalog.DND:
                    return new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS);
                case PermCatalog.DIALER:
                    return DialerRole.request(c);
                case PermCatalog.SCREENING:
                    return CallGuard.screeningRoleRequest(c);
                default:
                    return null;
            }
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * Opens the Permissions centre by itself when the rules say so (first run; then at most once a day while something the owner chose
     * is off). Returns true when it was started. Call from an Activity that is in front.
     */
    public static boolean offerIfDue(android.app.Activity a) {
        try {
            List<PermCatalog.Row> rows = rows(a);
            boolean anyRecommendedOff = false;
            for (PermCatalog.Row r : rows) if (r.item.recommended && !r.granted) anyRecommendedOff = true;
            int offChosen = PermsPrompt.offChosen(rows, PermsPrefs.chosen(a), PermsPrefs.dontAsk(a));
            if (!PermsPrompt.shouldShow(PermsPrefs.firstRunDone(a), offChosen, anyRecommendedOff, PermsPrefs.lastShown(a), System.currentTimeMillis())) {
                return false;
            }
            PermsPrefs.markShown(a);
            a.startActivity(new Intent(a, PermissionsActivity.class));
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Number of recommended items that are off (for the voice answer). */
    public static int offRecommended(Context c) {
        int n = 0;
        for (PermCatalog.Row r : rows(c)) if (r.item.recommended && !r.granted) n++;
        return n;
    }
}
