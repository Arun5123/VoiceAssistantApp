package com.example.voiceassistant.features.places;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;
import android.util.Log;

/** Hands navigation to Google Maps, or to the browser version of Maps when the app is missing. */
final class Navigator {
    private static final String TAG = "Navigator";
    private static final String MAPS_PACKAGE = "com.google.android.apps.maps";

    private Navigator() {}

    /** Starts turn-by-turn navigation to a place name or "lat,lon". */
    static boolean navigate(Context context, String destination) {
        Intent nav = new Intent(Intent.ACTION_VIEW, Uri.parse(GeoMath.navigationUri(destination)));
        nav.setPackage(MAPS_PACKAGE);
        if (start(context, nav)) return true;
        return start(context, new Intent(Intent.ACTION_VIEW, Uri.parse(GeoMath.directionsUrl(destination))));
    }

    /** Lets Maps search by itself ("petrol bunk near me") when we have no position. */
    static boolean search(Context context, String query) {
        return start(context, new Intent(Intent.ACTION_VIEW, Uri.parse(GeoMath.searchUrl(query))));
    }

    static boolean openLocationSettings(Context context) {
        return start(context, new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));
    }

    private static boolean start(Context context, Intent intent) {
        // We may be started from the background service: the overlay permission allows it with NEW_TASK.
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            context.startActivity(intent);
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            Log.w(TAG, "Couldn't start " + intent.getData() + ": " + e.getMessage());
            return false;
        }
    }
}
