package com.example.voiceassistant.features.api;
import android.content.Context;
/**
 * Hook for features to receive latency data for API integrations.
 * Features can implement this interface or use lambda expressions.
 */
public interface LatencyHook {
    /**
     * Called when latency data is available for the given endpoint.
     * 
     * @param context Android context
     * @param endpoint The API endpoint hostname
     * @param latencyMs The latency in milliseconds
     * @param timestamp Unix timestamp when the measurement was taken
     */
    void onLatencyData(Context context, String endpoint, long latencyMs, long timestamp);
}
