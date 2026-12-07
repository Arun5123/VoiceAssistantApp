package com.example.voiceassistant.features.comms;

import android.Manifest;
import android.content.Context;
import android.database.Cursor;
import android.provider.CallLog;

import java.util.ArrayList;
import java.util.List;

/** Reads the phone's call log (READ_CALL_LOG), newest first. Call off the main thread. */
final class CallLogReader {
    private CallLogReader() {}

    /** Enough history for "when did I last talk to X" without loading years of calls. */
    private static final int MAX_ROWS = 600;

    static boolean hasPermission(Context ctx) {
        return CommsActions.granted(ctx, Manifest.permission.READ_CALL_LOG);
    }

    static List<CallLogText.Entry> read(Context ctx) {
        List<CallLogText.Entry> out = new ArrayList<>();
        String[] projection = {CallLog.Calls.CACHED_NAME, CallLog.Calls.NUMBER, CallLog.Calls.TYPE,
                CallLog.Calls.DATE, CallLog.Calls.DURATION};
        try (Cursor c = ctx.getContentResolver().query(CallLog.Calls.CONTENT_URI, projection, null, null,
                CallLog.Calls.DATE + " DESC")) {
            if (c == null) return out;
            while (c.moveToNext() && out.size() < MAX_ROWS) {
                out.add(new CallLogText.Entry(c.getString(0), c.getString(1), c.getInt(2), c.getLong(3), c.getLong(4)));
            }
        } catch (SecurityException e) {
            // Permission revoked between the check and the query: treated as an empty log.
        }
        return out;
    }
}
