package com.example.voiceassistant.models;

public class LatencyMetric {
    private String actionName;
    private long latencyMs;
    private long timestamp;
    private String metadata;

    public LatencyMetric(String actionName, long latencyMs, long timestamp, String metadata) {
        this.actionName = actionName;
        this.latencyMs = latencyMs;
        this.timestamp = timestamp;
        this.metadata = metadata;
    }

    public String getActionName() {
        return actionName;
    }

    public long getLatencyMs() {
        return latencyMs;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public String getMetadata() {
        return metadata;
    }

    @Override
    public String toString() {
        return "LatencyMetric{" +
                "actionName='" + actionName + '\'' +
                ", latencyMs=" + latencyMs +
                ", timestamp=" + timestamp +
                ", metadata='" + metadata + '\'' +
                '}';
    }
}
