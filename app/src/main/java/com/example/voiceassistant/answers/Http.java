package com.example.voiceassistant.answers;

import com.example.voiceassistant.features.perf.LatencyTracker;
import com.example.voiceassistant.features.perf.RequestLatency;
import com.example.voiceassistant.utils.OutboundGuard;
import com.example.voiceassistant.utils.Redactor;
import android.util.Log;

import com.example.voiceassistant.BuildConfig;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * Minimal GET client for the free public APIs the assistant uses (also used by features). Every request goes through
 * {@link OutboundGuard}, which keeps card and login secrets and private details on the phone and counts the hosts.
 */
public final class Http {
    private static final String TAG = "Http";
    // Wikimedia requires a descriptive User-Agent; other services are fine with it too.
    private static final String USER_AGENT = "VoiceAssistantApp/" + BuildConfig.VERSION_NAME
            + " (Android personal voice assistant)";
    private static final int MAX_BYTES = 400_000;

    private Http() {}

    /**
     * GET with one retry, since mobile connections often drop a single request. A refusal from the
     * server (rate limit, not found) is not retried: asking again at once only makes it worse.
     */
    public static String get(String url) {
        boolean[] retry = {false};
        String result = getOnce(url, retry);
        if (result == null && retry[0]) {
            try {
                Thread.sleep(600);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return null;
            }
            result = getOnce(url, new boolean[1]);
        }
        return result;
    }

    /** retry[0] is set when the request failed in a way worth trying again (network, server error). */
    private static String getOnce(String url, boolean[] retry) {
        HttpURLConnection conn = null;
        RequestLatency.Handle timing = RequestLatency.GLOBAL.start();
        String host = extractHost(url);
        LatencyTracker.StartHandle endpointTiming = LatencyTracker.global().startHttpRequest(host);
        try {
            conn = OutboundGuard.open(url);
            conn.setRequestProperty("User-Agent", USER_AGENT);
            conn.setRequestProperty("Accept-Language", "en-IN,en;q=0.9,ta;q=0.8");
            conn.setConnectTimeout(6000);
            conn.setReadTimeout(8000);
            long t0 = System.currentTimeMillis();
            int code = conn.getResponseCode();
            long ms = System.currentTimeMillis() - t0;
            if (code != HttpURLConnection.HTTP_OK) {
                Log.w(TAG, "HTTP " + code + " for " + Redactor.url(url));
                retry[0] = code >= 500;
                timing.fail();
                endpointTiming.fail();
                return null;
            }
            // First successful response is the cold start.
            if (RequestLatency.GLOBAL.coldMs() < 0) RequestLatency.GLOBAL.recordCold(ms);
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                StringBuilder sb = new StringBuilder();
                char[] buf = new char[8192];
                int n;
                while ((n = reader.read(buf)) > 0 && sb.length() < MAX_BYTES) sb.append(buf, 0, n);
                timing.ok(ms);
                endpointTiming.ok(ms);
                return sb.toString();
            }
        } catch (OutboundGuard.Blocked e) {
            // Kept on the phone on purpose: asking again would be blocked (and counted) again, 600 ms later. OutboundGuard has
            // already counted it with its reason for "what left my phone".
            retry[0] = false;
            timing.fail();
            endpointTiming.fail();
            return null;
        } catch (IOException e) {
            Log.w(TAG, "Request failed: " + e.getMessage());
            retry[0] = true;
            timing.fail();
            endpointTiming.fail();
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    /** Extract hostname from URL for endpoint tracking. */
    private static String extractHost(String url) {
        try {
            int hostStart = url.indexOf("://");
            if (hostStart < 0) hostStart = 0;
            else hostStart += 3;
            int hostEnd = url.indexOf('/', hostStart);
            int portStart = url.indexOf(':', hostStart);
            if (portStart >= 0 && (hostEnd < 0 || portStart < hostEnd)) hostEnd = portStart;
            if (hostEnd < 0) hostEnd = url.length();
            return url.substring(hostStart, hostEnd).toLowerCase();
        } catch (Exception e) {
            return "unknown";
        }
    }

    public static String enc(String s) {
        try {
            return URLEncoder.encode(s, "UTF-8").replace("+", "%20");
        } catch (Exception e) {
            return s;
        }
    }
}
